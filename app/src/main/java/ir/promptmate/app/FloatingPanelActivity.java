package ir.promptmate.app;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.graphics.Insets;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import ir.promptmate.app.ui.MaxScrollView;
import ir.promptmate.app.ui.PromptPanelView;
import ir.promptmate.app.ui.Ui;

/**
 * Small fast window that opens when the floating bubble is tapped.
 * It is a translucent activity, so the keyboard, clipboard, share sheet and speech
 * recognizer all work normally.
 */
public class FloatingPanelActivity extends Activity implements PromptPanelView.Host {
    private static final int REQ_MIC = 501;

    private PromptPanelView panel;
    private View card;
    private FrameLayout root;

    private int dp(float v) {
        return Ui.dp(this, v);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Window w = getWindow();
        w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        w.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT);

        root = new FrameLayout(this);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.setOnClickListener(v -> finish());

        card = buildCard();
        final FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
        clp.bottomMargin = dp(10);
        clp.leftMargin = dp(10);
        clp.rightMargin = dp(10);
        clp.topMargin = dp(36);
        root.addView(card, clp);

        root.setOnApplyWindowInsetsListener((v, insets) -> {
            int bottom;
            int left = 0;
            int right = 0;
            if (Build.VERSION.SDK_INT >= 30) {
                Insets i = insets.getInsets(WindowInsets.Type.ime() | WindowInsets.Type.systemBars());
                bottom = i.bottom;
                left = i.left;
                right = i.right;
            } else {
                bottom = insets.getSystemWindowInsetBottom();
                left = insets.getSystemWindowInsetLeft();
                right = insets.getSystemWindowInsetRight();
            }
            clp.bottomMargin = dp(10) + bottom;
            clp.leftMargin = dp(10) + left;
            clp.rightMargin = dp(10) + right;
            card.setLayoutParams(clp);
            return insets;
        });

        setContentView(root);
    }

    private View buildCard() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        c.setBackground(Ui.outlined(Ui.SURFACE, Ui.STROKE, this, 28));
        int p = dp(14);
        c.setPadding(p, dp(10), p, p);
        c.setClickable(true); // consume taps so the window does not close
        c.setElevation(dp(18));

        // Small drag handle: tells the user this is a sheet, not a full screen.
        View handle = new View(this);
        handle.setBackground(Ui.solid(0xFF3A465C, this, 500));
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(dp(36), dp(4));
        hlp.gravity = Gravity.CENTER_HORIZONTAL;
        hlp.bottomMargin = dp(10);
        c.addView(handle, hlp);

        LinearLayout header = Ui.row(this);
        header.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);

        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.ic_bubble);
        logo.setColorFilter(0xFFFFFFFF);
        android.graphics.drawable.GradientDrawable bg = Ui.gradient(Ui.ACCENT, Ui.ACCENT2, this, 500);
        bg.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        logo.setBackground(bg);
        logo.setPadding(dp(5), dp(5), dp(5), dp(5));
        header.addView(logo, new LinearLayout.LayoutParams(dp(26), dp(26)));

        TextView title = Ui.text(this, "PromptMate", 16, Ui.TEXT, true);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tlp.setMarginStart(dp(8));
        header.addView(title, tlp);

        View spacer = new View(this);
        header.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));

        ImageView close = new ImageView(this);
        close.setImageResource(R.drawable.ic_close);
        close.setColorFilter(0xFFFFFFFF);
        close.setBackground(Ui.ripple(Ui.solid(Ui.SURFACE2, this, 500)));
        close.setPadding(dp(10), dp(10), dp(10), dp(10));
        close.setContentDescription("بستن پنجره");
        close.setOnClickListener(v -> finish());
        header.addView(close, new LinearLayout.LayoutParams(dp(36), dp(36)));
        c.addView(header, Ui.lpMatchWrap());

        panel = new PromptPanelView(this, true, this);
        MaxScrollView scroll = new MaxScrollView(this);
        scroll.setMaxHeightFraction(0.64f);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setFillViewport(false);
        scroll.addView(panel, new ScrollView.LayoutParams(ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(8);
        c.addView(scroll, slp);
        return c;
    }

    @Override
    public void onOpenSettings() {
        startActivity(new Intent(this, SettingsActivity.class));
        finish();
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
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_MIC) {
            boolean granted = grantResults.length > 0 && grantResults[0] == android.content.pm.PackageManager.PERMISSION_GRANTED;
            if (panel != null) panel.onMicPermissionResult(granted);
        }
    }
}
