package ir.promptmate.app.ai;

import java.util.Locale;

/**
 * Lightweight, deterministic reading of the user's request. Pure Java, JVM-testable.
 *
 * It does three things the prompt engine needs before calling a model:
 *   1. Pick the task type, so the instructions for the target AI match the kind of work.
 *   2. Decide whether the request is probably too vague and needs short questions.
 *      Clear requests skip the clarification call completely (one API call instead of two).
 *   3. This is a heuristic on words, not real understanding. It is deliberately conservative:
 *      a clear request must never be forced through extra steps, and a vague one can still be
 *      answered directly by the user with "بدون پاسخ".
 */
public final class IntentAnalyzer {
    public enum TaskType { CODE, RESEARCH, AUDIT, CONTENT, DECISION, LEARNING, PLANNING, PROBLEM, GENERAL }

    public static final class Analysis {
        public final TaskType type;
        public final int words;
        public final boolean concrete;
        public final boolean needsClarify;
        public final String reason;

        Analysis(TaskType type, int words, boolean concrete, boolean needsClarify, String reason) {
            this.type = type;
            this.words = words;
            this.concrete = concrete;
            this.needsClarify = needsClarify;
            this.reason = reason;
        }
    }

    private static final int MIN_WORDS_FOR_QUESTIONS = 3;
    private static final int CLEAR_WORD_COUNT = 14;
    private static final int VAGUE_WORD_LIMIT = 9;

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

    private static final java.util.regex.Pattern TECHNICAL_TOKEN =
            java.util.regex.Pattern.compile("\\b[A-Za-z][A-Za-z0-9_.-]*[A-Z0-9][A-Za-z0-9_.-]*\\b");

    private IntentAnalyzer() {
    }

    // ------------------------------------------------------------- public API

    public static Analysis analyze(String request) {
        String raw = request == null ? "" : request.trim();
        String norm = normalizeForMatch(raw);
        int words = wordCount(norm);
        TaskType type = detectType(raw);
        boolean concrete = hasConcreteDetail(raw, norm);
        boolean needs;
        String reason;
        if (words == 0) {
            needs = false;
            reason = "empty";
        } else if (words < MIN_WORDS_FOR_QUESTIONS) {
            needs = true;
            reason = "too_short";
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
        return new Analysis(type, words, concrete, needs, reason);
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

        // Highest score wins; ties follow a fixed priority, so "audit of code" stays an audit
        // and "code with an error message" stays code.
        int best = 0;
        TaskType picked = TaskType.GENERAL;
        int[] scores = {audit, research, decision, code, planning, content, learning, problem};
        TaskType[] order = {TaskType.AUDIT, TaskType.RESEARCH, TaskType.DECISION, TaskType.CODE,
                TaskType.PLANNING, TaskType.CONTENT, TaskType.LEARNING, TaskType.PROBLEM};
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

    /** Short Persian label, used for logs-free debugging notes and documentation. */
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
            default: return "عمومی";
        }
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
            String kw = normalizeForMatch(raw);
            if (!kw.isEmpty() && padded.contains(" " + kw + " ")) return true;
        }
        return false;
    }

    private static boolean hasConcreteDetail(String raw, String norm) {
        if (hasAny(norm, CONCRETE)) return true;
        if (raw.indexOf('«') >= 0 || raw.indexOf('"') >= 0) return true; // the user quoted exact text
        for (int i = 0; i < raw.length(); i++) {
            if (Character.isDigit(raw.charAt(i))) return true;
        }
        // A technical Latin token such as API, DNS, HTML, SQLite or an identifier with a number.
        // Ordinary English words do not count, so a vague English request stays vague.
        return TECHNICAL_TOKEN.matcher(raw).find();
    }
}
