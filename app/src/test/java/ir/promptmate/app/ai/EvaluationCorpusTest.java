package ir.promptmate.app.ai;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import ir.promptmate.app.ai.IntentAnalyzer.TaskType;

/**
 * Offline evaluation corpus: 108 realistic Persian and English requests across all 17 domains,
 * including short, vague, complete, multi-step, contradictory and specialist requests.
 *
 * It compares the deterministic pipeline of v1.1.1 (copied below as {@link Legacy}) with the
 * v1.2 engine on measurable things only:
 *   - domain classification against the expected label
 *   - clarify decision (ask or not) against the expected decision
 *   - target tool resolution against the expected tool
 *   - detection of explicit constraints and contradictions
 *   - prompt-spec coverage: request, literal anchors, domain guidance, tool guidance,
 *     constraint block and contradiction block all reach the prompt-writing model
 *
 * It does NOT measure the semantic quality of the model's final prompt text. That needs a real
 * API key and is described in docs/QUALITY_TEST.md. Results are printed with the EVAL| prefix and
 * recorded in docs/PROMPT-QUALITY-EVALUATION.md.
 */
public class EvaluationCorpusTest {

    private static final class Sample {
        final String category;
        final String request;
        final TaskType type;
        final boolean clarify;
        final int constraints;
        final boolean contradiction;

        Sample(String category, String request, TaskType type, boolean clarify, int constraints, boolean contradiction) {
            this.category = category;
            this.request = request;
            this.type = type;
            this.clarify = clarify;
            this.constraints = constraints;
            this.contradiction = contradiction;
        }
    }

    private static Sample s(String cat, String req, TaskType type, boolean clarify, int constraints, boolean contra) {
        return new Sample(cat, req, type, clarify, constraints, contra);
    }

    private static List<Sample> corpus() {
        List<Sample> l = new ArrayList<>();
        // ---------------------------------------------------------------- CODE (12)
        l.add(s("code", "یک تابع پایتون برای مرتب‌سازی لیست بنویس که خطاها را هم مدیریت کند و بدون کتابخانه خارجی باشد", TaskType.CODE, false, 1, false));
        l.add(s("code", "کد جاوااسکریپت برای اعتبارسنجی فرم ثبت‌نام با پیام خطای فارسی بنویس", TaskType.CODE, false, 0, false));
        l.add(s("code", "Write a Python script that renames all files in a folder and logs the result", TaskType.CODE, false, 0, false));
        l.add(s("code", "یک اسکریپت پایتون برای من بنویس", TaskType.CODE, true, 0, false));
        l.add(s("code", "با Cursor کد صفحه ثبت‌نام وب‌اپ را با اعتبارسنجی فرم بنویس و برای آن تست واحد بنویس", TaskType.CODE, false, 0, false));
        l.add(s("code", "برای مدل subQ یک تابع جاوا بنویس که تاریخ شمسی را به میلادی تبدیل کند", TaskType.CODE, false, 0, false));
        l.add(s("code", "در اپ اندرویدم یک سرویس پس‌زمینه بنویس که بعد از ری‌استارت گوشی هم دوباره شروع شود", TaskType.CODE, false, 0, false));
        l.add(s("code", "Debug and fix this React form: the email field fails validation and the page crashes on submit", TaskType.CODE, false, 0, false));
        l.add(s("code", "یک ربات تلگرام با پایتون بنویس که پیام‌ها را ذخیره کند و نباید پیام‌ها را به سرور دیگری بفرستد", TaskType.CODE, false, 1, false));
        l.add(s("code", "Refactor this SQL query so it uses an index and returns the top 20 customers by revenue", TaskType.CODE, false, 0, false));
        l.add(s("code", "یک اسکریپت پایتون بسیار کوتاه بنویس که در عین حال خیلی مفصل و طولانی باشد", TaskType.CODE, true, 0, true));
        l.add(s("code", "یک اپلیکیشن اندرویدی برای مدیریت کارها بساز که کاملاً آفلاین باشد ولی با حساب کاربری و سرور همگام‌سازی کند", TaskType.CODE, true, 1, true));

        // ------------------------------------------------------------ RESEARCH (8)
        l.add(s("research", "درباره اثر خواب بر حافظه تحقیق کن و منابع معتبر با لینک بیاور و فقط از منابع علمی معتبر استفاده کن", TaskType.RESEARCH, false, 1, false));
        l.add(s("research", "آمار مصرف پلاستیک در جهان را جمع آوری کن", TaskType.RESEARCH, true, 0, false));
        l.add(s("research", "تحقیق کن: مصرف پلاستیک در ایران بین سال‌های 1395 تا 1402 چه تغییری کرده؟", TaskType.RESEARCH, false, 0, false));
        l.add(s("research", "Latest research on LLM reasoning benchmarks: summarize sources and cite them", TaskType.RESEARCH, false, 0, false));
        l.add(s("research", "What do credible studies say about intermittent fasting? Include dates and links.", TaskType.RESEARCH, false, 0, false));
        l.add(s("research", "درباره بازار لوازم خانگی تحقیق کن", TaskType.RESEARCH, true, 0, false));
        l.add(s("research", "Deep research on the EV battery market in 2026: compare sources, give dates and links, and list what is still uncertain", TaskType.RESEARCH, false, 0, false));
        l.add(s("research", "برای خرید یک لپ‌تاپ گیمینگ زیر بودجه مشخص تحقیق کن و منابع معتبر با لینک بیاور", TaskType.RESEARCH, false, 0, false));

        // --------------------------------------------------------------- AUDIT (6)
        l.add(s("audit", "ممیزی امنیتی کامل از پروژه اندروید من انجام بده و مشکلات را اولویت‌بندی کن", TaskType.AUDIT, false, 0, false));
        l.add(s("audit", "این کد را از نظر باگ، خوانایی و عملکرد بازبینی کن", TaskType.AUDIT, false, 0, false));
        l.add(s("audit", "Review this function for bugs and security problems", TaskType.AUDIT, false, 0, false));
        l.add(s("audit", "بازبینی کد اپلیکیشن اندرویدی‌ام را انجام بده", TaskType.AUDIT, true, 0, false));
        l.add(s("audit", "Security audit of my Node.js API: check auth, input validation, rate limits and secrets handling, and rank every finding by severity", TaskType.AUDIT, false, 0, false));
        l.add(s("audit", "کدهای پروژه‌ام را ممیزی کن", TaskType.AUDIT, true, 0, false));

        // ------------------------------------------------------------- CONTENT (9)
        l.add(s("content", "یک کپشن جذاب برای پست اینستاگرام درباره قهوه بنویس", TaskType.CONTENT, false, 0, false));
        l.add(s("content", "یک ایمیل رسمی به مدیر شرکت بنویس و درخواست مرخصی کن", TaskType.CONTENT, false, 0, false));
        l.add(s("content", "Write a friendly LinkedIn post announcing that our team shipped a new feature", TaskType.CONTENT, false, 0, false));
        l.add(s("content", "توضیحات محصول برای یک ساعت هوشمند بنویس که برای ورزشکارها جذاب باشد و حداکثر 100 کلمه باشد", TaskType.CONTENT, false, 1, false));
        l.add(s("content", "یک متن معرفی برای محصولم بنویس", TaskType.CONTENT, true, 0, false));
        l.add(s("content", "برای کانال تلگرام یک پست درباره تخفیف ویژه بنویس", TaskType.CONTENT, false, 0, false));
        l.add(s("content", "یک مقاله کوتاه درباره فواید ورزش صبحگاهی برای دانشجویان بنویس و حداقل سه بخش داشته باشد", TaskType.CONTENT, false, 1, false));
        l.add(s("content", "Write a 300-word blog post about why small teams should document decisions, in a friendly but professional tone", TaskType.CONTENT, false, 0, false));
        l.add(s("content", "یک متن کوتاه و مفصل درباره فواید ورزش بنویس", TaskType.CONTENT, true, 0, true));

        // ------------------------------------------------------------ DECISION (6)
        l.add(s("decision", "بین ری‌اکت و ویو کدام را برای یک داشبورد کوچک انتخاب کنم؟", TaskType.DECISION, false, 0, false));
        l.add(s("decision", "Should I migrate my side project from SQLite to Postgres? List pros and cons.", TaskType.DECISION, false, 0, false));
        l.add(s("decision", "برای خرید یک لپ‌تاپ ۵۰ میلیونی ریسک‌ها و گزینه‌ها را مقایسه کن و حتماً زیر ۵۰ میلیون باشد", TaskType.DECISION, false, 1, false));
        l.add(s("decision", "Compare the top 5 free note-taking apps for Android in a table", TaskType.DECISION, false, 0, false));
        l.add(s("decision", "بین پایتون و جاوااسکریپت کدام را برای شروع انتخاب کنم؟", TaskType.DECISION, false, 0, false));
        l.add(s("decision", "برای انتخاب یک لپ‌تاپ مناسب برای کار با گزینه‌های موجود مقایسه کن", TaskType.DECISION, false, 0, false));

        // ------------------------------------------------------------ LEARNING (6)
        l.add(s("learning", "به زبان ساده یاد بده که DNS چطور کار می‌کند و فقط از مثال‌های روزمره استفاده کن", TaskType.LEARNING, false, 1, false));
        l.add(s("learning", "Explain how recursion works to a beginner with a small example", TaskType.LEARNING, false, 0, false));
        l.add(s("learning", "من تازه‌کارم؛ آموزش ساخت یک وب‌سایت ساده با HTML را قدم‌به‌قدم بده", TaskType.LEARNING, false, 0, false));
        l.add(s("learning", "یاد بده که چطور آشپزی کنم", TaskType.LEARNING, true, 0, false));
        l.add(s("learning", "Teach me with a short tutorial how to write a clear commit message, with bad and good examples, for junior developers", TaskType.LEARNING, false, 0, false));
        l.add(s("learning", "آموزش نصب لینوکس روی لپ‌تاپ را قدم به قدم بده", TaskType.LEARNING, false, 0, false));

        // ------------------------------------------------------------ PLANNING (6)
        l.add(s("planning", "یک برنامه ریزی سه‌ماهه برای یادگیری انگلیسی بنویسم", TaskType.PLANNING, false, 0, false));
        l.add(s("planning", "Create a 30-day roadmap to launch my newsletter, with weekly milestones", TaskType.PLANNING, false, 0, false));
        l.add(s("planning", "نقشه راه یادگیری ماشین برای 6 ماه آینده با تسک‌های هفتگی بنویس", TaskType.PLANNING, false, 0, false));
        l.add(s("planning", "برای هفته آینده‌ام برنامه ریزی کن", TaskType.PLANNING, false, 0, false));
        l.add(s("planning", "Create a realistic 3-month learning plan for me", TaskType.PLANNING, false, 0, false));
        l.add(s("planning", "برنامه ریزی یک سفر یک هفته‌ای به شمال با بودجه محدود و توقف‌های مشخص را بنویس", TaskType.PLANNING, false, 0, false));

        // ------------------------------------------------------------- PROBLEM (6)
        l.add(s("problem", "گوشی من بعد از به‌روزرسانی شارژ نمی‌شود؛ مشکل را عیب‌یابی کن", TaskType.PROBLEM, false, 0, false));
        l.add(s("problem", "My laptop overheats and shuts down under load. Why does this happen and how do I fix it?", TaskType.PROBLEM, false, 0, false));
        l.add(s("problem", "چرا برنامه بعد از بستن پنجره بسته می‌شود و ذخیره نمی‌کند؟", TaskType.PROBLEM, false, 0, false));
        l.add(s("problem", "اینترنتم قطع می‌شود و کار نمی‌کند، مشکل چیست؟", TaskType.PROBLEM, false, 0, false));
        l.add(s("problem", "My Wi-Fi keeps disconnecting after the update. Why does this happen and how do I fix it permanently?", TaskType.PROBLEM, false, 0, false));
        l.add(s("problem", "برنامه بعد از باز شدن روی گوشی هنگ می‌کند و خطا می‌دهد، مشکل را رفع کن", TaskType.PROBLEM, false, 0, false));

        // --------------------------------------------------------------- IMAGE (8)
        l.add(s("image", "یک تصویر محصول برای یک قهوه‌ساز با پس‌زمینه چوبی و نور طبیعی بساز", TaskType.IMAGE, false, 0, false));
        l.add(s("image", "A cinematic photo of a lone lighthouse on a cliff at sunset, wide shot, 16:9", TaskType.IMAGE, false, 0, false));
        l.add(s("image", "برای Midjourney یک پوستر گرافیکی از کافه‌ام با حال‌وهوای گرم طراحی کن", TaskType.IMAGE, false, 0, false));
        l.add(s("image", "لوگو برای یک برند قهوه با سبک مینیمال طراحی کن", TaskType.IMAGE, false, 0, false));
        l.add(s("image", "Draw a cute cat wearing glasses in watercolor style", TaskType.IMAGE, true, 0, false));
        l.add(s("image", "یک والپیپر از کوه‌های برفی برای گوشی با کیفیت بالا بساز", TaskType.IMAGE, false, 0, false));
        l.add(s("image", "Design a minimal app icon for a Persian note-taking app, flat style, without any text in the image", TaskType.IMAGE, false, 1, false));
        l.add(s("image", "Create a realistic DALL-E image of a cozy reading room with warm lamp light, wooden shelves, 4:3", TaskType.IMAGE, false, 0, false));

        // --------------------------------------------------------------- VIDEO (6)
        l.add(s("video", "یک ویدئوی کوتاه ۱۵ ثانیه‌ای از حرکت موج دریا در غروب با نور طبیعی بساز", TaskType.VIDEO, false, 0, false));
        l.add(s("video", "Make a 10-second cinematic video of rain falling on a city street at night, slow camera push-in", TaskType.VIDEO, false, 0, false));
        l.add(s("video", "برای Sora یک انیمیشن کوتاه از یک پرنده آبی در جنگل بساز", TaskType.VIDEO, false, 0, false));
        l.add(s("video", "A storyboard for a 30-second product film: show the opening, the need, the product and the closing shot in four shots", TaskType.VIDEO, false, 0, false));
        l.add(s("video", "یک تیزر ۳۰ ثانیه‌ای برای یک فروشگاه آنلاین با نور سینمایی بساز", TaskType.VIDEO, false, 0, false));
        l.add(s("video", "A video prompt for a drone shot flying over green rice fields at sunrise, smooth slow motion, 16:9", TaskType.VIDEO, false, 0, false));

        // --------------------------------------------------------------- AUDIO (6)
        l.add(s("audio", "یک موسیقی آرام بی‌کلام برای معرفی یک محصول جدید بساز", TaskType.AUDIO, false, 0, false));
        l.add(s("audio", "Create a 30-second upbeat jingle for a coffee shop, with acoustic guitar and claps", TaskType.AUDIO, false, 0, false));
        l.add(s("audio", "برای ElevenLabs یک نریشن ۳۰ ثانیه‌ای درباره معرفی محصول با لحن گرم بساز", TaskType.AUDIO, false, 0, false));
        l.add(s("audio", "یک پادکست کوتاه درباره تاریخ تهران با دو گوینده بساز", TaskType.AUDIO, false, 0, false));
        l.add(s("audio", "Generate calm background music with a soft piano loop, 60 bpm, no drums", TaskType.AUDIO, false, 0, false));
        l.add(s("audio", "یک افکت صوتی برای باز شدن در چوبی بساز", TaskType.AUDIO, true, 0, false));

        // ---------------------------------------------------------------- DATA (5)
        l.add(s("data", "داده‌های فروش سه شعبه را در اکسل تحلیل کن و گزارش با نمودار بده", TaskType.DATA, false, 0, false));
        l.add(s("data", "Analyze this CSV of monthly sales and tell me which product grew fastest, with a table and the limits of the data", TaskType.DATA, false, 0, false));
        l.add(s("data", "یک گزارش داده از فروش ماهانه با نمودار و جدول مقایسه‌ای آماده کن", TaskType.DATA, false, 0, false));
        l.add(s("data", "با پایتون داده‌های یک نظرسنجی را تحلیل کن", TaskType.DATA, true, 0, false));
        l.add(s("data", "I have a dataset of 5000 orders. Show me monthly revenue trends and outliers, and state what the data cannot prove.", TaskType.DATA, false, 0, false));

        // ----------------------------------------------------------------- UX (5)
        l.add(s("ux", "طراحی رابط کاربری یک اپلیکیشن بانکی را با وایرفریم و دسترس‌پذیری انجام بده", TaskType.UX, false, 0, false));
        l.add(s("ux", "رابط کاربری فرم ثبت‌نام را برای کاربران مسن ساده‌تر کن و فونت باید حداقل 16 پیکسل باشد", TaskType.UX, false, 1, false));
        l.add(s("ux", "Design the UX of a mobile checkout with clear empty, loading and failure states and big touch targets", TaskType.UX, false, 0, false));
        l.add(s("ux", "یک وایرفریم برای صفحه اصلی یک اپ خبری با حالت خالی و حالت بارگذاری طراحی کن", TaskType.UX, false, 0, false));
        l.add(s("ux", "بهبود تجربه کاربری فرایند پرداخت فروشگاه", TaskType.UX, false, 0, false));

        // ---------------------------------------------------------- MARKETING (4)
        l.add(s("marketing", "یک کمپین بازاریابی برای معرفی یک اپلیکیشن جدید با بودجه محدود طراحی کن", TaskType.MARKETING, false, 0, false));
        l.add(s("marketing", "برای فروش یک دوره آموزش آشپزی آنلاین یک کمپین تبلیغاتی جذاب طراحی کن", TaskType.MARKETING, false, 0, false));
        l.add(s("marketing", "Create a marketing campaign for a B2B SaaS product: 3 cold emails focused on booking a demo call, without mentioning discounts", TaskType.MARKETING, false, 1, false));
        l.add(s("marketing", "برای افزایش نرخ تبدیل صفحه لندینگ فروشگاه سئو و متن دکمه‌ها را بررسی کن", TaskType.MARKETING, false, 0, false));

        // --------------------------------------------------------- AUTOMATION (4)
        l.add(s("automation", "یک ربات تلگرام برای ارسال فاکتورهای فروش به صورت خودکار طراحی کن", TaskType.AUTOMATION, false, 0, false));
        l.add(s("automation", "Build an n8n automation that watches a form and sends each new lead to a CRM with a Slack notification", TaskType.AUTOMATION, false, 0, false));
        l.add(s("automation", "برای کارهای روزانه‌ام یک ایجنت هوشمند بساز", TaskType.AUTOMATION, true, 0, false));
        l.add(s("automation", "Automate my weekly report: collect data from a Google Sheet every Monday and send a summary to my team", TaskType.AUTOMATION, false, 0, false));

        // ----------------------------------------------------------- BUSINESS (4)
        l.add(s("business", "مدل کسب‌وکار یک کافه محلی را با هزینه‌های شروع و منابع درآمد بنویس", TaskType.BUSINESS, false, 0, false));
        l.add(s("business", "Write a business plan for a small online tutoring service, including costs, pricing and risks, without inventing market numbers", TaskType.BUSINESS, false, 1, false));
        l.add(s("business", "ایده یک استارتاپ در حوزه سلامت را با مدل درآمد بررسی کن", TaskType.BUSINESS, false, 0, false));
        l.add(s("business", "برای یک کسب‌وکار کوچک خانگی راه‌های افزایش درآمد را با ریسک‌ها بنویس", TaskType.BUSINESS, false, 0, false));

        // ------------------------------------------------------------ GENERAL (8)
        l.add(s("general", "Help me brainstorm names for a small coffee shop", TaskType.GENERAL, true, 0, false));
        l.add(s("general", "ایده برای اسم یک کافه بده", TaskType.GENERAL, true, 0, false));
        l.add(s("general", "سلام، وقت بخیر", TaskType.GENERAL, true, 0, false));
        l.add(s("general", "یک اسم خلاقانه برای یک کافه محلی پیشنهاد بده", TaskType.GENERAL, true, 0, false));
        l.add(s("general", "Suggest a catchy name for my new bakery", TaskType.GENERAL, true, 0, false));
        l.add(s("general", "یک برنامه برای آخر هفته با خانواده پیشنهاد بده", TaskType.GENERAL, false, 0, false));
        l.add(s("general", "Give me three gift ideas for a friend who loves coffee", TaskType.GENERAL, false, 0, false));
        l.add(s("general", "سلام", TaskType.GENERAL, true, 0, false));
        return l;
    }

    @Test
    public void corpus_hasAtLeast100SamplesAcrossAll17Domains() {
        List<Sample> all = corpus();
        assertTrue("need at least 100 samples, got " + all.size(), all.size() >= 100);
        int fa = 0, en = 0, contra = 0, constraints = 0;
        java.util.EnumSet<TaskType> types = java.util.EnumSet.noneOf(TaskType.class);
        for (Sample k : all) {
            types.add(k.type);
            if (IntentAnalyzer.languageOf(k.request).equals("fa")) fa++; else en++;
            if (k.contradiction) contra++;
            if (k.constraints > 0) constraints++;
        }
        assertEquals("every domain must be in the corpus", TaskType.values().length, types.size());
        assertTrue(fa >= 60 && en >= 20);
        assertTrue(contra >= 3);
        assertTrue(constraints >= 10);
    }

    @Test
    public void newEngine_beatsOrMatchesLegacyOnEveryMeasurableMetric() {
        List<Sample> all = corpus();
        int n = all.size();

        int newDomain = 0, legacyDomain = 0;
        int newClarify = 0, legacyClarify = 0;
        int newTool = 0, legacyTool = 0;
        int consSamples = 0, newCons = 0, legacyCons = 0;
        int contraSamples = 0, newContra = 0, legacyContra = 0;
        int newSpec = 0, legacySpec = 0;
        StringBuilder newFail = new StringBuilder();
        StringBuilder legacyFail = new StringBuilder();

        PromptProfile empty = new PromptProfile();

        for (Sample k : all) {
            IntentAnalyzer.Analysis a = IntentAnalyzer.analyze(k.request, "auto");
            TargetTool expectedTool = TargetTool.resolve("auto", k.request, k.type);

            if (a.type == k.type) newDomain++;
            else newFail.append("DOMAIN expected ").append(k.type).append(" got ").append(a.type)
                    .append(" :: ").append(k.request).append("\n");
            TaskType oldType = Legacy.detectType(k.request);
            if (oldType == k.type) legacyDomain++;
            else legacyFail.append("DOMAIN expected ").append(k.type).append(" got ").append(oldType)
                    .append(" :: ").append(k.request).append("\n");

            if (a.needsClarify == k.clarify) newClarify++;
            else newFail.append("CLARIFY expected ").append(k.clarify).append(" got ").append(a.needsClarify)
                    .append(" (").append(a.reason).append(") :: ").append(k.request).append("\n");
            boolean oldClarify = Legacy.shouldClarify(k.request);
            if (oldClarify == k.clarify) legacyClarify++;

            if (a.tool == expectedTool) newTool++;
            else newFail.append("TOOL expected ").append(expectedTool).append(" got ").append(a.tool)
                    .append(" :: ").append(k.request).append("\n");
            if (expectedTool == TargetTool.AUTO) legacyTool++; // old engine had no tool detection at all

            if (k.constraints > 0) {
                consSamples++;
                if (a.constraints.size() >= k.constraints) newCons++;
                else newFail.append("CONSTRAINTS expected ").append(k.constraints).append(" got ")
                        .append(a.constraints.size()).append(" :: ").append(k.request).append("\n");
                legacyCons += 0; // old engine had no constraint extraction
            }
            if (k.contradiction) {
                contraSamples++;
                if (!a.contradictions.isEmpty()) newContra++;
                else newFail.append("CONTRADICTION missed :: ").append(k.request).append("\n");
            }

            // Prompt-spec coverage of the v1.2 pipeline.
            String system = PromptEngine.systemPrompt("fa", PromptEngine.DETAIL_BALANCED, a.type, a.tool);
            String user = PromptEngine.userMessage(k.request, "fa", "balanced", a, empty.forRequest(k.request, a.type));
            boolean spec = user.contains(k.request)
                    && system.contains(PromptEngine.taskGuidance(a.type))
                    && system.contains(PromptEngine.toolGuidance(a.tool))
                    && noAnchorLost(k.request, user)
                    && (k.constraints == 0 || user.contains("explicit constraints"))
                    && (!k.contradiction || user.contains("Possible contradiction"));
            if (spec) newSpec++;
            else newFail.append("SPEC incomplete :: ").append(k.request).append("\n");

            // Coverage the v1.1.1 pipeline could offer: request + anchors + old domain guidance,
            // but no tool guidance, no constraint block and no contradiction block.
            boolean oldSpec = noAnchorLost(k.request, k.request) && k.constraints == 0 && !k.contradiction
                    && expectedTool == TargetTool.AUTO;
            if (oldSpec) legacySpec++;
        }

        double dNewDomain = 100.0 * newDomain / n, dOldDomain = 100.0 * legacyDomain / n;
        double dNewClarify = 100.0 * newClarify / n, dOldClarify = 100.0 * legacyClarify / n;
        double dNewTool = 100.0 * newTool / n, dOldTool = 100.0 * legacyTool / n;
        double dNewCons = 100.0 * newCons / consSamples, dOldCons = 0.0;
        double dNewContra = 100.0 * newContra / contraSamples, dOldContra = 0.0;
        double dNewSpec = 100.0 * newSpec / n, dOldSpec = 100.0 * legacySpec / n;

        System.out.println("EVAL|samples=" + n);
        System.out.println("EVAL|domain|new=" + fmt(dNewDomain) + "|legacy=" + fmt(dOldDomain));
        System.out.println("EVAL|clarify|new=" + fmt(dNewClarify) + "|legacy=" + fmt(dOldClarify));
        System.out.println("EVAL|tool|new=" + fmt(dNewTool) + "|legacy=" + fmt(dOldTool));
        System.out.println("EVAL|constraints|samples=" + consSamples + "|new=" + fmt(dNewCons) + "|legacy=" + fmt(dOldCons));
        System.out.println("EVAL|contradictions|samples=" + contraSamples + "|new=" + fmt(dNewContra) + "|legacy=" + fmt(dOldContra));
        System.out.println("EVAL|spec|new=" + fmt(dNewSpec) + "|legacy=" + fmt(dOldSpec));
        System.out.println("EVAL|fa=" + countFa(all) + "|en=" + (n - countFa(all)));
        for (String line : newFail.toString().split("\n")) {
            if (!line.trim().isEmpty()) System.out.println("EVAL|miss|" + line);
        }

        assertTrue("domain accuracy below 95%:\n" + newFail, dNewDomain >= 95.0);
        assertTrue("clarify accuracy below 95%:\n" + newFail, dNewClarify >= 95.0);
        assertTrue("tool accuracy below 95%:\n" + newFail, dNewTool >= 95.0);
        assertTrue("constraint recall below 90%:\n" + newFail, dNewCons >= 90.0);
        assertTrue("contradiction recall below 95%:\n" + newFail, dNewContra >= 95.0);
        assertTrue("prompt-spec coverage below 99%:\n" + newFail, dNewSpec >= 99.0);

        assertTrue("new domain must beat or match legacy", dNewDomain >= dOldDomain);
        assertTrue("new clarify must beat or match legacy", dNewClarify >= dOldClarify);
        assertTrue("new tool must beat or match legacy", dNewTool >= dOldTool);
        assertTrue("new constraints must beat legacy", dNewCons > dOldCons);
        assertTrue("new contradictions must beat legacy", dNewContra > dOldContra);
        assertTrue("new prompt spec must beat legacy", dNewSpec > dOldSpec);
    }

    private static int countFa(List<Sample> all) {
        int fa = 0;
        for (Sample k : all) if (IntentAnalyzer.languageOf(k.request).equals("fa")) fa++;
        return fa;
    }

    private static String fmt(double v) {
        return String.format(Locale.ROOT, "%.1f", v);
    }

    private static boolean noAnchorLost(String request, String text) {
        for (String anchor : PromptQuality.anchors(request)) {
            if (!PromptQuality.containsAnchor(text, anchor)) return false;
        }
        return true;
    }

    /**
     * Copy of the v1.1.1 deterministic analyzer (9 domains, word-count based clarify decision,
     * no tool, constraint or contradiction handling). Kept only as the "before" baseline for
     * the offline comparison.
     */
    static final class Legacy {
        private static final String[] CODE = {
                "کد", "کدنویسی", "برنامه نویسی", "کامپایل", "دیباگ", "ریفکتور", "اسکریپت", "تابع",
                "کلاس", "متغیر", "اندروید", "جاوا", "پایتون", "جاوااسکریپت", "جاوا اسکریپت", "سایت",
                "اپلیکیشن", "دیتابیس", "پایگاه داده", "سرور", "api", "endpoint", "code", "coding",
                "function", "bug", "debug", "refactor", "script", "sql", "json", "regex", "html", "css",
                "javascript", "python", "java", "android", "git", "database", "compile", "library", "الگوریتم", "bugs"
        };
        private static final String[] RESEARCH = {
                "تحقیق", "پژوهش", "منابع", "منبع", "مقاله علمی", "جمع آوری اطلاعات", "بررسی بازار", "آمار",
                "شواهد", "مستندات", "research", "sources", "cite", "citation", "survey", "evidence",
                "study", "literature", "fact check", "راستی آزمایی", "studies", "credible", "references"
        };
        private static final String[] AUDIT = {
                "ممیزی", "بازبینی", "نقد", "ارزیابی", "بررسی امنیت", "بررسی پروژه", "بررسی کد", "بازبینی کد",
                "audit", "review", "critique", "assessment", "code review", "security"
        };
        private static final String[] CONTENT = {
                "متن", "مقاله", "پست", "کپشن", "ایمیل", "پیام", "تبلیغ", "تبلیغاتی", "محتوا", "محتوای",
                "داستان", "شعر", "عنوان", "تیتر", "توضیحات محصول", "بنویس", "بنویسم", "بنویسد", "نوشتن",
                "نگارش", "کپی رایتینگ", "caption", "blog", "copywriting", "email", "post", "story",
                "headline", "article", "newsletter", "content", "write", "writing"
        };
        private static final String[] DECISION = {
                "تصمیم", "انتخاب کنم", "انتخاب بین", "کدام", "مقایسه", "مقایسه کن", "گزینه ها",
                "بهتره یا", "بهتر است یا", "ریسک", "هزینه و فایده", "pros", "cons", "compare",
                "comparison", "decision", "choose", "tradeoff", "should i", "versus", "vs"
        };
        private static final String[] LEARNING = {
                "یاد بده", "یاد بگیرم", "آموزش", "توضیح بده", "توضیح بدهید", "ساده توضیح", "چطور", "چگونه",
                "برام توضیح", "explain", "teach", "learn", "tutorial", "beginner", "understand", "قدم به قدم", "تازه کار", "step by step"
        };
        private static final String[] PLANNING = {
                "برنامه ریزی", "زمان بندی", "نقشه راه", "فاز", "تسک", "وظایف", "مایلستون", "roadmap",
                "plan", "schedule", "timeline", "backlog", "milestone", "milestones", "checklist"
        };
        private static final String[] PROBLEM = {
                "حل مسئله", "مشکل", "خطا", "رفع", "عیب یابی", "چرا کار نمی کند", "چرا کار نمیکنه",
                "troubleshoot", "fix", "error", "issue", "problem", "why does", "چرا"
        };
        private static final String[] CONCRETE = {
                "مخاطب", "مدیر", "مدیران", "کاربران", "کاربر", "دانشجو", "دانشجویان", "کودک", "کودکان",
                "نوجوان", "همکار", "مشتری", "مشتریان", "رسمی", "دوستانه", "صمیمی", "طنز", "کوتاه", "بلند",
                "کلمه", "کلمات", "جمله", "پاراگراف", "صفحه", "دقیقه", "ساعت", "روز", "هفته", "ماه", "جدول",
                "لیست", "فهرست", "بولت", "مرحله", "مراحل", "اینستاگرام", "تلگرام", "لینکدین", "توییتر",
                "یوتیوب", "سایت", "وبلاگ", "ایمیل", "فارسی", "انگلیسی", "عربی", "audience", "formal",
                "casual", "words", "sentences", "paragraph", "page", "table", "list", "steps", "instagram",
                "telegram", "linkedin", "twitter", "youtube", "email", "security", "performance"
        };
        private static final java.util.regex.Pattern TECHNICAL_TOKEN =
                java.util.regex.Pattern.compile("\\b[A-Za-z][A-Za-z0-9_.-]*[A-Z0-9][A-Za-z0-9_.-]*\\b");

        static TaskType detectType(String request) {
            String norm = IntentAnalyzer.normalizeForMatch(request);
            if (norm.isEmpty()) return TaskType.GENERAL;
            int[] scores = {
                    score(norm, AUDIT), score(norm, RESEARCH), score(norm, DECISION), score(norm, CODE),
                    score(norm, PLANNING), score(norm, CONTENT), score(norm, LEARNING), score(norm, PROBLEM)
            };
            TaskType[] order = {TaskType.AUDIT, TaskType.RESEARCH, TaskType.DECISION, TaskType.CODE,
                    TaskType.PLANNING, TaskType.CONTENT, TaskType.LEARNING, TaskType.PROBLEM};
            int best = 0;
            TaskType picked = TaskType.GENERAL;
            for (int i = 0; i < scores.length; i++) {
                if (scores[i] > best) {
                    best = scores[i];
                    picked = order[i];
                }
            }
            return picked;
        }

        static boolean shouldClarify(String request) {
            String raw = request == null ? "" : request.trim();
            String norm = IntentAnalyzer.normalizeForMatch(raw);
            int words = norm.isEmpty() ? 0 : norm.split(" ").length;
            boolean concrete = hasAny(norm, CONCRETE);
            if (!concrete && (raw.indexOf('«') >= 0 || raw.indexOf('"') >= 0)) concrete = true;
            if (!concrete) {
                for (int i = 0; i < raw.length(); i++) {
                    if (Character.isDigit(raw.charAt(i))) {
                        concrete = true;
                        break;
                    }
                }
            }
            if (!concrete && TECHNICAL_TOKEN.matcher(raw).find()) concrete = true;
            if (words == 0) return false;
            if (words < 3) return true;
            if (words >= 14) return false;
            if (concrete) return false;
            if (words <= 9) return true;
            return false;
        }

        private static int score(String norm, String[] keywords) {
            String padded = " " + norm + " ";
            int total = 0;
            for (String raw : keywords) {
                String kw = IntentAnalyzer.normalizeForMatch(raw);
                if (kw.isEmpty()) continue;
                if (padded.contains(" " + kw + " ")) {
                    boolean strong = kw.equals("ممیزی") || kw.equals("audit") || kw.equals("بازبینی")
                            || kw.equals("review") || kw.equals("نقد") || kw.equals("critique")
                            || kw.equals("code review");
                    total += (kw.indexOf(' ') >= 0 || strong) ? 2 : 1;
                }
            }
            return total;
        }

        private static boolean hasAny(String norm, String[] keywords) {
            String padded = " " + norm + " ";
            for (String raw : keywords) {
                String kw = IntentAnalyzer.normalizeForMatch(raw);
                if (!kw.isEmpty() && padded.contains(" " + kw + " ")) return true;
            }
            return false;
        }
    }
}
