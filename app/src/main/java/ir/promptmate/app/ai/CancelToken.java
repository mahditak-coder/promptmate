package ir.promptmate.app.ai;

import java.net.HttpURLConnection;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Lets the user cancel a running request. Pure Java.
 * Calling cancel() disconnects the active HTTP connection, so a slow model does not keep
 * the app busy and does not burn time after the user pressed "لغو".
 */
public final class CancelToken {
    private final AtomicBoolean cancelled = new AtomicBoolean(false);
    private volatile HttpURLConnection active;

    public boolean isCancelled() {
        return cancelled.get();
    }

    public void cancel() {
        cancelled.set(true);
        HttpURLConnection c = active;
        if (c != null) {
            try {
                c.disconnect();
            } catch (Exception ignored) {
            }
        }
    }

    /** Used by AiClient while a request is on the wire. */
    void attach(HttpURLConnection c) {
        active = c;
        if (cancelled.get() && c != null) {
            try {
                c.disconnect();
            } catch (Exception ignored) {
            }
        }
    }

    void detach() {
        active = null;
    }
}
