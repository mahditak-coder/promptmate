package ir.promptmate.app.ai;

import java.util.Locale;

/**
 * The AI tool or model family that will receive the generated prompt. Pure Java, JVM-testable.
 *
 * Why this matters: a prompt for an image model must be a visual description with no role or
 * steps, a prompt for a coding agent must list scope, steps and verification, and a prompt for a
 * chat model is a normal instruction. The app lets the user pick a tool, or detects it from the
 * request text; if nothing is known the prompt stays tool-agnostic unless the task itself
 * (image, video, audio) already decides the output structure.
 */
public enum TargetTool {
    AUTO("auto", "خودکار (تشخیص از متن)", Family.GENERAL),
    CHATGPT("chatgpt", "ChatGPT", Family.CHAT),
    CLAUDE("claude", "Claude", Family.CHAT),
    GEMINI("gemini", "Gemini", Family.CHAT),
    CODEX("codex", "Codex", Family.CODING),
    CLAUDE_CODE("claude_code", "Claude Code", Family.CODING),
    CURSOR("cursor", "Cursor", Family.CODING),
    OPENCODE("opencode", "OpenCode", Family.CODING),
    FREEBUFF("freebuff", "Freebuff", Family.CODING),
    CODING_TOOL("coding_tool", "ابزار کدنویسی هوش مصنوعی", Family.CODING),
    RESEARCH_TOOL("research_tool", "ابزار تحقیق و جست‌وجو", Family.RESEARCH),
    IMAGE_TOOL("image_tool", "ابزار تولید تصویر", Family.IMAGE),
    VIDEO_TOOL("video_tool", "ابزار تولید ویدئو", Family.VIDEO),
    AUDIO_TOOL("audio_tool", "ابزار تولید صدا", Family.AUDIO),
    CONTENT_TOOL("content_tool", "ابزار تولید محتوا", Family.CONTENT);

    public enum Family { GENERAL, CHAT, CODING, RESEARCH, IMAGE, VIDEO, AUDIO, CONTENT }

    public final String id;
    public final String label;
    public final Family family;

    TargetTool(String id, String label, Family family) {
        this.id = id;
        this.label = label;
        this.family = family;
    }

    public static TargetTool[] options() {
        return values();
    }

    public static TargetTool byId(String id) {
        if (id == null) return AUTO;
        String k = id.trim().toLowerCase(Locale.ROOT);
        for (TargetTool t : values()) {
            if (t.id.equals(k)) return t;
        }
        return AUTO;
    }

    /**
     * Finds a tool name in the request. Returns null when no tool is named, so the caller can
     * fall back to the domain or to a tool-agnostic prompt.
     */
    public static TargetTool detect(String request) {
        String norm = IntentAnalyzer.normalizeForMatch(request);
        if (norm.isEmpty()) return null;
        String p = " " + norm + " ";
        // Most specific names first, so "claude code" never becomes "claude".
        if (any(p, "claude code", "کلود کد", "کلوید کد")) return CLAUDE_CODE;
        if (any(p, "opencode", "open code", "اوپن کد")) return OPENCODE;
        if (any(p, "freebuff", "فری باف", "فریباف")) return FREEBUFF;
        if (any(p, "codex", "کدکس")) return CODEX;
        if (any(p, "cursor", "کرسر", "کورسر")) return CURSOR;
        if (any(p, "github copilot", "copilot", "windsurf", "aider", "cline", "devin",
                "coding agent", "ai coding", "ابزار کدنویسی", "دستیار کدنویسی", "عامل کدنویسی",
                "کدنویس هوش مصنوعی")) return CODING_TOOL;
        if (any(p, "chatgpt", "chat gpt", "gpt", "چت جی پی تی", "جی پی تی")) return CHATGPT;
        if (any(p, "claude", "کلود", "کلوید", "claude sonnet", "sonnet 4", "opus 4")) return CLAUDE;
        if (any(p, "gemini", "جمنای", "جمینای", "جیمینای", "bard")) return GEMINI;
        if (any(p, "perplexity", "پرپلکسیتی", "deep research", "جستجوی عمیق",
                "ابزار تحقیق", "ابزار جستجو", "notebooklm")) return RESEARCH_TOOL;
        if (any(p, "midjourney", "میدجرنی", "dall e", "dalle", "stable diffusion", "دیفیوژن",
                "flux", "ideogram", "leonardo", "firefly", "ابزار تصویر", "ابزار تولید تصویر")) return IMAGE_TOOL;
        if (any(p, "sora", "veo", "runway", "kling", "pika", "luma", "seedance", "hailuo",
                "ابزار ویدئو", "ابزار ویدیو", "ابزار تولید ویدئو", "ابزار تولید ویدیو")) return VIDEO_TOOL;
        if (any(p, "elevenlabs", "eleven labs", "الیون لبز", "suno", "سانو", "udio", "murf",
                "ابزار صدا", "ابزار تولید صدا")) return AUDIO_TOOL;
        if (any(p, "jasper", "copy ai", "notion ai", "writesonic", "ابزار تولید محتوا")) return CONTENT_TOOL;
        return null;
    }

    /**
     * Explicit user choice wins. Otherwise the tool named in the request. Otherwise the task
     * itself decides the family for image, video and audio; everything else stays tool-agnostic.
     */
    public static TargetTool resolve(String selectedId, String request, IntentAnalyzer.TaskType type) {
        TargetTool selected = byId(selectedId);
        if (selected != AUTO) return selected;
        TargetTool detected = detect(request);
        if (detected != null) return detected;
        if (type == IntentAnalyzer.TaskType.IMAGE) return IMAGE_TOOL;
        if (type == IntentAnalyzer.TaskType.VIDEO) return VIDEO_TOOL;
        if (type == IntentAnalyzer.TaskType.AUDIO) return AUDIO_TOOL;
        return AUTO;
    }

    /** True when the tool receives a descriptive media prompt, not chat instructions. */
    public boolean isMedia() {
        return family == Family.IMAGE || family == Family.VIDEO || family == Family.AUDIO;
    }

    private static boolean any(String padded, String... keywords) {
        for (String raw : keywords) {
            String kw = raw.trim().toLowerCase(Locale.ROOT)
                    .replace('\u200C', ' ').replaceAll("\\s+", " ").trim();
            if (kw.isEmpty()) continue;
            if (kw.indexOf(' ') >= 0) {
                if (padded.contains(" " + kw + " ") || padded.contains(" " + kw)) return true;
            } else if (padded.contains(" " + kw + " ")) {
                return true;
            }
        }
        return false;
    }
}
