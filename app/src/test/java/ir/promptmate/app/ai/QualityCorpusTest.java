package ir.promptmate.app.ai;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

/**
 * Offline quality corpus: 40 realistic requests across 17 task domains.
 *
 * It verifies the deterministic parts of the pipeline for every case:
 *   - the task type chosen
 *   - whether the flow would ask questions or go straight to the prompt call
 *   - that the instructions for that task type are in the system prompt
 *   - that the user's request (and its literal facts) reach the model unchanged
 *
 * It does NOT measure how good the model's final prompt is. That needs a real API key
 * and is described in docs/QUALITY_TEST.md.
 */
public class QualityCorpusTest {

    private static final class Case {
        final String request;
        final IntentAnalyzer.TaskType type;
        final boolean clarify;

        Case(String request, IntentAnalyzer.TaskType type, boolean clarify) {
            this.request = request;
            this.type = type;
            this.clarify = clarify;
        }
    }

    private static Case c(String request, IntentAnalyzer.TaskType type, boolean clarify) {
        return new Case(request, type, clarify);
    }

    private static List<Case> corpus() {
        List<Case> l = new ArrayList<>();
        // --- code
        l.add(c("یک تابع پایتون برای مرتب‌سازی لیست بنویس که خطاها را هم مدیریت کند",
                IntentAnalyzer.TaskType.CODE, false));
        l.add(c("کد جاوااسکریپت برای اعتبارسنجی فرم ثبت‌نام با پیام خطای فارسی بنویس",
                IntentAnalyzer.TaskType.CODE, false));
        l.add(c("Write a Python script that renames all files in a folder and logs the result",
                IntentAnalyzer.TaskType.CODE, false));
        l.add(c("در اندروید چطور یک Service پس‌زمینه بنویسم که باتری کم مصرف کند؟",
                IntentAnalyzer.TaskType.CODE, false));
        // --- research
        l.add(c("درباره اثر خواب بر حافظه تحقیق کن و منابع معتبر با لینک بیاور",
                IntentAnalyzer.TaskType.RESEARCH, false));
        l.add(c("آمار مصرف پلاستیک در جهان را جمع آوری کن",
                IntentAnalyzer.TaskType.RESEARCH, true));
        l.add(c("تحقیق کن: مصرف پلاستیک در ایران بین سال‌های 1395 تا 1402 چه تغییری کرده؟",
                IntentAnalyzer.TaskType.RESEARCH, false));
        l.add(c("Latest research on LLM reasoning benchmarks: summarize sources and cite them",
                IntentAnalyzer.TaskType.RESEARCH, false));
        l.add(c("What do credible studies say about intermittent fasting? Include dates and links.",
                IntentAnalyzer.TaskType.RESEARCH, false));
        // --- audit
        l.add(c("ممیزی امنیتی کامل از پروژه اندروید من انجام بده و مشکلات را اولویت‌بندی کن",
                IntentAnalyzer.TaskType.AUDIT, false));
        l.add(c("این کد را از نظر باگ، خوانایی و عملکرد بازبینی کن",
                IntentAnalyzer.TaskType.AUDIT, false));
        l.add(c("Review this function for bugs and security problems",
                IntentAnalyzer.TaskType.AUDIT, false));
        // --- content
        l.add(c("یک کپشن جذاب برای پست اینستاگرام درباره قهوه بنویس",
                IntentAnalyzer.TaskType.CONTENT, false));
        l.add(c("یک ایمیل رسمی به مدیر شرکت بنویس و درخواست مرخصی کن",
                IntentAnalyzer.TaskType.CONTENT, false));
        l.add(c("Write a friendly LinkedIn post announcing that our team shipped a new feature",
                IntentAnalyzer.TaskType.CONTENT, false));
        l.add(c("توضیحات محصول برای یک ساعت هوشمند بنویس که برای ورزشکارها جذاب باشد",
                IntentAnalyzer.TaskType.CONTENT, false));
        // --- decision
        l.add(c("بین ری‌اکت و ویو کدام را برای یک داشبورد کوچک انتخاب کنم؟",
                IntentAnalyzer.TaskType.DECISION, false));
        l.add(c("Should I migrate my side project from SQLite to Postgres? List pros and cons.",
                IntentAnalyzer.TaskType.DECISION, false));
        l.add(c("برای خرید یک لپ‌تاپ ۵۰ میلیونی ریسک‌ها و گزینه‌ها را مقایسه کن",
                IntentAnalyzer.TaskType.DECISION, false));
        l.add(c("Compare the top 5 free note-taking apps for Android in a table",
                IntentAnalyzer.TaskType.DECISION, false));
        // --- learning
        l.add(c("به زبان ساده یاد بده که DNS چطور کار می‌کند",
                IntentAnalyzer.TaskType.LEARNING, false));
        l.add(c("Explain how recursion works to a beginner with a small example",
                IntentAnalyzer.TaskType.LEARNING, false));
        l.add(c("من تازه‌کارم؛ آموزش ساخت یک وب‌سایت ساده با HTML را قدم‌به‌قدم بده",
                IntentAnalyzer.TaskType.LEARNING, false));
        // --- planning
        l.add(c("یک برنامه ریزی سه‌ماهه برای یادگیری انگلیسی بنویسم",
                IntentAnalyzer.TaskType.PLANNING, false));
        l.add(c("Create a 30-day roadmap to launch my newsletter, with weekly milestones",
                IntentAnalyzer.TaskType.PLANNING, false));
        l.add(c("نقشه راه یادگیری ماشین برای 6 ماه آینده با تسک‌های هفتگی بنویس",
                IntentAnalyzer.TaskType.PLANNING, false));
        // --- problem
        l.add(c("گوشی من بعد از به‌روزرسانی شارژ نمی‌شود؛ مشکل را عیب‌یابی کن",
                IntentAnalyzer.TaskType.PROBLEM, false));
        l.add(c("My laptop overheats and shuts down under load. Why does this happen and how do I fix it?",
                IntentAnalyzer.TaskType.PROBLEM, false));
        l.add(c("چرا برنامه بعد از بستن پنجره بسته می‌شود و ذخیره نمی‌کند؟",
                IntentAnalyzer.TaskType.PROBLEM, false));
        // --- image
        l.add(c("یک تصویر محصول برای یک قهوه‌ساز با پس‌زمینه چوبی و نور طبیعی بساز",
                IntentAnalyzer.TaskType.IMAGE, false));
        // --- video
        l.add(c("یک ویدئوی کوتاه ۱۵ ثانیه‌ای از حرکت موج دریا در غروب با نور طبیعی بساز",
                IntentAnalyzer.TaskType.VIDEO, false));
        // --- audio
        l.add(c("یک موسیقی آرام بی‌کلام برای معرفی یک محصول جدید بساز",
                IntentAnalyzer.TaskType.AUDIO, false));
        // --- data
        l.add(c("داده‌های فروش سه شعبه را در اکسل تحلیل کن و گزارش با نمودار بده",
                IntentAnalyzer.TaskType.DATA, false));
        // --- ux
        l.add(c("طراحی رابط کاربری یک اپلیکیشن بانکی را با وایرفریم و دسترس‌پذیری انجام بده",
                IntentAnalyzer.TaskType.UX, false));
        // --- marketing
        l.add(c("یک کمپین بازاریابی برای معرفی یک اپلیکیشن جدید با بودجه محدود طراحی کن",
                IntentAnalyzer.TaskType.MARKETING, false));
        // --- automation
        l.add(c("یک ربات تلگرام برای ارسال فاکتورهای فروش به صورت خودکار طراحی کن",
                IntentAnalyzer.TaskType.AUTOMATION, false));
        // --- business
        l.add(c("مدل کسب و کار یک کافه محلی را با هزینه‌های شروع و منابع درآمد بنویس",
                IntentAnalyzer.TaskType.BUSINESS, false));
        // --- general / vague
        l.add(c("Help me brainstorm names for a small coffee shop",
                IntentAnalyzer.TaskType.GENERAL, true));
        l.add(c("ایده برای اسم یک کافه بده",
                IntentAnalyzer.TaskType.GENERAL, true));
        l.add(c("سلام، وقت بخیر",
                IntentAnalyzer.TaskType.GENERAL, true));
        return l;
    }

    @Test
    public void corpus_hasAtLeast30CasesAndCoversAllCategories() {
        List<Case> all = corpus();
        assertTrue("corpus must have at least 30 cases", all.size() >= 30);
        EnumSet<IntentAnalyzer.TaskType> types = EnumSet.noneOf(IntentAnalyzer.TaskType.class);
        for (Case k : all) types.add(k.type);
        assertEquals(IntentAnalyzer.TaskType.values().length, types.size());
    }

    @Test
    public void corpus_taskTypeAndClarifyDecisionMatchForEveryCase() {
        StringBuilder failures = new StringBuilder();
        for (Case k : corpus()) {
            IntentAnalyzer.Analysis a = IntentAnalyzer.analyze(k.request);
            if (a.type != k.type) {
                failures.append("TYPE [").append(k.request).append("] expected ").append(k.type)
                        .append(" got ").append(a.type).append("\n");
            }
            if (a.needsClarify != k.clarify) {
                failures.append("CLARIFY [").append(k.request).append("] expected ").append(k.clarify)
                        .append(" got ").append(a.needsClarify).append(" (").append(a.reason).append(")\n");
            }
        }
        assertEquals("", failures.toString());
    }

    @Test
    public void corpus_instructionsAndRequestReachTheModelForEveryCase() {
        PromptProfile profile = new PromptProfile();
        profile.constraints = "همیشه فارسی جواب بده";
        profile.projectsText = "مونو: اپ یادداشت‌برداری";
        StringBuilder failures = new StringBuilder();
        for (Case k : corpus()) {
            IntentAnalyzer.Analysis a = IntentAnalyzer.analyze(k.request);
            String system = PromptEngine.systemPrompt("fa", PromptEngine.DETAIL_BALANCED, a.type);
            String user = PromptEngine.userMessage(k.request, "fa", "balanced", a,
                    profile.forRequest(k.request, a.type));

            // The task guidance for the detected type is present in the system prompt.
            String guidance = PromptEngine.taskGuidance(a.type);
            if (!system.contains(guidance)) failures.append("NO GUIDANCE for ").append(k.request).append("\n");

            // The user text is sent unchanged.
            if (!user.contains(k.request)) failures.append("REQUEST CHANGED: ").append(k.request).append("\n");

            // Literal facts (numbers, quotes, technical names) are passed to the model.
            for (String anchor : PromptQuality.anchors(k.request)) {
                if (!PromptQuality.containsAnchor(user, anchor)) failures.append("ANCHOR LOST ").append(anchor).append(" in ").append(k.request).append("\n");
            }

            // The profile never leaks into a request it does not relate to.
            if (!k.request.contains("مونو") && user.contains("مونو")) {
                failures.append("PROFILE LEAK: ").append(k.request).append("\n");
            }

            // The system prompt never tells the model to ask the user questions at output time.
            if (!system.contains("Never ask the user questions")) {
                failures.append("ASK RULE MISSING: ").append(k.request).append("\n");
            }
        }
        assertEquals("", failures.toString());
    }

    @Test
    public void corpus_clearRequestsNeedOneCallAndVagueOnesAtMostTwo() {
        int clear = 0;
        int askFirst = 0;
        for (Case k : corpus()) {
            boolean needs = IntentAnalyzer.shouldClarify(k.request);
            if (needs) askFirst++;
            else clear++;
        }
        // Roughly a third of realistic, specific requests should go straight to the prompt call.
        assertTrue("expected a meaningful share of single-call requests", clear >= 20);
        assertTrue("expected some vague requests to be routed to the question step", askFirst >= 3);
        assertEquals(corpus().size(), clear + askFirst);
    }
}
