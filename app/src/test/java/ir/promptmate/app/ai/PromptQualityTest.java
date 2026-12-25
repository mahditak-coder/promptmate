package ir.promptmate.app.ai;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.List;

public class PromptQualityTest {

    @Test
    public void repair_stripsPersianAndEnglishChatter() {
        String fa = "حتماً! این هم پرامپت نهایی:\n\nنقش: ویراستار\nمتن را کوتاه و رسمی کن.";
        PromptQuality.Report r = PromptQuality.check("متن را کوتاه و رسمی کن", fa, PromptEngine.DETAIL_BALANCED);
        assertTrue(r.ok());
        assertTrue(r.cleaned.startsWith("نقش: ویراستار"));
        assertFalse(r.cleaned.contains("حتماً"));
        assertTrue(r.soft.size() >= 1);

        String en = "Here is your prompt:\n\nYou are a senior editor. Shorten the text and keep the tone formal.";
        PromptQuality.Report r2 = PromptQuality.check("Shorten the text and keep the tone formal", en, PromptEngine.DETAIL_BALANCED);
        assertTrue(r2.ok());
        assertTrue(r2.cleaned.startsWith("You are a senior editor"));
    }

    @Test
    public void repair_stripsClosingOfferAndDuplicateLines() {
        String raw = "نقش: مترجم\nمتن انگلیسی را به فارسی روان ترجمه کن.\nمتن انگلیسی را به فارسی روان ترجمه کن.\n\nامیدوارم مفید باشد!";
        PromptQuality.Report r = PromptQuality.check("متن انگلیسی را به فارسی روان ترجمه کن", raw, PromptEngine.DETAIL_BALANCED);
        assertTrue(r.ok());
        assertFalse(r.cleaned.contains("امیدوارم"));
        int first = r.cleaned.indexOf("ترجمه کن");
        int last = r.cleaned.lastIndexOf("ترجمه کن");
        assertEquals(first, last);
    }

    @Test
    public void anchors_keepNumbersQuotesLinksAndTechnicalNames() {
        List<String> fa = PromptQuality.anchors("برای تیم ۱۲ نفره یک پلن 30 روزه با بودجه 500 دلار و ابزار React بنویس");
        assertTrue(fa.contains("12"));
        assertTrue(fa.contains("30"));
        assertTrue(fa.contains("500"));
        assertTrue(fa.contains("React"));
        assertTrue(PromptQuality.anchors("متن درباره «مونو» بنویس").contains("مونو"));
        assertTrue(PromptQuality.anchors("Compare https://example.com/a with our tool").contains("https://example.com/a"));

        // Ordinary English words are not anchors, so normal prose can be reworded.
        List<String> en = PromptQuality.anchors("Write a blog post about coffee for beginners");
        assertTrue(en.isEmpty());
    }

    @Test
    public void check_flagsMissingLiteralFactsAndPersianDigitsCountAsSameNumber() {
        String req = "برای تیم ۱۲ نفره یک پلن 30 روزه با بودجه 500 دلار بنویس";
        PromptQuality.Report missing = PromptQuality.check(req, "نقش: برنامه‌ریز\nیک پلن ماهانه برای تیم شما بنویس.", PromptEngine.DETAIL_BALANCED);
        assertFalse(missing.ok());
        assertTrue(missing.needsRetry());
        assertTrue(join(missing.hard).contains("12"));
        assertTrue(join(missing.hard).contains("30"));
        assertTrue(join(missing.hard).contains("500"));

        String withFacts = "نقش: برنامه‌ریز\nیک پلن ۳۰ روزه با بودجه ۵۰۰ دلار برای تیم ۱۲ نفره بنویس.";
        assertTrue(PromptQuality.check(req, withFacts, PromptEngine.DETAIL_BALANCED).ok());

        String quoteReq = "متن کوتاه درباره «مونو» بنویس";
        PromptQuality.Report q = PromptQuality.check(quoteReq, "نقش: کپی‌رایتر\nیک متن کوتاه درباره اپلیکیشن تو بنویس.", PromptEngine.DETAIL_BALANCED);
        assertFalse(q.ok());
        assertTrue(join(q.hard).contains("مونو"));
    }

    @Test
    public void check_rejectsEmptyOutputAndChatterAboutBeingAnAi() {
        PromptQuality.Report empty = PromptQuality.check("یک ایمیل رسمی بنویس", "   ", PromptEngine.DETAIL_BALANCED);
        assertFalse(empty.ok());

        PromptQuality.Report ai = PromptQuality.check("یک ایمیل رسمی بنویس",
                "به عنوان یک هوش مصنوعی، من نمی‌توانم پرامپت بنویسم ولی تلاش می‌کنم.", PromptEngine.DETAIL_BALANCED);
        assertFalse(ai.ok());
        assertTrue(join(ai.hard).contains("خودِ مدل"));
    }

    @Test
    public void check_isSoftOnTooLongPromptForShortLevel() {
        StringBuilder sb = new StringBuilder("نقش: ویراستار\n");
        for (int i = 0; i < 150; i++) sb.append("کلمه").append(i).append(" ");
        PromptQuality.Report r = PromptQuality.check("متن را ویرایش کن", sb.toString(), PromptEngine.DETAIL_SHORT);
        assertTrue(r.ok()); // long but not a reason to throw the prompt away
        assertTrue(join(r.soft).contains("بلندتر"));
    }

    @Test
    public void retryInstruction_listsProblemsAndKeepsFacts() {
        String ins = PromptQuality.retryInstruction(java.util.Arrays.asList("مشکل الف", "مشکل ب"));
        assertTrue(ins.contains("مشکل الف"));
        assertTrue(ins.contains("مشکل ب"));
        assertTrue(ins.contains("Keep every name, number, quote and constraint"));
        assertTrue(ins.contains("Output only the corrected final prompt"));
    }

    private static String join(List<String> l) {
        StringBuilder sb = new StringBuilder();
        for (String s : l) sb.append(s).append(" | ");
        return sb.toString();
    }
}
