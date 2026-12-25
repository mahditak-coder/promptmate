package ir.promptmate.app.ai;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;

/**
 * Lightweight, deterministic reading of the user's request. Pure Java, JVM-testable.
 *
 * It prepares what the prompt engine needs before calling a model:
 *   1. Pick the task domain (17 types), so the instructions for the target AI match the work.
 *   2. Detect the target tool (or keep it tool-agnostic).
 *   3. Decide whether the request is probably too vague or contradictory and needs short questions.
 *      Clear requests skip the clarification call completely (one API call instead of two).
 *   4. Extract explicit constraints (kept word for word), likely missing details (gap hints for
 *      the question step and the prompt call) and possible contradictions.
 *
 * This is a deterministic reading of words and patterns, not real semantic understanding.
 * It is deliberately conservative: a clear request must never be forced through extra steps,
 * and a vague one can still be answered directly by the user with "بدون پاسخ".
 */
public final class IntentAnalyzer {
    public enum TaskType {
        CODE, RESEARCH, AUDIT, CONTENT, DECISION, LEARNING, PLANNING, PROBLEM, GENERAL,
        IMAGE, VIDEO, AUDIO, DATA, UX, MARKETING, AUTOMATION, BUSINESS
    }

    public static final class Analysis {
        public final TaskType type;
        public final TargetTool tool;
        public final int words;
        public final boolean concrete;
        public final boolean needsClarify;
        public final String reason;
        /** Verbatim clauses from the request that state a hard limit (must / never / without / max ...). */
        public final List<String> constraints;
        /** Keys of details that look missing and matter for this kind of task. */
        public final List<String> missing;
        /** Human-readable notes about requirements that conflict with each other. */
        public final List<String> contradictions;
        /** "fa" when the request is written in Persian script, otherwise "en". */
        public final String language;

        Analysis(TaskType type, TargetTool tool, int words, boolean concrete, boolean needsClarify,
                 String reason, List<String> constraints, List<String> missing,
                 List<String> contradictions, String language) {
            this.type = type;
            this.tool = tool == null ? TargetTool.AUTO : tool;
            this.words = words;
            this.concrete = concrete;
            this.needsClarify = needsClarify;
            this.reason = reason;
            this.constraints = Collections.unmodifiableList(constraints);
            this.missing = Collections.unmodifiableList(missing);
            this.contradictions = Collections.unmodifiableList(contradictions);
            this.language = language;
        }
    }

    private static final int MIN_WORDS_FOR_QUESTIONS = 3;
    private static final int CLEAR_WORD_COUNT = 14;
    private static final int VAGUE_WORD_LIMIT = 9;
    public static final int MAX_CONSTRAINTS = 8;
    public static final int MAX_MISSING = 4;

    private static final String[] CODE = {
            "کد", "کدنویسی", "برنامه نویسی", "کامپایل", "دیباگ", "ریفکتور", "اسکریپت", "تابع",
            "کلاس", "متغیر", "اندروید", "جاوا", "پایتون", "جاوااسکریپت", "جاوا اسکریپت", "سایت",
            "کدها", "کدهای", "اپ", "سرویس",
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
            "داستان", "شعر", "عنوان", "تیتر", "توضیحات محصول", "بنویس", "نوشتن",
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
    private static final String[] IMAGE = {
            "تصویر", "عکس", "نقاشی", "پوستر", "لوگو", "طرح گرافیکی", "تصویرسازی", "والپیپر",
            "بک گراند", "کاور", "تصویر محصول", "image", "photo", "poster", "logo", "illustration",
            "wallpaper", "cover art", "thumbnail", "midjourney", "dall e", "dalle", "stable diffusion",
            "ideogram", "flux", "گرافیک", "draw", "drawing", "painting", "sketch", "icon", "آیکون"
    };
    private static final String[] VIDEO = {
            "ویدئو", "ویدیو", "انیمیشن", "کلیپ", "تیزر", "فیلم کوتاه", "استوری بورد", "video",
            "animation", "animate", "reel", "shorts", "storyboard", "sora", "veo", "runway", "kling", "pika"
    };
    private static final String[] AUDIO = {
            "صدا", "صوتی", "موسیقی", "آهنگ", "پادکست", "گویندگی", "دوبله", "نریشن", "audio", "music",
            "song", "podcast", "voiceover", "voice over", "narration", "sfx", "sound effect", "jingle",
            "suno", "elevenlabs"
    };
    private static final String[] DATA = {
            "تحلیل داده", "داده ها", "داده های", "دیتاست", "اکسل", "صفحه گسترده", "گزارش داده",
            "تحلیل فروش", "رگرسیون", "همبستگی", "data analysis", "analyze data", "dataset", "excel",
            "spreadsheet", "csv", "pandas", "tableau", "power bi", "regression", "statistics"
    };
    private static final String[] UX = {
            "رابط کاربری", "تجربه کاربری", "وایرفریم", "پروتوتایپ", "کاربردپذیری", "طراحی اپ",
            "دسترس پذیری", "ui", "ux", "user interface", "user experience", "wireframe", "prototype",
            "usability", "accessibility", "figma"
    };
    private static final String[] MARKETING = {
            "بازاریابی", "کمپین", "فروش", "قیف فروش", "سئو", "تبلیغات", "لندینگ", "برندینگ",
            "marketing", "campaign", "seo", "sales", "funnel", "landing page", "ads", "ad copy",
            "email marketing", "branding", "call to action"
    };
    private static final String[] AUTOMATION = {
            "اتوماسیون", "خودکارسازی", "عامل هوشمند", "ایجنت", "ربات", "بات", "اتوماتیک کن",
            "workflow", "automation", "automate", "agent", "chatbot", "n8n", "zapier", "make com", "webhook", "rpa"
    };
    private static final String[] BUSINESS = {
            "کسب و کار", "کسب وکار", "کسب کار", "مدل کسب", "طرح کسب", "استارتاپ", "طرح تجاری", "مدل درآمد",
            "قیمت گذاری", "بیزنس", "business plan", "business model", "startup", "swot", "pricing",
            "revenue model", "value proposition"
    };

    private static java.util.Set<String> genericCues() {
        java.util.Set<String> domain = domainWords();
        java.util.HashSet<String> out = new java.util.HashSet<>();
        for (String raw : CHANNEL_WORDS) {
            String kw = normalizeForMatch(raw);
            if (!kw.isEmpty() && domain.contains(kw)) out.add(kw);
        }
        return out;
    }

    private static java.util.Set<String> domainWords() {
        java.util.HashSet<String> set = new java.util.HashSet<>();
        String[][] groups = {CODE, RESEARCH, AUDIT, CONTENT, DECISION, LEARNING, PLANNING, PROBLEM,
                IMAGE, VIDEO, AUDIO, DATA, UX, MARKETING, AUTOMATION, BUSINESS};
        for (String[] group : groups) {
            for (String w : group) {
                String kw = normalizeForMatch(w);
                if (!kw.isEmpty()) set.add(kw);
            }
        }
        return set;
    }

    /** Details that make a short request specific enough to answer without questions. */
    private static final String[] CONCRETE = {
            "مخاطب", "مدیر", "مدیران", "کاربران", "کاربر", "دانشجو", "دانشجویان", "کودک", "کودکان",
            "نوجوان", "همکار", "مشتری", "مشتریان", "رسمی", "دوستانه", "صمیمی", "طنز", "کوتاه", "بلند",
            "کلمه", "کلمات", "جمله", "پاراگراف", "صفحه", "دقیقه", "ساعت", "روز", "هفته", "ماه", "جدول",
            "لیست", "فهرست", "بولت", "مرحله", "مراحل", "اینستاگرام", "تلگرام", "لینکدین", "توییتر",
            "یوتیوب", "سایت", "وبلاگ", "ایمیل", "فارسی", "انگلیسی", "عربی", "audience", "formal",
            "casual", "words", "sentences", "paragraph", "page", "table", "list", "steps", "instagram",
            "telegram", "linkedin", "twitter", "youtube", "email", "security", "performance"
    };

    private static final String[] AUDIENCE_WORDS = {
            "مخاطب", "مدیر", "مدیران", "کاربر", "کاربران", "دانشجو", "دانشجویان", "کودک", "کودکان",
            "نوجوان", "نوجوانان", "همکار", "همکاران", "مشتری", "مشتریان", "ورزشکار", "ورزشکاران",
            "مبتدی", "تازه کار", "حرفه ای", "تیم", "مردم", "جوانان", "والدین", "معلم", "دانش آموز",
            "audience", "beginners", "beginner", "students", "kids", "children", "managers", "customers",
            "users", "team", "professionals", "parents", "teachers"
    };
    private static final String[] TONE_WORDS = {
            "رسمی", "دوستانه", "صمیمی", "طنز", "جدی", "حرفه ای", "ساده", "محاوره ای", "انگیزشی",
            "محترمانه", "خشک", "گرم", "official", "formal", "friendly", "casual", "funny", "serious",
            "professional", "simple", "persuasive", "polite", "warm", "tone"
    };
    private static final String[] CHANNEL_WORDS = {
            "اینستاگرام", "تلگرام", "لینکدین", "توییتر", "ایکس", "یوتیوب", "وبلاگ", "سایت", "ایمیل",
            "پیامک", "واتساپ", "ریلز", "استوری", "instagram", "telegram", "linkedin", "twitter", "youtube",
            "blog", "website", "email", "newsletter", "sms", "whatsapp", "tiktok", "reels", "channel"
    };
    private static final String[] FORMAT_WORDS = {
            "جدول", "لیست", "فهرست", "بولت", "پاراگراف", "کلمه", "کلمات", "جمله", "صفحه", "فرمت",
            "json", "markdown", "html", "csv", "گزارش", "checklist", "چک لیست", "مراحل", "قدم به قدم",
            "table", "list", "bullet", "paragraph", "words", "sentences", "format", "report", "steps",
            "step by step", "roadmap", "نقشه راه", "سناریو", "script", "قالب", "ساختار", "نسبت تصویر",
            "aspect ratio", "16 9", "9 16", "1 1"
    };
    private static final String[] PURPOSE_WORDS = {
            "معرفی", "فروش", "اطلاع", "دعوت", "آموزش", "جذب", "افزایش", "ترویج", "تشکر", "درخواست",
            "توضیح", "announce", "promote", "sell", "invite", "teach", "explain", "launch", "convert",
            "persuade", "goal", "هدف"
    };
    private static final String[] SCOPE_WORDS = {
            "همه", "کامل", "ساده", "کوچک", "بزرگ", "حداقل", "حداکثر", "پروژه", "فایل", "پوشه", "ماژول",
            "قابلیت", "ویژگی", "نسخه", "برای", "simple", "small", "large", "complete", "full", "project",
            "file", "folder", "module", "feature", "version", "scope", "minimum", "maximum"
    };

    private static final String[] SHORT_CUES = {
            "کوتاه", "مختصر", "خلاصه", "کم کلمه", "short", "brief", "concise", "one paragraph"
    };
    private static final String[] LONG_CUES = {
            "مفصل", "طولانی", "مفصل و کامل", "long", "lengthy", "very detailed", "in depth"
    };
    private static final String[] OFFLINE_CUES = {
            "آفلاین", "بدون اینترنت", "offline", "no internet", "local only", "فقط روی دستگاه"
    };
    private static final String[] ONLINE_CUES = {
            "آنلاین", "همگام سازی", "ابری", "حساب کاربری", "online", "cloud", "sync", "backend",
            "sign in", "log in", "login", "سرور انلاین", "سرور آنلاین", "cloud sync"
    };
    private static final String[] NO_CODE_CUES = {
            "بدون کدنویسی", "بدون کد", "no code", "no-code", "without coding"
    };
    private static final String[] CODE_CUES = {
            "تابع", "کد بنویس", "اسکریپت", "write code", "function", "script"
    };

    private static final String[] CONSTRAINT_CUES = {
            "باید", "نباید", "حتما", "حتماً", "فقط", "بدون", "حداکثر", "حداقل", "کمتر از", "بیش از",
            "زیر", "به جز", "ممنوع", "الزامی", "آفلاین", "رایگان", "must", "never", "don't", "do not",
            "only", "without", "at least", "at most", "max", "min", "no more than", "no less than",
            "exactly", "offline", "free"
    };

    private static final java.util.regex.Pattern TECHNICAL_TOKEN =
            java.util.regex.Pattern.compile("\\b[A-Za-z][A-Za-z0-9_.-]*[A-Z0-9][A-Za-z0-9_.-]*\\b");
    private static final java.util.regex.Pattern NUM_WORDS =
            java.util.regex.Pattern.compile("(?:(?:بیش از|حداقل|at least|more than|over)\\s+)?(\\d{3,})\\s*(?:کلمه|کلمات|words)");

    /** All domain keywords, normalized. Initialized after every keyword array is ready. */
    private static final java.util.Set<String> DOMAIN_WORDS = domainWords();

    /**
     * Cues that only name a task family or channel ("سایت", "ایمیل") are not extra detail:
     * "سایت سه بعدی رایگان" is still vague. Technical cues such as "function" or
     * "security" stay real detail.
     */
    private static final java.util.Set<String> GENERIC_CUES = genericCues();

    private IntentAnalyzer() {
    }

    // ------------------------------------------------------------- public API

    /** Same as analyze(request, "auto"): no explicit target tool chosen by the user. */
    public static Analysis analyze(String request) {
        return analyze(request, TargetTool.AUTO.id);
    }

    /** Full analysis with an optional explicit target tool id from the app settings. */
    public static Analysis analyze(String request, String selectedToolId) {
        String raw = request == null ? "" : request.trim();
        String norm = normalizeForMatch(raw);
        int words = wordCount(norm);
        TaskType type = detectType(raw);
        TargetTool tool = TargetTool.resolve(selectedToolId, raw, type);
        boolean concrete = hasConcreteDetail(raw, norm);
        List<String> contradictions = contradictions(raw);
        List<String> constraints = constraints(raw);
        List<String> missing = missing(raw, norm, type, tool);
        String language = languageOf(raw);
        boolean needs;
        String reason;
        if (words == 0) {
            needs = false;
            reason = "empty";
        } else if (words < MIN_WORDS_FOR_QUESTIONS) {
            needs = true;
            reason = "too_short";
        } else if (!contradictions.isEmpty()) {
            needs = true;
            reason = "contradiction";
        } else if (words >= CLEAR_WORD_COUNT) {
            needs = false;
            reason = "enough_detail";
        } else if (concrete) {
            needs = false;
            reason = "has_details";
        } else if (words <= VAGUE_WORD_LIMIT) {
            needs = true;
            reason = "vague";
        } else {
            needs = false;
            reason = "medium";
        }
        return new Analysis(type, tool, words, concrete, needs, reason,
                constraints, missing, contradictions, language);
    }

    public static TaskType detectType(String request) {
        String norm = normalizeForMatch(request);
        if (norm.isEmpty()) return TaskType.GENERAL;
        int code = score(norm, CODE);
        int research = score(norm, RESEARCH);
        int audit = score(norm, AUDIT);
        int content = score(norm, CONTENT);
        int decision = score(norm, DECISION);
        int learning = score(norm, LEARNING);
        int planning = score(norm, PLANNING);
        int problem = score(norm, PROBLEM);
        int image = score(norm, IMAGE);
        int video = score(norm, VIDEO);
        int audio = score(norm, AUDIO);
        int data = score(norm, DATA);
        int ux = score(norm, UX);
        int marketing = score(norm, MARKETING);
        int automation = score(norm, AUTOMATION);
        int business = score(norm, BUSINESS);

        // Highest score wins; ties follow a fixed priority, so "audit of code" stays an audit,
        // "code with an error message" stays code, and older categories win a tie against the
        // newer, more specific ones.
        int best = 0;
        TaskType picked = TaskType.GENERAL;
        int[] scores = {audit, research, decision, ux, code, planning, content, learning, problem,
                data, automation, marketing, business, image, video, audio};
        TaskType[] order = {TaskType.AUDIT, TaskType.RESEARCH, TaskType.DECISION, TaskType.UX,
                TaskType.CODE, TaskType.PLANNING, TaskType.CONTENT, TaskType.LEARNING, TaskType.PROBLEM,
                TaskType.DATA, TaskType.AUTOMATION, TaskType.MARKETING,
                TaskType.BUSINESS, TaskType.IMAGE, TaskType.VIDEO, TaskType.AUDIO};
        for (int i = 0; i < scores.length; i++) {
            if (scores[i] > best) {
                best = scores[i];
                picked = order[i];
            }
        }
        return picked;
    }

    public static boolean shouldClarify(String request) {
        return analyze(request).needsClarify;
    }

    /** Short Persian label, used for UI notes and documentation. */
    public static String label(TaskType type) {
        switch (type) {
            case CODE: return "برنامه‌نویسی";
            case RESEARCH: return "تحقیق";
            case AUDIT: return "ممیزی";
            case CONTENT: return "تولید محتوا";
            case DECISION: return "تحلیل و تصمیم";
            case LEARNING: return "آموزش";
            case PLANNING: return "برنامه‌ریزی";
            case PROBLEM: return "حل مسئله";
            case IMAGE: return "تولید تصویر";
            case VIDEO: return "تولید ویدئو";
            case AUDIO: return "تولید صدا";
            case DATA: return "تحلیل داده";
            case UX: return "طراحی رابط کاربری";
            case MARKETING: return "بازاریابی";
            case AUTOMATION: return "اتوماسیون";
            case BUSINESS: return "کسب‌وکار";
            default: return "عمومی";
        }
    }

    /** Persian label for a gap key, used in the prompt hints. */
    public static String gapLabel(String key) {
        if ("target_tool".equals(key)) return "ابزار مقصد";
        if ("audience".equals(key)) return "مخاطب";
        if ("channel".equals(key)) return "کانال یا بستر انتشار";
        if ("format".equals(key)) return "قالب و طول خروجی";
        if ("tone".equals(key)) return "لحن";
        if ("purpose".equals(key)) return "هدف دقیق";
        if ("scope".equals(key)) return "محدوده کار";
        if ("data_source".equals(key)) return "منبع داده";
        return key;
    }

    // ------------------------------------------------------- analysis helpers

    /** "fa" when the request uses Persian script, otherwise "en". */
    public static String languageOf(String text) {
        if (text == null) return "fa";
        int persian = 0;
        int latin = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c >= '\u0600' && c <= '\u06FF') persian++;
            else if ((c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z')) latin++;
        }
        return persian > 0 && persian >= latin ? "fa" : (latin > 0 ? "en" : "fa");
    }

    /**
     * Clauses of the request that state a hard limit. Returned word for word, so the
     * prompt-writer model can keep them without guessing.
     */
    public static List<String> constraints(String request) {
        List<String> out = new ArrayList<>();
        if (request == null) return out;
        String[] parts = request.split("[.،؛;!؟?\\n]+");
        LinkedHashSet<String> seen = new LinkedHashSet<>();
        for (String part : parts) {
            String clause = part.trim();
            if (clause.length() < 3 || clause.length() > 140) continue;
            String norm = normalizeForMatch(clause);
            if (!hasAny(norm, CONSTRAINT_CUES)) continue;
            if (seen.add(norm) && out.size() < MAX_CONSTRAINTS) out.add(clause);
        }
        return out;
    }

    /** Requirement conflicts that the engine can see without a model. */
    public static List<String> contradictions(String request) {
        List<String> out = new ArrayList<>();
        String norm = normalizeForMatch(request);
        if (norm.isEmpty()) return out;
        // Words like "فیلم کوتاه" or "داستان کوتاه" describe the product, not the length.
        String lengthText = norm.replace("فیلم کوتاه", " ").replace("داستان کوتاه", " ")
                .replace("کلیپ کوتاه", " ").replace("ویدیو کوتاه", " ").replace("ویدیوی کوتاه", " ")
                .replace("انیمیشن کوتاه", " ").replace("پست کوتاه", " ");
        if (hasAny(lengthText, SHORT_CUES) && hasLong(lengthText)) {
            out.add("هم خروجی کوتاه و هم خروجی مفصل/طولانی خواسته شده است.");
        }
        if (hasAny(norm, OFFLINE_CUES) && hasAny(norm, ONLINE_CUES)) {
            out.add("هم کار آفلاین (بدون اینترنت) و هم آنلاین/همگام‌سازی با سرور خواسته شده است.");
        }
        if (hasAny(norm, NO_CODE_CUES) && hasAny(norm, CODE_CUES)) {
            out.add("هم «بدون کدنویسی» و هم نوشتن کد یا تابع خواسته شده است.");
        }
        return out;
    }

    /** Keys of details that look missing for this domain. Hints only; never a hard block. */
    public static List<String> missing(String request, String norm, TaskType type, TargetTool tool) {
        List<String> out = new ArrayList<>();
        if (norm.isEmpty()) return out;
        if (type == null) type = TaskType.GENERAL;
        if (tool == null) tool = TargetTool.AUTO;

        boolean toolMatters = type == TaskType.CODE || type == TaskType.IMAGE || type == TaskType.VIDEO
                || type == TaskType.AUDIO || type == TaskType.DATA || type == TaskType.AUTOMATION;
        if (tool == TargetTool.AUTO && toolMatters && TargetTool.detect(request) == null) {
            out.add("target_tool");
        }
        boolean audienceMatters = type == TaskType.CONTENT || type == TaskType.MARKETING
                || type == TaskType.LEARNING || type == TaskType.UX || type == TaskType.BUSINESS;
        if (audienceMatters && !hasAny(norm, AUDIENCE_WORDS)) out.add("audience");
        boolean channelMatters = type == TaskType.CONTENT || type == TaskType.MARKETING;
        if (channelMatters && !hasAny(norm, CHANNEL_WORDS)) out.add("channel");
        if (audienceMatters && type == TaskType.CONTENT && !hasAny(norm, PURPOSE_WORDS)) out.add("purpose");
        if (audienceMatters && type == TaskType.MARKETING && !hasAny(norm, TONE_WORDS)) out.add("tone");
        if (type == TaskType.DATA && !hasAny(norm, CHANNEL_WORDS)
                && !norm.contains("فایل") && !norm.contains("اکسل") && !norm.contains("csv")
                && !norm.contains("دیتاست") && !norm.contains("dataset") && !norm.contains("داده")) {
            out.add("data_source");
        }
        boolean formatMatters = type != TaskType.IMAGE && type != TaskType.VIDEO && type != TaskType.AUDIO
                && type != TaskType.GENERAL && type != TaskType.PROBLEM;
        if (formatMatters && !hasAny(norm, FORMAT_WORDS)) out.add("format");
        boolean scopeMatters = type == TaskType.CODE || type == TaskType.RESEARCH || type == TaskType.AUDIT
                || type == TaskType.PLANNING || type == TaskType.DATA || type == TaskType.BUSINESS;
        if (scopeMatters && wordCount(norm) < 10 && !hasDigits(norm) && !hasAny(norm, SCOPE_WORDS)) {
            out.add("scope");
        }
        if (out.size() > MAX_MISSING) return new ArrayList<>(out.subList(0, MAX_MISSING));
        return out;
    }

    private static boolean hasLong(String norm) {
        if (hasAny(norm, LONG_CUES)) return true;
        java.util.regex.Matcher m = NUM_WORDS.matcher(norm);
        while (m.find()) {
            try {
                if (Integer.parseInt(m.group(1)) >= 300) return true;
            } catch (Exception ignored) {
            }
        }
        return false;
    }

    private static boolean hasDigits(String norm) {
        for (int i = 0; i < norm.length(); i++) {
            if (Character.isDigit(norm.charAt(i))) return true;
        }
        return false;
    }

    // --------------------------------------------------------------- internals

    static String normalizeForMatch(String s) {
        if (s == null) return "";
        String t = s.replace('\u064A', '\u06CC').replace('\u0643', '\u06A9')
                .replace('\u200C', ' ').replace('\u200F', ' ').replace('\u200E', ' ')
                .replace('\u0640', ' ')
                .toLowerCase(Locale.ROOT);
        // Keep only letters, digits and spaces, so punctuation never blocks a keyword match.
        t = t.replaceAll("[^\\p{L}\\p{N}\\s]", " ");
        return t.replaceAll("\\s+", " ").trim();
    }

    private static int wordCount(String norm) {
        if (norm.isEmpty()) return 0;
        return norm.split(" ").length;
    }

    private static int score(String norm, String[] keywords) {
        String padded = " " + norm + " ";
        int total = 0;
        for (String raw : keywords) {
            String kw = normalizeForMatch(raw);
            if (kw.isEmpty()) continue;
            if (matches(padded, kw)) {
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
            String kw = normalizeForMatch(raw);
            if (!kw.isEmpty() && matches(padded, kw)) return true;
        }
        return false;
    }

    /**
     * Exact word match, plus a common Persian suffix on a keyword of 4+ letters
     * ("ویدئو" matches "ویدئوی", "پادکست" matches "پادکستی"). Short keywords such as "چرا"
     * stay exact, so unrelated words never trigger a domain.
     */
    private static boolean matches(String padded, String kw) {
        if (padded.contains(" " + kw + " ")) return true;
        if (kw.indexOf(' ') >= 0 || kw.length() < 4) return false;
        int from = 0;
        while (true) {
            int i = padded.indexOf(" " + kw, from);
            if (i < 0) return false;
            int j = i + 1 + kw.length();
            if (j < padded.length() && padded.charAt(j) != ' ') {
                int end = padded.indexOf(' ', j);
                if (end < 0) end = padded.length();
                if (isPersianSuffix(padded.substring(j, end))) return true;
            }
            from = i + 1;
        }
    }

    private static boolean isPersianSuffix(String s) {
        switch (s) {
            case "ی": case "ای": case "ها": case "های": case "هایی": case "هایم": case "هایت":
            case "هایش": case "ام": case "ات": case "اش": case "مان": case "تان": case "شان":
            case "م": case "ت": case "ش": case "د": case "ند":
            case "انه": case "هایمان": case "هایتان": case "هایشان":
                return true;
            default:
                return false;
        }
    }

    private static boolean hasConcreteDetail(String raw, String norm) {
        String padded = " " + norm + " ";
        for (String cue : CONCRETE) {
            String kw = normalizeForMatch(cue);
            // A generic cue that only names the task or channel is not extra detail.
            // "سایت سه بعدی رایگان" is still vague (no topic, audience or purpose) and must get questions.
            if (kw.isEmpty() || GENERIC_CUES.contains(kw)) continue;
            if (matches(padded, kw)) return true;
        }
        if (raw.indexOf('«') >= 0 || raw.indexOf('"') >= 0) return true; // the user quoted exact text
        for (int i = 0; i < raw.length(); i++) {
            if (Character.isDigit(raw.charAt(i))) return true;
        }
        // A technical Latin token such as API, DNS, HTML, SQLite or an identifier with a number.
        // Ordinary English words do not count, so a vague English request stays vague.
        return TECHNICAL_TOKEN.matcher(raw).find();
    }
}
