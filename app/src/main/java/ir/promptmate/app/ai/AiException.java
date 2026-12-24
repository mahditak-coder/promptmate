package ir.promptmate.app.ai;

/** An error with a message that can be shown to the user as-is. */
public final class AiException extends Exception {
    public final int httpCode; // 0 when the error is not an HTTP error
    public final String detail;

    public AiException(String userMessage) {
        this(userMessage, 0, "");
    }

    public AiException(String userMessage, int httpCode, String detail) {
        super(userMessage);
        this.httpCode = httpCode;
        this.detail = detail == null ? "" : detail;
    }

    public String userMessage() {
        String m = getMessage() == null ? "خطای ناشناخته" : getMessage();
        if (detail != null && !detail.isEmpty()) {
            String d = detail.length() > 260 ? detail.substring(0, 260) + "…" : detail;
            return m + "\nجزئیات: " + d;
        }
        return m;
    }
}
