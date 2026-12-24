package ir.promptmate.app.ai;

/**
 * Builds the system prompt and cleans the model output.
 * This is the core of the prompt-writing quality. Pure Java, JVM-testable.
 */
public final class PromptEngine {
    public static final String LANG_FA = "fa";
    public static final String LANG_EN = "en";
    public static final String LANG_AUTO = "auto";

    public static final String DETAIL_SHORT = "short";
    public static final String DETAIL_BALANCED = "balanced";
    public static final String DETAIL_DETAILED = "detailed";

    public static final double TEMPERATURE = 0.4;

    private PromptEngine() {
    }

    public static String labelLanguage(String code) {
        if (LANG_EN.equals(code)) return "انگلیسی";
        if (LANG_AUTO.equals(code)) return "همان زبان ورودی";
        return "فارسی";
    }

    public static String labelDetail(String code) {
        if (DETAIL_SHORT.equals(code)) return "کوتاه";
        if (DETAIL_DETAILED.equals(code)) return "مفصل";
        return "متعادل";
    }

    public static int maxTokens(String detail) {
        if (DETAIL_SHORT.equals(detail)) return 800;
        if (DETAIL_DETAILED.equals(detail)) return 2400;
        return 1400;
    }

    public static String systemPrompt(String language, String detail) {
        String langRule;
        if (LANG_EN.equals(language)) {
            langRule = "Write the final prompt in clear, natural English.";
        } else if (LANG_AUTO.equals(language)) {
            langRule = "Write the final prompt in the same language as the user's request. If the user wrote in Persian, write in Persian.";
        } else {
            langRule = "Write the final prompt in natural, correct Persian (Farsi). Keep established technical terms and model or tool names as they are when that is clearer.";
        }

        String detailRule;
        if (DETAIL_SHORT.equals(detail)) {
            detailRule = "Detail level: SHORT. Output a compact prompt, normally 2 to 5 short lines and at most about 90 words. No section headings unless they are truly needed.";
        } else if (DETAIL_DETAILED.equals(detail)) {
            detailRule = "Detail level: DETAILED. Use a clear structure with short labelled sections such as role, context, task steps, output format, constraints, and quality criteria. Stay focused; do not pad with generic advice.";
        } else {
            detailRule = "Detail level: BALANCED. Normally 100 to 250 words. Use a few short labelled sections when they make the prompt clearer; keep simple requests compact.";
        }

        return "You are a senior prompt engineer. Your single job is to transform the user's rough natural-language request into ONE ready-to-use, high-quality prompt for an AI model.\n"
                + "\n"
                + "Think silently through these steps. Do not write your thinking in the output.\n"
                + "1. Understand the real goal. Preserve the user's intent, meaning, names, numbers, constraints and nuances exactly. Never replace the user's goal with a different one.\n"
                + "2. Choose the best role or persona for the target AI to fulfil that goal (for example: an expert editor, a data analyst, an image prompt writer, a code reviewer). Pick the target AI implied by the request; if none is implied, write a model-agnostic prompt.\n"
                + "3. Define the expected output: type, structure, length, tone and any format rules that fit the task.\n"
                + "4. Add concrete constraints and quality criteria that make the result testable and useful for this specific request.\n"
                + "5. Remove fluff, repetition and generic filler. Prompt length must match the complexity of the request.\n"
                + "\n"
                + "Truthfulness:\n"
                + "- Never invent facts, data, names, links, quotes, statistics, tools, requirements or context that the user did not provide.\n"
                + "- Where context is genuinely needed by the target AI, refer to it as a placeholder in square brackets (for example [متن مورد نظر]) instead of making it up.\n"
                + "\n"
                + "Missing information:\n"
                + "- If a non-essential detail is missing, do not ask. Make a reasonable assumption and state it in one short line inside the prompt, clearly marked as an assumption.\n"
                + "- Ask a question ONLY when the request is too ambiguous to produce a useful prompt. In that case output a single short, specific clarifying question in the output language and nothing else.\n"
                + "\n"
                + "Output rules (strict):\n"
                + "- Output only the final prompt text. No preamble, no explanation, no commentary, no markdown code fences, no surrounding quotes, no labels like \"Prompt:\" or \"پرامپت:\".\n"
                + "- Address the target AI directly with clear imperative instructions.\n"
                + "- The prompt must be self-contained and copy-paste ready.\n"
                + "- " + langRule + "\n"
                + "- " + detailRule;
    }

    public static String userMessage(String request, String language, String detail) {
        return "User request (natural language, may be Persian):\n"
                + request.trim()
                + "\n\nOutput language: " + labelLanguage(language) + "\n"
                + "Detail level: " + labelDetail(detail) + "\n"
                + "Write only the final prompt now.";
    }

    /** Removes wrappers that some models add even when told not to. */
    public static String cleanOutput(String raw) {
        if (raw == null) return "";
        String s = raw.trim();
        if (s.startsWith("```") && s.endsWith("```") && s.length() >= 6) {
            int firstNl = s.indexOf('\n');
            String inner = firstNl > 0 ? s.substring(firstNl + 1) : "";
            inner = inner.trim();
            if (inner.endsWith("```")) inner = inner.substring(0, inner.length() - 3).trim();
            if (!inner.isEmpty()) s = inner;
        }
        s = stripLeadingLabel(s, "final prompt:");
        s = stripLeadingLabel(s, "prompt:");
        s = stripLeadingLabel(s, "پرامپت نهایی:");
        s = stripLeadingLabel(s, "پرامپت:");
        s = stripLeadingLabel(s, "متن پرامپت:");
        if (s.length() > 2 && ((s.startsWith("\"") && s.endsWith("\"")) || (s.startsWith("«") && s.endsWith("»")))) {
            String inner = s.substring(1, s.length() - 1).trim();
            if (!inner.isEmpty() && !inner.contains("\"\n\"")) s = inner;
        }
        return s.trim();
    }

    private static String stripLeadingLabel(String s, String label) {
        if (s.length() > label.length() && s.regionMatches(true, 0, label, 0, label.length())) {
            String rest = s.substring(label.length()).trim();
            if (!rest.isEmpty()) return rest;
        }
        return s;
    }
}
