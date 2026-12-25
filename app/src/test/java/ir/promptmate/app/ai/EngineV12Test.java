package ir.promptmate.app.ai;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

public class EngineV12Test {

    @Test
    public void detectType_coversTheNewDomains() {
        assertEquals(IntentAnalyzer.TaskType.IMAGE,
                IntentAnalyzer.detectType("یک تصویر از غروب دریا با سبک آبرنگ بساز"));
        assertEquals(IntentAnalyzer.TaskType.VIDEO,
                IntentAnalyzer.detectType("یک ویدئوی کوتاه از موج دریا در غروب بساز"));
        assertEquals(IntentAnalyzer.TaskType.AUDIO,
                IntentAnalyzer.detectType("یک موسیقی آرام برای پس‌زمینه معرفی محصول بساز"));
        assertEquals(IntentAnalyzer.TaskType.DATA,
                IntentAnalyzer.detectType("داده‌های فروش را در اکسل تحلیل کن"));
        assertEquals(IntentAnalyzer.TaskType.UX,
                IntentAnalyzer.detectType("رابط کاربری صفحه پرداخت را با وایرفریم طراحی کن"));
        assertEquals(IntentAnalyzer.TaskType.MARKETING,
                IntentAnalyzer.detectType("یک کمپین بازاریابی برای معرفی محصول طراحی کن"));
        assertEquals(IntentAnalyzer.TaskType.AUTOMATION,
                IntentAnalyzer.detectType("یک ربات برای ارسال فاکتورها به صورت خودکار بساز"));
        assertEquals(IntentAnalyzer.TaskType.BUSINESS,
                IntentAnalyzer.detectType("مدل کسب و کار یک استارتاپ را بنویس"));
        // Old domains still win their own requests.
        assertEquals(IntentAnalyzer.TaskType.CODE,
                IntentAnalyzer.detectType("یک تابع پایتون برای مرتب‌سازی بنویس"));
        assertEquals(IntentAnalyzer.TaskType.RESEARCH,
                IntentAnalyzer.detectType("درباره اثر خواب بر حافظه تحقیق کن و منابع معتبر بیاور"));
        for (IntentAnalyzer.TaskType t : IntentAnalyzer.TaskType.values()) {
            assertFalse("every domain needs a label", IntentAnalyzer.label(t) == null || IntentAnalyzer.label(t).isEmpty());
        }
    }

    @Test
    public void constraints_areExtractedVerbatim() {
        List<String> c = IntentAnalyzer.constraints(
                "یک اپ اندرویدی آفلاین برایم بساز. حتماً بدون کتابخانه خارجی باشد، حداکثر 3 صفحه داشته باشد و رایگان باشد.");
        assertEquals(3, c.size());
        assertTrue(c.get(0).contains("آفلاین"));
        assertTrue(c.get(1).contains("حتماً بدون کتابخانه خارجی باشد"));
        assertTrue(c.get(2).contains("حداکثر 3 صفحه"));
        assertTrue(IntentAnalyzer.constraints("یک ایمیل کوتاه بنویس").isEmpty());
        assertTrue(IntentAnalyzer.constraints(null).isEmpty());

        IntentAnalyzer.Analysis a = IntentAnalyzer.analyze(
                "یک گزارش کوتاه از فروش بنویس. فقط فارسی باشد و از کلمه «تخفیف» استفاده نکن.");
        assertFalse(a.constraints.isEmpty());
        String user = PromptEngine.userMessage("x", "fa", "balanced", a, "");
        assertTrue(user.contains("explicit constraints"));
        for (String s : a.constraints) assertTrue(user.contains(s));
    }

    @Test
    public void contradictions_areDetectedAndFlagged() {
        IntentAnalyzer.Analysis shortLong = IntentAnalyzer.analyze(
                "یک متن کوتاه و مفصل درباره فواید ورزش بنویس");
        assertFalse(shortLong.contradictions.isEmpty());
        assertTrue(shortLong.needsClarify);
        assertEquals("contradiction", shortLong.reason);

        IntentAnalyzer.Analysis offlineOnline = IntentAnalyzer.analyze(
                "یک اپ آفلاین بدون اینترنت بساز که با سرور همگام‌سازی کند و حساب کاربری داشته باشد");
        assertFalse(offlineOnline.contradictions.isEmpty());
        assertTrue(offlineOnline.needsClarify);

        // Not contradictions: a short film is a product, not a length request; only one side present.
        assertTrue(IntentAnalyzer.contradictions("یک فیلم کوتاه از موج دریا بساز").isEmpty());
        assertTrue(IntentAnalyzer.contradictions("یک اپ آفلاین و بدون اینترنت بساز").isEmpty());
        assertTrue(IntentAnalyzer.contradictions("یک مقاله حداقل 500 کلمه‌ای درباره خواب بنویس").isEmpty());

        String system = PromptEngine.systemPrompt("fa", PromptEngine.DETAIL_BALANCED);
        assertTrue(system.toLowerCase(java.util.Locale.ROOT).contains("possible contradiction"));
        String user = PromptEngine.userMessage("x", "fa", "balanced", shortLong, "");
        assertTrue(user.contains("Possible contradiction"));
        assertTrue(user.contains("توجه"));
    }

    @Test
    public void missing_gaps_driveTheClarifyHints() {
        IntentAnalyzer.Analysis app = IntentAnalyzer.analyze("یک اپلیکیشن اندرویدی برای مدیریت کارها بساز");
        assertTrue(app.missing.contains("target_tool"));
        assertTrue(app.needsClarify); // short and vague: asks before writing
        String msg = PromptEngine.clarifyUserMessage("یک اپلیکیشن اندرویدی برای مدیریت کارها بساز", "fa", app);
        assertTrue(msg.contains("Suspected gaps"));
        assertTrue(msg.contains("ابزار مقصد"));
        assertTrue(msg.contains("Detected domain"));

        // Clear request with the tool named: no tool gap, no questions.
        IntentAnalyzer.Analysis clear = IntentAnalyzer.analyze(
                "با Cursor یک صفحه ورود برای وب‌اپ من با اعتبارسنجی ایمیل بنویس و تست واحد هم اضافه کن");
        assertFalse(clear.missing.contains("target_tool"));
        assertEquals(TargetTool.CURSOR, clear.tool);
        assertFalse(clear.needsClarify);

        // Request that already answers the audience, channel and format.
        IntentAnalyzer.Analysis post = IntentAnalyzer.analyze(
                "یک کپشن جذاب برای پست اینستاگرام درباره قهوه بنویس");
        assertFalse(post.missing.contains("channel"));
        assertFalse(post.missing.contains("target_tool"));
        assertFalse(post.needsClarify);

        assertEquals("fa", IntentAnalyzer.languageOf("یک متن بنویس"));
        assertEquals("en", IntentAnalyzer.languageOf("Write a short email"));
    }

    @Test
    public void promptEngine_domainAndToolGuidanceAreAllPresent() {
        for (IntentAnalyzer.TaskType t : IntentAnalyzer.TaskType.values()) {
            String guide = PromptEngine.taskGuidance(t);
            assertTrue("guidance too short for " + t, guide.length() > 60);
            String sys = PromptEngine.systemPrompt("fa", PromptEngine.DETAIL_DETAILED, t, TargetTool.AUTO);
            assertTrue(sys.contains(guide));
            assertTrue(sys.contains("Never invent facts"));
            assertTrue(sys.contains("Never ask the user questions"));
        }
        // Domain-specific words that the mission requires.
        assertTrue(PromptEngine.taskGuidance(IntentAnalyzer.TaskType.IMAGE).contains("composition"));
        assertTrue(PromptEngine.taskGuidance(IntentAnalyzer.TaskType.IMAGE).contains("lighting"));
        assertTrue(PromptEngine.taskGuidance(IntentAnalyzer.TaskType.IMAGE).contains("aspect ratio"));
        assertTrue(PromptEngine.taskGuidance(IntentAnalyzer.TaskType.VIDEO).contains("camera angle and movement"));
        assertTrue(PromptEngine.taskGuidance(IntentAnalyzer.TaskType.VIDEO).contains("continuity"));
        assertTrue(PromptEngine.taskGuidance(IntentAnalyzer.TaskType.AUDIO).contains("tempo"));
        assertTrue(PromptEngine.taskGuidance(IntentAnalyzer.TaskType.DATA).contains("never invent numbers"));
        assertTrue(PromptEngine.taskGuidance(IntentAnalyzer.TaskType.UX).contains("accessibility"));
        assertTrue(PromptEngine.taskGuidance(IntentAnalyzer.TaskType.MARKETING).contains("call to action"));
        assertTrue(PromptEngine.taskGuidance(IntentAnalyzer.TaskType.AUTOMATION).contains("trigger"));
        assertTrue(PromptEngine.taskGuidance(IntentAnalyzer.TaskType.BUSINESS).contains("value proposition"));
        assertTrue(PromptEngine.taskGuidance(IntentAnalyzer.TaskType.CODE).contains("runtime environment"));
        assertTrue(PromptEngine.taskGuidance(IntentAnalyzer.TaskType.RESEARCH).contains("collection method"));
        assertTrue(PromptEngine.taskGuidance(IntentAnalyzer.TaskType.AUDIT).contains("what could not be checked"));

        // Media prompts never get section labels.
        String mediaSystem = PromptEngine.systemPrompt("fa", PromptEngine.DETAIL_DETAILED,
                IntentAnalyzer.TaskType.IMAGE, TargetTool.IMAGE_TOOL);
        assertTrue(mediaSystem.contains("never add role or step labels"));
        assertTrue(mediaSystem.contains("No role, no step list"));
    }

    @Test
    public void clarifyPrompt_forbidsRepeatsAndLimitsToThree() {
        String s = PromptEngine.clarifySystemPrompt(PromptEngine.LANG_FA);
        assertTrue(s.contains("at most 3"));
        assertTrue(s.contains("Never ask about something already listed under \"Known facts\""));
        assertTrue(s.contains("one question must ask which side to keep"));
        assertTrue(s.contains("Priority of questions"));
    }

    @Test
    public void quality_gate_rejectsChatStructureForMediaTools() {
        TargetTool image = TargetTool.IMAGE_TOOL;
        PromptQuality.Report bad = PromptQuality.check("یک تصویر از دریا بساز",
                "نقش: تصویرگر حرفه‌ای\nیک تصویر از دریای آرام با نور غروب بساز.", "balanced", image, null);
        assertFalse(bad.ok());
        assertTrue(bad.hard.get(0).contains("نقش"));

        PromptQuality.Report badEn = PromptQuality.check("make an image of the sea",
                "You are a professional photographer. Describe a calm sea at sunset.", "balanced", image, null);
        assertFalse(badEn.ok());

        PromptQuality.Report good = PromptQuality.check("یک تصویر از دریا بساز",
                "یک دریای آرام در غروب با آب آبی و نور طلایی، نمای باز، سبک واقع‌گرایانه، نسبت 16:9.", "balanced", image, null);
        assertTrue(good.ok());

        // The same structure is fine for a chat tool.
        PromptQuality.Report chat = PromptQuality.check("یک ایمیل رسمی بنویس",
                "نقش: نویسنده حرفه‌ای\nیک ایمیل رسمی و کوتاه به مدیر شرکت بنویس.", "balanced", TargetTool.CHATGPT, null);
        assertTrue(chat.ok());
    }

    @Test
    public void quality_gate_rejectsRefusalAndUnchangedEcho() {
        PromptQuality.Report refusal = PromptQuality.check("یک کد بنویس",
                "متأسفم، نمی‌توانم در این مورد کمک کنم.", "balanced", TargetTool.AUTO, null);
        assertFalse(refusal.ok());

        String req = "یک ایمیل رسمی به مدیر شرکت بنویس";
        IntentAnalyzer.Analysis a = IntentAnalyzer.analyze(req);
        PromptQuality.Report echo = PromptQuality.check(req, req, "balanced", TargetTool.AUTO, a);
        assertFalse(echo.ok());

        // Without analysis: no echo rule, so the plain check behaves as before.
        assertTrue(PromptQuality.check(req, req, "balanced").ok());
    }

    @Test
    public void userMessageWithAnswers_keepsConstraintsAndOmitsGapHints() {
        List<Clarification.Answer> answers = new ArrayList<>();
        answers.add(new Clarification.Answer("آفلاین باشد یا آنلاین؟", "آفلاین"));
        IntentAnalyzer.Analysis a = IntentAnalyzer.analyze(
                "یک اپلیکیشن اندرویدی برای مدیریت کارها بساز", "auto");
        a = IntentAnalyzer.analyze("یک اپلیکیشن اندرویدی برای مدیریت کارها بساز که باید رایگان باشد", "auto");
        String m = PromptEngine.userMessageWithAnswers(
                "یک اپلیکیشن اندرویدی برای مدیریت کارها بساز که باید رایگان باشد", "fa", "balanced", answers, a, "");
        assertTrue(m.contains("1. آفلاین باشد یا آنلاین؟ → آفلاین"));
        assertTrue(m.contains("explicit constraints"));
        assertTrue(m.contains("باید رایگان باشد"));
        assertFalse(m.contains("Suspected missing details"));
    }
}
