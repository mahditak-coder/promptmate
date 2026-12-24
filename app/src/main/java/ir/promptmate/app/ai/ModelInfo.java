package ir.promptmate.app.ai;

/** One model returned by a provider's model list endpoint. */
public final class ModelInfo {
    public static final int FREE_UNKNOWN = -1;
    public static final int FREE_NO = 0;
    public static final int FREE_YES = 1;

    public final String id;
    public final String name;
    public final int free; // FREE_YES / FREE_NO / FREE_UNKNOWN, based only on API data
    public final int contextLength;

    public ModelInfo(String id, String name, int free, int contextLength) {
        this.id = id;
        this.name = name == null || name.trim().isEmpty() ? id : name;
        this.free = free;
        this.contextLength = contextLength;
    }

    /** Short label for the free state. Never claims a model is permanently free. */
    public String freeLabel() {
        if (free == FREE_YES) return "رایگان طبق اطلاعات API";
        if (free == FREE_NO) return "دارای هزینه طبق اطلاعات API";
        return "قیمت اعلام نشده";
    }
}
