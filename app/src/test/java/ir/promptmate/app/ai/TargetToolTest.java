package ir.promptmate.app.ai;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class TargetToolTest {

    @Test
    public void detect_findsNamedToolsInPersianAndEnglish() {
        assertEquals(TargetTool.CHATGPT, TargetTool.detect("یک پرامپت برای ChatGPT بنویس"));
        assertEquals(TargetTool.CLAUDE, TargetTool.detect("با Claude یک مقاله را خلاصه کن"));
        assertEquals(TargetTool.GEMINI, TargetTool.detect("Ask Gemini to compare these options"));
        assertEquals(TargetTool.CLAUDE_CODE, TargetTool.detect("با Claude Code این پروژه را تمیز کن"));
        assertEquals(TargetTool.CODEX, TargetTool.detect("برای Codex یک تسک تعریف کن"));
        assertEquals(TargetTool.CURSOR, TargetTool.detect("با Cursor این فرم را درست کن"));
        assertEquals(TargetTool.OPENCODE, TargetTool.detect("OpenCode rules for this repository"));
        assertEquals(TargetTool.FREEBUFF, TargetTool.detect("یک پرامپت برای Freebuff بنویس"));
        assertEquals(TargetTool.CODING_TOOL, TargetTool.detect("برای GitHub Copilot این تابع را بنویس"));
        assertEquals(TargetTool.RESEARCH_TOOL, TargetTool.detect("با Perplexity درباره این موضوع تحقیق کن"));
        assertEquals(TargetTool.IMAGE_TOOL, TargetTool.detect("برای Midjourney یک پوستر بساز"));
        assertEquals(TargetTool.VIDEO_TOOL, TargetTool.detect("یک پرامپت برای Sora بنویس"));
        assertEquals(TargetTool.AUDIO_TOOL, TargetTool.detect("برای ElevenLabs متن گویندگی بنویس"));
        assertEquals(TargetTool.CONTENT_TOOL, TargetTool.detect("با Jasper یک پست بنویس"));
    }

    @Test
    public void detect_prefersTheMoreSpecificToolName() {
        assertEquals(TargetTool.CLAUDE_CODE, TargetTool.detect("Claude Code"));
        assertEquals(TargetTool.CLAUDE, TargetTool.detect("Claude"));
        assertEquals(TargetTool.CHATGPT, TargetTool.detect("ChatGPT"));
        assertEquals(TargetTool.CODEX, TargetTool.detect("codex"));
        assertEquals(TargetTool.OPENCODE, TargetTool.detect("opencode"));
        assertNull(TargetTool.detect("یک ایمیل رسمی بنویس"));
        assertNull(TargetTool.detect(""));
        assertNull(TargetTool.detect(null));
    }

    @Test
    public void resolve_explicitChoiceWinsOverTextAndDomain() {
        assertEquals(TargetTool.CHATGPT, TargetTool.resolve("chatgpt", "برای Midjourney یک پوستر بساز", IntentAnalyzer.TaskType.IMAGE));
        assertEquals(TargetTool.IMAGE_TOOL, TargetTool.resolve("auto", "برای Midjourney یک پوستر بساز", IntentAnalyzer.TaskType.IMAGE));
        assertEquals(TargetTool.RESEARCH_TOOL, TargetTool.resolve("auto", "با Perplexity تحقیق کن", IntentAnalyzer.TaskType.RESEARCH));
        assertEquals(TargetTool.CURSOR, TargetTool.resolve("auto", "برای Cursor این کد را بنویس", IntentAnalyzer.TaskType.CODE));
        assertEquals(TargetTool.CODING_TOOL, TargetTool.resolve("auto", "برای GitHub Copilot این کد را بنویس", IntentAnalyzer.TaskType.CODE));
    }

    @Test
    public void resolve_domainDecidesMediaAndLeavesOthersToolAgnostic() {
        assertEquals(TargetTool.IMAGE_TOOL, TargetTool.resolve("auto", "یک پوستر بساز", IntentAnalyzer.TaskType.IMAGE));
        assertEquals(TargetTool.VIDEO_TOOL, TargetTool.resolve("auto", "یک ویدئو بساز", IntentAnalyzer.TaskType.VIDEO));
        assertEquals(TargetTool.AUDIO_TOOL, TargetTool.resolve("auto", "یک موسیقی بساز", IntentAnalyzer.TaskType.AUDIO));
        assertEquals(TargetTool.AUTO, TargetTool.resolve("auto", "یک کد بنویس", IntentAnalyzer.TaskType.CODE));
        assertEquals(TargetTool.AUTO, TargetTool.resolve("auto", "یک ایمیل بنویس", IntentAnalyzer.TaskType.CONTENT));
        assertEquals(TargetTool.AUTO, TargetTool.resolve(null, "", IntentAnalyzer.TaskType.GENERAL));
        assertEquals(TargetTool.AUTO, TargetTool.byId("unknown-id"));
        assertEquals(TargetTool.CURSOR, TargetTool.byId("CURSOR"));
    }

    @Test
    public void mediaFamiliesAreFlaggedAndGuidanceMatchesFamily() {
        assertTrue(TargetTool.IMAGE_TOOL.isMedia());
        assertTrue(TargetTool.VIDEO_TOOL.isMedia());
        assertTrue(TargetTool.AUDIO_TOOL.isMedia());
        assertFalse(TargetTool.CHATGPT.isMedia());
        assertFalse(TargetTool.CURSOR.isMedia());
        assertTrue(PromptEngine.toolGuidance(TargetTool.IMAGE_TOOL).contains("descriptive visual prompt"));
        assertTrue(PromptEngine.toolGuidance(TargetTool.CURSOR).contains("coding agent"));
        assertTrue(PromptEngine.toolGuidance(TargetTool.AUDIO_TOOL).contains("audio / music / voice"));
        assertTrue(PromptEngine.toolGuidance(TargetTool.AUTO).contains("model-agnostic"));
    }

    @Test
    public void analyze_usesTheSelectedToolAndAddsItToTheUserMessage() {
        IntentAnalyzer.Analysis a = IntentAnalyzer.analyze("یک تابع برای مرتب‌سازی بنویس", "cursor");
        assertEquals(TargetTool.CURSOR, a.tool);
        assertEquals(IntentAnalyzer.TaskType.CODE, a.type);
        String system = PromptEngine.systemPrompt("fa", PromptEngine.DETAIL_BALANCED, a.type, a.tool);
        assertTrue(system.contains("coding agent"));
        String user = PromptEngine.userMessage("یک تابع برای مرتب‌سازی بنویس", "fa", "balanced", a, "");
        assertTrue(user.contains("Target tool: Cursor"));
    }
}
