package ir.promptmate.app.ui;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.animation.DecelerateInterpolator;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Design system and visual toolkit. The whole UI is built in code to keep the APK tiny and fast.
 *
 * Tokens: 4dp spacing grid, 3 radius levels (14 fields, 18-20 buttons/pills, 26-28 cards),
 * a warm paper light palette with one accent gradient (deep green to blue-teal) and
 * 4 text colors (text, muted, hint, accent).
 */
public final class Ui {
    private Ui() {
    }

    // ---------------------------------------------------------------- colors

    public static final int BG = 0xFFF6F1E7;
    public static final int SURFACE = 0xFFFFFDF8;
    public static final int SURFACE2 = 0xFFEFE8DA;
    public static final int STROKE = 0xFFE0D6C3;
    public static final int STROKE_SOFT = 0xFFEAE2D2;
    public static final int TEXT = 0xFF2B2620;
    public static final int MUTED = 0xFF665E53;
    public static final int HINT = 0xFF7F7567;
    public static final int ACCENT = 0xFF2F7A66;
    public static final int ACCENT_BLUE = 0xFF2C7E9E;
    public static final int ACCENT2 = 0xFF3D9480;
    public static final int ACCENT_SOFT = 0xFFE2EDE8;
    public static final int ACCENT_TEXT = 0xFF1E5B4A;
    public static final int DANGER = 0xFFB3402F;
    public static final int DANGER_SOFT = 0x14B3402F;
    public static final int DANGER_STROKE = 0x66B3402F;
    public static final int OK = 0xFF1F7A55;
    public static final int OK_SOFT = 0x1F1F7A55;
    public static final int WARN = 0xFF9C5F16;

    // ---------------------------------------------------------------- shapes

    public static int dp(Context c, float v) {
        return Math.round(c.getResources().getDisplayMetrics().density * v);
    }

    public static GradientDrawable solid(int color, Context c, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setColor(color);
        g.setCornerRadius(dp(c, radiusDp));
        return g;
    }

    public static GradientDrawable outlined(int fill, int stroke, Context c, float radiusDp) {
        GradientDrawable g = solid(fill, c, radiusDp);
        g.setStroke(Math.max(1, dp(c, 1)), stroke);
        return g;
    }

    public static GradientDrawable gradient(int start, int end, Context c, float radiusDp) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{start, end});
        g.setCornerRadius(dp(c, radiusDp));
        return g;
    }

    public static Drawable ripple(Drawable content) {
        return new RippleDrawable(ColorStateList.valueOf(0x29000000), content, null);
    }

    /** Light status and navigation bar icons, matching the paper background. */
    public static void lightSystemBars(Window w, int bg) {
        w.setStatusBarColor(bg);
        w.setNavigationBarColor(bg);
        View decor = w.getDecorView();
        int flags = decor.getSystemUiVisibility() | View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        if (Build.VERSION.SDK_INT >= 27) flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        decor.setSystemUiVisibility(flags);
    }

    /** Soft top fade used behind the home header. */
    public static Drawable headerWash(Context c) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xFFFFFBF3, 0xFFF9F4EA, BG});
        g.setShape(GradientDrawable.RECTANGLE);
        return g;
    }

    /** Input background that shows a clear accent border while focused. */
    public static Drawable fieldBg(Context c, int fill, float radiusDp) {
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_focused}, outlined(fill, ACCENT, c, radiusDp));
        s.addState(new int[]{}, outlined(fill, STROKE, c, radiusDp));
        return s;
    }

    // ------------------------------------------------------------ typography

    public static TextView text(Context c, CharSequence s, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setTypeface(Typeface.create("sans-serif", bold ? Typeface.BOLD : Typeface.NORMAL));
        t.setIncludeFontPadding(false);
        return t;
    }

    /** Small label above or beside a group of controls. */
    public static TextView overline(Context c, String s) {
        TextView t = text(c, s, 11, HINT, true);
        t.setLetterSpacing(0.06f);
        return t;
    }

    public static TextView badge(Context c, String s, int bg, int fg) {
        TextView t = text(c, s, 11, fg, true);
        t.setBackground(solid(bg, c, 500));
        t.setPadding(dp(c, 9), dp(c, 4), dp(c, 9), dp(c, 4));
        return t;
    }

    // ----------------------------------------------------------------- pills

    public static TextView stylePill(TextView tv, boolean selected, Context c) {
        tv.setBackground(ripple(selected ? gradient(ACCENT, ACCENT_BLUE, c, 500)
                : outlined(SURFACE2, STROKE, c, 500)));
        tv.setTextColor(selected ? 0xFFFFFFFF : MUTED);
        tv.setTypeface(Typeface.create("sans-serif", selected ? Typeface.BOLD : Typeface.NORMAL));
        return tv;
    }

    public static TextView pill(Context c, String label, boolean selected) {
        TextView tv = text(c, label, 13, selected ? 0xFFFFFFFF : MUTED, selected);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(dp(c, 14), dp(c, 8), dp(c, 14), dp(c, 8));
        tv.setMinimumHeight(dp(c, 44));
        stylePill(tv, selected, c);
        return tv;
    }

    /** Quiet segmented chip: selected = soft accent fill + accent text, no heavy gradient. */
    public static TextView seg(Context c, String label, boolean selected) {
        TextView tv = text(c, label, 12.5f, selected ? ACCENT_TEXT : MUTED, selected);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(dp(c, 14), dp(c, 7), dp(c, 14), dp(c, 7));
        tv.setMinimumHeight(dp(c, 42));
        styleSeg(tv, selected, c);
        return tv;
    }

    public static TextView styleSeg(TextView tv, boolean selected, Context c) {
        tv.setBackground(ripple(selected ? outlined(ACCENT_SOFT, ACCENT, c, 500) : solid(0x00000000, c, 500)));
        tv.setTextColor(selected ? ACCENT_TEXT : MUTED);
        tv.setTypeface(Typeface.create("sans-serif", selected ? Typeface.BOLD : Typeface.NORMAL));
        return tv;
    }

    // --------------------------------------------------------------- buttons

    public static TextView button(Context c, String label, int kind) {
        // kind: 0 = primary gradient, 1 = secondary, 2 = danger
        TextView tv = text(c, label, 15, TEXT, true);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(dp(c, 16), dp(c, 12), dp(c, 16), dp(c, 12));
        tv.setMinimumHeight(dp(c, 48));
        if (kind == 0) {
            tv.setBackground(ripple(gradient(ACCENT, ACCENT_BLUE, c, 18)));
            tv.setTextColor(0xFFFFFFFF);
        } else if (kind == 2) {
            tv.setBackground(ripple(outlined(DANGER_SOFT, DANGER_STROKE, c, 18)));
            tv.setTextColor(DANGER);
        } else {
            tv.setBackground(ripple(outlined(SURFACE2, STROKE, c, 18)));
            tv.setTextColor(TEXT);
        }
        tv.setClickable(true);
        tv.setFocusable(true);
        return tv;
    }

    public static void setButtonEnabled(TextView b, boolean enabled) {
        b.setEnabled(enabled);
        b.setAlpha(enabled ? 1f : 0.45f);
    }

    /** Subtle enter animation for cards (result, question card). */
    public static void animateIn(View v) {
        if (v == null) return;
        v.setAlpha(0f);
        v.setTranslationY(dp(v.getContext(), 8));
        v.animate().alpha(1f).translationY(0f).setDuration(200)
                .setInterpolator(new DecelerateInterpolator()).start();
    }

    // ------------------------------------------------------------- containers

    public static LinearLayout card(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setBackground(outlined(SURFACE, STROKE_SOFT, c, 26));
        int p = dp(c, 16);
        l.setPadding(p, p, p, p);
        return l;
    }

    public static LinearLayout row(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    public static View divider(Context c) {
        View v = new View(c);
        v.setBackgroundColor(STROKE_SOFT);
        v.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(c, 1))));
        return v;
    }

    public static View space(Context c, int hDp) {
        View v = new View(c);
        v.setLayoutParams(new LinearLayout.LayoutParams(1, dp(c, hDp)));
        return v;
    }

    public static LinearLayout.LayoutParams lp(int w, int h) {
        return new LinearLayout.LayoutParams(w, h);
    }

    public static LinearLayout.LayoutParams lpWeight(float weight) {
        return new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, weight);
    }

    public static LinearLayout.LayoutParams lpMatchWrap() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    public static LinearLayout.LayoutParams lpTop(int topMarginPx) {
        LinearLayout.LayoutParams lp = lpMatchWrap();
        lp.topMargin = topMarginPx;
        return lp;
    }

    // ----------------------------------------------------------------- input

    public static EditText boxedField(Context c, String hint) {
        EditText e = new EditText(c);
        e.setHint(hint);
        e.setHintTextColor(HINT);
        e.setTextColor(TEXT);
        e.setTextSize(14.5f);
        e.setBackground(fieldBg(c, SURFACE2, 14));
        int p = dp(c, 13);
        e.setPadding(p, p, p, p);
        e.setSingleLine(true);
        e.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        return e;
    }

    public static ImageView icon(Context c, int resId, int sizeDp, int tint) {
        ImageView iv = new ImageView(c);
        iv.setImageResource(resId);
        iv.setLayoutParams(new LinearLayout.LayoutParams(dp(c, sizeDp), dp(c, sizeDp)));
        iv.setColorFilter(tint);
        return iv;
    }

    // -------------------------------------------------------------- keyboard

    public static void hideKeyboard(View v) {
        InputMethodManager imm = (InputMethodManager) v.getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(v.getWindowToken(), 0);
    }

    public static void showKeyboard(View v) {
        InputMethodManager imm = (InputMethodManager) v.getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.showSoftInput(v, InputMethodManager.SHOW_IMPLICIT);
    }

    // --------------------------------------------------------------- actions

    public static void toast(Context c, String msg) {
        Toast.makeText(c, msg, Toast.LENGTH_SHORT).show();
    }

    public static void copyToClipboard(Context c, String text) {
        ClipboardManager cm = (ClipboardManager) c.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm == null) return;
        cm.setPrimaryClip(ClipData.newPlainText("prompt", text));
        if (Build.VERSION.SDK_INT < 33) toast(c, "کپی شد ✓");
    }

    public static void shareText(Context c, String text) {
        Intent i = new Intent(Intent.ACTION_SEND);
        i.setType("text/plain");
        i.putExtra(Intent.EXTRA_TEXT, text);
        i.putExtra(Intent.EXTRA_SUBJECT, "پرامپت ساخته‌شده با PromptMate");
        Intent chooser = Intent.createChooser(i, "ارسال پرامپت به…");
        chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            c.startActivity(chooser);
        } catch (Exception e) {
            toast(c, "برنامه‌ای برای اشتراک‌گذاری پیدا نشد.");
        }
    }

    public static String formatTime(long t) {
        if (t <= 0) return "";
        return new SimpleDateFormat("yyyy/MM/dd  HH:mm", Locale.US).format(new Date(t));
    }
}
