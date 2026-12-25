package ir.promptmate.app.ai;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Test;

public class CancelAndTransportTest {

    @Test
    public void cancelToken_stopsTheRequestBeforeItStarts() {
        Provider p = Provider.custom("c", "T", "https://example.com/v1", "m");
        CancelToken token = new CancelToken();
        token.cancel();
        assertTrue(token.isCancelled());
        try {
            AiClient.chat(p, "k", "m", "s", "u", 0.4, 100, token);
            fail("expected AiException");
        } catch (AiException e) {
            assertTrue(e.userMessage().contains("لغو شد"));
        }
    }

    @Test
    public void cancelToken_canBeCancelledTwiceSafely() {
        CancelToken token = new CancelToken();
        token.cancel();
        token.cancel();
        assertTrue(token.isCancelled());
    }

    @Test
    public void cleartextHttpToRemoteHost_isRejectedWithClearMessage() {
        Provider p = Provider.custom("c", "T", "http://example.com/v1", "m");
        try {
            AiClient.chat(p, "k", "m", "s", "u", 0.4, 100);
            fail("expected AiException");
        } catch (AiException e) {
            assertTrue(e.userMessage().contains("https"));
            assertTrue(e.userMessage().contains("http"));
        }
    }

    @Test
    public void nonHttpSchemes_areRejected() {
        try {
            AiClient.chat(Provider.custom("c", "T", "ftp://example.com/v1", "m"), "k", "m", "s", "u", 0.4, 10);
            fail("expected AiException");
        } catch (AiException e) {
            assertTrue(e.userMessage().contains("https"));
        }
    }

    @Test
    public void loopbackHttp_isStillAllowedForLocalTesting() {
        // The check must not reject 127.0.0.1 in validate(); the request itself will fail to connect
        // with a network error, not a validation error.
        Provider p = Provider.custom("c", "T", "http://127.0.0.1:1/v1", "m");
        try {
            AiClient.chat(p, "k", "m", "s", "u", 0.4, 100);
            fail("expected AiException");
        } catch (AiException e) {
            assertFalse(e.userMessage().contains("https"));
        }
    }
}
