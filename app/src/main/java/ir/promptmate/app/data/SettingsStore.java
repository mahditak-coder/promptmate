package ir.promptmate.app.data;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import ir.promptmate.app.ai.PromptEngine;
import ir.promptmate.app.ai.PromptProfile;
import ir.promptmate.app.ai.Provider;

/** Non-secret settings and on-device history. API keys are stored only in SecretVault. */
public final class SettingsStore {
    private static final String PREFS = "pm_settings";
    private static final String K_PROVIDERS = "providers";
    private static final String K_ACTIVE = "active_provider";
    private static final String K_LANG = "language";
    private static final String K_DETAIL = "detail";
    private static final String K_CLARIFY = "clarify";
    private static final String K_TARGET_TOOL = "target_tool";
    private static final String K_HISTORY = "history";
    private static final String K_PROFILE = "profile";
    private static final String K_BUBBLE_X = "bubble_x";
    private static final String K_BUBBLE_Y = "bubble_y";
    private static final String K_BUBBLE_ON = "bubble_enabled";
    private static final String K_BUBBLE_HIDDEN = "bubble_hidden";
    public static final int MAX_HISTORY = 50;

    private final SharedPreferences prefs;

    public SettingsStore(Context context) {
        this.prefs = context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    // ------------------------------------------------------------ providers

    public synchronized List<Provider> providers() {
        List<Provider> list = new ArrayList<>();
        String raw = prefs.getString(K_PROVIDERS, null);
        if (raw == null) {
            list.add(Provider.openRouter());
            list.add(Provider.openAi());
            saveProviders(list);
            return list;
        }
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o != null) list.add(Provider.fromJson(o));
            }
        } catch (Exception ignored) {
        }
        if (list.isEmpty()) {
            list.add(Provider.openRouter());
            list.add(Provider.openAi());
            saveProviders(list);
        }
        return list;
    }

    private void saveProviders(List<Provider> list) {
        JSONArray arr = new JSONArray();
        for (Provider p : list) arr.put(p.toJson());
        prefs.edit().putString(K_PROVIDERS, arr.toString()).apply();
    }

    public synchronized Provider provider(String id) {
        for (Provider p : providers()) {
            if (p.id.equals(id)) return p;
        }
        return null;
    }

    public synchronized Provider activeProvider() {
        String id = prefs.getString(K_ACTIVE, Provider.ID_OPENROUTER);
        Provider p = provider(id);
        if (p == null) {
            List<Provider> all = providers();
            p = all.get(0);
            prefs.edit().putString(K_ACTIVE, p.id).apply();
        }
        return p;
    }

    public synchronized void setActiveProvider(String id) {
        prefs.edit().putString(K_ACTIVE, id).apply();
    }

    /** Inserts or replaces a provider with the same id. */
    public synchronized void upsertProvider(Provider p) {
        List<Provider> all = providers();
        boolean replaced = false;
        for (int i = 0; i < all.size(); i++) {
            if (all.get(i).id.equals(p.id)) {
                all.set(i, p);
                replaced = true;
                break;
            }
        }
        if (!replaced) all.add(p);
        saveProviders(all);
    }

    public synchronized boolean deleteProvider(String id) {
        List<Provider> all = providers();
        Provider target = null;
        for (Provider p : all) {
            if (p.id.equals(id)) {
                target = p;
                break;
            }
        }
        if (target == null || target.isBuiltIn()) return false;
        all.remove(target);
        saveProviders(all);
        if (id.equals(prefs.getString(K_ACTIVE, ""))) {
            prefs.edit().putString(K_ACTIVE, all.get(0).id).apply();
        }
        return true;
    }

    public static String newCustomId() {
        return "custom_" + UUID.randomUUID().toString().substring(0, 8);
    }

    // ----------------------------------------------------------- preferences

    public String language() {
        return prefs.getString(K_LANG, PromptEngine.LANG_FA);
    }

    public void setLanguage(String v) {
        prefs.edit().putString(K_LANG, v).apply();
    }

    public String detail() {
        return prefs.getString(K_DETAIL, PromptEngine.DETAIL_BALANCED);
    }

    public void setDetail(String v) {
        prefs.edit().putString(K_DETAIL, v).apply();
    }

    /** True when the app may ask short clarifying questions before writing the prompt. */
    public boolean clarify() {
        return prefs.getBoolean(K_CLARIFY, true);
    }

    public void setClarify(boolean v) {
        prefs.edit().putBoolean(K_CLARIFY, v).apply();
    }

    /** Target tool selected by the user; "auto" means detect from the request text. */
    public String targetTool() {
        return prefs.getString(K_TARGET_TOOL, "auto");
    }

    public void setTargetTool(String v) {
        prefs.edit().putString(K_TARGET_TOOL, v == null || v.trim().isEmpty() ? "auto" : v.trim()).apply();
    }

    // ----------------------------------------------------------- profile

    /** Optional personal profile. Empty by default; only what the user writes is stored, on this device. */
    public PromptProfile profile() {
        String raw = prefs.getString(K_PROFILE, null);
        if (raw == null || raw.trim().isEmpty()) return new PromptProfile();
        try {
            return PromptProfile.fromJson(new JSONObject(raw));
        } catch (Exception e) {
            return new PromptProfile();
        }
    }

    public void setProfile(PromptProfile p) {
        if (p == null) {
            prefs.edit().remove(K_PROFILE).apply();
            return;
        }
        prefs.edit().putString(K_PROFILE, p.toJson().toString()).apply();
    }

    // ---------------------------------------------------------- floating icon

    public boolean bubbleEnabled() {
        return prefs.getBoolean(K_BUBBLE_ON, false);
    }

    public void setBubbleEnabled(boolean v) {
        prefs.edit().putBoolean(K_BUBBLE_ON, v).apply();
    }

    public boolean bubbleHidden() {
        return prefs.getBoolean(K_BUBBLE_HIDDEN, false);
    }

    public void setBubbleHidden(boolean v) {
        prefs.edit().putBoolean(K_BUBBLE_HIDDEN, v).apply();
    }

    public int bubbleX() {
        return prefs.getInt(K_BUBBLE_X, -1);
    }

    public int bubbleY() {
        return prefs.getInt(K_BUBBLE_Y, -1);
    }

    public void setBubblePos(int x, int y) {
        prefs.edit().putInt(K_BUBBLE_X, x).putInt(K_BUBBLE_Y, y).apply();
    }

    // ---------------------------------------------------------------- history

    public static final class HistoryItem {
        public String id;
        public String request;
        public String prompt;
        public String provider;
        public String model;
        public long time;
        public boolean favorite;
        public boolean edited;

        public JSONObject toJson() {
            JSONObject o = new JSONObject();
            try {
                o.put("id", id);
                o.put("request", request);
                o.put("prompt", prompt);
                o.put("provider", provider);
                o.put("model", model);
                o.put("time", time);
                o.put("favorite", favorite);
                o.put("edited", edited);
            } catch (Exception ignored) {
            }
            return o;
        }

        public static HistoryItem fromJson(JSONObject o) {
            HistoryItem h = new HistoryItem();
            h.id = o.optString("id", "");
            h.request = o.optString("request", "");
            h.prompt = o.optString("prompt", "");
            h.provider = o.optString("provider", "");
            h.model = o.optString("model", "");
            h.time = o.optLong("time", 0);
            h.favorite = o.optBoolean("favorite", false);
            h.edited = o.optBoolean("edited", false);
            return h;
        }
    }

    public synchronized List<HistoryItem> history() {
        List<HistoryItem> out = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(prefs.getString(K_HISTORY, "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o != null) out.add(HistoryItem.fromJson(o));
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    /** Adds an item and returns its id, so edits to the prompt can be saved later on the same item. */
    public synchronized String addHistory(String request, String prompt, String providerName, String model) {
        List<HistoryItem> all = history();
        HistoryItem h = new HistoryItem();
        h.id = UUID.randomUUID().toString();
        h.request = request;
        h.prompt = prompt;
        h.provider = providerName;
        h.model = model;
        h.time = System.currentTimeMillis();
        all.add(0, h);
        while (all.size() > MAX_HISTORY) all.remove(all.size() - 1);
        saveHistory(all);
        return h.id;
    }

    /** Saves the user's final, edited prompt on the same history item. */
    public synchronized boolean updateHistoryPrompt(String id, String newPrompt) {
        if (id == null || newPrompt == null || newPrompt.trim().isEmpty()) return false;
        List<HistoryItem> all = history();
        for (HistoryItem h : all) {
            if (id.equals(h.id)) {
                String t = newPrompt.trim();
                if (t.equals(h.prompt)) return false;
                h.prompt = t;
                h.edited = true;
                saveHistory(all);
                return true;
            }
        }
        return false;
    }

    public synchronized void setFavorite(String id, boolean favorite) {
        if (id == null) return;
        List<HistoryItem> all = history();
        for (HistoryItem h : all) {
            if (id.equals(h.id)) {
                h.favorite = favorite;
                saveHistory(all);
                return;
            }
        }
    }

    public synchronized void deleteHistory(String id) {
        List<HistoryItem> all = history();
        for (int i = 0; i < all.size(); i++) {
            if (all.get(i).id.equals(id)) {
                all.remove(i);
                break;
            }
        }
        saveHistory(all);
    }

    public synchronized void clearHistory() {
        prefs.edit().remove(K_HISTORY).apply();
    }

    private void saveHistory(List<HistoryItem> all) {
        JSONArray arr = new JSONArray();
        for (HistoryItem h : all) arr.put(h.toJson());
        prefs.edit().putString(K_HISTORY, arr.toString()).apply();
    }
}
