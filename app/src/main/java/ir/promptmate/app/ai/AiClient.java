package ir.promptmate.app.ai;

import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONTokener;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import javax.net.ssl.SSLException;

/**
 * One shared HTTP engine for every provider.
 * It speaks the OpenAI Chat Completions format:
 *   GET  {baseUrl}{modelsPath}
 *   POST {baseUrl}{chatPath}
 * Pure Java, so it can be tested on the JVM without Android.
 */
public final class AiClient {
    public static final int CONNECT_TIMEOUT_MS = 15000;
    public static final int MODELS_READ_TIMEOUT_MS = 30000;
    public static final int CHAT_READ_TIMEOUT_MS = 100000;
    private static final String USER_AGENT = "PromptMate/1.1 (Android)";

    private AiClient() {
    }

    private static final class Raw {
        final int code;
        final String body;

        Raw(int code, String body) {
            this.code = code;
            this.body = body;
        }
    }

    // ---------------------------------------------------------------- models

    public static List<ModelInfo> listModels(Provider p, String apiKey) throws AiException {
        validate(p);
        String url = Provider.joinUrl(p.baseUrl, p.modelsPath);
        Raw r = request("GET", url, p, apiKey, null, MODELS_READ_TIMEOUT_MS, null);
        if (r.code < 200 || r.code >= 300) throw httpError(r, "دریافت فهرست مدل‌ها");
        try {
            Object root = new JSONTokener(r.body).nextValue();
            JSONArray arr = null;
            if (root instanceof JSONObject) {
                JSONObject o = (JSONObject) root;
                arr = o.optJSONArray("data");
                if (arr == null) arr = o.optJSONArray("models");
            } else if (root instanceof JSONArray) {
                arr = (JSONArray) root;
            }
            if (arr == null) {
                throw new AiException("پاسخ سرور برای فهرست مدل‌ها قابل خواندن نبود.", r.code, snippet(r.body));
            }
            List<ModelInfo> out = new ArrayList<>();
            for (int i = 0; i < arr.length(); i++) {
                JSONObject m = arr.optJSONObject(i);
                if (m == null) continue;
                String id = m.optString("id", "").trim();
                if (id.isEmpty()) id = m.optString("model", "").trim();
                if (id.isEmpty()) id = m.optString("name", "").trim();
                if (id.isEmpty()) continue;
                String name = m.optString("name", "").trim();
                if (name.isEmpty()) name = id;
                int free = freeState(m, id, p.isOpenRouter());
                int ctx = m.optInt("context_length", m.optInt("context_window", m.optInt("max_context_length", 0)));
                out.add(new ModelInfo(id, name, free, ctx));
            }
            return out;
        } catch (AiException e) {
            throw e;
        } catch (Exception e) {
            throw new AiException("پاسخ سرور برای فهرست مدل‌ها قابل خواندن نبود.", r.code, snippet(r.body));
        }
    }

    /** Uses only the price fields that the API really returned. Unknown stays unknown. */
    static int freeState(JSONObject model, String id, boolean openRouter) {
        JSONObject pricing = model.optJSONObject("pricing");
        if (pricing != null) {
            boolean any = false;
            boolean allZero = true;
            String[] keys = {"prompt", "completion", "request", "image", "web_search", "internal_reasoning"};
            for (String k : keys) {
                if (!pricing.has(k) || pricing.isNull(k)) continue;
                double v = parsePrice(pricing.opt(k));
                if (Double.isNaN(v)) continue;
                any = true;
                if (v != 0d) allZero = false;
            }
            if (any) return allZero ? ModelInfo.FREE_YES : ModelInfo.FREE_NO;
        }
        if (openRouter && id.endsWith(":free")) return ModelInfo.FREE_YES;
        return ModelInfo.FREE_UNKNOWN;
    }

    private static double parsePrice(Object v) {
        if (v == null) return Double.NaN;
        try {
            String s = String.valueOf(v).trim();
            if (s.isEmpty()) return Double.NaN;
            return Double.parseDouble(s);
        } catch (Exception e) {
            return Double.NaN;
        }
    }

    // ------------------------------------------------------------------ chat

    public static String chat(Provider p, String apiKey, String model, String systemPrompt,
                              String userPrompt, double temperature, int maxTokens) throws AiException {
        return chat(p, apiKey, model, systemPrompt, userPrompt, temperature, maxTokens, null);
    }

    /** Same as chat, with an optional token that lets the user cancel the request. */
    public static String chat(Provider p, String apiKey, String model, String systemPrompt,
                              String userPrompt, double temperature, int maxTokens,
                              CancelToken cancel) throws AiException {
        validate(p);
        String m = model == null ? "" : model.trim();
        if (m.isEmpty()) throw new AiException("مدلی انتخاب نشده است. در تنظیمات یک مدل انتخاب کنید.");
        if (userPrompt == null || userPrompt.trim().isEmpty()) throw new AiException("متن درخواست خالی است.");
        if (cancel != null && cancel.isCancelled()) throw new AiException("عملیات لغو شد.");
        String url = Provider.joinUrl(p.baseUrl, p.chatPath);
        boolean withTemperature = true;
        Raw r = request("POST", url, p, apiKey,
                chatBody(m, systemPrompt, userPrompt, temperature, maxTokens, withTemperature, true), CHAT_READ_TIMEOUT_MS, cancel);
        // Some models (for example reasoning models) only accept temperature = 1 and reject any other value
        // with HTTP 400. In that case send the same request again without the temperature field.
        if ((r.code == 400 || r.code == 422) && mentionsTemperature(r.body)) {
            if (cancel != null && cancel.isCancelled()) throw new AiException("عملیات لغو شد.");
            withTemperature = false;
            Raw retry = request("POST", url, p, apiKey,
                    chatBody(m, systemPrompt, userPrompt, temperature, maxTokens, withTemperature, true), CHAT_READ_TIMEOUT_MS, cancel);
            if (retry.code >= 200 && retry.code < 300) r = retry;
        }
        if (r.code < 200 || r.code >= 300) throw httpError(r, "ساخت پرامپت");
        Answer a = parseAnswer(r.body, r.code);
        // Reasoning models share one output allowance between the reasoning and the answer.
        // When the allowance is used up before the answer starts, the server answers 200 with
        // an empty content and finish_reason = "length". In that case send the same request once
        // more without a token cap, so the provider's own default applies.
        if (a.content.isEmpty() && "length".equalsIgnoreCase(a.finishReason)) {
            if (cancel != null && cancel.isCancelled()) throw new AiException("عملیات لغو شد.");
            try {
                Raw noCap = request("POST", url, p, apiKey,
                        chatBody(m, systemPrompt, userPrompt, temperature, maxTokens, withTemperature, false), CHAT_READ_TIMEOUT_MS, cancel);
                if (noCap.code >= 200 && noCap.code < 300) {
                    Answer b = parseAnswer(noCap.body, noCap.code);
                    if (!b.content.isEmpty()) return b.content;
                }
            } catch (AiException e) {
                if (cancel != null && cancel.isCancelled()) throw new AiException("عملیات لغو شد.");
                // Fall through to the readable error below.
            }
        }
        if (a.content.isEmpty()) {
            if ("length".equalsIgnoreCase(a.finishReason)) {
                throw new AiException("مدل به سقف طول پاسخ رسید و متنی تولید نکرد. کمی بعد دوباره تلاش کنید یا سطح جزئیات را کوتاه‌تر کنید.");
            }
            throw new AiException("مدل پاسخ خالی برگرداند. مدل یا سطح جزئیات را تغییر دهید و دوباره تلاش کنید.");
        }
        return a.content;
    }

    private static final class Answer {
        final String content;
        final String finishReason;

        Answer(String content, String finishReason) {
            this.content = content == null ? "" : content;
            this.finishReason = finishReason == null ? "" : finishReason;
        }
    }

    /** Reads the answer text and the finish reason from a 2xx chat reply. */
    private static Answer parseAnswer(String body, int httpCode) throws AiException {
        try {
            JSONObject root = new JSONObject(body);
            if (root.has("error") && !root.isNull("error")) {
                throw new AiException("ارائه‌دهنده خطا برگرداند.", httpCode, extractErrorMessage(body));
            }
            JSONArray choices = root.optJSONArray("choices");
            if (choices == null || choices.length() == 0) {
                throw new AiException("پاسخ سرور شامل متن نبود.", httpCode, snippet(body));
            }
            JSONObject first = choices.optJSONObject(0);
            if (first == null) throw new AiException("پاسخ سرور قابل خواندن نبود.", httpCode, snippet(body));
            JSONObject msg = first.optJSONObject("message");
            if (msg == null) msg = first;
            String content = readContent(msg.opt("content"));
            if (content == null || content.trim().isEmpty()) {
                // Some reasoning models put text in "reasoning_content" or "text" only.
                content = readContent(msg.opt("reasoning_content"));
            }
            if (content == null || content.trim().isEmpty()) {
                content = readContent(msg.opt("text"));
            }
            return new Answer(content, first.optString("finish_reason", ""));
        } catch (AiException e) {
            throw e;
        } catch (Exception e) {
            throw new AiException("پاسخ سرور قابل خواندن نبود.", httpCode, snippet(body));
        }
    }

    private static String chatBody(String model, String systemPrompt, String userPrompt,
                                   double temperature, int maxTokens, boolean withTemperature,
                                   boolean withMaxTokens) throws AiException {
        JSONObject body = new JSONObject();
        try {
            body.put("model", model);
            JSONArray messages = new JSONArray();
            if (systemPrompt != null && !systemPrompt.isEmpty()) {
                messages.put(new JSONObject().put("role", "system").put("content", systemPrompt));
            }
            messages.put(new JSONObject().put("role", "user").put("content", userPrompt));
            body.put("messages", messages);
            if (withTemperature) body.put("temperature", temperature);
            if (withMaxTokens) body.put("max_tokens", maxTokens);
            body.put("stream", false);
        } catch (Exception e) {
            throw new AiException("ساخت درخواست ممکن نشد.");
        }
        return body.toString();
    }

    /** True when the provider rejected the request because of the temperature field. */
    static boolean mentionsTemperature(String body) {
        String detail = extractErrorMessage(body);
        return detail != null && detail.toLowerCase(java.util.Locale.ROOT).contains("temperature");
    }

    private static String readContent(Object content) {
        if (content == null || content == JSONObject.NULL) return null;
        if (content instanceof String) return (String) content;
        if (content instanceof JSONArray) {
            StringBuilder sb = new StringBuilder();
            JSONArray arr = (JSONArray) content;
            for (int i = 0; i < arr.length(); i++) {
                Object part = arr.opt(i);
                if (part instanceof JSONObject) {
                    String t = ((JSONObject) part).optString("text", "");
                    if (!t.isEmpty()) {
                        if (sb.length() > 0) sb.append('\n');
                        sb.append(t);
                    }
                } else if (part instanceof String) {
                    if (sb.length() > 0) sb.append('\n');
                    sb.append((String) part);
                }
            }
            return sb.toString();
        }
        return null;
    }

    // ------------------------------------------------------------------ test

    /**
     * Tries the models endpoint first. If the provider does not offer it, sends a tiny chat request
     * so the test reflects what the app really needs.
     */
    public static String testConnection(Provider p, String apiKey, String model) throws AiException {
        validate(p);
        AiException modelsError;
        try {
            List<ModelInfo> list = listModels(p, apiKey);
            String msg = "اتصال برقرار شد ✓\n" + list.size() + " مدل از API دریافت شد.";
            if (!list.isEmpty()) {
                ModelInfo first = list.get(0);
                msg += "\nنمونه: " + first.id;
            }
            return msg;
        } catch (AiException e) {
            modelsError = e;
            if (e.httpCode != 400 && e.httpCode != 404 && e.httpCode != 405 && e.httpCode != 501) {
                throw e;
            }
        }
        String m = model == null ? "" : model.trim();
        if (m.isEmpty()) m = p.modelId == null ? "" : p.modelId.trim();
        if (m.isEmpty()) throw modelsError;
        chat(p, apiKey, m, "You are a connection test. Follow the instruction exactly.",
                "Reply with the single word: OK", 0.0, 16);
        return "اتصال برقرار شد ✓\nفهرست مدل‌ها در این سرویس در دسترس نبود؛ آزمایش با یک درخواست چت موفق بود.";
    }

    // ---------------------------------------------------------------- errors

    private static void validate(Provider p) throws AiException {
        if (p == null) throw new AiException("ارائه‌دهنده‌ای انتخاب نشده است.");
        String base = p.baseUrl == null ? "" : p.baseUrl.trim();
        if (base.isEmpty()) throw new AiException("آدرس سرور (Base URL) خالی است.");
        boolean https = base.regionMatches(true, 0, "https://", 0, 8);
        // Cleartext http is refused, except for a loopback address that never leaves the device
        // (used by the local JVM tests). The manifest also sets usesCleartextTraffic=false.
        boolean loopback = base.regionMatches(true, 0, "http://127.0.0.1", 0, 16)
                || base.regionMatches(true, 0, "http://localhost", 0, 16)
                || base.regionMatches(true, 0, "http://[::1]", 0, 12);
        if (!https && !loopback) {
            throw new AiException("آدرس سرور باید با https:// شروع شود. اتصال ناامن (http) پشتیبانی نمی‌شود.");
        }
    }

    private static AiException httpError(Raw r, String action) {
        String detail = extractErrorMessage(r.body);
        int c = r.code;
        String msg;
        if (c == 401 || c == 403) {
            msg = "کلید API پذیرفته نشد (" + c + "). کلید را در تنظیمات بررسی کنید.";
        } else if (c == 402) {
            msg = "اعتبار حساب ارائه‌دهنده کافی نیست (402).";
        } else if (c == 404) {
            msg = "مدل، مسیر درخواست یا آدرس سرور پیدا نشد (404).";
        } else if (c == 429) {
            msg = "محدودیت تعداد درخواست یا پایان سهمیه (429). کمی بعد دوباره تلاش کنید.";
        } else if (c == 400 || c == 422) {
            msg = "درخواست نامعتبر بود (" + c + ").";
        } else if (c >= 500) {
            msg = "خطای سرور ارائه‌دهنده (" + c + "). دوباره تلاش کنید.";
        } else {
            msg = "خطای HTTP " + c + " در " + action + ".";
        }
        return new AiException(msg, c, detail);
    }

    static String extractErrorMessage(String body) {
        if (body == null) return "";
        String b = body.trim();
        if (b.isEmpty()) return "";
        try {
            Object root = new JSONTokener(b).nextValue();
            if (root instanceof JSONObject) {
                JSONObject o = (JSONObject) root;
                Object err = o.opt("error");
                if (err instanceof JSONObject) {
                    JSONObject e = (JSONObject) err;
                    String m = e.optString("message", "");
                    if (m.isEmpty()) m = e.optString("detail", "");
                    if (m.isEmpty()) m = e.optString("code", "");
                    if (!m.isEmpty()) return m;
                } else if (err instanceof String && !((String) err).isEmpty()) {
                    return (String) err;
                }
                String m = o.optString("message", "");
                if (m.isEmpty()) m = o.optString("detail", "");
                if (!m.isEmpty()) return m;
            }
        } catch (Exception ignored) {
        }
        return snippet(b);
    }

    private static String snippet(String s) {
        if (s == null) return "";
        String t = s.replaceAll("\\s+", " ").trim();
        if (t.length() > 220) t = t.substring(0, 220) + "…";
        return t;
    }

    // ------------------------------------------------------------- transport

    private static Raw request(String method, String url, Provider p, String apiKey, String jsonBody,
                               int readTimeout, CancelToken cancel) throws AiException {
        HttpURLConnection c = null;
        try {
            if (cancel != null && cancel.isCancelled()) throw new AiException("عملیات لغو شد.");
            URL u = new URL(url);
            String protocol = u.getProtocol();
            String host = u.getHost() == null ? "" : u.getHost();
            boolean loopbackHost = "127.0.0.1".equals(host) || "localhost".equalsIgnoreCase(host) || "::1".equals(host) || "[::1]".equals(host);
            if (!"https".equals(protocol) && !("http".equals(protocol) && loopbackHost)) {
                throw new AiException("آدرس سرور باید با https:// شروع شود. اتصال ناامن (http) پشتیبانی نمی‌شود.");
            }
            c = (HttpURLConnection) u.openConnection();
            if (cancel != null) cancel.attach(c);
            c.setConnectTimeout(CONNECT_TIMEOUT_MS);
            c.setReadTimeout(readTimeout);
            c.setRequestMethod(method);
            c.setRequestProperty("Accept", "application/json");
            c.setRequestProperty("User-Agent", USER_AGENT);
            if (apiKey != null && !apiKey.trim().isEmpty()) {
                c.setRequestProperty("Authorization", "Bearer " + apiKey.trim());
            }
            if (p.isOpenRouter()) {
                c.setRequestProperty("X-Title", "PromptMate");
            }
            if (jsonBody != null) {
                c.setDoOutput(true);
                c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                byte[] bytes = jsonBody.getBytes(StandardCharsets.UTF_8);
                c.setFixedLengthStreamingMode(bytes.length);
                try (OutputStream os = c.getOutputStream()) {
                    os.write(bytes);
                }
            }
            int code = c.getResponseCode();
            InputStream is = code >= 200 && code < 400 ? c.getInputStream() : c.getErrorStream();
            String body = is == null ? "" : readAll(is);
            return new Raw(code, body);
        } catch (AiException e) {
            if (cancel != null && cancel.isCancelled()) throw new AiException("عملیات لغو شد.");
            throw e;
        } catch (UnknownHostException e) {
            if (cancel != null && cancel.isCancelled()) throw new AiException("عملیات لغو شد.");
            throw new AiException("اتصال برقرار نشد: اینترنت یا آدرس سرور را بررسی کنید.");
        } catch (SocketTimeoutException e) {
            if (cancel != null && cancel.isCancelled()) throw new AiException("عملیات لغو شد.");
            throw new AiException("زمان انتظار پاسخ سرور تمام شد. اینترنت را بررسی کنید و دوباره تلاش کنید.");
        } catch (SSLException e) {
            if (cancel != null && cancel.isCancelled()) throw new AiException("عملیات لغو شد.");
            throw new AiException("خطای امنیتی اتصال (SSL). آدرس سرور را بررسی کنید.");
        } catch (IOException e) {
            if (cancel != null && cancel.isCancelled()) throw new AiException("عملیات لغو شد.");
            String m = e.getMessage() == null ? "" : e.getMessage();
            throw new AiException("خطای شبکه در ارتباط با سرور.", 0, m);
        } catch (Exception e) {
            if (cancel != null && cancel.isCancelled()) throw new AiException("عملیات لغو شد.");
            throw new AiException("خطای غیرمنتظره در ارتباط با سرور.", 0, String.valueOf(e.getMessage()));
        } finally {
            if (cancel != null) cancel.detach();
            if (c != null) c.disconnect();
        }
    }

    private static String readAll(InputStream is) throws IOException {
        try (InputStream in = is; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) != -1) {
                out.write(buf, 0, n);
                if (out.size() > 8 * 1024 * 1024) break;
            }
            return out.toString("UTF-8");
        }
    }
}
