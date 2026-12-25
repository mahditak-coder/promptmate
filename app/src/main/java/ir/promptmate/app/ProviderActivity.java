package ir.promptmate.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import ir.promptmate.app.ai.AiClient;
import ir.promptmate.app.ai.AiException;
import ir.promptmate.app.ai.ModelInfo;
import ir.promptmate.app.ai.Provider;
import ir.promptmate.app.data.SettingsStore;
import ir.promptmate.app.security.SecretVault;
import ir.promptmate.app.ui.PromptPanelView;
import ir.promptmate.app.ui.Ui;

/** Add, edit, test and delete a provider. */
public class ProviderActivity extends Activity {
    public static final String EXTRA_ID = "provider_id";
    public static final String NEW = "__new__";

    private static final int REQ = 0; // reserved

    private SettingsStore store;
    private SecretVault vault;
    private Provider provider;
    private boolean isNew = false;

    private EditText nameEt, baseEt, keyEt, modelEt, chatEt, modelsEt;
    private TextView resultText, fetchBtn, testBtn, saveBtn, saveActiveBtn, deleteBtn, clearKeyBtn;
    private final ExecutorService exec = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private boolean busy = false;

    private int dp(float v) {
        return Ui.dp(this, v);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(Ui.BG);
        getWindow().setNavigationBarColor(Ui.BG);
        store = new SettingsStore(this);
        vault = new SecretVault(this);

        String id = getIntent().getStringExtra(EXTRA_ID);
        if (NEW.equals(id)) {
            isNew = true;
            provider = Provider.custom(SettingsStore.newCustomId(), "", "", "");
        } else {
            provider = store.provider(id == null ? "" : id);
            if (provider == null) {
                finish();
                return;
            }
            if (provider.chatPath == null || provider.chatPath.trim().isEmpty()) provider.chatPath = Provider.DEFAULT_CHAT_PATH;
            if (provider.modelsPath == null || provider.modelsPath.trim().isEmpty()) provider.modelsPath = Provider.DEFAULT_MODELS_PATH;
        }

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.setBackgroundColor(Ui.BG);

        LinearLayout header = Ui.row(this);
        header.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        header.setPadding(dp(16), dp(14), dp(16), dp(8));
        TextView back = Ui.pill(this, "‹ بازگشت", false);
        back.setOnClickListener(v -> finish());
        header.addView(back);
        String titleText;
        if (isNew) titleText = "ارائه‌دهنده سفارشی جدید";
        else titleText = provider.displayName();
        TextView title = Ui.text(this, titleText, 19, Ui.TEXT, true);
        title.setSingleLine(true);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tlp.setMarginStart(dp(12));
        header.addView(title, tlp);
        root.addView(header, Ui.lpMatchWrap());

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        content.setPadding(dp(16), dp(8), dp(16), dp(32));

        boolean custom = Provider.KIND_CUSTOM.equals(provider.kind);
        boolean openRouter = provider.isOpenRouter();

        if (custom) {
            nameEt = ltrField(InputType.TYPE_CLASS_TEXT);
            nameEt.setHint("مثلاً: سرور من یا سرویس دلخواه");
            nameEt.setText(provider.name);
            content.addView(field("نام سرویس", nameEt, null));
        }

        baseEt = ltrField(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        baseEt.setHint("https://api.example.com/v1");
        baseEt.setText(provider.baseUrl);
        if (openRouter) {
            baseEt.setEnabled(false);
            baseEt.setAlpha(0.7f);
        }
        content.addView(field(openRouter ? "آدرس سرور (برای OpenRouter ثابت است)" : "آدرس سرور (Base URL)", baseEt,
                openRouter ? null : "آدرس پایه API که با قالب OpenAI Chat Completions سازگار است. باید با https:// شروع شود."));

        keyEt = ltrField(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        keyEt.setHint("کلید API");
        content.addView(field("کلید API", keyEt, "کلید فقط رمزنگاری‌شده با Android Keystore ذخیره می‌شود و در هیچ فایل یا لاگی نوشته نمی‌شود."));

        clearKeyBtn = Ui.pill(this, "حذف کلید ذخیره‌شده", false);
        clearKeyBtn.setTextColor(Ui.DANGER);
        clearKeyBtn.setTextSize(12);
        clearKeyBtn.setOnClickListener(v -> {
            vault.putSecret(PromptPanelView.secretName(provider.id), "");
            keyEt.setText("");
            refreshKeyHint();
            Ui.toast(this, "کلید ذخیره‌شده حذف شد.");
        });
        LinearLayout.LayoutParams cklp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cklp.topMargin = dp(8);
        content.addView(clearKeyBtn, cklp);
        refreshKeyHint();

        modelEt = ltrField(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        modelEt.setHint(openRouter ? "openrouter/free" : "model-id");
        modelEt.setText(provider.modelId);
        content.addView(field("شناسه مدل (Model ID)", modelEt,
                "می‌توانی شناسه را دستی بنویسی یا از فهرست مدل‌های API انتخاب کنی."
                        + (openRouter ? " برای OpenRouter مدل openrouter/free هم قابل استفاده است." : "")));

        if (openRouter) {
            TextView freeNote = Ui.text(this, "برچسب «رایگان» فقط از اطلاعات لحظه‌ای API گرفته می‌شود. هیچ مدلی رایگان دائمی معرفی نمی‌شود و ممکن است قیمت‌ها تغییر کنند.", 12, Ui.WARN, false);
            freeNote.setLineSpacing(0, 1.35f);
            LinearLayout.LayoutParams flp = Ui.lpMatchWrap();
            flp.topMargin = dp(6);
            content.addView(freeNote, flp);
        }

        LinearLayout toolRow = Ui.row(this);
        toolRow.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        fetchBtn = Ui.button(this, "دریافت فهرست مدل‌ها", 1);
        fetchBtn.setTextSize(13.5f);
        fetchBtn.setOnClickListener(v -> fetchModels());
        testBtn = Ui.button(this, "آزمایش اتصال", 1);
        testBtn.setTextSize(13.5f);
        testBtn.setOnClickListener(v -> testConnection());
        LinearLayout.LayoutParams f1 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        LinearLayout.LayoutParams f2 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        f2.setMarginStart(dp(8));
        toolRow.addView(fetchBtn, f1);
        toolRow.addView(testBtn, f2);
        LinearLayout.LayoutParams tlp2 = Ui.lpMatchWrap();
        tlp2.topMargin = dp(14);
        content.addView(toolRow, tlp2);

        resultText = Ui.text(this, "", 13, Ui.TEXT, false);
        resultText.setLineSpacing(0, 1.35f);
        resultText.setTextIsSelectable(true);
        resultText.setBackground(Ui.outlined(Ui.SURFACE2, Ui.STROKE, this, 14));
        int rp = dp(12);
        resultText.setPadding(rp, rp, rp, rp);
        resultText.setVisibility(View.GONE);
        LinearLayout.LayoutParams rlp = Ui.lpMatchWrap();
        rlp.topMargin = dp(10);
        content.addView(resultText, rlp);

        if (custom) {
            chatEt = ltrField(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
            chatEt.setHint(Provider.DEFAULT_CHAT_PATH);
            chatEt.setText(provider.chatPath);
            content.addView(field("مسیر درخواست چت", chatEt, "اگر سرویس تو مسیر متفاوتی دارد اینجا بنویس؛ وگرنه /chat/completions بماند."));

            modelsEt = ltrField(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
            modelsEt.setHint(Provider.DEFAULT_MODELS_PATH);
            modelsEt.setText(provider.modelsPath);
            content.addView(field("مسیر فهرست مدل‌ها", modelsEt, "اگر سرویس تو endpoint دیگری برای مدل‌ها دارد اینجا بنویس؛ وگرنه /models بماند."));
        }

        saveActiveBtn = Ui.button(this, "ذخیره و انتخاب به‌عنوان فعال", 0);
        saveActiveBtn.setOnClickListener(v -> save(true));
        LinearLayout.LayoutParams salp = Ui.lpMatchWrap();
        salp.topMargin = dp(18);
        content.addView(saveActiveBtn, salp);

        saveBtn = Ui.button(this, "ذخیره", 1);
        saveBtn.setOnClickListener(v -> save(false));
        LinearLayout.LayoutParams slp = Ui.lpMatchWrap();
        slp.topMargin = dp(8);
        content.addView(saveBtn, slp);

        if (custom && !isNew) {
            deleteBtn = Ui.button(this, "حذف این ارائه‌دهنده", 2);
            deleteBtn.setOnClickListener(v -> confirmDelete());
            LinearLayout.LayoutParams dlp = Ui.lpMatchWrap();
            dlp.topMargin = dp(8);
            content.addView(deleteBtn, dlp);
        }

        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);
    }

    private EditText ltrField(int inputType) {
        EditText e = Ui.boxedField(this, "");
        e.setInputType(inputType);
        e.setSingleLine(true);
        e.setTextDirection(View.TEXT_DIRECTION_LTR);
        e.setGravity(Gravity.LEFT | Gravity.CENTER_VERTICAL);
        return e;
    }

    private View field(String label, EditText et, String helper) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        TextView l = Ui.text(this, label, 12.5f, Ui.MUTED, true);
        box.addView(l, Ui.lpMatchWrap());
        LinearLayout.LayoutParams elp = Ui.lpMatchWrap();
        elp.topMargin = dp(6);
        box.addView(et, elp);
        if (helper != null) {
            TextView h = Ui.text(this, helper, 12, Ui.HINT, false);
            h.setLineSpacing(0, 1.3f);
            LinearLayout.LayoutParams hlp = Ui.lpMatchWrap();
            hlp.topMargin = dp(6);
            box.addView(h, hlp);
        }
        LinearLayout.LayoutParams blp = Ui.lpMatchWrap();
        blp.topMargin = dp(14);
        box.setLayoutParams(blp);
        return box;
    }

    private void refreshKeyHint() {
        if (keyEt == null) return;
        String stored = vault.getSecret(PromptPanelView.secretName(provider.id));
        boolean has = stored != null && !stored.isEmpty();
        if (has) {
            keyEt.setHint("ذخیره شده " + vault.mask(stored) + " — برای تغییر، کلید جدید را وارد کنید");
        } else {
            keyEt.setHint(Provider.KIND_CUSTOM.equals(provider.kind) ? "کلید API (برای سرویس محلی اختیاری است)" : "کلید API");
        }
        if (clearKeyBtn != null) clearKeyBtn.setVisibility(has ? View.VISIBLE : View.GONE);
    }

    private String typedKey() {
        return keyEt == null ? "" : keyEt.getText().toString().trim();
    }

    private String effectiveKey() {
        String t = typedKey();
        if (!t.isEmpty()) return t;
        return vault.getSecret(PromptPanelView.secretName(provider.id));
    }

    /** Builds a Provider from the form. Returns null and shows an error when invalid. */
    private Provider collect(boolean requireModel, boolean requireKey) {
        Provider p = new Provider();
        p.id = provider.id;
        p.kind = provider.kind;
        if (nameEt != null) p.name = nameEt.getText().toString().trim();
        else p.name = provider.name;
        p.baseUrl = baseEt.getText().toString().trim();
        p.modelId = modelEt.getText().toString().trim();
        p.chatPath = chatEt == null ? provider.chatPath : chatEt.getText().toString().trim();
        p.modelsPath = modelsEt == null ? provider.modelsPath : modelsEt.getText().toString().trim();
        if (p.chatPath == null || p.chatPath.isEmpty()) p.chatPath = Provider.DEFAULT_CHAT_PATH;
        if (p.modelsPath == null || p.modelsPath.isEmpty()) p.modelsPath = Provider.DEFAULT_MODELS_PATH;

        if (Provider.KIND_CUSTOM.equals(p.kind) && (p.name == null || p.name.isEmpty())) {
            showResult("نام سرویس را وارد کن.", Ui.DANGER);
            return null;
        }
        if (p.baseUrl.isEmpty()) {
            showResult("آدرس سرور (Base URL) را وارد کن.", Ui.DANGER);
            return null;
        }
        if (!p.baseUrl.startsWith("https://")) {
            showResult("آدرس سرور باید با https:// شروع شود. اتصال ناامن (http) پشتیبانی نمی‌شود.", Ui.DANGER);
            return null;
        }
        if (requireModel && p.modelId.isEmpty()) {
            showResult("شناسه مدل (Model ID) را وارد کن یا از فهرست مدل‌ها انتخاب کن.", Ui.DANGER);
            return null;
        }
        if (requireKey && !Provider.KIND_CUSTOM.equals(p.kind) && effectiveKey().isEmpty()) {
            showResult("کلید API را وارد کن.", Ui.DANGER);
            return null;
        }
        return p;
    }

    private void showResult(String text, int color) {
        resultText.setText(text);
        resultText.setTextColor(color);
        resultText.setVisibility(View.VISIBLE);
    }

    private void setBusy(boolean b) {
        busy = b;
        Ui.setButtonEnabled(fetchBtn, !b);
        Ui.setButtonEnabled(testBtn, !b);
        Ui.setButtonEnabled(saveBtn, !b);
        Ui.setButtonEnabled(saveActiveBtn, !b);
        if (deleteBtn != null) Ui.setButtonEnabled(deleteBtn, !b);
    }

    private void fetchModels() {
        if (busy) return;
        Provider p = collect(false, false);
        if (p == null) return;
        final String key = effectiveKey();
        setBusy(true);
        showResult("در حال دریافت فهرست مدل‌ها از API…", Ui.MUTED);
        final Provider fp = p;
        exec.execute(() -> {
            try {
                final List<ModelInfo> list = AiClient.listModels(fp, key);
                sortModels(list);
                main.post(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    setBusy(false);
                    if (list.isEmpty()) {
                        showResult("API فهرست مدل‌ها را خالی برگرداند. شناسه مدل را دستی وارد کن.", Ui.WARN);
                        return;
                    }
                    showResult(list.size() + " مدل از API دریافت شد. یکی را از فهرست انتخاب کن یا شناسه را دستی بنویس.", Ui.OK);
                    showModelDialog(list);
                });
            } catch (final AiException e) {
                main.post(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    setBusy(false);
                    showResult(e.userMessage(), Ui.DANGER);
                });
            } catch (final Throwable t) {
                main.post(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    setBusy(false);
                    showResult("خطای غیرمنتظره: " + String.valueOf(t.getMessage()), Ui.DANGER);
                });
            }
        });
    }

    private void sortModels(List<ModelInfo> list) {
        Collections.sort(list, new Comparator<ModelInfo>() {
            @Override
            public int compare(ModelInfo a, ModelInfo b) {
                int ra = rank(a);
                int rb = rank(b);
                if (ra != rb) return ra - rb;
                return a.name.toLowerCase(Locale.ROOT).compareTo(b.name.toLowerCase(Locale.ROOT));
            }

            private int rank(ModelInfo m) {
                if ("openrouter/free".equals(m.id)) return 0;
                if (m.free == ModelInfo.FREE_YES) return 1;
                if (m.free == ModelInfo.FREE_UNKNOWN) return 2;
                return 3;
            }
        });
    }

    private void testConnection() {
        if (busy) return;
        Provider p = collect(false, true);
        if (p == null) return;
        final String key = effectiveKey();
        final String model = p.modelId;
        setBusy(true);
        showResult("در حال آزمایش اتصال به سرور…", Ui.MUTED);
        final Provider fp = p;
        exec.execute(() -> {
            try {
                final String msg = AiClient.testConnection(fp, key, model);
                main.post(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    setBusy(false);
                    showResult(msg, Ui.OK);
                });
            } catch (final AiException e) {
                main.post(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    setBusy(false);
                    showResult(e.userMessage(), Ui.DANGER);
                });
            } catch (final Throwable t) {
                main.post(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    setBusy(false);
                    showResult("خطای غیرمنتظره: " + String.valueOf(t.getMessage()), Ui.DANGER);
                });
            }
        });
    }

    private void save(boolean activate) {
        if (busy) return;
        Provider p = collect(true, true);
        if (p == null) return;
        String typed = typedKey();
        if (!typed.isEmpty()) {
            boolean saved = vault.putSecret(PromptPanelView.secretName(p.id), typed);
            if (!saved) {
                showResult("کلید API ذخیره نشد (خطای Keystore دستگاه). دوباره تلاش کن.", Ui.DANGER);
                return;
            }
        }
        store.upsertProvider(p);
        if (activate || isNew) {
            store.setActiveProvider(p.id);
        }
        Ui.toast(this, "ذخیره شد ✓");
        finish();
    }

    private void confirmDelete() {
        new AlertDialog.Builder(this)
                .setTitle("حذف ارائه‌دهنده")
                .setMessage("ارائه‌دهنده «" + provider.displayName() + "» و کلید API آن حذف شود؟")
                .setPositiveButton("حذف", (d, w) -> {
                    store.deleteProvider(provider.id);
                    vault.putSecret(PromptPanelView.secretName(provider.id), "");
                    Ui.toast(this, "ارائه‌دهنده حذف شد.");
                    finish();
                })
                .setNegativeButton("انصراف", null)
                .show();
    }

    // ------------------------------------------------------------ model picker

    private void showModelDialog(final List<ModelInfo> all) {
        final List<ModelInfo> filtered = new ArrayList<>(all);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        box.setPadding(dp(16), dp(8), dp(16), dp(4));

        final EditText search = Ui.boxedField(this, "جستجو بر اساس نام یا شناسه مدل…");
        box.addView(search, Ui.lpMatchWrap());

        TextView legend = Ui.text(this, "برچسب قیمت از پاسخ لحظه‌ای API می‌آید و تضمینی برای رایگان ماندن نیست.", 11.5f, Ui.HINT, false);
        legend.setLineSpacing(0, 1.25f);
        LinearLayout.LayoutParams llp = Ui.lpMatchWrap();
        llp.topMargin = dp(6);
        box.addView(legend, llp);

        final ListView listView = new ListView(this);
        listView.setDivider(null);
        listView.setDividerHeight(0);
        LinearLayout.LayoutParams lvlp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(360));
        lvlp.topMargin = dp(8);
        box.addView(listView, lvlp);

        final String selectedId = modelEt.getText().toString().trim();
        final BaseAdapter adapter = new BaseAdapter() {
            @Override
            public int getCount() {
                return filtered.size();
            }

            @Override
            public Object getItem(int position) {
                return filtered.get(position);
            }

            @Override
            public long getItemId(int position) {
                return position;
            }

            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                ModelInfo m = filtered.get(position);
                LinearLayout row = new LinearLayout(ProviderActivity.this);
                row.setOrientation(LinearLayout.VERTICAL);
                row.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
                row.setPadding(dp(10), dp(10), dp(10), dp(10));
                row.setBackground(Ui.ripple(Ui.outlined(Ui.SURFACE, Ui.STROKE, ProviderActivity.this, 14)));

                LinearLayout titleRow = Ui.row(ProviderActivity.this);
                titleRow.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
                TextView name = Ui.text(ProviderActivity.this, m.name, 14.5f, Ui.TEXT, true);
                name.setSingleLine(true);
                name.setEllipsize(android.text.TextUtils.TruncateAt.END);
                titleRow.addView(name, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
                if (m.id.equals(selectedId)) {
                    titleRow.addView(Ui.badge(ProviderActivity.this, "انتخاب‌شده", 0x337C5CFF, 0xFFC9BEFF));
                }
                row.addView(titleRow, Ui.lpMatchWrap());

                TextView id = Ui.text(ProviderActivity.this, m.id, 12, Ui.MUTED, false);
                id.setSingleLine(true);
                id.setEllipsize(android.text.TextUtils.TruncateAt.END);
                id.setTextDirection(View.TEXT_DIRECTION_LTR);
                id.setGravity(Gravity.LEFT);
                LinearLayout.LayoutParams ilp = Ui.lpMatchWrap();
                ilp.topMargin = dp(4);
                row.addView(id, ilp);

                String meta = m.freeLabel();
                if (m.contextLength > 0) meta += "  ·  Context: " + m.contextLength;
                int metaColor = m.free == ModelInfo.FREE_YES ? Ui.OK : (m.free == ModelInfo.FREE_NO ? Ui.MUTED : Ui.WARN);
                TextView metaTv = Ui.text(ProviderActivity.this, meta, 11.5f, metaColor, false);
                LinearLayout.LayoutParams mlp = Ui.lpMatchWrap();
                mlp.topMargin = dp(4);
                row.addView(metaTv, mlp);

                row.setLayoutParams(new ListView.LayoutParams(ListView.LayoutParams.MATCH_PARENT, ListView.LayoutParams.WRAP_CONTENT));
                return row;
            }
        };
        listView.setAdapter(adapter);

        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                String q = s.toString().trim().toLowerCase(Locale.ROOT);
                filtered.clear();
                if (q.isEmpty()) {
                    filtered.addAll(all);
                } else {
                    for (ModelInfo m : all) {
                        if (m.id.toLowerCase(Locale.ROOT).contains(q) || m.name.toLowerCase(Locale.ROOT).contains(q)) {
                            filtered.add(m);
                        }
                    }
                }
                adapter.notifyDataSetChanged();
            }
        });

        final AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("انتخاب مدل (" + all.size() + " مدل)")
                .setView(box)
                .setNegativeButton("بستن", null)
                .create();
        listView.setOnItemClickListener((parent, view, position, id) -> {
            ModelInfo m = filtered.get(position);
            modelEt.setText(m.id);
            Ui.toast(this, "مدل انتخاب شد؛ برای ذخیره، «ذخیره» را بزن.");
            dialog.dismiss();
        });
        dialog.setOnShowListener(d -> {
            if (dialog.getWindow() != null) {
                int w = (int) (getResources().getDisplayMetrics().widthPixels * 0.94f);
                dialog.getWindow().setLayout(w, ViewGroup.LayoutParams.WRAP_CONTENT);
            }
        });
        dialog.show();
    }

    @Override
    protected void onDestroy() {
        exec.shutdownNow();
        main.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}
