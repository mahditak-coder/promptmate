package ir.promptmate.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

import ir.promptmate.app.ai.PromptEngine;
import ir.promptmate.app.ai.Provider;
import ir.promptmate.app.data.SettingsStore;
import ir.promptmate.app.security.SecretVault;
import ir.promptmate.app.ui.PromptPanelView;
import ir.promptmate.app.ui.Ui;

public class SettingsActivity extends Activity {
    private SettingsStore store;
    private SecretVault vault;
    private LinearLayout content;
    private ScrollView scroll;
    private boolean pendingOverlayEnable = false;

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
        TextView title = Ui.text(this, "تنظیمات", 20, Ui.TEXT, true);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tlp.setMarginStart(dp(12));
        header.addView(title, tlp);
        root.addView(header, Ui.lpMatchWrap());

        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        content.setPadding(dp(16), dp(8), dp(16), dp(32));
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (pendingOverlayEnable) {
            pendingOverlayEnable = false;
            if (BubbleController.canDrawOverlays(this)) {
                BubbleController.enable(this);
                Ui.toast(this, "آیکون شناور فعال شد ✓");
            } else {
                Ui.toast(this, "مجوز نمایش روی برنامه‌های دیگر داده نشد.");
            }
        }
        if (store.bubbleEnabled() && !BubbleController.canDrawOverlays(this)) {
            BubbleController.disable(this);
        }
        rebuild();
    }

    private LinearLayout.LayoutParams withTop(int top) {
        LinearLayout.LayoutParams lp = Ui.lpMatchWrap();
        lp.topMargin = top;
        return lp;
    }

    private void sectionTitle(String s) {
        TextView t = Ui.text(this, s, 14, Ui.TEXT, true);
        content.addView(t, withTop(dp(20)));
    }

    private void rebuild() {
        content.removeAllViews();

        // ------------------------------------------------------- providers
        sectionTitle("ارائه‌دهنده‌های هوش مصنوعی");
        Provider active = store.activeProvider();
        for (Provider p : store.providers()) {
            content.addView(providerCard(p, p.id.equals(active.id)), withTop(dp(10)));
        }
        TextView add = Ui.button(this, "+ افزودن ارائه‌دهنده سفارشی", 1);
        add.setOnClickListener(v -> {
            Intent i = new Intent(this, ProviderActivity.class);
            i.putExtra(ProviderActivity.EXTRA_ID, ProviderActivity.NEW);
            startActivity(i);
        });
        content.addView(add, withTop(dp(10)));

        TextView hint = Ui.text(this, "همه ارائه‌دهنده‌ها از یک موتور مشترک سازگار با OpenAI Chat Completions استفاده می‌کنند.", 12, Ui.HINT, false);
        hint.setLineSpacing(0, 1.3f);
        content.addView(hint, withTop(dp(8)));

        // -------------------------------------------------------- language
        sectionTitle("زبان خروجی پرامپت");
        content.addView(segmented(
                new String[]{PromptEngine.LANG_FA, PromptEngine.LANG_EN, PromptEngine.LANG_AUTO},
                new String[]{"فارسی", "انگلیسی", "همان زبان ورودی"},
                store.language(),
                store::setLanguage), withTop(dp(10)));
        TextView langHint = Ui.text(this, "پیش‌فرض: فارسی. پرامپت نهایی به این زبان نوشته می‌شود. تشخیص گفتار میکروفون هم با زبان فارسی/انگلیسی تنظیم می‌شود.", 12, Ui.HINT, false);
        langHint.setLineSpacing(0, 1.3f);
        content.addView(langHint, withTop(dp(8)));

        // ---------------------------------------------------------- detail
        sectionTitle("سطح جزئیات پیش‌فرض");
        content.addView(segmented(
                new String[]{PromptEngine.DETAIL_SHORT, PromptEngine.DETAIL_BALANCED, PromptEngine.DETAIL_DETAILED},
                new String[]{"کوتاه", "متعادل", "مفصل"},
                store.detail(),
                store::setDetail), withTop(dp(10)));

        // --------------------------------------------------------- profile
        sectionTitle("پروفایل شخصی");
        content.addView(profileCard(), withTop(dp(10)));

        // ---------------------------------------------------- floating icon
        sectionTitle("آیکون شناور");
        content.addView(floatingCard(), withTop(dp(10)));

        // --------------------------------------------------------- privacy
        sectionTitle("حریم خصوصی و تاریخچه");
        LinearLayout priv = Ui.card(this);
        priv.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        List<SettingsStore.HistoryItem> hist = store.history();
        TextView hc = Ui.text(this, "تاریخچه: " + hist.size() + " مورد روی همین دستگاه", 13, Ui.TEXT, false);
        priv.addView(hc, Ui.lpMatchWrap());
        TextView clear = Ui.button(this, "پاک کردن کامل تاریخچه", 2);
        final int histCount = hist.size();
        Ui.setButtonEnabled(clear, histCount > 0);
        clear.setOnClickListener(v -> {
            if (histCount == 0) return;
            new AlertDialog.Builder(this)
                    .setTitle("پاک کردن تاریخچه")
                    .setMessage("همه " + histCount + " مورد تاریخچه از روی دستگاه پاک شود؟")
                    .setPositiveButton("پاک کن", (d, w) -> {
                        store.clearHistory();
                        Ui.toast(this, "تاریخچه پاک شد.");
                        rebuild();
                    })
                    .setNegativeButton("انصراف", null)
                    .show();
        });
        priv.addView(clear, withTop(dp(10)));

        TextView note = Ui.text(this, "• کلیدهای API با Android Keystore و رمزنگاری AES-256-GCM ذخیره می‌شوند و هرگز در فایل متنی، لاگ یا پشتیبان ابری نوشته نمی‌شوند.\n• هیچ سرویس تحلیلی، تبلیغات یا ردیابی در برنامه نیست.\n• متن درخواست فقط به ارائه‌دهنده‌ای که خودت انتخاب کرده‌ای فرستاده می‌شود.\n• تاریخچه فقط روی همین دستگاه ذخیره می‌شود.", 12.5f, Ui.MUTED, false);
        note.setLineSpacing(0, 1.45f);
        priv.addView(note, withTop(dp(12)));
        content.addView(priv, withTop(dp(10)));

        TextView about = Ui.text(this, "PromptMate نسخه 1.1.0 — ابزار شخصی، بدون حساب کاربری و بدون سرور", 11.5f, Ui.HINT, false);
        about.setGravity(android.view.Gravity.CENTER);
        content.addView(about, withTop(dp(20)));
    }

    private View providerCard(final Provider p, final boolean isActive) {
        LinearLayout card = Ui.card(this);
        card.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        card.setClickable(true);

        LinearLayout head = Ui.row(this);
        head.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        head.addView(Ui.text(this, p.displayName(), 16, Ui.TEXT, true));
        TextView kind = Ui.badge(this, p.kindLabel(), Ui.SURFACE2, Ui.MUTED);
        LinearLayout.LayoutParams klp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        klp.setMarginStart(dp(8));
        head.addView(kind, klp);
        View sp = new View(this);
        head.addView(sp, new LinearLayout.LayoutParams(0, 1, 1f));
        if (isActive) head.addView(Ui.badge(this, "فعال", 0x337C5CFF, 0xFFC9BEFF));
        card.addView(head, Ui.lpMatchWrap());

        TextView base = Ui.text(this, p.baseUrl, 11.5f, Ui.HINT, false);
        base.setSingleLine(true);
        base.setEllipsize(android.text.TextUtils.TruncateAt.END);
        base.setTextDirection(View.TEXT_DIRECTION_LTR);
        base.setGravity(android.view.Gravity.LEFT);
        card.addView(base, withTop(dp(6)));

        String model = p.modelId == null || p.modelId.trim().isEmpty() ? "انتخاب نشده" : p.modelId.trim();
        TextView m = Ui.text(this, "مدل: " + model, 13, Ui.TEXT, false);
        m.setSingleLine(true);
        m.setEllipsize(android.text.TextUtils.TruncateAt.END);
        card.addView(m, withTop(dp(8)));

        String key = vault.getSecret(PromptPanelView.secretName(p.id));
        boolean hasKey = key != null && !key.isEmpty();
        String keyText;
        int keyColor;
        if (hasKey) {
            keyText = "کلید API: ذخیره شده " + vault.mask(key);
            keyColor = Ui.OK;
        } else if (Provider.KIND_CUSTOM.equals(p.kind)) {
            keyText = "کلید API: ثبت نشده (برای سرویس محلی لازم نیست)";
            keyColor = Ui.MUTED;
        } else {
            keyText = "کلید API: ثبت نشده";
            keyColor = Ui.WARN;
        }
        card.addView(Ui.text(this, keyText, 12.5f, keyColor, false), withTop(dp(6)));

        LinearLayout actions = Ui.row(this);
        actions.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        final TextView edit = Ui.button(this, "ویرایش", 1);
        edit.setOnClickListener(v -> openEdit(p.id));
        if (isActive) {
            actions.addView(edit, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        } else {
            final TextView activate = Ui.button(this, "انتخاب به‌عنوان فعال", 0);
            activate.setOnClickListener(v -> {
                store.setActiveProvider(p.id);
                Ui.toast(this, "«" + p.displayName() + "» فعال شد.");
                rebuild();
            });
            LinearLayout.LayoutParams e1 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            LinearLayout.LayoutParams e2 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            e2.setMarginStart(dp(8));
            actions.addView(edit, e1);
            actions.addView(activate, e2);
        }
        card.addView(actions, withTop(dp(10)));

        card.setOnClickListener(v -> openEdit(p.id));
        return card;
    }

    private void openEdit(String providerId) {
        Intent i = new Intent(this, ProviderActivity.class);
        i.putExtra(ProviderActivity.EXTRA_ID, providerId);
        startActivity(i);
    }

    private interface Pick {
        void onPick(String code);
    }

    private View segmented(String[] codes, String[] labels, String selected, final Pick pick) {
        LinearLayout row = Ui.row(this);
        row.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        for (int i = 0; i < codes.length; i++) {
            final String code = codes[i];
            TextView tv = Ui.pill(this, labels[i], code.equals(selected));
            tv.setOnClickListener(v -> {
                pick.onPick(code);
                rebuild();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            if (i > 0) lp.setMarginStart(dp(8));
            row.addView(tv, lp);
        }
        return row;
    }

    private View profileCard() {
        LinearLayout card = Ui.card(this);
        card.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        ir.promptmate.app.ai.PromptProfile p = store.profile();
        boolean empty = p.isEmpty();
        TextView status = Ui.text(this, empty
                        ? "پروفایل خالی است؛ فقط تنظیمات عمومی بالا استفاده می‌شوند."
                        : "پروفایل ذخیره شده است. فقط بخش‌های مرتبط با هر درخواست به مدل فرستاده می‌شوند.",
                12.5f, empty ? Ui.MUTED : Ui.OK, false);
        status.setLineSpacing(0, 1.3f);
        card.addView(status, Ui.lpMatchWrap());

        TextView open = Ui.button(this, empty ? "ساخت پروفایل شخصی" : "ویرایش پروفایل", 1);
        open.setOnClickListener(v -> startActivity(new Intent(this, ProfileActivity.class)));
        card.addView(open, withTop(dp(10)));

        TextView hint = Ui.text(this, "سبک نگارش، سطح فنی، قواعد ثابت، ترجیح منابع و برنامه‌نویسی، برخورد با ابهام و یادداشت پروژه‌ها. همه اختیاری است و اطلاعات حساس را نباید در آن نوشت.", 12, Ui.HINT, false);
        hint.setLineSpacing(0, 1.3f);
        card.addView(hint, withTop(dp(8)));
        return card;
    }

    private View floatingCard() {
        LinearLayout card = Ui.card(this);
        card.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);

        boolean can = BubbleController.canDrawOverlays(this);
        boolean enabled = store.bubbleEnabled() && can;
        boolean hidden = enabled && store.bubbleHidden();

        String status;
        int color;
        if (enabled) {
            if (hidden) {
                status = "فعال است، ولی آیکون موقتاً پنهان شده";
                color = Ui.WARN;
            } else {
                status = "فعال است؛ آیکون روی صفحه دیده می‌شود";
                color = Ui.OK;
            }
        } else if (!can) {
            status = "مجوز «نمایش روی برنامه‌های دیگر» داده نشده است";
            color = Ui.WARN;
        } else {
            status = "غیرفعال است";
            color = Ui.MUTED;
        }
        card.addView(Ui.text(this, status, 13, color, true), Ui.lpMatchWrap());

        TextView toggle = Ui.button(this, enabled ? "غیرفعال کردن آیکون شناور" : "فعال‌سازی آیکون شناور", enabled ? 2 : 0);
        toggle.setOnClickListener(v -> {
            if (store.bubbleEnabled() && BubbleController.canDrawOverlays(this)) {
                BubbleController.disable(this);
                rebuild();
                return;
            }
            if (!BubbleController.canDrawOverlays(this)) {
                pendingOverlayEnable = true;
                BubbleController.openOverlayPermission(this);
                return;
            }
            BubbleController.enable(this);
            Ui.toast(this, "آیکون شناور فعال شد ✓");
            rebuild();
        });
        card.addView(toggle, withTop(dp(12)));

        if (hidden) {
            TextView restore = Ui.button(this, "نمایش دوباره آیکون", 1);
            restore.setOnClickListener(v -> {
                BubbleController.restoreBubble(this);
                rebuild();
            });
            card.addView(restore, withTop(dp(8)));
        }

        TextView note = Ui.text(this, "آیکون را بکش تا جابه‌جا شود. فشار طولانی، دکمه پنهان‌کردن موقت را نشان می‌دهد. موقعیت آیکون ذخیره می‌شود. برای کار کردن آیکون روی برنامه‌های دیگر، سرویس پیش‌زمینه یک اعلان دائمی کم‌اهمیت نشان می‌دهد.", 12, Ui.HINT, false);
        note.setLineSpacing(0, 1.35f);
        card.addView(note, withTop(dp(10)));
        return card;
    }
}
