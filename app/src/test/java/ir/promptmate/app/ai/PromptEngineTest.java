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
        assertTrue(shortP.contains("Ask a question ONLY"));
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
