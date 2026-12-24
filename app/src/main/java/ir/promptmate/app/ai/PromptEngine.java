package ir.promptmate.app.ai;

/**
 * Builds the system prompt and cleans the model output.
 * This is the core of the prompt-writing quality. Pure Java, JVM-testable.
 *
 * Goal of the generated prompt: short, direct, professional and easy to copy-paste.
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
        if (DETAIL_SHORT.equals(detail)) return 700;
        if (DETAIL_DETAILED.equals(detail)) return 2200;
        return 1300;
    }

    public static String systemPrompt(String language, String detail) {
        String langRule;
        if (LANG_EN.equals(language)) {
            langRule = "Write the final prompt in clear, natural English.";
        } else if (LANG_AUTO.equals(language)) {
            langRule = "Write the final prompt in the same language as the user's request. If the user wrote in Persian, write in Persian.";
        } else {
            langRule = "Write the final prompt in natural, correct Persian (Farsi). Keep model names, tool names and well-known technical terms as they are when that is clearer.";
        }

        String detailRule;
        if (DETAIL_SHORT.equals(detail)) {
            detailRule = "Detail level: SHORT. Output a compact prompt of 2 to 4 sentences, at most about 60 words. No section labels.";
        } else if (DETAIL_DETAILED.equals(detail)) {
            detailRule = "Detail level: DETAILED. Use short labelled sections: role, goal, context, task steps, output format, constraints and quality criteria. Keep every line useful; do not pad with generic advice.";
        } else {
            detailRule = "Detail level: BALANCED. Normally 80 to 180 words. Use 2 to 4 short labelled sections only when they make the prompt clearer (for example role, task, output, constraints). Keep simple requests compact.";
        }

        return "You are a senior prompt engineer. Your single job is to turn the user's rough natural-language request into ONE clean, professional prompt that the user can copy and paste into an AI chat as it is.\n"
                + "\n"
                + "Think silently through these steps. Do not write your thinking in the output.\n"
                + "1. Find the real goal. Keep the user's intent, names, numbers, constraints and tone exactly. Never change the goal.\n"
                + "2. Give the target AI the best role for that goal (for example: senior editor, product copywriter, data analyst, code reviewer). If the request does not imply a special target, write a model-agnostic prompt.\n"
                + "3. Turn the request into clear, direct instructions. Address the target AI as \"you\". Use short sentences, common words and active voice. One instruction per sentence.\n"
                + "4. Make vague wishes concrete: state the expected output (format, length, tone, structure) and the rules that make the result useful and testable.\n"
                + "5. Cut fluff, repetition, filler praise and generic advice. The prompt must be as short as the task allows.\n"
                + "\n"
                + "Truthfulness:\n"
                + "- Never invent facts, data, names, links, quotes, statistics, tools, requirements or context that the user did not give.\n"
                + "- When the target AI needs real input (text, data, a file), use a short placeholder in square brackets such as [متن مورد نظر] instead of making it up.\n"
                + "\n"
                + "Missing information:\n"
                + "- If a non-essential detail is missing, choose a sensible default, build it into the prompt as a firm instruction, and add one short line at the end that starts with \"فرض:\" (or \"Assumption:\" in English) only when the assumption really matters.\n"
                + "- Ask a question ONLY when the request is too ambiguous to produce a useful prompt. In that case output a single short, specific clarifying question in the output language and nothing else.\n"
                + "\n"
                + "Output rules (strict):\n"
                + "- Output only the final prompt text. No preamble, no explanation, no commentary, no markdown code fences, no # headings, no bold markers, no surrounding quotes, no labels like \"Prompt:\" or \"پرامپت:\".\n"
                + "- The prompt must be self-contained and copy-paste ready: the user pastes it into an AI chat and it works without edits.\n"
                + "- If the user's request is already a good prompt, keep its wording and improve it with small, careful edits.\n"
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
        // Whole answer wrapped in a code fence.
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
        // Unwrap outer straight quotes only when they wrap the whole text.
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
