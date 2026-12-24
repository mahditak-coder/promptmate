package ir.promptmate.app.ai;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class PromptEngineTest {

    @Test
    public void systemPrompt_persianIsDefaultAndEnglishAndAutoWork() {
        String fa = PromptEngine.systemPrompt(PromptEngine.LANG_FA, PromptEngine.DETAIL_BALANCED);
        assertTrue(fa.contains("Persian"));
        assertTrue(fa.contains("senior prompt engineer"));

        String en = PromptEngine.systemPrompt(PromptEngine.LANG_EN, PromptEngine.DETAIL_BALANCED);
        assertTrue(en.contains("natural English"));

        String auto = PromptEngine.systemPrompt(PromptEngine.LANG_AUTO, PromptEngine.DETAIL_BALANCED);
        assertTrue(auto.contains("same language as the user's request"));

        assertEquals("فارسی", PromptEngine.labelLanguage(PromptEngine.LANG_FA));
        assertEquals(PromptEngine.LANG_FA, PromptEngine.LANG_FA);
    }

    @Test
    public void systemPrompt_hasQualityRulesForEveryDetailLevel() {
        String shortP = PromptEngine.systemPrompt("fa", PromptEngine.DETAIL_SHORT);
        assertTrue(shortP.contains("SHORT"));
        assertTrue(shortP.contains("Never invent facts"));
        assertTrue(shortP.contains("Never ask the user questions"));
        assertTrue(shortP.contains("treat every answer as a firm requirement"));
        assertTrue(shortP.contains("Output only the final prompt text"));

        String detailed = PromptEngine.systemPrompt("fa", PromptEngine.DETAIL_DETAILED);
        assertTrue(detailed.contains("DETAILED"));
        assertTrue(detailed.contains("quality criteria"));

        assertEquals(700, PromptEngine.maxTokens(PromptEngine.DETAIL_SHORT));
        assertEquals(1300, PromptEngine.maxTokens(PromptEngine.DETAIL_BALANCED));
        assertEquals(2200, PromptEngine.maxTokens(PromptEngine.DETAIL_DETAILED));
    }

    @Test
    public void userMessage_keepsUserTextAndSettings() {
        String m = PromptEngine.userMessage("  برایم یک ایمیل بنویس  ", "fa", "short");
        assertTrue(m.contains("برایم یک ایمیل بنویس"));
        assertTrue(m.contains("Output language: فارسی"));
        assertTrue(m.contains("Detail level: کوتاه"));
    }

    @Test
    public void systemPrompt_asksForSimpleProfessionalCopyReadyOutput() {
        String fa = PromptEngine.systemPrompt(PromptEngine.LANG_FA, PromptEngine.DETAIL_BALANCED);
        assertTrue(fa.contains("copy-paste ready"));
        assertTrue(fa.contains("short sentences"));
        assertTrue(fa.contains("Never invent facts"));
        assertTrue(fa.contains("BALANCED"));
    }

    @Test
    public void clarifyPrompts_askForShortJsonQuestionsInTheRightLanguage() {
        String fa = PromptEngine.clarifySystemPrompt(PromptEngine.LANG_FA);
        assertTrue(fa.contains("simple, everyday Persian"));
        assertTrue(fa.contains("1 to 3 short questions"));
        assertTrue(fa.contains("2 to 4 options"));
        assertTrue(fa.contains("{\"needMore\": false}"));
        assertTrue(fa.contains("{\"needMore\": true"));

        String en = PromptEngine.clarifySystemPrompt(PromptEngine.LANG_EN);
        assertTrue(en.contains("simple English"));
        String auto = PromptEngine.clarifySystemPrompt(PromptEngine.LANG_AUTO);
        assertTrue(auto.contains("same language as the user's request"));

        String msg = PromptEngine.clarifyUserMessage("  یک متن معرفی محصول بنویس  ", PromptEngine.LANG_FA);
        assertTrue(msg.contains("یک متن معرفی محصول بنویس"));
        assertTrue(msg.contains("فارسی"));
    }

    @Test
    public void userMessageWithAnswers_putsAnswersAsFirmRequirements() {
        java.util.List<Clarification.Answer> answers = new java.util.ArrayList<>();
        answers.add(new Clarification.Answer("مخاطب کیست؟", "مدیران شرکت‌ها"));
        answers.add(new Clarification.Answer("لحن چگونه باشد؟", "رسمی"));
        String m = PromptEngine.userMessageWithAnswers("یک ایمیل بنویس", PromptEngine.LANG_FA, PromptEngine.DETAIL_BALANCED, answers);
        assertTrue(m.contains("یک ایمیل بنویس"));
        assertTrue(m.contains("firm requirement"));
        assertTrue(m.contains("1. مخاطب کیست؟ → مدیران شرکت‌ها"));
        assertTrue(m.contains("2. لحن چگونه باشد؟ → رسمی"));
        assertTrue(m.contains("Output language: فارسی"));
        assertTrue(m.contains("Write only the final prompt now."));

        // No answers: exactly the plain message.
        assertEquals(PromptEngine.userMessage("x", "fa", "short"),
                PromptEngine.userMessageWithAnswers("x", "fa", "short", new java.util.ArrayList<Clarification.Answer>()));
        assertEquals(PromptEngine.userMessage("x", "fa", "short"),
                PromptEngine.userMessageWithAnswers("x", "fa", "short", null));
    }

    @Test
    public void cleanOutput_stripsFencesLabelsAndOuterQuotes() {
        assertEquals("سلام", PromptEngine.cleanOutput("```\nسلام\n```"));
        assertEquals("سلام", PromptEngine.cleanOutput("```markdown\nسلام\n```"));
        assertEquals("سلام", PromptEngine.cleanOutput("Prompt: سلام"));
        assertEquals("سلام", PromptEngine.cleanOutput("پرامپت نهایی:\nسلام"));
        assertEquals("سلام", PromptEngine.cleanOutput("«سلام»"));
        assertEquals("سلام", PromptEngine.cleanOutput("\"سلام\""));
        assertEquals("سلام", PromptEngine.cleanOutput("  سلام  "));
    }

    @Test
    public void cleanOutput_keepsRealContentUntouched() {
        String p = "نقش: ویراستار\n\nوظیفه: متن را ویرایش کن.\n- لحن: رسمی";
        assertEquals(p, PromptEngine.cleanOutput(p));
        String quoted = "نقش: ویراستار\n\"نقل قول\" را حفظ کن";
        assertEquals(quoted, PromptEngine.cleanOutput(quoted));
        assertFalse(PromptEngine.cleanOutput(quoted).startsWith("\""));
        assertEquals("", PromptEngine.cleanOutput(null));
    }
}
