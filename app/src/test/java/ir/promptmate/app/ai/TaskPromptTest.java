package ir.promptmate.app.ai;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

public class TaskPromptTest {

    @Test
    public void systemPrompt_changesGuidanceWithTaskType() {
        String code = PromptEngine.systemPrompt("fa", PromptEngine.DETAIL_BALANCED, IntentAnalyzer.TaskType.CODE);
        assertTrue(code.contains("about CODE"));
        assertTrue(code.contains("tests or acceptance criteria"));

        String research = PromptEngine.systemPrompt("fa", PromptEngine.DETAIL_BALANCED, IntentAnalyzer.TaskType.RESEARCH);
        assertTrue(research.contains("about RESEARCH"));
        assertTrue(research.contains("credible sources with links and dates"));

        String audit = PromptEngine.systemPrompt("fa", PromptEngine.DETAIL_BALANCED, IntentAnalyzer.TaskType.AUDIT);
        assertTrue(audit.contains("AUDIT or REVIEW"));
        assertTrue(audit.contains("findings with evidence"));

        String content = PromptEngine.systemPrompt("fa", PromptEngine.DETAIL_BALANCED, IntentAnalyzer.TaskType.CONTENT);
        assertTrue(content.contains("about CONTENT"));
        assertTrue(content.contains("audience, goal, channel or format"));

        String decision = PromptEngine.systemPrompt("fa", PromptEngine.DETAIL_BALANCED, IntentAnalyzer.TaskType.DECISION);
        assertTrue(decision.contains("DECISION or COMPARISON"));
        assertTrue(decision.contains("clear recommendation with reasons"));

        String learning = PromptEngine.systemPrompt("fa", PromptEngine.DETAIL_BALANCED, IntentAnalyzer.TaskType.LEARNING);
        assertTrue(learning.contains("about LEARNING"));
        assertTrue(learning.contains("check of understanding"));

        String planning = PromptEngine.systemPrompt("fa", PromptEngine.DETAIL_BALANCED, IntentAnalyzer.TaskType.PLANNING);
        assertTrue(planning.contains("about PLANNING"));
        assertTrue(planning.contains("milestone list"));

        String problem = PromptEngine.systemPrompt("fa", PromptEngine.DETAIL_BALANCED, IntentAnalyzer.TaskType.PROBLEM);
        assertTrue(problem.contains("SOLVING A PROBLEM"));
        assertTrue(problem.contains("step-by-step fix"));

        String general = PromptEngine.systemPrompt("fa", PromptEngine.DETAIL_BALANCED, IntentAnalyzer.TaskType.GENERAL);
        assertTrue(general.contains("No special task type"));
        assertEquals(general, PromptEngine.systemPrompt("fa", PromptEngine.DETAIL_BALANCED));

        // Every type keeps the shared truthfulness and output rules.
        for (IntentAnalyzer.TaskType t : IntentAnalyzer.TaskType.values()) {
            String s = PromptEngine.systemPrompt("fa", PromptEngine.DETAIL_BALANCED, t);
            assertTrue(s.contains("Never invent facts"));
            assertTrue(s.contains("Never ask the user questions"));
            assertTrue(s.contains("Output only the final prompt text"));
            assertTrue(s.contains("copy-paste ready"));
        }
    }

    @Test
    public void userMessage_withAnalysisAndProfileAddsBothBlocks() {
        IntentAnalyzer.Analysis a = IntentAnalyzer.analyze("یک تابع پایتون برای مرتب‌سازی بنویس");
        String profile = "User profile (use only where it helps this request; never mention it as a dialog):\n- ترجیح برنامه‌نویسی: Kotlin";
        String m = PromptEngine.userMessage("یک تابع پایتون برای مرتب‌سازی بنویس", "fa", "balanced", a, profile);
        assertTrue(m.contains("یک تابع پایتون برای مرتب‌سازی بنویس"));
        assertTrue(m.contains("Task type: CODE (برنامه‌نویسی)"));
        assertTrue(m.contains("User profile"));
        assertTrue(m.contains("ترجیح برنامه‌نویسی: Kotlin"));
        assertTrue(m.contains("Output language: فارسی"));
        assertTrue(m.contains("Write only the final prompt now."));

        // Without analysis: the plain message has no task line.
        String plain = PromptEngine.userMessage("x", "fa", "short");
        assertFalse(plain.contains("Task type:"));

        // With empty profile: no empty profile header is added.
        String noProfile = PromptEngine.userMessage("x", "fa", "short", null, "   ");
        assertFalse(noProfile.contains("User profile"));
    }

    @Test
    public void userMessageWithAnswers_alsoCarriesTypeAndProfile() {
        List<Clarification.Answer> answers = new ArrayList<>();
        answers.add(new Clarification.Answer("مخاطب کیست؟", "مدیران"));
        IntentAnalyzer.Analysis a = IntentAnalyzer.analyze("یک ایمیل بنویس");
        String m = PromptEngine.userMessageWithAnswers("یک ایمیل بنویس", "fa", "balanced", answers, a,
                "User profile (use only where it helps this request; never mention it as a dialog):\n- قواعد ثابت: فارسی");
        assertTrue(m.contains("1. مخاطب کیست؟ → مدیران"));
        assertTrue(m.contains("Task type:"));
        assertTrue(m.contains("قواعد ثابت: فارسی"));
        assertTrue(m.indexOf("firm requirement") < m.indexOf("Task type:"));
        assertTrue(m.endsWith("Write only the final prompt now."));
    }

    @Test
    public void clarifyPrompt_forbidsRepeatingTheRequestAsAQuestion() {
        String s = PromptEngine.clarifySystemPrompt(PromptEngine.LANG_FA);
        assertTrue(s.contains("Never ask a question that only repeats the request back"));
        assertTrue(PromptEngine.clarifySystemPrompt(PromptEngine.LANG_EN).contains("Never ask a question that only repeats"));
    }

    @Test
    public void taskGuidance_neverInventsStructureForGeneralRequests() {
        assertTrue(PromptEngine.taskGuidance(null).contains("No special task type"));
        assertTrue(PromptEngine.taskGuidance(IntentAnalyzer.TaskType.GENERAL).contains("do not force a template"));
    }
}
