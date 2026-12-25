package ir.promptmate.app.ai;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class IntentAnalyzerTest {

    @Test
    public void detectType_recognisesEachTaskCategory() {
        assertEquals(IntentAnalyzer.TaskType.CODE,
                IntentAnalyzer.detectType("یک تابع پایتون برای مرتب‌سازی لیست بنویس"));
        assertEquals(IntentAnalyzer.TaskType.RESEARCH,
                IntentAnalyzer.detectType("درباره اثر خواب بر حافظه تحقیق کن و منابع معتبر بیاور"));
        assertEquals(IntentAnalyzer.TaskType.AUDIT,
                IntentAnalyzer.detectType("ممیزی امنیتی کامل از پروژه اندروید من انجام بده"));
        assertEquals(IntentAnalyzer.TaskType.CONTENT,
                IntentAnalyzer.detectType("یک کپشن جذاب برای پست اینستاگرام بنویس"));
        assertEquals(IntentAnalyzer.TaskType.DECISION,
                IntentAnalyzer.detectType("بین ری‌اکت و ویو کدام را انتخاب کنم؟"));
        assertEquals(IntentAnalyzer.TaskType.LEARNING,
                IntentAnalyzer.detectType("به زبان ساده یاد بده که DNS چطور کار می‌کند"));
        assertEquals(IntentAnalyzer.TaskType.PLANNING,
                IntentAnalyzer.detectType("یک برنامه ریزی سه‌ماهه برای یادگیری انگلیسی بنویس"));
        assertEquals(IntentAnalyzer.TaskType.PROBLEM,
                IntentAnalyzer.detectType("مشکل شارژ نشدن گوشی را حل کن"));
        assertEquals(IntentAnalyzer.TaskType.GENERAL,
                IntentAnalyzer.detectType("سلام، وقت بخیر"));
    }

    @Test
    public void detectType_worksForEnglishRequests() {
        assertEquals(IntentAnalyzer.TaskType.CODE,
                IntentAnalyzer.detectType("Write a Python script that renames all files in a folder"));
        assertEquals(IntentAnalyzer.TaskType.CONTENT,
                IntentAnalyzer.detectType("Write a friendly LinkedIn post announcing a new feature"));
        assertEquals(IntentAnalyzer.TaskType.DECISION,
                IntentAnalyzer.detectType("Should I use React or Vue for my new website?"));
        assertEquals(IntentAnalyzer.TaskType.LEARNING,
                IntentAnalyzer.detectType("Explain how recursion works to a beginner"));
        assertEquals(IntentAnalyzer.TaskType.PLANNING,
                IntentAnalyzer.detectType("Create a roadmap with milestones for launching my newsletter"));
        assertEquals(IntentAnalyzer.TaskType.PROBLEM,
                IntentAnalyzer.detectType("My laptop overheats under load. Why does this happen and how do I fix it?"));
    }

    @Test
    public void detectType_auditWinsOverCodeWhenBothAreMentioned() {
        assertEquals(IntentAnalyzer.TaskType.AUDIT,
                IntentAnalyzer.detectType("این کد را از نظر باگ، خوانایی و عملکرد بازبینی کن"));
        assertEquals(IntentAnalyzer.TaskType.AUDIT,
                IntentAnalyzer.detectType("Review this function for bugs and security problems"));
        assertEquals(IntentAnalyzer.TaskType.GENERAL,
                IntentAnalyzer.detectType(""));
        assertEquals(IntentAnalyzer.TaskType.GENERAL,
                IntentAnalyzer.detectType(null));
    }

    @Test
    public void shouldClarify_onlyForShortOrVagueRequests() {
        // Vague: no audience, format, tone, number or concrete detail.
        assertTrue(IntentAnalyzer.shouldClarify("یه متن بنویس"));
        assertTrue(IntentAnalyzer.shouldClarify("کمکم کن بهتر شه"));
        assertTrue(IntentAnalyzer.shouldClarify("کد بزن"));
        assertTrue(IntentAnalyzer.shouldClarify("Help me brainstorm names for a small coffee shop"));
        assertTrue(IntentAnalyzer.shouldClarify("برایم چند ایده برای اسم یک کافه بده"));
        // A word that only names the task family ("سایت", "ایمیل") is not extra detail.
        assertTrue(IntentAnalyzer.shouldClarify("سایت سه بعدی رایگان"));
        assertTrue(IntentAnalyzer.shouldClarify("یه ایمیل بنویس"));

        // Clear: enough words or at least one concrete detail.
        assertFalse(IntentAnalyzer.shouldClarify("برایم یک ایمیل رسمی به مدیر شرکت بنویس"));
        assertFalse(IntentAnalyzer.shouldClarify("یک کپشن جذاب برای پست اینستاگرام بنویس"));
        assertFalse(IntentAnalyzer.shouldClarify("یک برنامه پایتون برای مدیریت تسک‌ها با ذخیره در SQLite بنویس که تست واحد هم داشته باشد"));
        assertFalse(IntentAnalyzer.shouldClarify("درباره اثر خواب بر حافظه تحقیق کن و منابع معتبر با لینک بیاور"));

        // No text at all: never asks, the panel blocks an empty request before this point.
        assertFalse(IntentAnalyzer.shouldClarify(""));
        assertFalse(IntentAnalyzer.shouldClarify(null));
    }

    @Test
    public void analyze_reportsWordsTypeAndReason() {
        IntentAnalyzer.Analysis a = IntentAnalyzer.analyze("یک تابع پایتون برای مرتب‌سازی لیست بنویس");
        assertEquals(IntentAnalyzer.TaskType.CODE, a.type);
        assertEquals(8, a.words);
        assertFalse(a.needsClarify);
        assertEquals("has_details", a.reason);
        assertTrue(a.concrete);

        IntentAnalyzer.Analysis v = IntentAnalyzer.analyze("یه متن بنویس");
        assertTrue(v.needsClarify);
        assertEquals("vague", v.reason);
        assertFalse(v.concrete);

        IntentAnalyzer.Analysis tiny = IntentAnalyzer.analyze("کمک");
        assertTrue(tiny.needsClarify);
        assertEquals("too_short", tiny.reason);
    }

    @Test
    public void labels_areHumanReadablePersian() {
        assertEquals("برنامه‌نویسی", IntentAnalyzer.label(IntentAnalyzer.TaskType.CODE));
        assertEquals("ممیزی", IntentAnalyzer.label(IntentAnalyzer.TaskType.AUDIT));
        assertEquals("عمومی", IntentAnalyzer.label(IntentAnalyzer.TaskType.GENERAL));
    }
}
