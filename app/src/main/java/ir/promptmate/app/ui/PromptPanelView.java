package ir.promptmate.app.ui;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import ir.promptmate.app.R;
import ir.promptmate.app.ai.AiClient;
import ir.promptmate.app.ai.AiException;
import ir.promptmate.app.ai.Clarification;
import ir.promptmate.app.ai.PromptEngine;
import ir.promptmate.app.ai.Provider;
import ir.promptmate.app.data.SettingsStore;
import ir.promptmate.app.security.SecretVault;

/**
 * The main prompt-making panel. It is used on the home screen and inside the floating window,
 * so the two share exactly the same logic and look.
 */
public class PromptPanelView extends LinearLayout {
    public interface Host {
        void onOpenSettings();

        void onMicPermissionNeeded();

        void onShare(String text);

        void onToast(String text);

        default void onPromptSaved() {
        }
    }

    private static final String COPY_LABEL = "کپی پرامپت";

    private final Context ctx;
    private final boolean overlay;
    private final Host host;
    private final SettingsStore store;
    private final SecretVault vault;
    private final ExecutorService exec = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Map<String, TextView> detailChips = new LinkedHashMap<>();

    private EditText input;
    private EditText resultText;
    private LinearLayout inputCard;
    private LinearLayout resultBox;
    private LinearLayout errorBox;
    private LinearLayout progressBox;
    private TextView modelChip;
    private TextView buildBtn;
    private TextView micBtn;
    private TextView copyBtn;
    private TextView shareBtn;
    private TextView regenBtn;
    private TextView errorText;
    private TextView settingsLink;
    private ProgressBar progress;
    private TextView progressLabel;
    private LinearLayout clarifyBox;
    private LinearLayout clarifyQuestions;
    private TextView clarifyToggle;

    private String detail;
    private boolean clarifyOn;
    private boolean busy = false;
    private List<Clarification.Question> pendingQuestions;
    private String[] selectedOption;
    private List<TextView[]> clarifyOptionViews;
    private List<String[]> clarifyOptionValues;
    private List<Clarification.Answer> lastAnswers;
    private String lastAnswersRequest;

    private SpeechRecognizer recognizer;
    private boolean listening = false;
    private boolean cancelledByUser = false;

    public PromptPanelView(Context ctx, boolean overlay, Host host) {
        super(ctx);
        this.ctx = ctx;
        this.overlay = overlay;
        this.host = host;
        this.store = new SettingsStore(ctx);
        this.vault = new SecretVault(ctx);
        this.detail = store.detail();
        this.clarifyOn = store.clarify();
        setOrientation(VERTICAL);
        setLayoutDirection(LAYOUT_DIRECTION_RTL);
        buildUi();
        refreshModelChip();
    }

    private int d(float v) {
        return Ui.dp(ctx, v);
    }

    // ------------------------------------------------------------------- UI

    private void buildUi() {
        // Model bar: quiet, one line, tap to change the model in settings.
        LinearLayout modelBar = Ui.row(ctx);
        modelBar.setLayoutDirection(LAYOUT_DIRECTION_RTL);
        modelBar.setBackground(Ui.ripple(Ui.outlined(Ui.SURFACE, Ui.STROKE_SOFT, ctx, 16)));
        modelBar.setPadding(d(12), d(10), d(12), d(10));
        modelBar.setClickable(true);
        modelBar.setFocusable(true);

        View dot = new View(ctx);
        dot.setBackground(Ui.solid(Ui.ACCENT, ctx, 500));
        modelBar.addView(dot, new LinearLayout.LayoutParams(d(7), d(7)));

        modelChip = Ui.text(ctx, "", 12.5f, Ui.TEXT, true);
        modelChip.setSingleLine(true);
        modelChip.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams chipLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        chipLp.setMarginStart(d(9));
        chipLp.setMarginEnd(d(9));
        modelBar.addView(modelChip, chipLp);

        TextView change = Ui.text(ctx, "تغییر", 12, Ui.ACCENT_TEXT, true);
        modelBar.addView(change);
        modelBar.setOnClickListener(v -> host.onOpenSettings());
        addView(modelBar, Ui.lpMatchWrap());

        addView(Ui.space(ctx, 12));

        // Input card: text area + actions + detail chips in one calm surface.
        inputCard = new LinearLayout(ctx);
        inputCard.setOrientation(VERTICAL);
        inputCard.setLayoutDirection(LAYOUT_DIRECTION_RTL);
        inputCard.setBackground(Ui.outlined(Ui.SURFACE, Ui.STROKE, ctx, 26));

        input = new EditText(ctx);
        input.setHint("چه چیزی می‌خواهی بسازی؟\nمثلاً: «یک پرامپت برای نوشتن متن معرفی محصول»");
        input.setHintTextColor(Ui.HINT);
        input.setTextColor(Ui.TEXT);
        input.setTextSize(16);
        input.setBackground(null);
        input.setPadding(d(16), d(16), d(16), d(6));
        input.setGravity(Gravity.TOP | Gravity.START);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        input.setMinLines(3);
        input.setMaxLines(8);
        input.setLineSpacing(0, 1.25f);
        input.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        inputCard.addView(input, Ui.lpMatchWrap());

        View div1 = new View(ctx);
        div1.setBackgroundColor(Ui.STROKE_SOFT);
        LinearLayout.LayoutParams divLp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, d(1)));
        divLp.setMarginStart(d(14));
        divLp.setMarginEnd(d(14));
        divLp.topMargin = d(4);
        inputCard.addView(div1, divLp);

        // Mic + build row
        LinearLayout actionRow = Ui.row(ctx);
        actionRow.setLayoutDirection(LAYOUT_DIRECTION_RTL);
        actionRow.setPadding(d(12), d(10), d(12), d(4));

        micBtn = Ui.pill(ctx, "میکروفون", false);
        micBtn.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_mic, 0, 0, 0);
        micBtn.setCompoundDrawablePadding(d(6));
        micBtn.setPadding(d(14), d(12), d(14), d(12));
        micBtn.setOnClickListener(v -> onMicClick());

        buildBtn = Ui.button(ctx, "ساخت پرامپت", 0);
        buildBtn.setOnClickListener(v -> build());

        LinearLayout.LayoutParams micLp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        LinearLayout.LayoutParams buildLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        buildLp.setMarginStart(d(8));
        actionRow.addView(micBtn, micLp);
        actionRow.addView(buildBtn, buildLp);
        inputCard.addView(actionRow, Ui.lpMatchWrap());

        // Detail level row: quiet segmented chips
        LinearLayout detailRow = Ui.row(ctx);
        detailRow.setLayoutDirection(LAYOUT_DIRECTION_RTL);
        detailRow.setPadding(d(14), d(6), d(12), d(10));
        detailRow.addView(Ui.overline(ctx, "جزئیات"));
        addDetailChip(detailRow, PromptEngine.DETAIL_SHORT, "کوتاه");
        addDetailChip(detailRow, PromptEngine.DETAIL_BALANCED, "متعادل");
        addDetailChip(detailRow, PromptEngine.DETAIL_DETAILED, "مفصل");
        inputCard.addView(detailRow, Ui.lpMatchWrap());

        // Clarifying questions toggle: on by default, short questions with options.
        LinearLayout clarifyRow = Ui.row(ctx);
        clarifyRow.setLayoutDirection(LAYOUT_DIRECTION_RTL);
        clarifyRow.setPadding(d(14), 0, d(12), d(10));
        clarifyToggle = Ui.seg(ctx, "سؤال شفاف‌ساز", clarifyOn);
        clarifyToggle.setOnClickListener(v -> toggleClarify());
        clarifyRow.addView(clarifyToggle);
        TextView clarifyHint = Ui.text(ctx, "چند سؤال کوتاه با گزینه، برای پرامپت دقیق‌تر", 11, Ui.HINT, false);
        LinearLayout.LayoutParams chlp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        chlp.setMarginStart(d(8));
        clarifyRow.addView(clarifyHint, chlp);
        inputCard.addView(clarifyRow, Ui.lpMatchWrap());

        addView(inputCard, Ui.lpMatchWrap());

        clarifyBox = buildClarifyBox();
        addView(clarifyBox, Ui.lpTop(d(12)));

        // Error box
        errorBox = new LinearLayout(ctx);
        errorBox.setOrientation(VERTICAL);
        errorBox.setLayoutDirection(LAYOUT_DIRECTION_RTL);
        errorBox.setBackground(Ui.outlined(Ui.DANGER_SOFT, Ui.DANGER_STROKE, ctx, 18));
        int ep = d(14);
        errorBox.setPadding(ep, ep, ep, ep);
        errorBox.setVisibility(GONE);
        TextView errLabel = Ui.overline(ctx, "خطا");
        errLabel.setTextColor(Ui.DANGER);
        errorBox.addView(errLabel, Ui.lpMatchWrap());
        errorText = Ui.text(ctx, "", 13.5f, Ui.TEXT, false);
        errorText.setLineSpacing(0, 1.35f);
        LinearLayout.LayoutParams etlp = Ui.lpMatchWrap();
        etlp.topMargin = d(6);
        errorBox.addView(errorText, etlp);
        settingsLink = Ui.text(ctx, "رفتن به تنظیمات ›", 13, Ui.ACCENT_TEXT, true);
        settingsLink.setPadding(0, d(10), 0, 0);
        settingsLink.setVisibility(GONE);
        settingsLink.setOnClickListener(v -> host.onOpenSettings());
        errorBox.addView(settingsLink, Ui.lpMatchWrap());
        addView(errorBox, Ui.lpTop(d(12)));

        // Progress
        progressBox = new LinearLayout(ctx);
        progressBox.setOrientation(VERTICAL);
        progressBox.setLayoutDirection(LAYOUT_DIRECTION_RTL);
        progressBox.setVisibility(GONE);
        progress = new ProgressBar(ctx, null, android.R.attr.progressBarStyleHorizontal);
        progress.setIndeterminate(true);
        progress.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(Ui.ACCENT));
        progressBox.addView(progress, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, d(4)));
        progressLabel = Ui.text(ctx, "در حال ساخت پرامپت…", 12, Ui.MUTED, false);
        progressLabel.setPadding(0, d(8), 0, 0);
        progressBox.addView(progressLabel, Ui.lpMatchWrap());
        addView(progressBox, Ui.lpTop(d(14)));

        // Result card
        resultBox = new LinearLayout(ctx);
        resultBox.setOrientation(VERTICAL);
        resultBox.setLayoutDirection(LAYOUT_DIRECTION_RTL);
        resultBox.setBackground(Ui.outlined(Ui.SURFACE, Ui.STROKE, ctx, 26));
        int rcp = d(14);
        resultBox.setPadding(rcp, rcp, rcp, rcp);
        resultBox.setVisibility(GONE);

        LinearLayout resHeader = Ui.row(ctx);
        resHeader.setLayoutDirection(LAYOUT_DIRECTION_RTL);
        resHeader.addView(Ui.text(ctx, "پرامپت نهایی", 15, Ui.TEXT, true));
        View sp = new View(ctx);
        resHeader.addView(sp, new LinearLayout.LayoutParams(0, 1, 1f));
        resHeader.addView(Ui.badge(ctx, "قابل ویرایش", Ui.SURFACE2, Ui.MUTED));
        resultBox.addView(resHeader, Ui.lpMatchWrap());

        resultText = new EditText(ctx);
        resultText.setTextColor(Ui.TEXT);
        resultText.setTextSize(15);
        resultText.setBackground(Ui.fieldBg(ctx, Ui.SURFACE2, 16));
        int rp = d(14);
        resultText.setPadding(rp, rp, rp, rp);
        resultText.setGravity(Gravity.TOP | Gravity.START);
        resultText.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        resultText.setMinLines(5);
        resultText.setMaxLines(14);
        resultText.setLineSpacing(0, 1.35f);
        resultText.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        LinearLayout.LayoutParams rtlp = Ui.lpMatchWrap();
        rtlp.topMargin = d(12);
        resultBox.addView(resultText, rtlp);

        LinearLayout row1 = Ui.row(ctx);
        row1.setLayoutDirection(LAYOUT_DIRECTION_RTL);
        copyBtn = Ui.button(ctx, COPY_LABEL, 0);
        copyBtn.setTextSize(14.5f);
        copyBtn.setOnClickListener(v -> onCopy());
        shareBtn = Ui.button(ctx, "اشتراک‌گذاری", 1);
        shareBtn.setTextSize(14.5f);
        shareBtn.setOnClickListener(v -> {
            String t = resultText.getText().toString().trim();
            if (t.isEmpty()) return;
            host.onShare(t);
        });
        LinearLayout.LayoutParams b1 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.15f);
        LinearLayout.LayoutParams b2 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        b2.setMarginStart(d(8));
        row1.addView(copyBtn, b1);
        row1.addView(shareBtn, b2);
        resultBox.addView(row1, Ui.lpTop(d(12)));

        LinearLayout row2 = Ui.row(ctx);
        row2.setLayoutDirection(LAYOUT_DIRECTION_RTL);
        regenBtn = Ui.button(ctx, "تولید مجدد", 1);
        regenBtn.setTextSize(13.5f);
        regenBtn.setOnClickListener(v -> regen());
        TextView editBtn = Ui.button(ctx, "ویرایش درخواست", 1);
        editBtn.setTextSize(13.5f);
        editBtn.setOnClickListener(v -> backToInput());
        LinearLayout.LayoutParams b3 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        LinearLayout.LayoutParams b4 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        b4.setMarginStart(d(8));
        row2.addView(regenBtn, b3);
        row2.addView(editBtn, b4);
        resultBox.addView(row2, Ui.lpTop(d(8)));

        addView(resultBox, Ui.lpTop(d(16)));
    }

    private void addDetailChip(LinearLayout parent, String code, String label) {
        TextView tv = Ui.seg(ctx, label, code.equals(detail));
        tv.setTag(code);
        tv.setOnClickListener(v -> selectDetail(code));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMarginStart(d(2));
        parent.addView(tv, lp);
        detailChips.put(code, tv);
    }

    private void selectDetail(String code) {
        detail = code;
        store.setDetail(code);
        for (Map.Entry<String, TextView> e : detailChips.entrySet()) {
            Ui.styleSeg(e.getValue(), e.getKey().equals(code), ctx);
        }
        if (!busy && resultBox.getVisibility() == VISIBLE) {
            host.onToast("سطح جزئیات تغییر کرد. برای اعمال، «تولید مجدد» را بزنید.");
        }
    }

    // ---------------------------------------------------- clarifying questions

    private void toggleClarify() {
        clarifyOn = !clarifyOn;
        store.setClarify(clarifyOn);
        Ui.styleSeg(clarifyToggle, clarifyOn, ctx);
        if (!clarifyOn) hideClarify();
    }

    private LinearLayout buildClarifyBox() {
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(VERTICAL);
        box.setLayoutDirection(LAYOUT_DIRECTION_RTL);
        box.setBackground(Ui.outlined(Ui.SURFACE, Ui.STROKE, ctx, 26));
        int p = d(14);
        box.setPadding(p, p, p, p);
        box.setVisibility(GONE);

        box.addView(Ui.text(ctx, "چند سؤال کوتاه", 15, Ui.TEXT, true), Ui.lpMatchWrap());
        TextView sub = Ui.text(ctx, "برای پرامپت دقیق‌تر و خاص‌تر. یک گزینه را بزن؛ اگر جوابی نداری «خودت تصمیم بگیر» را انتخاب کن.", 12, Ui.MUTED, false);
        sub.setLineSpacing(0, 1.3f);
        LinearLayout.LayoutParams slp = Ui.lpMatchWrap();
        slp.topMargin = d(4);
        box.addView(sub, slp);

        clarifyQuestions = new LinearLayout(ctx);
        clarifyQuestions.setOrientation(VERTICAL);
        clarifyQuestions.setLayoutDirection(LAYOUT_DIRECTION_RTL);
        LinearLayout.LayoutParams qlp = Ui.lpMatchWrap();
        qlp.topMargin = d(10);
        box.addView(clarifyQuestions, qlp);

        LinearLayout actions = Ui.row(ctx);
        actions.setLayoutDirection(LAYOUT_DIRECTION_RTL);
        TextView go = Ui.button(ctx, "ساخت پرامپت", 0);
        go.setTextSize(14.5f);
        go.setOnClickListener(v -> submitClarify());
        TextView skip = Ui.button(ctx, "بدون پاسخ", 1);
        skip.setTextSize(14f);
        skip.setOnClickListener(v -> skipClarify());
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.3f);
        LinearLayout.LayoutParams sklp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        sklp.setMarginStart(d(8));
        actions.addView(go, glp);
        actions.addView(skip, sklp);
        LinearLayout.LayoutParams alp = Ui.lpMatchWrap();
        alp.topMargin = d(12);
        box.addView(actions, alp);
        return box;
    }

    private void showClarify(Clarification c) {
        clarifyQuestions.removeAllViews();
        clarifyOptionViews = new ArrayList<>();
        clarifyOptionValues = new ArrayList<>();
        selectedOption = new String[c.questions.size()];
        for (int i = 0; i < c.questions.size(); i++) {
            final int qi = i;
            Clarification.Question q = c.questions.get(i);
            TextView qt = Ui.text(ctx, q.text, 14, Ui.TEXT, true);
            qt.setLineSpacing(0, 1.3f);
            LinearLayout.LayoutParams qlp = Ui.lpMatchWrap();
            qlp.topMargin = i == 0 ? 0 : d(14);
            clarifyQuestions.addView(qt, qlp);

            List<String> values = new ArrayList<>(q.options);
            values.add(null); // "خودت تصمیم بگیر" = the user leaves this choice to the model
            LinearLayout opts = new LinearLayout(ctx);
            opts.setOrientation(VERTICAL);
            opts.setLayoutDirection(LAYOUT_DIRECTION_RTL);
            TextView[] views = new TextView[values.size()];
            String[] vals = new String[values.size()];
            for (int j = 0; j < values.size(); j++) {
                final String val = values.get(j);
                String label = val == null ? "خودت تصمیم بگیر" : val;
                TextView opt = Ui.text(ctx, label, 13.5f, Ui.TEXT, false);
                opt.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
                opt.setPadding(d(12), d(11), d(12), d(11));
                opt.setLineSpacing(0, 1.2f);
                opt.setClickable(true);
                opt.setFocusable(true);
                styleOption(opt, false);
                opt.setOnClickListener(v -> selectOption(qi, val));
                LinearLayout.LayoutParams olp = Ui.lpMatchWrap();
                olp.topMargin = d(6);
                opts.addView(opt, olp);
                views[j] = opt;
                vals[j] = val;
            }
            clarifyOptionViews.add(views);
            clarifyOptionValues.add(vals);
            LinearLayout.LayoutParams blp = Ui.lpMatchWrap();
            blp.topMargin = d(8);
            clarifyQuestions.addView(opts, blp);
        }
        clarifyBox.setVisibility(VISIBLE);
        resultBox.setVisibility(GONE);
    }

    private void selectOption(int qi, String val) {
        if (selectedOption == null || qi >= selectedOption.length) return;
        selectedOption[qi] = val;
        TextView[] views = clarifyOptionViews.get(qi);
        String[] vals = clarifyOptionValues.get(qi);
        for (int j = 0; j < views.length; j++) {
            boolean selected = vals[j] == null ? val == null : vals[j].equals(val);
            styleOption(views[j], selected);
        }
    }

    private void styleOption(TextView tv, boolean selected) {
        tv.setBackground(Ui.ripple(selected
                ? Ui.outlined(Ui.ACCENT_SOFT, Ui.ACCENT, ctx, 14)
                : Ui.outlined(Ui.SURFACE2, Ui.STROKE, ctx, 14)));
        tv.setTextColor(selected ? Ui.ACCENT_TEXT : Ui.TEXT);
        tv.setTypeface(Typeface.create("sans-serif", selected ? Typeface.BOLD : Typeface.NORMAL));
    }

    private void hideClarify() {
        pendingQuestions = null;
        selectedOption = null;
        if (clarifyBox != null) clarifyBox.setVisibility(GONE);
    }

    private void submitClarify() {
        if (busy) return;
        String req = input.getText().toString().trim();
        if (req.isEmpty()) {
            host.onToast("اول خواسته‌ات را بنویس.");
            return;
        }
        List<Clarification.Answer> answers = new ArrayList<>();
        if (pendingQuestions != null && selectedOption != null) {
            for (int i = 0; i < pendingQuestions.size() && i < selectedOption.length; i++) {
                if (selectedOption[i] != null) {
                    answers.add(new Clarification.Answer(pendingQuestions.get(i).text, selectedOption[i]));
                }
            }
        }
        startFinal(req, answers);
    }

    private void skipClarify() {
        if (busy) return;
        String req = input.getText().toString().trim();
        if (req.isEmpty()) {
            host.onToast("اول خواسته‌ات را بنویس.");
            return;
        }
        startFinal(req, new ArrayList<Clarification.Answer>());
    }

    // ------------------------------------------------------------- public API

    public void refreshModelChip() {
        Provider p = store.activeProvider();
        String model = p.modelId == null || p.modelId.trim().isEmpty() ? "بدون مدل" : p.modelId.trim();
        modelChip.setText(p.displayName() + " · " + model);
    }

    public void loadHistory(String request, String prompt) {
        hideError();
        hideClarify();
        lastAnswers = null;
        lastAnswersRequest = null;
        setBusy(false);
        if (request != null) {
            input.setText(request);
            input.setSelection(input.getText().length());
        }
        inputCard.setVisibility(VISIBLE);
        if (prompt != null && !prompt.isEmpty()) {
            resultText.setText(prompt);
            resultBox.setVisibility(VISIBLE);
        } else {
            resultBox.setVisibility(GONE);
        }
    }

    public String getPromptText() {
        return resultText == null ? "" : resultText.getText().toString().trim();
    }

    public void onMicPermissionResult(boolean granted) {
        if (granted) startListening();
        else host.onToast("برای استفاده از میکروفون، مجوز ضبط صدا لازم است.");
    }

    // ---------------------------------------------------------------- actions

    private void onCopy() {
        String t = resultText.getText().toString().trim();
        if (t.isEmpty()) return;
        Ui.copyToClipboard(ctx, t);
        copyBtn.setText("کپی شد ✓");
        main.postDelayed(() -> {
            if (copyBtn != null) copyBtn.setText(COPY_LABEL);
        }, 1400);
    }

    private void backToInput() {
        hideError();
        hideClarify();
        resultBox.setVisibility(GONE);
        inputCard.setVisibility(VISIBLE);
        input.requestFocus();
        Ui.showKeyboard(input);
    }

    private void setBusy(boolean b) {
        busy = b;
        buildBtn.setEnabled(!b);
        buildBtn.setAlpha(b ? 0.6f : 1f);
        buildBtn.setText(b ? "در حال ساخت…" : "ساخت پرامپت");
        regenBtn.setEnabled(!b);
        regenBtn.setAlpha(b ? 0.6f : 1f);
        micBtn.setEnabled(!b);
        micBtn.setAlpha(b ? 0.6f : 1f);
        progressBox.setVisibility(b ? VISIBLE : GONE);
        if (b) {
            resultBox.setVisibility(GONE);
            if (progressLabel != null) progressLabel.setText("در حال ساخت پرامپت…");
        }
    }

    private void hideError() {
        errorBox.setVisibility(GONE);
        settingsLink.setVisibility(GONE);
    }

    private void showError(String msg, boolean showSettingsLink) {
        errorText.setText(msg);
        settingsLink.setVisibility(showSettingsLink ? VISIBLE : GONE);
        errorBox.setVisibility(VISIBLE);
    }

    /** Builds the prompt. A second tap while waiting is ignored, so no duplicate requests are sent. */
    public void build() {
        if (busy) return;
        final String req = input.getText().toString().trim();
        if (req.isEmpty()) {
            host.onToast("اول خواسته‌ات را بنویس.");
            input.requestFocus();
            return;
        }
        hideClarify();
        launch(req, null, clarifyOn);
    }

    /** Regenerates the prompt; reuses the answers that were already given for the same request. */
    private void regen() {
        if (busy) return;
        String req = input.getText().toString().trim();
        if (req.isEmpty()) {
            host.onToast("اول خواسته‌ات را بنویس.");
            input.requestFocus();
            return;
        }
        if (lastAnswers != null && lastAnswersRequest != null && req.equals(lastAnswersRequest)) {
            startFinal(req, lastAnswers);
        } else {
            build();
        }
    }

    private void startFinal(String req, List<Clarification.Answer> answers) {
        if (busy) return;
        hideClarify();
        launch(req, answers, false);
    }

    private void launch(final String req, final List<Clarification.Answer> answers, final boolean askClarify) {
        final Provider p = store.activeProvider();
        final String key = vault.getSecret(secretName(p.id));
        if (!Provider.KIND_CUSTOM.equals(p.kind) && key.isEmpty()) {
            showError("کلید API برای «" + p.displayName() + "» ثبت نشده است. در تنظیمات آن را وارد کنید.", true);
            return;
        }
        if (p.modelId == null || p.modelId.trim().isEmpty()) {
            showError("برای «" + p.displayName() + "» مدلی انتخاب نشده است. در تنظیمات یک مدل انتخاب یا وارد کنید.", true);
            return;
        }
        final String model = p.modelId.trim();
        final String lang = store.language();
        final String det = detail;

        hideError();
        setBusy(true);
        input.clearFocus();
        Ui.hideKeyboard(this);
        stopListening(false);

        exec.execute(() -> runBuild(p, key, model, req, lang, det, answers, askClarify));
    }

    private void postProgress(final String text) {
        main.post(() -> {
            if (!isDetached() && progressLabel != null) progressLabel.setText(text);
        });
    }

    private void runBuild(final Provider p, final String key, final String model, final String req,
                          final String lang, final String det, final List<Clarification.Answer> answers,
                          final boolean askClarify) {
        try {
            if (askClarify) {
                postProgress("در حال بررسی درخواست…");
                String rawQ = AiClient.chat(p, key, model,
                        PromptEngine.clarifySystemPrompt(lang),
                        PromptEngine.clarifyUserMessage(req, lang),
                        PromptEngine.CLARIFY_TEMPERATURE, PromptEngine.CLARIFY_MAX_TOKENS);
                final Clarification c = Clarification.parse(rawQ);
                if (c.needMore()) {
                    main.post(() -> {
                        if (isDetached()) return;
                        setBusy(false);
                        pendingQuestions = c.questions;
                        showClarify(c);
                    });
                    return;
                }
            }
            final boolean useAnswers = answers != null && !answers.isEmpty();
            postProgress("در حال ساخت پرامپت…");
            String system = PromptEngine.systemPrompt(lang, det);
            String user = useAnswers
                    ? PromptEngine.userMessageWithAnswers(req, lang, det, answers)
                    : PromptEngine.userMessage(req, lang, det);
            String raw = AiClient.chat(p, key, model, system, user, PromptEngine.TEMPERATURE, PromptEngine.maxTokens(det));
            final String cleaned = PromptEngine.cleanOutput(raw);
            if (cleaned.isEmpty()) {
                throw new AiException("پاسخ خالی از مدل دریافت شد. دوباره تلاش کنید یا مدل دیگری انتخاب کنید.");
            }
            main.post(() -> {
                if (isDetached()) return;
                setBusy(false);
                lastAnswers = useAnswers ? answers : null;
                lastAnswersRequest = useAnswers ? req : null;
                resultText.setText(cleaned);
                resultBox.setVisibility(VISIBLE);
                store.addHistory(req, cleaned, p.displayName() + " · " + p.kindLabel(), model);
                host.onPromptSaved();
            });
        } catch (final AiException e) {
            main.post(() -> {
                if (isDetached()) return;
                setBusy(false);
                boolean cfg = e.httpCode == 401 || e.httpCode == 403 || e.httpCode == 404 || e.httpCode == 400;
                showError(e.userMessage(), cfg);
            });
        } catch (final Throwable t) {
            main.post(() -> {
                if (isDetached()) return;
                setBusy(false);
                showError("خطای غیرمنتظره در ساخت پرامپت: " + String.valueOf(t.getMessage()), false);
            });
        }
    }

    private boolean isDetached() {
        return getWindowToken() == null && getParent() == null;
    }

    public static String secretName(String providerId) {
        return "api_key_" + providerId;
    }

    // ------------------------------------------------------------------- mic

    private boolean hasAudioPermission() {
        return ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
    }

    private void onMicClick() {
        if (busy) return;
        if (!hasAudioPermission()) {
            host.onMicPermissionNeeded();
            return;
        }
        if (listening) {
            stopListening(true);
        } else {
            startListening();
        }
    }

    public void startListening() {
        if (listening || busy || !hasAudioPermission()) return;
        if (!SpeechRecognizer.isRecognitionAvailable(ctx)) {
            host.onToast("سرویس تشخیص گفتار روی این دستگاه در دسترس نیست. متن را تایپ کنید.");
            return;
        }
        try {
            if (recognizer == null) {
                recognizer = SpeechRecognizer.createSpeechRecognizer(ctx);
                recognizer.setRecognitionListener(new RecognitionListener() {
                    @Override
                    public void onReadyForSpeech(Bundle params) {
                        micBtn.setText("در حال شنیدن…");
                    }

                    @Override
                    public void onBeginningOfSpeech() {
                    }

                    @Override
                    public void onRmsChanged(float rmsdB) {
                    }

                    @Override
                    public void onBufferReceived(byte[] buffer) {
                    }

                    @Override
                    public void onEndOfSpeech() {
                        if (listening) micBtn.setText("در حال پردازش…");
                    }

                    @Override
                    public void onError(int error) {
                        boolean wasCancelled = cancelledByUser;
                        setListeningUi(false);
                        if (wasCancelled) return;
                        host.onToast(speechErrorText(error));
                    }

                    @Override
                    public void onResults(Bundle results) {
                        setListeningUi(false);
                        ArrayList<String> list = results == null ? null : results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                        if (list == null || list.isEmpty() || list.get(0) == null || list.get(0).trim().isEmpty()) {
                            host.onToast("متنی از گفتار تشخیص داده نشد. دوباره تلاش کنید.");
                            return;
                        }
                        String text = list.get(0).trim();
                        input.setText(text);
                        input.setSelection(input.getText().length());
                        input.requestFocus();
                    }

                    @Override
                    public void onPartialResults(Bundle partialResults) {
                    }

                    @Override
                    public void onEvent(int eventType, Bundle params) {
                    }
                });
            }
            cancelledByUser = false;
            Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            String lang = store.language();
            if (PromptEngine.LANG_EN.equals(lang)) {
                i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-US");
            } else if (PromptEngine.LANG_FA.equals(lang)) {
                i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "fa-IR");
            }
            i.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false);
            i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);
            i.putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, ctx.getPackageName());
            setListeningUi(true);
            recognizer.startListening(i);
        } catch (Exception e) {
            setListeningUi(false);
            host.onToast("تشخیص گفتار روی این دستگاه در دسترس نیست. متن را تایپ کنید.");
        }
    }

    private void stopListening(boolean byUser) {
        if (!listening && recognizer == null) return;
        cancelledByUser = byUser;
        if (recognizer != null) {
            try {
                if (byUser) recognizer.cancel();
                else recognizer.stopListening();
            } catch (Exception ignored) {
            }
        }
        setListeningUi(false);
    }

    private void setListeningUi(boolean on) {
        listening = on;
        if (micBtn == null) return;
        micBtn.setText(on ? "در حال شنیدن…" : "میکروفون");
        Ui.stylePill(micBtn, on, ctx);
        micBtn.setTextColor(on ? 0xFFFFFFFF : Ui.MUTED);
    }

    private String speechErrorText(int error) {
        switch (error) {
            case SpeechRecognizer.ERROR_AUDIO:
                return "خطای ضبط صدا. دوباره تلاش کنید.";
            case SpeechRecognizer.ERROR_NETWORK:
            case SpeechRecognizer.ERROR_NETWORK_TIMEOUT:
                return "برای تشخیص گفتار، اینترنت لازم است.";
            case SpeechRecognizer.ERROR_NO_MATCH:
            case SpeechRecognizer.ERROR_SPEECH_TIMEOUT:
                return "صدایی شنیده نشد. دوباره تلاش کنید.";
            case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS:
                return "مجوز میکروفون داده نشده است.";
            case SpeechRecognizer.ERROR_RECOGNIZER_BUSY:
                return "سرویس تشخیص گفتار مشغول است. کمی بعد دوباره تلاش کنید.";
            case SpeechRecognizer.ERROR_SERVER:
                return "سرویس تشخیص گفتار پاسخ نداد. کمی بعد دوباره تلاش کنید.";
            default:
                if (error == 12 || error == 13) {
                    return "زبان فارسی برای تشخیص گفتار روی این دستگاه در دسترس نیست. بسته زبان را در تنظیمات گفتار Google نصب کنید یا متن را تایپ کنید.";
                }
                return "تشخیص گفتار ممکن نشد (" + error + "). متن را تایپ کنید.";
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        cancelledByUser = true;
        if (recognizer != null) {
            try {
                recognizer.cancel();
                recognizer.destroy();
            } catch (Exception ignored) {
            }
            recognizer = null;
        }
        listening = false;
        main.removeCallbacksAndMessages(null);
        exec.shutdownNow();
    }
}
