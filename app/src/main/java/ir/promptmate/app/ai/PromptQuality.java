package ir.promptmate.app.ai;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;

/**
 * Deterministic quality control for the generated prompt. Pure Java, JVM-testable.
 *
 * It checks what can be checked without another model call:
 *   - empty or near-empty output
 *   - chatty preamble or closing offer that is not part of the prompt
 *   - repeated lines
 *   - literal facts from the request (numbers, names, quoted text, links) that were dropped
 *   - length that is far above the chosen detail level
 *
 * What it cannot check: whether the text is a "better" prompt, or subtle invented facts.
 * Those need model review or human reading; this class does not claim to cover them.
 * Hard problems are sent back to the model for one corrective retry.
 */
public final class PromptQuality {
    public static final int MAX_ANCHORS = 8;
    public static final int SHORT_MAX_WORDS = 130;
    public static final int BALANCED_MAX_WORDS = 360;
    public static final int DETAILED_MAX_WORDS = 700;

    public static final class Report {
        public final String cleaned;
        public final List<String> hard;
        public final List<String> soft;

        Report(String cleaned, List<String> hard, List<String> soft) {
            this.cleaned = cleaned;
            this.hard = hard;
            this.soft = soft;
        }

        public boolean ok() {
            return hard.isEmpty();
        }

        public boolean needsRetry() {
            return !hard.isEmpty();
        }
    }

    private PromptQuality() {
    }

    // ------------------------------------------------------------------ check

    public static Report check(String request, String rawPrompt, String detail) {
        return check(request, rawPrompt, detail, null, null);
    }

    /**
     * Full check with the target tool and the analyzer reading. On top of the deterministic checks
     * it makes sure a prompt for an image/video/audio model is a visual or audio description and not
     * chat instructions (no role line, no step list), and that the model did not refuse or echo the
     * request unchanged.
     */
    public static Report check(String request, String rawPrompt, String detail,
                               TargetTool tool, IntentAnalyzer.Analysis analysis) {
        List<String> hard = new ArrayList<>();
        List<String> soft = new ArrayList<>();
        String cleaned = repair(rawPrompt, soft);

        if (wordCount(cleaned) < 4) {
            hard.add("خروجی خیلی کوتاه یا خالی بود.");
            return new Report(cleaned, hard, soft);
        }
        if (mentionsBeingAnAi(cleaned)) {
            hard.add("خروجی به‌جای پرامپت، حرف زدن درباره خودِ مدل بود.");
        }
        if (tool != null && tool.isMedia() && hasChatStructure(cleaned)) {
            hard.add("پرامپت برای ابزار تصویر/ویدئو/صدا نباید نقش یا فهرست گام داشته باشد؛ باید توصیف مستقیم صحنه باشد.");
        }
        if (startsWithRefusal(cleaned) && wordCount(cleaned) < 50) {
            hard.add("خروجی به‌جای پرامپت، رد یا عذرخواهی بود.");
        }
        if (analysis != null && request != null && wordCount(request) >= 4
                && sameText(request, cleaned)) {
            hard.add("خروجی همان متن درخواست بود؛ پرامپت تازه‌ای ساخته نشد.");
        }

        int requestWords = wordCount(request);
        if (requestWords > 0 && requestWords <= 220) {
            List<String> missing = new ArrayList<>();
            for (String a : anchors(request)) {
                if (!containsAnchor(cleaned, a)) missing.add(a);
            }
            if (!missing.isEmpty()) {
                hard.add("این جزئیات از درخواست در پرامپت نیامده: " + join(missing));
            }
        }

        if (requestWords <= 220) {
            int max = maxWordsFor(detail);
            int w = wordCount(cleaned);
            if (w > max) soft.add("پرامپت از سطح جزئیات انتخاب‌شده بلندتر است (" + w + " کلمه).");
        }
        return new Report(cleaned, hard, soft);
    }

    /** One short instruction sent to the model when it must fix its own output once. */
    public static String retryInstruction(List<String> problems) {
        StringBuilder sb = new StringBuilder();
        sb.append("\n\nYour previous answer had problems. Rewrite the whole prompt and fix them:\n");
        for (String p : problems) sb.append("- ").append(p).append("\n");
        sb.append("Keep every name, number, quote and constraint from the user's request exactly. Keep the same language and detail level. Output only the corrected final prompt.");
        return sb.toString();
    }

    // --------------------------------------------------------------- anchors

    /**
     * Literal facts from the request that a faithful prompt should keep:
     * quoted text, links, numbers with 2+ digits and technical names.
     * For English requests only technical-looking words count, so normal prose can be reworded.
     */
    public static List<String> anchors(String request) {
        String raw = request == null ? "" : request;
        LinkedHashSet<String> out = new LinkedHashSet<>();
        boolean persian = containsPersian(raw);

        // Quoted text (exact words the user wants kept).
        collectQuoted(raw, '«', '»', out);
        collectQuoted(raw, '"', '"', out);
        if (!persian) collectQuoted(raw, '\'', '\'', out);

        // Numbers with two or more digits (Persian and Arabic digits are converted to ASCII).
        java.util.regex.Matcher num = java.util.regex.Pattern.compile("[0-9\\u06F0-\\u06F9\\u0660-\\u0669]{2,}").matcher(raw);
        while (num.find() && out.size() < MAX_ANCHORS) out.add(toAsciiDigits(num.group()));

        // Links.
        java.util.regex.Matcher url = java.util.regex.Pattern.compile("https?://[^\\s،؛)»\"']+").matcher(raw);
        while (url.find() && out.size() < MAX_ANCHORS) out.add(url.group());

        // Technical Latin tokens.
        java.util.regex.Matcher lat = java.util.regex.Pattern.compile("[A-Za-z][A-Za-z0-9_.+/:#-]{2,}").matcher(raw);
        while (lat.find() && out.size() < MAX_ANCHORS) {
            String tok = lat.group();
            // In a Persian request every Latin token is a name, tool or identifier.
            // In an English request only technical-looking tokens count, so prose can be reworded.
            boolean technical = persian
                    || tok.indexOf('.') >= 0 || tok.indexOf('/') >= 0 || tok.indexOf('-') >= 0
                    || tok.indexOf('_') >= 0 || tok.indexOf('#') >= 0 || tok.indexOf(':') >= 0
                    || hasUpperAfterFirst(tok) || hasDigit(tok);
            if (technical) out.add(tok);
        }
        // Never let a pure number list crowd out everything else.
        List<String> list = new ArrayList<>(out);
        if (list.size() > MAX_ANCHORS) list = list.subList(0, MAX_ANCHORS);
        return list;
    }

    static boolean containsAnchor(String text, String anchor) {
        if (anchor == null || anchor.isEmpty()) return true;
        if (text == null) return false;
        // Compare with ASCII digits on both sides, so 30 and ۳۰ count as the same number.
        String hay = toAsciiDigits(text).toLowerCase(Locale.ROOT);
        String needle = toAsciiDigits(anchor).toLowerCase(Locale.ROOT);
        return hay.contains(needle);
    }

    static String toAsciiDigits(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= '\u06F0' && c <= '\u06F9') sb.append((char) ('0' + (c - '\u06F0')));
            else if (c >= '\u0660' && c <= '\u0669') sb.append((char) ('0' + (c - '\u0660')));
            else sb.append(c);
        }
        return sb.toString();
    }

    // ---------------------------------------------------------------- repair

    /** Deterministic clean-up: fences and labels, chatty preamble, closing offer, duplicate lines. */
    public static String repair(String raw, List<String> notes) {
        String s = PromptEngine.cleanOutput(raw);
        if (s.isEmpty()) return "";

        String strippedPreamble = stripPreamble(s);
        if (notes != null && !strippedPreamble.equals(s)) notes.add("مقدمه اضافه حذف شد.");
        s = strippedPreamble;

        String strippedTail = stripClosingOffer(s);
        if (notes != null && !strippedTail.equals(s)) notes.add("جمله اضافه پایانی حذف شد.");
        s = strippedTail;

        s = collapseDuplicateLines(s);
        return s.trim();
    }

    /** Removes 1-2 leading chat lines such as "حتماً! این هم پرامپت نهایی:" or "Here is your prompt:". */
    public static String stripPreamble(String s) {
        if (s == null || s.isEmpty()) return "";
        String[] lines = s.split("\n", -1);
        int start = 0;
        while (start < lines.length && start < 2) {
            String line = lines[start].trim();
            if (line.isEmpty()) {
                start++;
                continue;
            }
            if (isPreambleLine(line)) {
                start++;
                continue;
            }
            break;
        }
        if (start == 0) return s;
        StringBuilder sb = new StringBuilder();
        for (int i = start; i < lines.length; i++) {
            if (sb.length() > 0) sb.append('\n');
            sb.append(lines[i]);
        }
        String rest = sb.toString().trim();
        // If everything looked like a preamble, keep the original text instead of returning nothing.
        return rest.isEmpty() ? s.trim() : rest;
    }

    private static boolean isPreambleLine(String line) {
        String low = line.toLowerCase(Locale.ROOT);
        if (low.length() > 160) return false;
        boolean pointsToPrompt = low.endsWith(":")
                || low.contains("پرامپت") || low.contains("prompt");
        if (!pointsToPrompt) return false;
        String[] prefixes = {
                "حتما", "حتماً", "بله", "البته", "این هم", "اینم", "در ادامه", "ارائه", "پرامپت نهایی",
                "sure", "certainly", "of course", "here is", "here's", "below is", "this is your",
                "i hope", "happy to"
        };
        for (String p : prefixes) {
            if (low.startsWith(p)) return true;
        }
        // A bare label line such as "پرامپت نهایی:" or "Final prompt:".
        return low.equals("پرامپت نهایی:") || low.equals("prompt:") || low.equals("final prompt:")
                || low.equals("پرامپت:");
    }

    /** Removes a final assistant-style offer to help more, which is not part of the prompt. */
    public static String stripClosingOffer(String s) {
        if (s == null || s.isEmpty()) return "";
        String[] lines = s.split("\n", -1);
        int end = lines.length;
        while (end > 1) {
            String line = lines[end - 1].trim();
            if (line.isEmpty()) {
                end--;
                continue;
            }
            if (isClosingOffer(line)) {
                end--;
                continue;
            }
            break;
        }
        if (end == lines.length) return s;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < end; i++) {
            if (i > 0) sb.append('\n');
            sb.append(lines[i]);
        }
        String rest = sb.toString().trim();
        return rest.isEmpty() ? s.trim() : rest;
    }

    private static boolean isClosingOffer(String line) {
        String low = line.toLowerCase(Locale.ROOT);
        if (low.length() > 150) return false;
        String[] starts = {
                "امیدوارم", "اگر می خواهی", "اگر بخواهی", "اگر خواستی", "خوشحال می شوم", "منتظر",
                "hope this helps", "let me know", "feel free", "happy to", "would you like"
        };
        for (String p : starts) {
            if (low.startsWith(p)) return true;
        }
        return false;
    }

    /** Removes a line that appears more than once as a full, separate line (short lines only). */
    public static String collapseDuplicateLines(String s) {
        if (s == null || s.isEmpty()) return "";
        String[] lines = s.split("\n", -1);
        LinkedHashSet<String> seen = new LinkedHashSet<>();
        List<String> out = new ArrayList<>();
        boolean changed = false;
        for (String line : lines) {
            String key = line.trim();
            if (key.length() >= 12) {
                if (!seen.add(key)) {
                    changed = true;
                    continue;
                }
            }
            out.add(line);
        }
        if (!changed) return s;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < out.size(); i++) {
            if (i > 0) sb.append('\n');
            sb.append(out.get(i));
        }
        return sb.toString().trim();
    }

    // --------------------------------------------------------------- helpers

    static int maxWordsFor(String detail) {
        if (PromptEngine.DETAIL_SHORT.equals(detail)) return SHORT_MAX_WORDS;
        if (PromptEngine.DETAIL_DETAILED.equals(detail)) return DETAILED_MAX_WORDS;
        return BALANCED_MAX_WORDS;
    }

    static int wordCount(String s) {
        if (s == null) return 0;
        String t = s.trim();
        if (t.isEmpty()) return 0;
        return t.split("\\s+").length;
    }

    private static boolean mentionsBeingAnAi(String s) {
        String low = s.toLowerCase(Locale.ROOT);
        return low.contains("as an ai language model") || low.contains("به عنوان یک هوش مصنوعی")
                || low.contains("به عنوان مدل زبانی");
    }

    /** True when the text is written as chat instructions (role line, step list) instead of a description. */
    static boolean hasChatStructure(String s) {
        if (s == null || s.isEmpty()) return false;
        String[] lines = s.split("\n");
        for (String line : lines) {
            String t = line.trim().toLowerCase(Locale.ROOT).replace('\u200C', ' ');
            if (t.startsWith("you are ") || t.startsWith("act as ") || t.startsWith("role:")
                    || t.startsWith("نقش:") || t.startsWith("نقش :") || t.startsWith("به عنوان ")
                    || t.startsWith("as a ") || t.startsWith("as an ")) {
                return true;
            }
            if (t.matches("^(step|مرحله|گام)[ 0-9\u06F0-\u06F9.:)-].*")) return true;
        }
        return false;
    }

    private static boolean startsWithRefusal(String s) {
        String t = s.trim().toLowerCase(Locale.ROOT);
        String[] starts = {"متاسفم", "متأسفم", "متاسفانه نمی توانم", "i'm sorry", "i am sorry", "sorry,",
                "i can't help", "i cannot help", "i can't assist", "i cannot assist",
                "i'm unable to", "i am unable to", "i can't write", "i cannot write"};
        for (String p : starts) {
            if (t.startsWith(p)) return true;
        }
        return false;
    }

    private static boolean sameText(String a, String b) {
        if (a == null || b == null) return false;
        String x = a.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
        String y = b.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
        return !x.isEmpty() && x.equals(y);
    }

    private static boolean containsPersian(String s) {
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= '\u0600' && c <= '\u06FF') return true;
        }
        return false;
    }

    private static boolean hasUpperAfterFirst(String s) {
        for (int i = 1; i < s.length(); i++) {
            if (Character.isUpperCase(s.charAt(i))) return true;
        }
        return false;
    }

    private static boolean hasDigit(String s) {
        for (int i = 0; i < s.length(); i++) {
            if (Character.isDigit(s.charAt(i))) return true;
        }
        return false;
    }

    private static void collectQuoted(String raw, char open, char close, LinkedHashSet<String> out) {
        int from = 0;
        while (out.size() < MAX_ANCHORS) {
            int a = raw.indexOf(open, from);
            if (a < 0) return;
            int b = raw.indexOf(close, a + 1);
            if (b < 0) return;
            String inner = raw.substring(a + 1, b).trim();
            if (inner.length() >= 2 && inner.length() <= 80) out.add(inner);
            from = b + 1;
        }
    }

    private static String join(List<String> items) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < items.size(); i++) {
            if (i > 0) sb.append("، ");
            sb.append(items.get(i));
        }
        return sb.toString();
    }
}
