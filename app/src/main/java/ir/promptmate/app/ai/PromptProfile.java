package ir.promptmate.app.ai;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Optional personal profile. Every field is short, optional and user-editable.
 * Pure Java, JVM-testable.
 *
 * The profile is never dumped into every prompt:
 *   - constant constraints and the ambiguity rule apply to every request
 *   - style, technical level, research and coding preferences apply only to matching task types
 *   - project notes apply only when the request mentions that project name
 *   - total size is capped, so the profile can never bloat a prompt
 * An empty profile adds nothing at all (the prompt is exactly as before).
 */
public final class PromptProfile {
    public static final int MAX_FIELD_CHARS = 240;
    public static final int MAX_TOTAL_CHARS = 700;
    public static final int MAX_PROJECTS = 5;

    public static final class Project {
        public final String name;
        public final String info;

        public Project(String name, String info) {
            this.name = name;
            this.info = info;
        }
    }

    public String style = "";
    public String techLevel = "";
    public String constraints = "";
    public String research = "";
    public String coding = "";
    public String ambiguity = "";
    /** One project per line: "name: info". Empty lines are ignored. */
    public String projectsText = "";

    public PromptProfile() {
    }

    public boolean isEmpty() {
        return clean(style).isEmpty() && clean(techLevel).isEmpty() && clean(constraints).isEmpty()
                && clean(research).isEmpty() && clean(coding).isEmpty() && clean(ambiguity).isEmpty()
                && projects().isEmpty();
    }

    /** Parses "name: info" lines (also accepts "name - info"). A line without a separator is ignored. */
    public List<Project> projects() {
        List<Project> out = new ArrayList<>();
        String[] lines = clean(projectsText).split("\\n");
        for (String line : lines) {
            String t = line.trim();
            if (t.isEmpty()) continue;
            int a = t.indexOf(':');
            int b = t.indexOf('：');
            int sep = a >= 0 ? a : b;
            if (sep < 0) sep = t.indexOf(" - ");
            int sepLen = sep >= 0 && t.startsWith(" - ", sep) ? 3 : 1;
            if (sep <= 0) continue;
            String name = t.substring(0, sep).trim();
            String info = t.substring(sep + sepLen).trim();
            if (name.isEmpty() || info.isEmpty()) continue;
            out.add(new Project(cut(name, 40), cut(info, MAX_FIELD_CHARS)));
            if (out.size() >= MAX_PROJECTS) break;
        }
        return out;
    }

    /**
     * Builds the profile block for one request. Returns "" when nothing relevant applies.
     */
    public String forRequest(String request, IntentAnalyzer.TaskType type) {
        if (type == null) type = IntentAnalyzer.TaskType.GENERAL;
        List<String> lines = new ArrayList<>();
        add(lines, "قواعد ثابت", constraints, true);
        add(lines, "برخورد با ابهام", ambiguity, true);
        add(lines, "سبک نگارش", style, type == IntentAnalyzer.TaskType.CONTENT
                || type == IntentAnalyzer.TaskType.GENERAL || type == IntentAnalyzer.TaskType.LEARNING
                || type == IntentAnalyzer.TaskType.PLANNING || type == IntentAnalyzer.TaskType.DECISION
                || type == IntentAnalyzer.TaskType.PROBLEM);
        add(lines, "سطح فنی", techLevel, type == IntentAnalyzer.TaskType.CODE
                || type == IntentAnalyzer.TaskType.RESEARCH || type == IntentAnalyzer.TaskType.AUDIT
                || type == IntentAnalyzer.TaskType.LEARNING || type == IntentAnalyzer.TaskType.PROBLEM
                || type == IntentAnalyzer.TaskType.GENERAL);
        add(lines, "ترجیح تحقیق و منابع", research, type == IntentAnalyzer.TaskType.RESEARCH
                || type == IntentAnalyzer.TaskType.AUDIT || type == IntentAnalyzer.TaskType.DECISION);
        add(lines, "ترجیح برنامه‌نویسی", coding, type == IntentAnalyzer.TaskType.CODE
                || type == IntentAnalyzer.TaskType.AUDIT || type == IntentAnalyzer.TaskType.PROBLEM);

        String mentioned = mentionedProjects(request);
        if (!mentioned.isEmpty()) {
            lines.add("پروژه مرتبط: " + mentioned);
        }
        if (lines.isEmpty()) return "";

        StringBuilder sb = new StringBuilder();
        sb.append("User profile (use only where it helps this request; never mention it as a dialog):\n");
        for (String line : lines) {
            String candidate = sb + "- " + line + "\n";
            if (candidate.length() > MAX_TOTAL_CHARS + 80) break;
            sb.append("- ").append(line).append('\n');
        }
        return sb.toString().trim();
    }

    private void add(List<String> lines, String label, String value, boolean relevant) {
        if (!relevant) return;
        String v = cut(clean(value), MAX_FIELD_CHARS);
        if (v.isEmpty()) return;
        lines.add(label + ": " + v);
    }

    private String mentionedProjects(String request) {
        List<Project> list = projects();
        if (list.isEmpty()) return "";
        String req = norm(request);
        StringBuilder sb = new StringBuilder();
        for (Project p : list) {
            boolean hit = false;
            for (String alias : p.name.split("[,،/]")) {
                String a = norm(alias);
                if (a.length() >= 2 && req.contains(a)) {
                    hit = true;
                    break;
                }
            }
            if (!hit) continue;
            if (sb.length() > 0) sb.append(" | ");
            sb.append(p.name).append(": ").append(p.info);
        }
        return cut(sb.toString(), MAX_FIELD_CHARS * 2);
    }

    private static String clean(String s) {
        return s == null ? "" : s.trim();
    }

    private static String cut(String s, int max) {
        if (s == null) return "";
        String t = s.trim();
        return t.length() > max ? t.substring(0, max).trim() : t;
    }

    private static String norm(String s) {
        return s == null ? "" : s.replace('\u064A', '\u06CC').replace('\u0643', '\u06A9')
                .replace('\u200C', ' ').replaceAll("\\s+", " ").trim().toLowerCase(Locale.ROOT);
    }

    // --------------------------------------------------------------- storage

    public JSONObject toJson() {
        JSONObject o = new JSONObject();
        try {
            o.put("style", clean(style));
            o.put("techLevel", clean(techLevel));
            o.put("constraints", clean(constraints));
            o.put("research", clean(research));
            o.put("coding", clean(coding));
            o.put("ambiguity", clean(ambiguity));
            o.put("projects", clean(projectsText));
        } catch (Exception ignored) {
        }
        return o;
    }

    public static PromptProfile fromJson(JSONObject o) {
        PromptProfile p = new PromptProfile();
        if (o == null) return p;
        p.style = o.optString("style", "");
        p.techLevel = o.optString("techLevel", "");
        p.constraints = o.optString("constraints", "");
        p.research = o.optString("research", "");
        p.coding = o.optString("coding", "");
        p.ambiguity = o.optString("ambiguity", "");
        p.projectsText = o.optString("projects", "");
        return p;
    }

    /** Kept for callers that want a compact list form. */
    public JSONArray projectsJson() {
        JSONArray arr = new JSONArray();
        for (Project p : projects()) {
            try {
                JSONObject o = new JSONObject();
                o.put("name", p.name);
                o.put("info", p.info);
                arr.put(o);
            } catch (Exception ignored) {
            }
        }
        return arr;
    }
}
