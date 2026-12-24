package ir.promptmate.app.ai;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Short multiple-choice questions that the model may ask before writing the prompt,
 * plus a tolerant parser for the model reply. Pure Java, JVM-testable.
 *
 * Expected model reply (strict JSON):
 *   {"needMore": true, "questions": [{"q": "question", "options": ["a", "b"]}]}
 *   {"needMore": false}
 * Any other text, broken JSON or empty reply means "no questions": the app then
 * builds the prompt right away, so a weak model can never block the main feature.
 */
public final class Clarification {
    public static final int MAX_QUESTIONS = 3;
    public static final int MAX_OPTIONS = 4;
    private static final int MAX_QUESTION_CHARS = 160;
    private static final int MAX_OPTION_CHARS = 70;

    public static final class Question {
        public final String text;
        public final List<String> options;

        Question(String text, List<String> options) {
            this.text = text;
            this.options = Collections.unmodifiableList(options);
        }
    }

    public static final class Answer {
        public final String question;
        public final String answer;

        public Answer(String question, String answer) {
            this.question = question;
            this.answer = answer;
        }
    }

    public final List<Question> questions;

    private Clarification(List<Question> questions) {
        this.questions = Collections.unmodifiableList(questions);
    }

    public boolean needMore() {
        return !questions.isEmpty();
    }

    public static Clarification none() {
        return new Clarification(new ArrayList<Question>());
    }

    public static Clarification parse(String raw) {
        if (raw == null) return none();
        String s = raw.trim();
        int start = s.indexOf('{');
        int end = s.lastIndexOf('}');
        if (start < 0 || end <= start) return none();
        try {
            JSONObject root = new JSONObject(s.substring(start, end + 1));
            JSONArray arr = root.optJSONArray("questions");
            if (arr == null) return none();
            List<Question> out = new ArrayList<>();
            for (int i = 0; i < arr.length() && out.size() < MAX_QUESTIONS; i++) {
                JSONObject q = arr.optJSONObject(i);
                if (q == null) continue;
                String text = cut(firstNonEmpty(q, "q", "question", "text", "title"), MAX_QUESTION_CHARS);
                if (text.isEmpty()) continue;
                JSONArray opts = q.optJSONArray("options");
                if (opts == null) opts = q.optJSONArray("choices");
                List<String> options = new ArrayList<>();
                if (opts != null) {
                    for (int j = 0; j < opts.length() && options.size() < MAX_OPTIONS; j++) {
                        Object v = opts.opt(j);
                        String label;
                        if (v instanceof JSONObject) {
                            label = firstNonEmpty((JSONObject) v, "label", "text", "value");
                        } else if (v == null || v == JSONObject.NULL) {
                            label = "";
                        } else {
                            label = String.valueOf(v);
                        }
                        label = cut(label, MAX_OPTION_CHARS);
                        if (!label.isEmpty() && !options.contains(label)) options.add(label);
                    }
                }
                // A one-option question is not a real choice. Skip it.
                if (options.size() < 2) continue;
                out.add(new Question(text, options));
            }
            return new Clarification(out);
        } catch (Exception e) {
            return none();
        }
    }

    private static String firstNonEmpty(JSONObject o, String... keys) {
        for (String k : keys) {
            String v = o.optString(k, "").trim();
            if (!v.isEmpty()) return v;
        }
        return "";
    }

    private static String cut(String s, int max) {
        if (s == null) return "";
        String t = s.replaceAll("\\s+", " ").trim();
        if (t.length() > max) t = t.substring(0, max).trim();
        return t;
    }
}
