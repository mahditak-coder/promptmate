package ir.promptmate.app.ai;

import org.json.JSONObject;

/** A provider configuration. Pure data, no Android dependency. */
public final class Provider {
    public static final String KIND_OPENROUTER = "openrouter";
    public static final String KIND_OPENAI = "openai";
    public static final String KIND_CUSTOM = "custom";

    public static final String ID_OPENROUTER = "openrouter";
    public static final String ID_OPENAI = "openai";

    public static final String OPENROUTER_BASE = "https://openrouter.ai/api/v1";
    public static final String OPENROUTER_DEFAULT_MODEL = "openrouter/free";
    public static final String OPENAI_BASE = "https://api.openai.com/v1";
    public static final String OPENAI_DEFAULT_MODEL = "gpt-4o-mini";
    public static final String DEFAULT_CHAT_PATH = "/chat/completions";
    public static final String DEFAULT_MODELS_PATH = "/models";

    public String id;
    public String kind;
    public String name;
    public String baseUrl;
    public String chatPath;
    public String modelsPath;
    public String modelId;

    public Provider() {
    }

    public static Provider openRouter() {
        Provider p = new Provider();
        p.id = ID_OPENROUTER;
        p.kind = KIND_OPENROUTER;
        p.name = "OpenRouter";
        p.baseUrl = OPENROUTER_BASE;
        p.chatPath = DEFAULT_CHAT_PATH;
        p.modelsPath = DEFAULT_MODELS_PATH;
        p.modelId = OPENROUTER_DEFAULT_MODEL;
        return p;
    }

    public static Provider openAi() {
        Provider p = new Provider();
        p.id = ID_OPENAI;
        p.kind = KIND_OPENAI;
        p.name = "OpenAI-compatible";
        p.baseUrl = OPENAI_BASE;
        p.chatPath = DEFAULT_CHAT_PATH;
        p.modelsPath = DEFAULT_MODELS_PATH;
        p.modelId = OPENAI_DEFAULT_MODEL;
        return p;
    }

    public static Provider custom(String id, String name, String baseUrl, String modelId) {
        Provider p = new Provider();
        p.id = id;
        p.kind = KIND_CUSTOM;
        p.name = name;
        p.baseUrl = baseUrl;
        p.chatPath = DEFAULT_CHAT_PATH;
        p.modelsPath = DEFAULT_MODELS_PATH;
        p.modelId = modelId;
        return p;
    }

    public boolean isOpenRouter() {
        return KIND_OPENROUTER.equals(kind);
    }

    public boolean isBuiltIn() {
        return ID_OPENROUTER.equals(id) || ID_OPENAI.equals(id);
    }

    public String displayName() {
        if (name != null && !name.trim().isEmpty()) return name.trim();
        if (isOpenRouter()) return "OpenRouter";
        return "سرویس سفارشی";
    }

    public String kindLabel() {
        if (isOpenRouter()) return "OpenRouter";
        if (KIND_OPENAI.equals(kind)) return "سازگار با OpenAI";
        return "سفارشی";
    }

    public String chatUrl() {
        return joinUrl(baseUrl, chatPath == null || chatPath.trim().isEmpty() ? DEFAULT_CHAT_PATH : chatPath);
    }

    public String modelsUrl() {
        return joinUrl(baseUrl, modelsPath == null || modelsPath.trim().isEmpty() ? DEFAULT_MODELS_PATH : modelsPath);
    }

    public static String joinUrl(String base, String path) {
        String b = base == null ? "" : base.trim();
        String p = path == null ? "" : path.trim();
        if (p.startsWith("http://") || p.startsWith("https://")) return p;
        while (b.endsWith("/")) b = b.substring(0, b.length() - 1);
        if (p.isEmpty()) return b;
        if (!p.startsWith("/")) p = "/" + p;
        return b + p;
    }

    public JSONObject toJson() {
        JSONObject o = new JSONObject();
        try {
            o.put("id", id);
            o.put("kind", kind);
            o.put("name", name == null ? "" : name);
            o.put("baseUrl", baseUrl == null ? "" : baseUrl);
            o.put("chatPath", chatPath == null ? "" : chatPath);
            o.put("modelsPath", modelsPath == null ? "" : modelsPath);
            o.put("modelId", modelId == null ? "" : modelId);
        } catch (Exception ignored) {
        }
        return o;
    }

    public static Provider fromJson(JSONObject o) {
        Provider p = new Provider();
        p.id = o.optString("id", "");
        p.kind = o.optString("kind", KIND_CUSTOM);
        p.name = o.optString("name", "");
        p.baseUrl = o.optString("baseUrl", "");
        p.chatPath = o.optString("chatPath", DEFAULT_CHAT_PATH);
        p.modelsPath = o.optString("modelsPath", DEFAULT_MODELS_PATH);
        p.modelId = o.optString("modelId", "");
        return p;
    }
}
