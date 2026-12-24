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
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Small visual toolkit. The whole UI is built in code to keep the APK tiny and fast. */
public final class Ui {
    private Ui() {
    }

    public static final int BG = 0xFF0B0F17;
    public static final int SURFACE = 0xFF141A26;
    public static final int SURFACE2 = 0xFF1C2434;
    public static final int STROKE = 0xFF2A3446;
    public static final int TEXT = 0xFFF3F5F9;
    public static final int MUTED = 0xFF95A1B5;
    public static final int HINT = 0xFF6B7689;
    public static final int ACCENT = 0xFF7C5CFF;
    public static final int ACCENT_BLUE = 0xFF4F8BFF;
    public static final int ACCENT2 = 0xFF19C3E6;
    public static final int DANGER = 0xFFFF5D6C;
    public static final int OK = 0xFF2ED49A;
    public static final int WARN = 0xFFFFB454;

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
        return new RippleDrawable(ColorStateList.valueOf(0x40FFFFFF), content, null);
    }

    public static TextView text(Context c, CharSequence s, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setTypeface(Typeface.create("sans-serif", bold ? Typeface.BOLD : Typeface.NORMAL));
        t.setIncludeFontPadding(false);
        return t;
    }

    public static TextView badge(Context c, String s, int bg, int fg) {
        TextView t = text(c, s, 11, fg, true);
        t.setBackground(solid(bg, c, 500));
        t.setPadding(dp(c, 9), dp(c, 4), dp(c, 9), dp(c, 4));
        return t;
    }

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
        stylePill(tv, selected, c);
        return tv;
    }

    public static TextView button(Context c, String label, int kind) {
        // kind: 0 = primary gradient, 1 = secondary, 2 = danger
        TextView tv = text(c, label, 15, TEXT, true);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(dp(c, 16), dp(c, 13), dp(c, 16), dp(c, 13));
        if (kind == 0) {
            tv.setBackground(ripple(gradient(ACCENT, ACCENT_BLUE, c, 16)));
            tv.setTextColor(0xFFFFFFFF);
        } else if (kind == 2) {
            tv.setBackground(ripple(outlined(0x22FF5D6C, 0x80FF5D6C, c, 16)));
            tv.setTextColor(DANGER);
        } else {
            tv.setBackground(ripple(outlined(SURFACE2, STROKE, c, 16)));
            tv.setTextColor(TEXT);
        }
        tv.setClickable(true);
        tv.setFocusable(true);
        return tv;
    }

    public static void setButtonEnabled(TextView b, boolean enabled) {
        b.setEnabled(enabled);
        b.setAlpha(enabled ? 1f : 0.5f);
    }

    public static LinearLayout card(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setBackground(outlined(SURFACE, STROKE, c, 20));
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

    public static EditText boxedField(Context c, String hint) {
        EditText e = new EditText(c);
        e.setHint(hint);
        e.setHintTextColor(HINT);
        e.setTextColor(TEXT);
        e.setTextSize(14.5f);
        e.setBackground(outlined(SURFACE2, STROKE, c, 14));
        int p = dp(c, 12);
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

    public static void hideKeyboard(View v) {
        InputMethodManager imm = (InputMethodManager) v.getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(v.getWindowToken(), 0);
    }

    public static void showKeyboard(View v) {
        InputMethodManager imm = (InputMethodManager) v.getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.showSoftInput(v, InputMethodManager.SHOW_IMPLICIT);
    }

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
