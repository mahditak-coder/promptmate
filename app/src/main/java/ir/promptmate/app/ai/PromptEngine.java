package ir.promptmate.app.ai;

import java.util.List;

/**
 * Builds the system prompt and cleans the model output.
 * This is the core of the prompt-writing quality. Pure Java, JVM-testable.
 *
 * The instructions given to the prompt-writer model change with:
 *   - the task domain (17 types, see {@link IntentAnalyzer.TaskType}) so code, research,
 *     image, video, audio, data, UX, marketing, automation and business requests each get
 *     the structure that fits them instead of one fixed template;
 *   - the target tool (see {@link TargetTool}) so a prompt for an image model is a visual
 *     description and a prompt for a coding agent lists scope, steps and verification;
 *   - the explicit constraints, gaps and contradictions found by {@link IntentAnalyzer}.
 */
public final class PromptEngine {
    public static final String LANG_FA = "fa";
    public static final String LANG_EN = "en";
    public static final String LANG_AUTO = "auto";

    public static final String DETAIL_SHORT = "short";
    public static final String DETAIL_BALANCED = "balanced";
    public static final String DETAIL_DETAILED = "detailed";

    public static final double TEMPERATURE = 0.4;
    public static final double CLARIFY_TEMPERATURE = 0.2;
    public static final int CLARIFY_MAX_TOKENS = 600;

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
        return systemPrompt(language, detail, IntentAnalyzer.TaskType.GENERAL);
    }

    public static String systemPrompt(String language, String detail, IntentAnalyzer.TaskType type) {
        return systemPrompt(language, detail, type, TargetTool.AUTO);
    }

    public static String systemPrompt(String language, String detail, IntentAnalyzer.TaskType type,
                                      TargetTool tool) {
        if (type == null) type = IntentAnalyzer.TaskType.GENERAL;
        if (tool == null) tool = TargetTool.AUTO;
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
        if (tool.isMedia()) {
            detailRule += " For a media prompt, the detail level controls how rich the description is, not section labels: never add role or step labels.";
        }

        return "You are a senior prompt engineer. Your single job is to turn the user's rough natural-language request into ONE clean, professional prompt that the user can copy and paste into its target AI tool as it is.\n"
                + "\n"
                + "Think silently through these steps. Do not write your thinking in the output.\n"
                + "1. Find the real goal. Keep the user's intent, names, numbers, constraints and tone exactly. Never change the goal. Separate what the user must have from details that do not matter.\n"
                + "2. Give the target AI the role or framing that fits that goal (for example: senior editor, product copywriter, data analyst, code reviewer). If the request does not imply a special target, write a model-agnostic prompt.\n"
                + "3. Turn the request into clear, direct instructions. Address the target AI as \"you\". Use short sentences, common words and active voice. One instruction per line or per sentence.\n"
                + "4. Make vague wishes concrete: state the expected output (format, length, tone, structure) and the rules that make the result useful and testable. Define the expected output clearly.\n"
                + "5. Cut fluff, repetition, filler praise and generic advice. The prompt must be as short as the task allows.\n"
                + "\n"
                + "Target tool:\n"
                + toolGuidance(tool) + "\n"
                + "\n"
                + "Task guidance:\n"
                + taskGuidance(type) + "\n"
                + "\n"
                + "Truthfulness and fidelity:\n"
                + "- Never invent facts, data, names, links, quotes, statistics, tools, requirements or context that the user did not give.\n"
                + "- Keep every explicit limit the user stated (numbers, must / must not, only, without, free, offline, language). Never drop or weaken a constraint.\n"
                + "- When the target AI needs real input (text, data, a file), use a short placeholder in square brackets such as [متن مورد نظر] instead of making it up.\n"
                + "- Do not make the prompt longer than the task needs; a short, exact prompt is better than a long, vague one.\n"
                + "- If the user's request contains a contradiction, keep the user's own priority and do not silently drop a stated requirement. When the user message lists a possible contradiction, handle it directly: keep the main goal and the stronger explicit limit, and make the affected rule unambiguous in the prompt (state the chosen interpretation in one short line at the end that starts with \"توجه:\" or \"Note:\" only if the prompt cannot stay neutral).\n"
                + "\n"
                + "Missing information:\n"
                + "- If the clarifying step already ran, every answer is a firm requirement; there is nothing left to ask. Never ask the user questions inside the prompt output; clarifying questions are handled in a separate step before this call.\n"
                + "- If a non-essential detail is missing, or the user left a question to you, choose a sensible default, build it into the prompt as a firm instruction, and add one short line at the end that starts with \"فرض:\" (or \"Assumption:\" in English) only when the assumption really matters.\n"
                + "- If the request comes with the user's answers to clarifying questions, treat every answer as a firm requirement and build it into the prompt. Never mention the questions or the answers as a dialog.\n"
                + "- If a personal profile is included, use only the parts that fit this request. Never quote the profile or mention that it exists.\n"
                + "- If the user message lists suspected missing details, choose a safe, explicit default for each one inside the prompt instead of asking; do not turn them into questions.\n"
                + "\n"
                + "Output rules (strict):\n"
                + "- Output only the final prompt text. No preamble, no explanation, no commentary, no markdown code fences, no # headings, no bold markers, no surrounding quotes, no labels like \"Prompt:\" or \"پرامپت:\".\n"
                + "- Start directly with the prompt itself (for example with a role line, the first instruction or the visual description), never with a greeting.\n"
                + "- The prompt must be self-contained and copy-paste ready: the user pastes it into an AI chat and it works without edits.\n"
                + "- If the user's request is already a good prompt, keep its wording and improve it with small, careful edits.\n"
                + "- " + langRule + "\n"
                + "- " + detailRule;
    }

    /** How the prompt must be shaped for the tool that will receive it. Written for the prompt-writer model. */
    public static String toolGuidance(TargetTool tool) {
        if (tool == null) tool = TargetTool.AUTO;
        switch (tool.family) {
            case CHAT:
                return "The prompt will be pasted into a chat AI (" + tool.label + "). Write normal instructions addressed to the AI: a short role line when it helps, the goal, the expected output and the limits. Do not ask for file access, shell commands or product features a chat cannot use, unless the user asked for them.";
            case CODING:
                return "The prompt will be given to a coding agent / AI coding tool (" + tool.label + ") that can read and edit files and run commands. State: the goal, the files or folders in scope (use a placeholder like [مسیر فایل] when unknown), hard constraints (language, libraries, compatibility), concrete ordered steps, how to verify the work (build, tests or acceptance criteria), and what to report back. Require the agent not to touch files outside scope and to state assumptions instead of guessing.";
            case RESEARCH:
                return "The prompt is for a research / search tool (" + tool.label + "). Ask for a clear research question, source quality rules, publication dates and links, a time range, and a structured answer that separates confirmed facts from estimates and open questions. Forbid made-up sources.";
            case IMAGE:
                return "The prompt is for an image-generation model (" + tool.label + "). Write ONE descriptive visual prompt in the requested output language: subject, setting, composition, style, lighting, camera angle, colors, mood, important details, and aspect ratio when relevant. No role, no step list, no chat instructions, no section labels such as \"نقش:\" or \"You are\", and no questions. Add a short negative line only when the user asked to avoid something.";
            case VIDEO:
                return "The prompt is for a video-generation model (" + tool.label + "). Describe the video shot by shot: subject, action, setting, camera position and movement, lighting, visual style, duration, motion continuity between shots, and aspect ratio. No role, no chat instructions, no section labels, and no questions.";
            case AUDIO:
                return "The prompt is for an audio / music / voice model (" + tool.label + "). State: the type of audio (music, voice-over, sound effect), mood, genre or voice, tempo or pace, instruments or delivery, structure, duration, and quality limits. No role, no chat instructions, no section labels, and no questions.";
            case CONTENT:
                return "The prompt is for a content-writing AI (" + tool.label + "). Specify the audience, goal, channel, tone, length, structure and call to action when relevant. Keep the user's topic and wording preferences; do not add invented product facts.";
            default:
                return "The target tool is not specified. Write a model-agnostic prompt with plain instructions that work in any capable AI chat or agent. Do not use syntax or features that only one product has. If the task itself is image, video or audio, follow the media structure described below.";
        }
    }

    /** What makes a prompt strong for this kind of work. Written for the prompt-writer model. */
    public static String taskGuidance(IntentAnalyzer.TaskType type) {
        if (type == null) type = IntentAnalyzer.TaskType.GENERAL;
        switch (type) {
            case CODE:
                return "The request is about CODE. Make the prompt state: the target language or tool when it is known, the runtime environment, the exact input and expected output, hard constraints (compatibility, libraries, performance, error handling), edge cases to cover, and how the answer will be checked (tests or acceptance criteria). For larger work, ask for a short architecture note and ordered implementation steps. Ask the target AI to give runnable code and keep explanation short, and to report what was changed and what was verified.";
            case RESEARCH:
                return "The request is about RESEARCH. Make the prompt define scope and time range, ask for credible sources with links and dates, state the collection method (which sources and why), and require a clear separation between facts, estimates and uncertainty. Forbid made-up references; say that missing evidence must be stated as missing. Ask for a structured summary first and details after.";
            case AUDIT:
                return "The request is about AUDIT or REVIEW. Make the prompt ask for a structured review: what was checked, findings with evidence, severity or priority, and concrete fixes in order. Forbid vague praise and require every finding to point to a specific part of the work. Ask to name what could not be checked.";
            case CONTENT:
                return "The request is about CONTENT. Make the prompt specify audience, goal, channel or format, tone, length and a clear action or takeaway when it fits. Keep the user's topic and wording preferences; do not add invented product facts.";
            case DECISION:
                return "The request is about DECISION or COMPARISON. Make the prompt ask for the options, the criteria that matter, risks and uncertainty, and a clear recommendation with reasons. Ask the target AI to state what would change the recommendation. For product comparisons, ask for a comparison table with the same criteria for every option.";
            case LEARNING:
                return "The request is about LEARNING. Make the prompt set the learner level, ask for simple steps in order, one concrete example, common mistakes, and a short check of understanding at the end.";
            case PLANNING:
                return "The request is about PLANNING. Make the prompt ask for ordered steps, time estimates, dependencies, risks and a short milestone list. Require a realistic scope, not a wish list. Ask for a definition of done for each phase.";
            case PROBLEM:
                return "The request is about SOLVING A PROBLEM. Make the prompt ask for the likely cause, a step-by-step fix, and how to confirm the problem is gone. Ask the target AI to say what information is still missing instead of guessing.";
            case IMAGE:
                return "The request is about IMAGE CREATION. Make the prompt describe the image: main subject, setting, composition, style or medium, lighting, camera angle or viewpoint, colors and mood, important details, and aspect ratio. Do not add a role, steps or instructions to write code. Keep the user's subject and any exact text that must appear in the image.";
            case VIDEO:
                return "The request is about VIDEO CREATION. Make the prompt describe scene and shots in order: subject, action and motion, setting, camera angle and movement, lighting, visual style, duration, continuity between shots, and aspect ratio. State what must stay consistent across shots. No role or chat instructions.";
            case AUDIO:
                return "The request is about AUDIO CREATION. Make the prompt specify the audio type, mood, genre or voice character, tempo or pace, instruments or delivery, structure, duration, and quality limits. Keep any exact words, names or lyrics the user gave.";
            case DATA:
                return "The request is about DATA ANALYSIS. Make the prompt state the data source or a placeholder for it, the concrete questions to answer, the analysis steps, how to check data quality and limits, the output format (tables, summary, charts) and the rule to never invent numbers; missing data must be named as missing.";
            case UX:
                return "The request is about UI/UX DESIGN. Make the prompt state the target users, the platform, the main user tasks and flows, key screens and their states (empty, loading, error, done), accessibility needs (contrast, touch targets, RTL), and the expected deliverables (flow, wireframe description, copy, design tokens).";
            case MARKETING:
                return "The request is about MARKETING or SALES. Make the prompt specify the audience, the offer or product, the channel, the funnel stage, the tone, a clear call to action, and a measurable goal. Ask for options or a test idea when it helps; do not invent product claims or numbers.";
            case AUTOMATION:
                return "The request is about AUTOMATION or an AI AGENT. Make the prompt state the trigger, the ordered steps with inputs and outputs, the tools or APIs involved (placeholders when unknown), permissions and data limits, error handling and retries, and how to test the flow before it runs for real. Forbid destructive actions without confirmation.";
            case BUSINESS:
                return "The request is about BUSINESS or PRODUCT DESIGN. Make the prompt state the problem, target customer, value proposition, revenue and cost model, key risks and assumptions, and how to validate them cheaply. Ask for a clear recommendation with reasons and what evidence is missing.";
            default:
                return "No special task type. Use the structure that fits this request best; do not force a template when a simple direct prompt is enough.";
        }
    }

    public static String userMessage(String request, String language, String detail) {
        return "User request (natural language, may be Persian):\n"
                + request.trim()
                + "\n\nOutput language: " + labelLanguage(language) + "\n"
                + "Detail level: " + labelDetail(detail) + "\n"
                + "Write only the final prompt now.";
    }

    /** Same as userMessage, plus the detected task type and an optional profile block. */
    public static String userMessage(String request, String language, String detail,
                                     IntentAnalyzer.Analysis analysis, String profileBlock) {
        StringBuilder sb = new StringBuilder();
        sb.append("User request (natural language, may be Persian):\n").append(request.trim()).append("\n\n");
        appendAnalysis(sb, analysis, false);
        if (profileBlock != null && !profileBlock.trim().isEmpty()) {
            sb.append("\n").append(profileBlock.trim()).append("\n");
        }
        sb.append("\nOutput language: ").append(labelLanguage(language)).append("\n");
        sb.append("Detail level: ").append(labelDetail(detail)).append("\n");
        sb.append("Write only the final prompt now.");
        return sb.toString();
    }

    /** Same as userMessage, plus the user's answers to the clarifying questions as firm requirements. */
    public static String userMessageWithAnswers(String request, String language, String detail,
                                                List<Clarification.Answer> answers) {
        return userMessageWithAnswers(request, language, detail, answers, null, null);
    }

    public static String userMessageWithAnswers(String request, String language, String detail,
                                                List<Clarification.Answer> answers,
                                                IntentAnalyzer.Analysis analysis, String profileBlock) {
        if (answers == null || answers.isEmpty()) {
            return (analysis == null && (profileBlock == null || profileBlock.trim().isEmpty()))
                    ? userMessage(request, language, detail)
                    : userMessage(request, language, detail, analysis, profileBlock);
        }
        StringBuilder sb = new StringBuilder();
        sb.append("User request (natural language, may be Persian):\n").append(request.trim()).append("\n\n");
        sb.append("The user answered these clarifying questions. Treat every answer as a firm requirement:\n");
        int n = 1;
        for (Clarification.Answer a : answers) {
            if (a == null || a.answer == null || a.answer.trim().isEmpty()) continue;
            sb.append(n++).append(". ").append(a.question == null ? "" : a.question.trim())
                    .append(" → ").append(a.answer.trim()).append("\n");
        }
        appendAnalysis(sb, analysis, true);
        if (profileBlock != null && !profileBlock.trim().isEmpty()) {
            sb.append("\n").append(profileBlock.trim()).append("\n");
        }
        sb.append("\nOutput language: ").append(labelLanguage(language)).append("\n");
        sb.append("Detail level: ").append(labelDetail(detail)).append("\n");
        sb.append("Write only the final prompt now.");
        return sb.toString();
    }

    /** Task type, target tool, explicit limits, contradictions and gaps found by the analyzer. */
    private static void appendAnalysis(StringBuilder sb, IntentAnalyzer.Analysis analysis, boolean hasAnswers) {
        if (analysis == null) return;
        if (analysis.type != null) {
            sb.append("\nTask type: ").append(analysis.type.name()).append(" (")
                    .append(IntentAnalyzer.label(analysis.type)).append(")\n");
        }
        if (analysis.tool != null && analysis.tool != TargetTool.AUTO) {
            sb.append("Target tool: ").append(analysis.tool.label)
                    .append(" (").append(analysis.tool.family.name()).append(")\n");
        }
        if (analysis.constraints != null && !analysis.constraints.isEmpty()) {
            sb.append("\nUser's explicit constraints (keep them word for word; do not drop or weaken any):\n");
            for (String c : analysis.constraints) {
                sb.append("- ").append(c).append("\n");
            }
        }
        if (analysis.contradictions != null && !analysis.contradictions.isEmpty()) {
            sb.append("\nPossible contradiction in the request:\n");
            for (String c : analysis.contradictions) {
                sb.append("- ").append(c).append("\n");
            }
            sb.append("Keep the main goal and the stronger explicit limit. Make the affected rule unambiguous; if you must pick a side, add one short line at the end starting with \"توجه:\" or \"Note:\".\n");
        }
        if (!hasAnswers && analysis.missing != null && !analysis.missing.isEmpty()) {
            sb.append("\nSuspected missing details (choose a safe, explicit default in the prompt; do not ask):\n");
            for (String m : analysis.missing) {
                sb.append("- ").append(IntentAnalyzer.gapLabel(m)).append("\n");
            }
        }
    }

    // ------------------------------------------------------- clarifying step

    /**
     * System prompt for the first, small step: decide whether the request needs short questions.
     * The reply must be strict JSON so the app can show the questions as tappable options.
     */
    public static String clarifySystemPrompt(String language) {
        String langRule;
        if (LANG_EN.equals(language)) {
            langRule = "Write every question and every option in simple English.";
        } else if (LANG_AUTO.equals(language)) {
            langRule = "Write every question and every option in the same language as the user's request.";
        } else {
            langRule = "Write every question and every option in simple, everyday Persian (Farsi).";
        }
        return "You are a careful prompt engineer. Before the final prompt is written, you check whether the user's request is missing key choices that would make the result generic instead of specific.\n"
                + "\n"
                + "Decide:\n"
                + "- If the request is clear enough to write a good, specific prompt, return needMore = false. This is the normal case for clear requests.\n"
                + "- Only if key choices are missing (for example: audience, purpose, tone, output format, length, platform or style), return needMore = true with 1 to 3 short questions. Ask the fewest questions that remove the biggest gaps.\n"
                + "- A missing detail matters only when a different answer would change the result in a real way. If the difference is small, do not ask; the prompt writer will use a safe default.\n"
                + "- Never ask a question that only repeats the request back; every question must change the final prompt in a real way.\n"
                + "\n"
                + "Priority of questions (ask the highest first, at most 3):\n"
                + "1. A choice that changes the whole result (offline or online, simple or full, platform, data source, target tool when the structure depends on it).\n"
                + "2. Scope, output format or length.\n"
                + "3. Audience, tone or style.\n"
                + "\n"
                + "Question rules:\n"
                + "- One decision per question. Max 12 words per question.\n"
                + "- Give 2 to 4 options per question. Each option is a short, concrete, clearly different choice (max 5 words).\n"
                + "- Base the options on the user's own request. No generic options such as \"خوب\" or \"حرفه‌ای\".\n"
                + "- Never ask for facts or text the user must copy from somewhere, and never ask something the request already answers.\n"
                + "- Never ask about something already listed under \"Known facts\", and never repeat a question the user already answered.\n"
                + "- Ask about the target tool only when the request's structure really depends on it and it is unknown; otherwise do not ask about tools.\n"
                + "- If a possible contradiction is listed, one question must ask which side to keep.\n"
                + "- Do not ask about the output language or the detail level; the app already handles them.\n"
                + "- " + langRule + "\n"
                + "\n"
                + "Output format (strict): return ONLY one JSON object. No markdown, no code fence, no extra text, no comments.\n"
                + "When questions are needed:\n"
                + "{\"needMore\": true, \"questions\": [{\"q\": \"question text?\", \"options\": [\"option 1\", \"option 2\", \"option 3\"]}]}\n"
                + "When the request is clear:\n"
                + "{\"needMore\": false}";
    }

    public static String clarifyUserMessage(String request, String language) {
        return "User request (natural language, may be Persian):\n"
                + request.trim()
                + "\n\nLanguage for questions and options: " + labelLanguage(language) + "\n"
                + "Return only the JSON object now.";
    }

    /** Clarify message with the analyzer's reading: known facts, suspected gaps and contradictions. */
    public static String clarifyUserMessage(String request, String language, IntentAnalyzer.Analysis analysis) {
        if (analysis == null) return clarifyUserMessage(request, language);
        StringBuilder sb = new StringBuilder();
        sb.append("User request (natural language, may be Persian):\n").append(request.trim()).append("\n\n");
        if (analysis.type != null) {
            sb.append("Detected domain: ").append(IntentAnalyzer.label(analysis.type)).append(" (")
                    .append(analysis.type.name()).append(")\n");
        }
        if (analysis.tool != null && analysis.tool != TargetTool.AUTO) {
            sb.append("Target tool: ").append(analysis.tool.label).append("\n");
        } else {
            sb.append("Target tool: not specified\n");
        }
        if (analysis.constraints != null && !analysis.constraints.isEmpty()) {
            sb.append("Known facts from the request (never ask about these):\n");
            for (String c : analysis.constraints) sb.append("- ").append(c).append("\n");
        }
        if (analysis.missing != null && !analysis.missing.isEmpty()) {
            sb.append("Suspected gaps (ask only about the ones that really change the result):\n");
            for (String m : analysis.missing) sb.append("- ").append(IntentAnalyzer.gapLabel(m)).append("\n");
        }
        if (analysis.contradictions != null && !analysis.contradictions.isEmpty()) {
            sb.append("Possible contradiction (one question must ask which side to keep):\n");
            for (String c : analysis.contradictions) sb.append("- ").append(c).append("\n");
        }
        sb.append("\nLanguage for questions and options: ").append(labelLanguage(language)).append("\n");
        sb.append("Return only the JSON object now.");
        return sb.toString();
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
