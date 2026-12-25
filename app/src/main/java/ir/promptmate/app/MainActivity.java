package ir.promptmate.app;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

import ir.promptmate.app.data.HistorySearch;
import ir.promptmate.app.data.SettingsStore;
import ir.promptmate.app.ui.PromptPanelView;
import ir.promptmate.app.ui.Ui;

public class MainActivity extends Activity implements PromptPanelView.Host {
    private static final int REQ_MIC = 402;
    private static final int REQ_NOTIF = 403;

    private SettingsStore store;
    private PromptPanelView panel;
    private ScrollView scroll;
    private LinearLayout historyCard;
    private LinearLayout historyList;
    private EditText historySearch;
    private TextView historyCount;
    private TextView historyClear;
    private TextView favFilter;
    private TextView allFilter;
    private TextView bubbleStatus;
    private TextView bubbleToggle;
    private TextView bubbleRestore;
    private boolean pendingOverlayEnable = false;
    private boolean historyExpanded = false;
    private boolean favoritesOnly = false;

    private int dp(float v) {
        return Ui.dp(this, v);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Ui.lightSystemBars(getWindow(), Ui.BG);
        store = new SettingsStore(this);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.setBackgroundColor(Ui.BG);

        root.addView(buildHeader(), Ui.lpMatchWrap());

        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        content.setPadding(dp(16), dp(8), dp(16), dp(28));

        panel = new PromptPanelView(this, false, this);
        content.addView(panel, Ui.lpMatchWrap());

        content.addView(Ui.space(this, 16));
        content.addView(buildFloatingCard(), Ui.lpMatchWrap());

        content.addView(Ui.space(this, 14));
        historyCard = Ui.card(this);
        buildHistoryBase();
        content.addView(historyCard, Ui.lpMatchWrap());

        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);

        refreshHistory();
        syncBubbleState();
    }

    private View buildHeader() {
        LinearLayout header = Ui.row(this);
        header.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        header.setBackground(Ui.headerWash(this));
        header.setPadding(dp(18), dp(18), dp(18), dp(16));

        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.ic_bubble);
        logo.setColorFilter(0xFFFFFFFF);
        GradientDrawable bg = Ui.gradient(Ui.ACCENT, Ui.ACCENT2, this, 500);
        bg.setShape(GradientDrawable.OVAL);
        logo.setBackground(bg);
        logo.setPadding(dp(7), dp(7), dp(7), dp(7));
        header.addView(logo, new LinearLayout.LayoutParams(dp(38), dp(38)));

        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        TextView t = Ui.text(this, "PromptMate", 22, Ui.TEXT, true);
        TextView s = Ui.text(this, "دستیار شخصی پرامپت‌نویسی", 12.5f, Ui.MUTED, false);
        LinearLayout.LayoutParams stlp = Ui.lpMatchWrap();
        stlp.topMargin = dp(3);
        titles.addView(t);
        titles.addView(s, stlp);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tlp.setMarginStart(dp(11));
        header.addView(titles, tlp);

        View spacer = new View(this);
        header.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));

        TextView settings = Ui.pill(this, "تنظیمات", false);
        settings.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_settings, 0, 0, 0);
        settings.getCompoundDrawablesRelative()[0].setTint(Ui.TEXT);
        settings.setCompoundDrawablePadding(dp(6));
        settings.setPadding(dp(13), dp(9), dp(13), dp(9));
        settings.setOnClickListener(v -> startActivity(new Intent(this, SettingsActivity.class)));
        header.addView(settings);
        return header;
    }

    private View buildFloatingCard() {
        LinearLayout card = Ui.card(this);
        card.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);

        LinearLayout head = Ui.row(this);
        head.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        head.addView(Ui.text(this, "آیکون شناور", 16, Ui.TEXT, true));
        View sp = new View(this);
        head.addView(sp, new LinearLayout.LayoutParams(0, 1, 1f));
        bubbleStatus = Ui.text(this, "", 12, Ui.MUTED, true);
        head.addView(bubbleStatus);
        card.addView(head, Ui.lpMatchWrap());

        TextView desc = Ui.text(this, "از هر برنامه‌ای روی گوشی، آیکون را لمس کن تا پنجره ساخت پرامپت باز شود. آیکون را بکش تا جابه‌جا شود؛ فشار طولانی، دکمه پنهان‌کردن را نشان می‌دهد.", 13, Ui.MUTED, false);
        desc.setLineSpacing(0, 1.3f);
        LinearLayout.LayoutParams dlp = Ui.lpMatchWrap();
        dlp.topMargin = dp(6);
        card.addView(desc, dlp);

        LinearLayout.LayoutParams blp = Ui.lpMatchWrap();
        blp.topMargin = dp(12);
        bubbleToggle = Ui.button(this, "فعال‌سازی آیکون شناور", 0);
        bubbleToggle.setOnClickListener(v -> onBubbleToggle());
        card.addView(bubbleToggle, blp);

        bubbleRestore = Ui.button(this, "نمایش دوباره آیکون", 1);
        LinearLayout.LayoutParams rlp = Ui.lpMatchWrap();
        rlp.topMargin = dp(8);
        bubbleRestore.setOnClickListener(v -> {
            BubbleController.restoreBubble(this);
            syncBubbleState();
            Ui.toast(this, "آیکون شناور دوباره نمایش داده شد.");
        });
        card.addView(bubbleRestore, rlp);

        TextView step = Ui.text(this, "بار اول: مجوز «نمایش روی برنامه‌های دیگر» را روشن کن. اعلان دائمی سرویس لازم است تا آیکون بعد از بستن برنامه هم بماند.", 12, Ui.HINT, false);
        step.setLineSpacing(0, 1.3f);
        LinearLayout.LayoutParams slp = Ui.lpMatchWrap();
        slp.topMargin = dp(10);
        card.addView(step, slp);
        return card;
    }

    private void onBubbleToggle() {
        if (store.bubbleEnabled() && BubbleController.canDrawOverlays(this)) {
            BubbleController.disable(this);
            syncBubbleState();
            return;
        }
        if (!BubbleController.canDrawOverlays(this)) {
            pendingOverlayEnable = true;
            BubbleController.openOverlayPermission(this);
            return;
        }
        BubbleController.enable(this);
        ensureNotificationPermission();
        syncBubbleState();
        Ui.toast(this, "آیکون شناور فعال شد ✓");
    }

    private void ensureNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIF);
        }
    }

    private void syncBubbleState() {
        boolean can = BubbleController.canDrawOverlays(this);
        boolean wanted = store.bubbleEnabled();
        if (wanted && !can) {
            BubbleController.disable(this);
            wanted = false;
        }
        boolean enabled = wanted && can;
        boolean hidden = enabled && store.bubbleHidden();
        if (enabled) {
            if (hidden) {
                bubbleStatus.setText("پنهان شده");
                bubbleStatus.setTextColor(Ui.WARN);
            } else {
                bubbleStatus.setText("فعال ✓");
                bubbleStatus.setTextColor(Ui.OK);
            }
            bubbleToggle.setText("غیرفعال کردن آیکون شناور");
            bubbleToggle.setBackground(Ui.ripple(Ui.outlined(Ui.DANGER_SOFT, Ui.DANGER_STROKE, this, 18)));
            bubbleToggle.setTextColor(Ui.DANGER);
        } else {
            bubbleStatus.setText("غیرفعال");
            bubbleStatus.setTextColor(Ui.MUTED);
            bubbleToggle.setText("فعال‌سازی آیکون شناور");
            bubbleToggle.setBackground(Ui.ripple(Ui.gradient(Ui.ACCENT, Ui.ACCENT_BLUE, this, 18)));
            bubbleToggle.setTextColor(0xFFFFFFFF);
        }
        bubbleRestore.setVisibility(hidden ? View.VISIBLE : View.GONE);
    }

    // ---------------------------------------------------------------- history

    /** Built once, so typing in the search field never loses focus when the list refreshes. */
    private void buildHistoryBase() {
        LinearLayout head = Ui.row(this);
        head.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        head.addView(Ui.text(this, "تاریخچه", 16, Ui.TEXT, true));
        historyCount = Ui.badge(this, "0", Ui.SURFACE2, Ui.MUTED);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        clp.setMarginStart(dp(8));
        head.addView(historyCount, clp);
        View sp = new View(this);
        head.addView(sp, new LinearLayout.LayoutParams(0, 1, 1f));
        historyClear = Ui.pill(this, "پاک کردن همه", false);
        historyClear.setTextColor(Ui.DANGER);
        historyClear.setTextSize(12);
        historyClear.setPadding(dp(10), dp(6), dp(10), dp(6));
        historyClear.setOnClickListener(v -> confirmClearHistory());
        head.addView(historyClear);
        historyCard.addView(head, Ui.lpMatchWrap());

        historySearch = Ui.boxedField(this, "جستجو در درخواست و پرامپت‌ها…");
        historySearch.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        historySearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                refreshHistoryList();
            }
        });
        historyCard.addView(historySearch, withTop(dp(10)));

        LinearLayout filters = Ui.row(this);
        filters.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        allFilter = Ui.seg(this, "همه", true);
        allFilter.setOnClickListener(v -> {
            favoritesOnly = false;
            updateFilterStyle();
            refreshHistoryList();
        });
        favFilter = Ui.seg(this, "موردعلاقه‌ها", false);
        favFilter.setOnClickListener(v -> {
            favoritesOnly = true;
            updateFilterStyle();
            refreshHistoryList();
        });
        LinearLayout.LayoutParams f1 = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        LinearLayout.LayoutParams f2 = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        f2.setMarginStart(dp(4));
        filters.addView(allFilter, f1);
        filters.addView(favFilter, f2);
        historyCard.addView(filters, withTop(dp(6)));

        historyList = new LinearLayout(this);
        historyList.setOrientation(LinearLayout.VERTICAL);
        historyList.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        historyCard.addView(historyList, withTop(dp(2)));
    }

    private void updateFilterStyle() {
        Ui.styleSeg(allFilter, !favoritesOnly, this);
        Ui.styleSeg(favFilter, favoritesOnly, this);
    }

    private void refreshHistory() {
        List<SettingsStore.HistoryItem> items = store.history();
        historyCount.setText(String.valueOf(items.size()));
        historyCount.setVisibility(items.isEmpty() ? View.GONE : View.VISIBLE);
        historyClear.setVisibility(items.isEmpty() ? View.GONE : View.VISIBLE);
        refreshHistoryList();
    }

    private void refreshHistoryList() {
        historyList.removeAllViews();
        List<SettingsStore.HistoryItem> all = store.history();
        String query = historySearch == null ? "" : historySearch.getText().toString();
        boolean filtering = favoritesOnly || !query.trim().isEmpty();
        List<SettingsStore.HistoryItem> items = HistorySearch.filter(all, query, favoritesOnly);

        if (items.isEmpty()) {
            String msg;
            if (!all.isEmpty() && filtering) {
                msg = favoritesOnly ? "پرامپت موردعلاقه‌ای پیدا نشد. با ستاره، پرامپت‌های مهم را علامت بزن." : "برای این جستجو موردی پیدا نشد.";
            } else {
                msg = "هنوز پرامپتی نساخته‌ای. اولین خواسته‌ات را بنویس!";
            }
            TextView empty = Ui.text(this, msg, 13, Ui.MUTED, false);
            empty.setPadding(0, dp(10), 0, 0);
            historyList.addView(empty, Ui.lpMatchWrap());
            return;
        }

        int limit = (historyExpanded || filtering) ? items.size() : Math.min(6, items.size());
        for (int i = 0; i < limit; i++) {
            historyList.addView(historyRow(items.get(i)), withTop(dp(8)));
        }
        if (!filtering && items.size() > 6) {
            TextView more = Ui.pill(this, historyExpanded ? "نمایش کمتر" : "نمایش همه (" + items.size() + ")", false);
            more.setTextSize(12);
            more.setOnClickListener(v -> {
                historyExpanded = !historyExpanded;
                refreshHistoryList();
            });
            historyList.addView(more, withTop(dp(10)));
        }
    }

    private LinearLayout.LayoutParams withTop(int top) {
        LinearLayout.LayoutParams lp = Ui.lpMatchWrap();
        lp.topMargin = top;
        return lp;
    }

    private View historyRow(final SettingsStore.HistoryItem h) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        row.setBackground(Ui.outlined(Ui.SURFACE2, Ui.STROKE, this, 16));
        int p = dp(12);
        row.setPadding(p, p, p, p);
        row.setClickable(true);

        LinearLayout top = Ui.row(this);
        top.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);

        TextView req = Ui.text(this, h.request, 14, Ui.TEXT, true);
        req.setSingleLine(true);
        req.setEllipsize(TextUtils.TruncateAt.END);
        top.addView(req, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        if (h.edited) {
            TextView ed = Ui.badge(this, "ویرایش‌شده", Ui.SURFACE, Ui.HINT);
            LinearLayout.LayoutParams edlp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            edlp.setMarginStart(dp(6));
            top.addView(ed, edlp);
        }

        TextView star = Ui.text(this, h.favorite ? "★" : "☆", 19, h.favorite ? Ui.WARN : Ui.HINT, true);
        star.setGravity(android.view.Gravity.CENTER);
        star.setContentDescription(h.favorite ? "حذف از موردعلاقه‌ها" : "افزودن به موردعلاقه‌ها");
        star.setPadding(dp(10), dp(4), dp(4), dp(4));
        star.setMinimumWidth(dp(40));
        star.setMinimumHeight(dp(40));
        star.setOnClickListener(v -> {
            store.setFavorite(h.id, !h.favorite);
            refreshHistoryList();
        });
        top.addView(star);
        row.addView(top, Ui.lpMatchWrap());

        TextView prompt = Ui.text(this, h.prompt, 12.5f, Ui.MUTED, false);
        prompt.setMaxLines(2);
        prompt.setEllipsize(TextUtils.TruncateAt.END);
        prompt.setLineSpacing(0, 1.2f);
        LinearLayout.LayoutParams plp = Ui.lpMatchWrap();
        plp.topMargin = dp(4);
        row.addView(prompt, plp);

        String meta = Ui.formatTime(h.time);
        if (h.provider != null && !h.provider.isEmpty()) meta += "  ·  " + h.provider;
        if (h.model != null && !h.model.isEmpty()) meta += "  ·  " + h.model;
        TextView m = Ui.text(this, meta, 11, Ui.HINT, false);
        m.setSingleLine(true);
        m.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams mlp = Ui.lpMatchWrap();
        mlp.topMargin = dp(6);
        row.addView(m, mlp);

        row.setOnClickListener(v -> {
            panel.loadHistory(h.id, h.request, h.prompt);
            scroll.smoothScrollTo(0, 0);
        });
        row.setOnLongClickListener(v -> {
            new AlertDialog.Builder(this)
                    .setTitle("حذف این مورد؟")
                    .setMessage("این مورد از تاریخچه حذف شود؟")
                    .setPositiveButton("حذف", (d, w) -> {
                        store.deleteHistory(h.id);
                        refreshHistory();
                    })
                    .setNegativeButton("انصراف", null)
                    .show();
            return true;
        });
        return row;
    }

    private void confirmClearHistory() {
        new AlertDialog.Builder(this)
                .setTitle("پاک کردن تاریخچه")
                .setMessage("همه موارد تاریخچه از این دستگاه پاک شود؟")
                .setPositiveButton("پاک کن", (d, w) -> {
                    store.clearHistory();
                    historyExpanded = false;
                    refreshHistory();
                    Ui.toast(this, "تاریخچه پاک شد.");
                })
                .setNegativeButton("انصراف", null)
                .show();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (pendingOverlayEnable) {
            pendingOverlayEnable = false;
            if (BubbleController.canDrawOverlays(this)) {
                BubbleController.enable(this);
                ensureNotificationPermission();
                Ui.toast(this, "آیکون شناور فعال شد ✓");
            } else {
                Ui.toast(this, "مجوز نمایش روی برنامه‌های دیگر داده نشد.");
            }
        }
        if (panel != null) panel.refreshModelChip();
        if (store.bubbleEnabled() && !BubbleController.canDrawOverlays(this)) {
            BubbleController.disable(this);
        }
        syncBubbleState();
        refreshHistory();
    }

    @Override
    public void onOpenSettings() {
        startActivity(new Intent(this, SettingsActivity.class));
    }

    @Override
    public void onMicPermissionNeeded() {
        requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_MIC);
    }

    @Override
    public void onShare(String text) {
        Ui.shareText(this, text);
    }

    @Override
    public void onToast(String text) {
        Ui.toast(this, text);
    }

    @Override
    public void onPromptSaved() {
        refreshHistory();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_MIC) {
            boolean granted = grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED;
            if (panel != null) panel.onMicPermissionResult(granted);
        }
    }
}
