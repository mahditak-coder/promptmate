package ir.promptmate.app.ai;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.json.JSONObject;
import org.junit.Test;

public class PromptProfileTest {

    private PromptProfile full() {
        PromptProfile p = new PromptProfile();
        p.style = "رسمی و بدون مقدمه";
        p.techLevel = "برنامه‌نویس متوسط";
        p.constraints = "همیشه فارسی جواب بده";
        p.research = "فقط منابع معتبر با لینک";
        p.coding = "Kotlin و تست واحد";
        p.ambiguity = "فرض معقول بگذار و بنویس فرض:";
        p.projectsText = "مونو: اپ یادداشت‌برداری با Kotlin\nکافه‌یار: سامانه سفارش کافه";
        return p;
    }

    @Test
    public void emptyProfile_addsNothing() {
        PromptProfile empty = new PromptProfile();
        assertTrue(empty.isEmpty());
        assertEquals("", empty.forRequest("یک کپشن برای پست اینستاگرام بنویس", IntentAnalyzer.TaskType.CONTENT));
        assertEquals("", new PromptProfile().forRequest("کد پایتون بنویس", IntentAnalyzer.TaskType.CODE));
    }

    @Test
    public void profile_isSelectiveByTaskType() {
        PromptProfile p = full();

        String content = p.forRequest("یک کپشن برای پست اینستاگرام بنویس", IntentAnalyzer.TaskType.CONTENT);
        assertTrue(content.contains("قواعد ثابت: همیشه فارسی جواب بده"));
        assertTrue(content.contains("سبک نگارش: رسمی و بدون مقدمه"));
        assertTrue(content.contains("برخورد با ابهام"));
        assertFalse(content.contains("ترجیح برنامه‌نویسی"));
        assertFalse(content.contains("ترجیح تحقیق و منابع"));
        assertFalse(content.contains("سطح فنی"));
        assertFalse(content.contains("مونو"));

        String code = p.forRequest("یک تابع Kotlin برای مرتب‌سازی بنویس", IntentAnalyzer.TaskType.CODE);
        assertTrue(code.contains("ترجیح برنامه‌نویسی: Kotlin و تست واحد"));
        assertTrue(code.contains("سطح فنی: برنامه‌نویس متوسط"));
        assertFalse(code.contains("سبک نگارش"));
        assertFalse(code.contains("ترجیح تحقیق و منابع"));

        String research = p.forRequest("درباره خواب تحقیق کن", IntentAnalyzer.TaskType.RESEARCH);
        assertTrue(research.contains("ترجیح تحقیق و منابع: فقط منابع معتبر با لینک"));
        assertTrue(research.contains("سطح فنی"));
        assertFalse(research.contains("ترجیح برنامه‌نویسی"));
        assertFalse(research.contains("سبک نگارش"));
    }

    @Test
    public void projects_areIncludedOnlyWhenTheirNameIsMentioned() {
        PromptProfile p = full();
        String related = p.forRequest("برای پروژه مونو یک صفحه ورود طراحی کن", IntentAnalyzer.TaskType.CODE);
        assertTrue(related.contains("پروژه مرتبط"));
        assertTrue(related.contains("مونو: اپ یادداشت‌برداری"));
        assertFalse(related.contains("کافه‌یار"));

        String unrelated = p.forRequest("یک ایمیل رسمی به مدیر شرکت بنویس", IntentAnalyzer.TaskType.CONTENT);
        assertFalse(unrelated.contains("پروژه مرتبط"));
        assertFalse(unrelated.contains("مونو"));

        // Arabic letter variants in the request still match the project name.
        String arabic = p.forRequest("براي پروژه مونو یک تست بنویس", IntentAnalyzer.TaskType.CODE);
        assertTrue(arabic.contains("مونو: اپ یادداشت‌برداری"));
    }

    @Test
    public void profile_neverBloatsThePrompt() {
        PromptProfile p = new PromptProfile();
        StringBuilder big = new StringBuilder();
        for (int i = 0; i < 200; i++) big.append("طولانی ");
        p.constraints = big.toString();
        p.style = big.toString();
        p.techLevel = big.toString();
        p.ambiguity = big.toString();
        String out = p.forRequest("یک متن بنویس", IntentAnalyzer.TaskType.GENERAL);
        assertTrue(out.length() <= PromptProfile.MAX_TOTAL_CHARS + 80);
        assertTrue(out.contains("قواعد ثابت:"));
        // Each injected field is capped on its own.
        for (String line : out.split("\n")) {
            if (line.startsWith("- ")) {
                assertTrue(line.length() <= PromptProfile.MAX_FIELD_CHARS + 40);
            }
        }
    }

    @Test
    public void projects_parseNameAndInfoLines() {
        PromptProfile p = new PromptProfile();
        p.projectsText = "مونو: اپ یادداشت\n\nخط بدون جداکننده\nکافه‌یار - سامانه سفارش";
        assertEquals(2, p.projects().size());
        assertEquals("مونو", p.projects().get(0).name);
        assertEquals("اپ یادداشت", p.projects().get(0).info);
        assertEquals("کافه‌یار", p.projects().get(1).name);
        assertEquals("سامانه سفارش", p.projects().get(1).info);
    }

    @Test
    public void jsonRoundTrip_keepsEveryField() {
        PromptProfile p = full();
        JSONObject o = p.toJson();
        PromptProfile back = PromptProfile.fromJson(o);
        assertEquals(p.style, back.style);
        assertEquals(p.techLevel, back.techLevel);
        assertEquals(p.constraints, back.constraints);
        assertEquals(p.research, back.research);
        assertEquals(p.coding, back.coding);
        assertEquals(p.ambiguity, back.ambiguity);
        assertEquals(p.projectsText, back.projectsText);
        assertFalse(back.isEmpty());
        assertTrue(PromptProfile.fromJson(null).isEmpty());
        assertEquals(2, p.projectsJson().length());
    }
}
