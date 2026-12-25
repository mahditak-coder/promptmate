package ir.promptmate.app.ai;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

/** Tests the real HTTP code path against a tiny local OpenAI-compatible mock server. */
public class AiClientTest {

    // ------------------------------------------------------------ mock server

    private static final class Reply {
        final int code;
        final String body;

        Reply(int code, String body) {
            this.code = code;
            this.body = body;
        }
    }

    private static final class MockServer implements Closeable {
        private final ServerSocket ss;
        private final Map<String, Reply> routes = new HashMap<>();
        private final Map<String, java.util.ArrayDeque<Reply>> queues = new HashMap<>();
        final java.util.List<String> bodies = java.util.Collections.synchronizedList(new java.util.ArrayList<String>());
        final AtomicReference<String> lastPath = new AtomicReference<>("");
        final AtomicReference<String> lastAuth = new AtomicReference<>("");
        final AtomicReference<String> lastBody = new AtomicReference<>("");

        MockServer() throws IOException {
            ss = new ServerSocket(0, 20, InetAddress.getLoopbackAddress());
            Thread t = new Thread(this::loop, "mock-http");
            t.setDaemon(true);
            t.start();
        }

        int port() {
            return ss.getLocalPort();
        }

        synchronized void route(String path, int code, String body) {
            routes.put(path, new Reply(code, body));
        }

        /** Replies served in order before the fixed route is used. */
        synchronized void queue(String path, int code, String body) {
            java.util.ArrayDeque<Reply> q = queues.get(path);
            if (q == null) {
                q = new java.util.ArrayDeque<>();
                queues.put(path, q);
            }
            q.add(new Reply(code, body));
        }

        private void loop() {
            while (!ss.isClosed()) {
                try (Socket s = ss.accept()) {
                    s.setSoTimeout(5000);
                    BufferedInputStream in = new BufferedInputStream(s.getInputStream());
                    String requestLine = readLine(in);
                    if (requestLine == null || requestLine.isEmpty()) continue;
                    String[] parts = requestLine.split(" ");
                    String method = parts.length > 0 ? parts[0] : "GET";
                    String path = parts.length > 1 ? parts[1] : "/";
                    int q = path.indexOf('?');
                    if (q >= 0) path = path.substring(0, q);
                    Map<String, String> headers = new HashMap<>();
                    String line;
                    while ((line = readLine(in)) != null && !line.isEmpty()) {
                        int c = line.indexOf(':');
                        if (c > 0) headers.put(line.substring(0, c).trim().toLowerCase(Locale.ROOT), line.substring(c + 1).trim());
                    }
                    int len = 0;
                    try {
                        len = Integer.parseInt(headers.getOrDefault("content-length", "0"));
                    } catch (Exception ignored) {
                    }
                    byte[] bodyBytes = new byte[len];
                    int off = 0;
                    while (off < len) {
                        int n = in.read(bodyBytes, off, len - off);
                        if (n < 0) break;
                        off += n;
                    }
                    lastPath.set(path);
                    lastAuth.set(headers.getOrDefault("authorization", ""));
                    String sentBody = new String(bodyBytes, 0, off, StandardCharsets.UTF_8);
                    lastBody.set(sentBody);
                    bodies.add(sentBody);

                    Reply r;
                    synchronized (this) {
                        java.util.ArrayDeque<Reply> dq = queues.get(path);
                        r = (dq != null && !dq.isEmpty()) ? dq.poll() : routes.get(path);
                    }
                    if (r == null) r = new Reply(404, "{\"error\":{\"message\":\"no route for " + method + " " + path + "\"}}");
                    byte[] out = r.body.getBytes(StandardCharsets.UTF_8);
                    String head = "HTTP/1.1 " + r.code + " X\r\nContent-Type: application/json\r\nContent-Length: " + out.length + "\r\nConnection: close\r\n\r\n";
                    OutputStream os = s.getOutputStream();
                    os.write(head.getBytes(StandardCharsets.US_ASCII));
                    os.write(out);
                    os.flush();
                } catch (Exception ignored) {
                }
            }
        }

        private static String readLine(InputStream in) throws IOException {
            ByteArrayOutputStream buf = new ByteArrayOutputStream();
            int b;
            boolean any = false;
            while ((b = in.read()) != -1) {
                any = true;
                if (b == '\n') break;
                if (b != '\r') buf.write(b);
            }
            if (!any) return null;
            return buf.toString("UTF-8");
        }

        @Override
        public void close() throws IOException {
            ss.close();
        }
    }

    private MockServer server;
    private String base;

    @Before
    public void setUp() throws Exception {
        server = new MockServer();
        base = "http://127.0.0.1:" + server.port() + "/v1";
    }

    @After
    public void tearDown() throws Exception {
        if (server != null) server.close();
    }

    private Provider custom() {
        return Provider.custom("c1", "Test", base, "test-model");
    }

    // ------------------------------------------------------------------ tests

    @Test
    public void openRouterModels_freeStateComesFromPricingFields() throws Exception {
        String body = "{\"data\":["
                + "{\"id\":\"openrouter/free\",\"name\":\"Free Models Router\",\"context_length\":8192,\"pricing\":{\"prompt\":\"0\",\"completion\":\"0\"}},"
                + "{\"id\":\"vendor/paid\",\"name\":\"Paid Model\",\"pricing\":{\"prompt\":\"0.000001\",\"completion\":\"0.000002\"}},"
                + "{\"id\":\"vendor/request-fee\",\"pricing\":{\"prompt\":\"0\",\"completion\":\"0\",\"request\":\"0.1\"}},"
                + "{\"id\":\"vendor/unknown-price\"}"
                + "]}";
        server.route("/v1/models", 200, body);
        List<ModelInfo> models = AiClient.listModels(custom(), "sk-test");
        assertEquals(4, models.size());
        assertEquals("/v1/models", server.lastPath.get());
        assertEquals("Bearer sk-test", server.lastAuth.get());

        assertEquals("openrouter/free", models.get(0).id);
        assertEquals(ModelInfo.FREE_YES, models.get(0).free);
        assertEquals(8192, models.get(0).contextLength);

        assertEquals(ModelInfo.FREE_NO, models.get(1).free);
        // Zero token price but a non-zero request fee must not be labelled free.
        assertEquals(ModelInfo.FREE_NO, models.get(2).free);
        assertEquals("vendor/request-fee", models.get(2).name); // name falls back to id
        // No pricing data at all: unknown, never guessed as free.
        assertEquals(ModelInfo.FREE_UNKNOWN, models.get(3).free);
    }

    @Test
    public void openAiStyleModels_plainDataIsUnknownPrice() throws Exception {
        server.route("/v1/models", 200, "{\"object\":\"list\",\"data\":[{\"id\":\"gpt-4o-mini\",\"owned_by\":\"x\"},{\"id\":\"gpt-4o\"}]}");
        List<ModelInfo> models = AiClient.listModels(custom(), "k");
        assertEquals(2, models.size());
        assertEquals(ModelInfo.FREE_UNKNOWN, models.get(0).free);
        assertEquals("gpt-4o-mini", models.get(0).id);
    }

    @Test
    public void chat_sendsOpenAiFormatAndReadsContent() throws Exception {
        server.route("/v1/chat/completions", 200,
                "{\"choices\":[{\"message\":{\"role\":\"assistant\",\"content\":\"پرامپت نهایی\"}}]}");
        String out = AiClient.chat(custom(), "sk-abc", "test-model", "SYS", "USER", 0.4, 900);
        assertEquals("پرامپت نهایی", out);
        assertEquals("/v1/chat/completions", server.lastPath.get());
        assertEquals("Bearer sk-abc", server.lastAuth.get());
        JSONObject sent = new JSONObject(server.lastBody.get());
        assertEquals("test-model", sent.getString("model"));
        assertEquals(900, sent.getInt("max_tokens"));
        assertEquals("SYS", sent.getJSONArray("messages").getJSONObject(0).getString("content"));
        assertEquals("system", sent.getJSONArray("messages").getJSONObject(0).getString("role"));
        assertEquals("USER", sent.getJSONArray("messages").getJSONObject(1).getString("content"));
    }

    @Test
    public void chat_readsArrayContentParts() throws Exception {
        server.route("/v1/chat/completions", 200,
                "{\"choices\":[{\"message\":{\"content\":[{\"type\":\"text\",\"text\":\"A\"},{\"type\":\"text\",\"text\":\"B\"}]}}]}");
        assertEquals("A\nB", AiClient.chat(custom(), "k", "m", "s", "u", 0.4, 100));
    }

    @Test
    public void chat_401ShowsReadableMessage() throws Exception {
        // Note: the JDK HttpURLConnection drops the body of a 401 reply, so the message must be useful on its own.
        server.route("/v1/chat/completions", 401, "{\"error\":{\"message\":\"No auth credentials found\",\"code\":401}}");
        try {
            AiClient.chat(custom(), "bad-key", "m", "s", "u", 0.4, 100);
            fail("expected AiException");
        } catch (AiException e) {
            assertEquals(401, e.httpCode);
            String msg = e.userMessage();
            assertTrue(msg.contains("کلید API"));
            assertTrue(msg.contains("401"));
        }
    }

    @Test
    public void chat_403KeepsRealServerDetail() throws Exception {
        server.route("/v1/chat/completions", 403, "{\"error\":{\"message\":\"Key disabled by owner\"}}");
        try {
            AiClient.chat(custom(), "k", "m", "s", "u", 0.4, 100);
            fail("expected AiException");
        } catch (AiException e) {
            assertEquals(403, e.httpCode);
            assertTrue(e.userMessage().contains("Key disabled by owner"));
        }
    }

    @Test
    public void chat_429AndMalformedAreHandled() throws Exception {
        server.route("/v1/chat/completions", 429, "{\"error\":{\"message\":\"Rate limit exceeded\"}}");
        try {
            AiClient.chat(custom(), "k", "m", "s", "u", 0.4, 100);
            fail();
        } catch (AiException e) {
            assertTrue(e.userMessage().contains("429"));
            assertTrue(e.userMessage().contains("Rate limit exceeded"));
        }
    }

    @Test
    public void chat_malformedBodyDoesNotCrash() throws Exception {
        server.route("/v1/chat/completions", 200, "<html>not json</html>");
        try {
            AiClient.chat(custom(), "k", "m", "s", "u", 0.4, 100);
            fail();
        } catch (AiException e) {
            assertNotNull(e.userMessage());
        }
    }

    @Test
    public void testConnection_fallsBackToChatWhenModelsEndpointMissing() throws Exception {
        server.route("/v1/models", 404, "{\"error\":{\"message\":\"not found\"}}");
        server.route("/v1/chat/completions", 200, "{\"choices\":[{\"message\":{\"content\":\"OK\"}}]}");
        String msg = AiClient.testConnection(custom(), "k", "test-model");
        assertTrue(msg.contains("موفق"));
    }

    @Test
    public void testConnection_reportsModelCount() throws Exception {
        server.route("/v1/models", 200, "{\"data\":[{\"id\":\"a\"},{\"id\":\"b\"},{\"id\":\"c\"}]}");
        String msg = AiClient.testConnection(custom(), "k", "");
        assertTrue(msg.contains("3"));
    }

    @Test
    public void testConnection_reportsAuthErrorWithoutFallback() throws Exception {
        server.route("/v1/models", 401, "{\"error\":{\"message\":\"invalid key\"}}");
        server.route("/v1/chat/completions", 200, "{\"choices\":[{\"message\":{\"content\":\"OK\"}}]}");
        try {
            AiClient.testConnection(custom(), "k", "m");
            fail();
        } catch (AiException e) {
            assertEquals(401, e.httpCode);
        }
    }

    @Test
    public void networkFailure_isReadable() throws Exception {
        int port;
        try (ServerSocket s = new ServerSocket(0)) {
            port = s.getLocalPort();
        }
        Provider p = Provider.custom("c", "T", "http://127.0.0.1:" + port + "/v1", "m");
        try {
            AiClient.chat(p, "k", "m", "s", "u", 0.4, 100);
            fail();
        } catch (AiException e) {
            String m = e.userMessage();
            assertTrue(m.contains("شبکه") || m.contains("اتصال"));
        }
    }

    @Test
    public void validation_rejectsBadUrlsAndEmptyModel() throws Exception {
        try {
            AiClient.chat(Provider.custom("c", "T", "ftp://x", "m"), "k", "m", "s", "u", 0.4, 10);
            fail();
        } catch (AiException e) {
            assertTrue(e.userMessage().contains("https"));
        }
        try {
            AiClient.chat(Provider.custom("c", "T", "https://example.com/v1", ""), "k", "", "s", "u", 0.4, 10);
            fail();
        } catch (AiException e) {
            assertTrue(e.userMessage().contains("مدل"));
        }
    }

    @Test
    public void chat_retriesWithoutTemperatureWhenModelRejectsIt() throws Exception {
        // Reasoning models can reject any temperature other than 1 (HTTP 400). The client must retry once without it.
        server.queue("/v1/chat/completions", 400,
                "{\"error\":{\"message\":\"Unsupported value: 'temperature' must be 1\",\"code\":400}}");
        server.route("/v1/chat/completions", 200, "{\"choices\":[{\"message\":{\"content\":\"OK\"}}]}");

        String out = AiClient.chat(custom(), "k", "reasoning-model", "s", "u", 0.4, 900);
        assertEquals("OK", out);
        assertEquals(2, server.bodies.size());
        JSONObject first = new JSONObject(server.bodies.get(0));
        JSONObject second = new JSONObject(server.bodies.get(1));
        assertEquals(0.4, first.getDouble("temperature"), 0.0001);
        assertTrue("retry must not send temperature", !second.has("temperature"));
        assertEquals("reasoning-model", second.getString("model"));
        assertEquals(900, second.getInt("max_tokens"));
        assertEquals(first.getJSONArray("messages").toString(), second.getJSONArray("messages").toString());
    }

    @Test
    public void chat_other400ErrorsAreNotRetried() throws Exception {
        server.route("/v1/chat/completions", 400, "{\"error\":{\"message\":\"max_tokens is too large\"}}");
        try {
            AiClient.chat(custom(), "k", "m", "s", "u", 0.4, 100);
            fail("expected AiException");
        } catch (AiException e) {
            assertEquals(400, e.httpCode);
            assertTrue(e.userMessage().contains("max_tokens is too large"));
        }
        assertEquals(1, server.bodies.size());
    }

    @Test
    public void chat_emptyReplyBecauseOfLength_isRetriedWithoutTokenCap() throws Exception {
        // Reasoning models (for example SubQ Savant) share one output allowance between the
        // reasoning and the answer. When the cap is used up first, the server answers 200 with
        // content = null, finish_reason = "length" and an encrypted reasoning field.
        server.queue("/v1/chat/completions", 200,
                "{\"choices\":[{\"message\":{\"role\":\"assistant\",\"content\":null,\"reasoning\":\"rt1.enc\"},\"finish_reason\":\"length\"}]}");
        server.route("/v1/chat/completions", 200,
                "{\"choices\":[{\"message\":{\"role\":\"assistant\",\"content\":\"پرامپت نهایی\"},\"finish_reason\":\"stop\"}]}");

        String out = AiClient.chat(custom(), "k", "subq-savant-1.4", "SYS", "USER", 0.4, 1300);
        assertEquals("پرامپت نهایی", out);
        assertEquals(2, server.bodies.size());
        JSONObject first = new JSONObject(server.bodies.get(0));
        JSONObject second = new JSONObject(server.bodies.get(1));
        assertEquals(1300, first.getInt("max_tokens"));
        assertTrue("retry must not send max_tokens", !second.has("max_tokens"));
        assertEquals(0.4, second.getDouble("temperature"), 0.0001);
        assertEquals("subq-savant-1.4", second.getString("model"));
        assertEquals(first.getJSONArray("messages").toString(), second.getJSONArray("messages").toString());
    }

    @Test
    public void chat_emptyReplyWithoutLengthFinish_isNotRetried() throws Exception {
        server.route("/v1/chat/completions", 200,
                "{\"choices\":[{\"message\":{\"role\":\"assistant\",\"content\":\"\"},\"finish_reason\":\"stop\"}]}");
        try {
            AiClient.chat(custom(), "k", "m", "s", "u", 0.4, 100);
            fail("expected AiException");
        } catch (AiException e) {
            assertTrue(e.userMessage().contains("پاسخ خالی"));
        }
        assertEquals(1, server.bodies.size());
    }

    @Test
    public void chat_stillEmptyAfterCapRetry_showsLengthMessage() throws Exception {
        server.route("/v1/chat/completions", 200,
                "{\"choices\":[{\"message\":{\"role\":\"assistant\",\"content\":null},\"finish_reason\":\"length\"}]}");
        try {
            AiClient.chat(custom(), "k", "subq-savant-1.4", "s", "u", 0.4, 1300);
            fail("expected AiException");
        } catch (AiException e) {
            assertTrue(e.userMessage().contains("سقف طول پاسخ"));
        }
        assertEquals(2, server.bodies.size());
        assertTrue("retry must not send max_tokens", !new JSONObject(server.bodies.get(1)).has("max_tokens"));
    }

    @Test
    public void urlJoining_handlesSlashesAndAbsolutePaths() {
        assertEquals("https://a.com/v1/chat/completions", Provider.joinUrl("https://a.com/v1/", "/chat/completions"));
        assertEquals("https://a.com/v1/chat/completions", Provider.joinUrl("https://a.com/v1", "chat/completions"));
        assertEquals("https://other.com/x", Provider.joinUrl("https://a.com/v1", "https://other.com/x"));
        assertEquals(Provider.OPENROUTER_BASE + "/models", Provider.openRouter().modelsUrl());
        assertEquals(Provider.OPENROUTER_BASE + "/chat/completions", Provider.openRouter().chatUrl());
    }
}
