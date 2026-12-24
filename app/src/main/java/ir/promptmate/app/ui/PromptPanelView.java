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
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import ir.promptmate.app.R;
import ir.promptmate.app.ai.AiClient;
import ir.promptmate.app.ai.AiException;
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

    private String detail;
    private boolean busy = false;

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
        // Model row
        LinearLayout modelRow = Ui.row(ctx);
        modelRow.setLayoutDirection(LAYOUT_DIRECTION_RTL);
        TextView ml = Ui.text(ctx, "مدل فعال:", 12, Ui.MUTED, false);
        modelChip = Ui.pill(ctx, "", false);
        modelChip.setTextSize(12);
        modelChip.setSingleLine(true);
        modelChip.setEllipsize(TextUtils.TruncateAt.END);
        modelChip.setMaxWidth(d(260));
        modelChip.setPadding(d(12), d(6), d(12), d(6));
        modelChip.setOnClickListener(v -> host.onOpenSettings());
        LinearLayout.LayoutParams chipLp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        chipLp.setMarginStart(d(8));
        modelRow.addView(ml);
        modelRow.addView(modelChip, chipLp);
        addView(modelRow, Ui.lpMatchWrap());

        addView(Ui.space(ctx, 10));

        // Input card
        inputCard = new LinearLayout(ctx);
        inputCard.setOrientation(VERTICAL);
        inputCard.setBackground(Ui.outlined(Ui.SURFACE, Ui.STROKE, ctx, 22));
        int cp = d(14);
        inputCard.setPadding(cp, cp, cp, cp);

        input = new EditText(ctx);
        input.setHint("خواسته‌ات را اینجا بنویس…\nمثلاً: «یک پرامپت برای نوشتن متن معرفی محصول»");
        input.setHintTextColor(Ui.HINT);
        input.setTextColor(Ui.TEXT);
        input.setTextSize(16);
        input.setBackground(null);
        input.setPadding(0, 0, 0, 0);
        input.setGravity(Gravity.TOP | Gravity.START);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        input.setMinLines(4);
        input.setMaxLines(8);
        input.setLineSpacing(0, 1.2f);
        input.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        inputCard.addView(input, Ui.lpMatchWrap());

        addView(inputCard, Ui.lpMatchWrap());

        // Mic + build row
        LinearLayout actionRow = Ui.row(ctx);
        actionRow.setLayoutDirection(LAYOUT_DIRECTION_RTL);
        actionRow.setPadding(cp, d(10), cp, 0);

        micBtn = Ui.pill(ctx, "میکروفون", false);
        micBtn.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_mic, 0, 0, 0);
        micBtn.setCompoundDrawablePadding(d(6));
        micBtn.setPadding(d(14), d(11), d(14), d(11));
        micBtn.setOnClickListener(v -> onMicClick());

        buildBtn = Ui.button(ctx, "ساخت پرامپت", 0);
        buildBtn.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        buildBtn.setOnClickListener(v -> build());

        LinearLayout.LayoutParams micLp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        LinearLayout.LayoutParams buildLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        buildLp.setMarginStart(d(8));
        actionRow.addView(micBtn, micLp);
        actionRow.addView(buildBtn, buildLp);
        addView(actionRow, Ui.lpMatchWrap());

        // Detail level row
        LinearLayout detailRow = Ui.row(ctx);
        detailRow.setLayoutDirection(LAYOUT_DIRECTION_RTL);
        detailRow.setPadding(cp, d(8), cp, cp);
        detailRow.addView(Ui.text(ctx, "سطح جزئیات:", 12, Ui.MUTED, false));
        addDetailChip(detailRow, PromptEngine.DETAIL_SHORT, "کوتاه");
        addDetailChip(detailRow, PromptEngine.DETAIL_BALANCED, "متعادل");
        addDetailChip(detailRow, PromptEngine.DETAIL_DETAILED, "مفصل");
        addView(detailRow, Ui.lpMatchWrap());

        // Error box
        errorBox = new LinearLayout(ctx);
        errorBox.setOrientation(VERTICAL);
        errorBox.setLayoutDirection(LAYOUT_DIRECTION_RTL);
        errorBox.setBackground(Ui.outlined(0x22FF5D6C, 0x70FF5D6C, ctx, 16));
        int ep = d(12);
        errorBox.setPadding(ep, ep, ep, ep);
        errorBox.setVisibility(GONE);
        errorText = Ui.text(ctx, "", 13, Ui.DANGER, false);
        errorText.setLineSpacing(0, 1.25f);
        errorBox.addView(errorText, Ui.lpMatchWrap());
        settingsLink = Ui.text(ctx, "باز کردن تنظیمات ←", 13, Ui.ACCENT, true);
        settingsLink.setPadding(0, d(8), 0, 0);
        settingsLink.setVisibility(GONE);
        settingsLink.setOnClickListener(v -> host.onOpenSettings());
        errorBox.addView(settingsLink, Ui.lpMatchWrap());
        LinearLayout.LayoutParams errLp = Ui.lpMatchWrap();
        errLp.topMargin = d(10);
        addView(errorBox, errLp);

        // Progress
        progressBox = new LinearLayout(ctx);
        progressBox.setOrientation(VERTICAL);
        progressBox.setVisibility(GONE);
        progress = new ProgressBar(ctx, null, android.R.attr.progressBarStyleHorizontal);
        progress.setIndeterminate(true);
        progress.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(Ui.ACCENT));
        progressBox.addView(progress, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, d(4)));
        TextView pl = Ui.text(ctx, "در حال ساخت پرامپت…", 12, Ui.MUTED, false);
        pl.setPadding(0, d(8), 0, 0);
        progressBox.addView(pl, Ui.lpMatchWrap());
        LinearLayout.LayoutParams progLp = Ui.lpMatchWrap();
        progLp.topMargin = d(12);
        addView(progressBox, progLp);

        // Result box
        resultBox = new LinearLayout(ctx);
        resultBox.setOrientation(VERTICAL);
        resultBox.setLayoutDirection(LAYOUT_DIRECTION_RTL);
        resultBox.setVisibility(GONE);
        LinearLayout.LayoutParams resLp = Ui.lpMatchWrap();
        resLp.topMargin = d(14);

        LinearLayout resHeader = Ui.row(ctx);
        resHeader.setLayoutDirection(LAYOUT_DIRECTION_RTL);
        TextView rl = Ui.text(ctx, "پرامپت نهایی", 14, Ui.TEXT, true);
        resHeader.addView(rl);
        View sp = new View(ctx);
        resHeader.addView(sp, new LinearLayout.LayoutParams(0, 1, 1f));
        resHeader.addView(Ui.text(ctx, "قابل ویرایش", 11, Ui.MUTED, false));
        resultBox.addView(resHeader, Ui.lpMatchWrap());

        resultText = new EditText(ctx);
        resultText.setTextColor(Ui.TEXT);
        resultText.setTextSize(15);
        resultText.setBackground(Ui.outlined(Ui.SURFACE, Ui.STROKE, ctx, 18));
        int rp = d(14);
        resultText.setPadding(rp, rp, rp, rp);
        resultText.setGravity(Gravity.TOP | Gravity.START);
        resultText.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        resultText.setMinLines(5);
        resultText.setMaxLines(14);
        resultText.setLineSpacing(0, 1.3f);
        resultText.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        LinearLayout.LayoutParams rtlp = Ui.lpMatchWrap();
        rtlp.topMargin = d(8);
        resultBox.addView(resultText, rtlp);

        LinearLayout row1 = Ui.row(ctx);
        row1.setLayoutDirection(LAYOUT_DIRECTION_RTL);
        LinearLayout.LayoutParams rowLp = Ui.lpMatchWrap();
        rowLp.topMargin = d(10);
        copyBtn = Ui.button(ctx, "کپی", 0);
        copyBtn.setOnClickListener(v -> onCopy());
        shareBtn = Ui.button(ctx, "اشتراک‌گذاری", 1);
        shareBtn.setOnClickListener(v -> {
            String t = resultText.getText().toString().trim();
            if (t.isEmpty()) return;
            host.onShare(t);
        });
        LinearLayout.LayoutParams b1 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        LinearLayout.LayoutParams b2 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        b2.setMarginStart(d(8));
        row1.addView(copyBtn, b1);
        row1.addView(shareBtn, b2);
        resultBox.addView(row1, rowLp);

        LinearLayout row2 = Ui.row(ctx);
        row2.setLayoutDirection(LAYOUT_DIRECTION_RTL);
        LinearLayout.LayoutParams row2Lp = Ui.lpMatchWrap();
        row2Lp.topMargin = d(8);
        regenBtn = Ui.button(ctx, "تولید مجدد", 1);
        regenBtn.setOnClickListener(v -> build());
        TextView editBtn = Ui.button(ctx, "ویرایش درخواست", 1);
        editBtn.setOnClickListener(v -> backToInput());
        LinearLayout.LayoutParams b3 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        LinearLayout.LayoutParams b4 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        b4.setMarginStart(d(8));
        row2.addView(regenBtn, b3);
        row2.addView(editBtn, b4);
        resultBox.addView(row2, row2Lp);

        addView(resultBox, resLp);
    }

    private void addDetailChip(LinearLayout parent, String code, String label) {
        TextView tv = Ui.pill(ctx, label, code.equals(detail));
        tv.setTextSize(12);
        tv.setPadding(d(12), d(6), d(12), d(6));
        tv.setTag(code);
        tv.setOnClickListener(v -> selectDetail(code));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMarginStart(d(6));
        parent.addView(tv, lp);
        detailChips.put(code, tv);
    }

    private void selectDetail(String code) {
        detail = code;
        store.setDetail(code);
        for (Map.Entry<String, TextView> e : detailChips.entrySet()) {
            Ui.stylePill(e.getValue(), e.getKey().equals(code), ctx);
        }
        if (!busy && resultBox.getVisibility() == VISIBLE) {
            host.onToast("سطح جزئیات تغییر کرد. برای اعمال، «تولید مجدد» را بزنید.");
        }
    }

    // ------------------------------------------------------------- public API

    public void refreshModelChip() {
        Provider p = store.activeProvider();
        String model = p.modelId == null || p.modelId.trim().isEmpty() ? "بدون مدل" : p.modelId.trim();
        modelChip.setText(p.displayName() + " · " + model);
    }

    public void loadHistory(String request, String prompt) {
        hideError();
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
            if (copyBtn != null) copyBtn.setText("کپی");
        }, 1300);
    }

    private void backToInput() {
        hideError();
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
        if (b) resultBox.setVisibility(GONE);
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
        final String system = PromptEngine.systemPrompt(lang, det);
        final String user = PromptEngine.userMessage(req, lang, det);
        final int maxTokens = PromptEngine.maxTokens(det);

        hideError();
        setBusy(true);
        input.clearFocus();
        Ui.hideKeyboard(this);
        stopListening(false);

        exec.execute(() -> {
            try {
                String raw = AiClient.chat(p, key, model, system, user, PromptEngine.TEMPERATURE, maxTokens);
                final String cleaned = PromptEngine.cleanOutput(raw);
                if (cleaned.isEmpty()) {
                    throw new AiException("پاسخ خالی از مدل دریافت شد. دوباره تلاش کنید یا مدل دیگری انتخاب کنید.");
                }
                main.post(() -> {
                    if (isDetached()) return;
                    setBusy(false);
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
        });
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
