package ir.promptmate.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Insets;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;

import ir.promptmate.app.data.SettingsStore;
import ir.promptmate.app.ui.Ui;

/**
 * Foreground service that owns the floating bubble and its ongoing notification.
 * The bubble is a standard TYPE_APPLICATION_OVERLAY window, so it works above other apps.
 */
public class FloatingService extends Service {
    public static final String ACTION_SHOW = "ir.promptmate.app.action.SHOW";
    public static final String ACTION_STOP = "ir.promptmate.app.action.STOP";
    public static final String ACTION_HIDE_BUBBLE = "ir.promptmate.app.action.HIDE_BUBBLE";
    public static final String ACTION_SHOW_BUBBLE = "ir.promptmate.app.action.SHOW_BUBBLE";
    /** Takes the bubble off the screen while a PromptMate screen is in front; the setting is kept. */
    public static final String ACTION_SUSPEND = "ir.promptmate.app.action.SUSPEND_BUBBLE";
    /** Puts the bubble back after PromptMate leaves the front. */
    public static final String ACTION_RESUME = "ir.promptmate.app.action.RESUME_BUBBLE";

    private static volatile boolean running = false;
    private static volatile boolean appVisible = false;

    private static final String CHANNEL_ID = "promptmate_floating";
    private static final int NOTIF_ID = 101;
    private static final int BUBBLE_SIZE_DP = 48;
    private static final int HIDE_SIZE_DP = 40;

    private WindowManager wm;
    private SettingsStore store;
    private View container;
    private View bubble;
    private View hideBtn;
    private WindowManager.LayoutParams params;
    private boolean foreground = false;
    private boolean expanded = false;
    private boolean longPressFired = false;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Runnable longPressRunnable;

    @Override
    public void onCreate() {
        super.onCreate();
        running = true;
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        store = new SettingsStore(this);
        createChannel();
    }

    /** True while the floating service is alive in this process. */
    public static boolean isRunning() {
        return running;
    }

    /** Called by the Application when a PromptMate screen comes to the front or leaves it. */
    public static void setAppVisible(boolean visible) {
        appVisible = visible;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? null : intent.getAction();
        if (ACTION_STOP.equals(action)) {
            removeBubble();
            store.setBubbleHidden(false);
            store.setBubbleEnabled(false);
            stopForeground(STOP_FOREGROUND_REMOVE);
            stopSelf();
            return START_NOT_STICKY;
        }
        ensureForeground();
        if (ACTION_SHOW.equals(action)) {
            store.setBubbleEnabled(true);
            store.setBubbleHidden(false);
            showBubble();
            updateNotification();
        } else if (ACTION_HIDE_BUBBLE.equals(action)) {
            store.setBubbleHidden(true);
            removeBubble();
            updateNotification();
        } else if (ACTION_SHOW_BUBBLE.equals(action)) {
            store.setBubbleHidden(false);
            showBubble();
            updateNotification();
        } else if (ACTION_SUSPEND.equals(action)) {
            removeBubble();
        } else if (ACTION_RESUME.equals(action)) {
            if (store.bubbleEnabled() && !store.bubbleHidden()) showBubble();
        } else {
            // Restarted by the system.
            if (store.bubbleEnabled() && !store.bubbleHidden()) {
                showBubble();
            } else {
                removeBubble();
            }
            updateNotification();
        }
        return START_STICKY;
    }

    // ------------------------------------------------------------ notification

    private void createChannel() {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm == null) return;
        NotificationChannel ch = new NotificationChannel(CHANNEL_ID, "آیکون شناور PromptMate", NotificationManager.IMPORTANCE_LOW);
        ch.setDescription("اعلان دائمی برای فعال نگه داشتن آیکون شناور");
        ch.setShowBadge(false);
        ch.enableVibration(false);
        ch.setSound(null, null);
        nm.createNotificationChannel(ch);
    }

    private Notification buildNotification() {
        boolean hidden = store.bubbleHidden();
        Intent open = new Intent(this, MainActivity.class);
        open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent openPi = PendingIntent.getActivity(this, 0, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification.Builder b = new Notification.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notif)
                .setContentTitle("PromptMate")
                .setContentText(hidden ? "آیکون شناور پنهان است؛ برای نمایش لمس کنید" : "آیکون شناور فعال است؛ از هر برنامه لمس کنید")
                .setOngoing(true)
                .setShowWhen(false)
                .setOnlyAlertOnce(true)
                .setCategory(Notification.CATEGORY_SERVICE)
                .setContentIntent(openPi);

        Intent toggle = new Intent(this, FloatingService.class).setAction(hidden ? ACTION_SHOW_BUBBLE : ACTION_HIDE_BUBBLE);
        PendingIntent togglePi = PendingIntent.getService(this, 1, toggle, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        b.addAction(0, hidden ? "نمایش آیکون" : "پنهان کردن آیکون", togglePi);

        Intent stop = new Intent(this, FloatingService.class).setAction(ACTION_STOP);
        PendingIntent stopPi = PendingIntent.getService(this, 2, stop, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        b.addAction(0, "بستن", stopPi);
        return b.build();
    }

    private void ensureForeground() {
        if (foreground) return;
        try {
            startForeground(NOTIF_ID, buildNotification());
            foreground = true;
        } catch (Exception e) {
            stopSelf();
        }
    }

    private void updateNotification() {
        if (!foreground) return;
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm != null) nm.notify(NOTIF_ID, buildNotification());
    }

    // ------------------------------------------------------------------ bubble

    private int d(float v) {
        return Ui.dp(this, v);
    }

    private void showBubble() {
        if (appVisible) return;
        if (container != null) {
            updateHideButton();
            return;
        }
        if (!Settings.canDrawOverlays(this)) {
            store.setBubbleEnabled(false);
            store.setBubbleHidden(false);
            stopForeground(STOP_FOREGROUND_REMOVE);
            foreground = false;
            stopSelf();
            return;
        }
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.HORIZONTAL);
        box.setGravity(Gravity.CENTER_VERTICAL);

        FrameLayout b = new FrameLayout(this);
        GradientDrawable bg = Ui.gradient(Ui.ACCENT, Ui.ACCENT2, this, 500);
        bg.setShape(GradientDrawable.OVAL);
        b.setBackground(bg);
        b.setElevation(d(8));
        b.setContentDescription("PromptMate؛ برای باز کردن پنجره لمس کنید");
        ImageView icon = new ImageView(this);
        icon.setImageResource(R.drawable.ic_bubble);
        icon.setColorFilter(0xFFFFFFFF);
        b.addView(icon, new FrameLayout.LayoutParams(d(24), d(24), Gravity.CENTER));
        b.setOnTouchListener(new BubbleTouch());
        box.addView(b, new LinearLayout.LayoutParams(d(BUBBLE_SIZE_DP), d(BUBBLE_SIZE_DP)));

        FrameLayout h = new FrameLayout(this);
        h.setBackground(Ui.ripple(Ui.outlined(0xF2182030, 0xFF3A465C, this, 500)));
        h.setContentDescription("پنهان کردن موقت آیکون");
        ImageView ci = new ImageView(this);
        ci.setImageResource(R.drawable.ic_close);
        ci.setColorFilter(0xFFFFFFFF);
        h.addView(ci, new FrameLayout.LayoutParams(d(15), d(15), Gravity.CENTER));
        h.setOnClickListener(v -> {
            store.setBubbleHidden(true);
            expanded = false;
            removeBubble();
            updateNotification();
        });
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(d(HIDE_SIZE_DP), d(HIDE_SIZE_DP));
        hlp.setMarginStart(d(6));
        box.addView(h, hlp);

        int[] pos = initialPosition();
        params = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        // Absolute LEFT (not START): x is always measured from the left edge, even on RTL devices.
        params.gravity = Gravity.TOP | Gravity.LEFT;
        params.x = pos[0];
        params.y = pos[1];

        container = box;
        bubble = b;
        hideBtn = h;
        updateHideButton();
        try {
            wm.addView(container, params);
        } catch (Exception e) {
            container = null;
            bubble = null;
            hideBtn = null;
            store.setBubbleEnabled(false);
            store.setBubbleHidden(false);
            stopForeground(STOP_FOREGROUND_REMOVE);
            foreground = false;
            stopSelf();
        }
    }

    /**
     * Area that is not covered by the status bar or the navigation bar, as {left, top, right, bottom}.
     * Keeps the bubble away from system bars so it never sits under them.
     */
    private int[] usableRect() {
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                android.view.WindowMetrics m = wm.getCurrentWindowMetrics();
                Rect r = m.getBounds();
                Insets i = m.getWindowInsets().getInsetsIgnoringVisibility(
                        WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
                return new int[]{r.left + i.left, r.top + i.top, r.right - i.right, r.bottom - i.bottom};
            } catch (Exception ignored) {
            }
        }
        DisplayMetrics dm = getResources().getDisplayMetrics();
        return new int[]{0, 0, dm.widthPixels, dm.heightPixels};
    }

    private int[] initialPosition() {
        int[] rect = usableRect();
        int x = store.bubbleX();
        int y = store.bubbleY();
        if (x < 0) x = rect[2] - d(BUBBLE_SIZE_DP) - d(2);
        if (y < 0) y = rect[1] + (int) ((rect[3] - rect[1]) * 0.62f);
        return clampPos(x, y);
    }

    private int[] clampPos(int x, int y) {
        int[] rect = usableRect();
        int width = d(BUBBLE_SIZE_DP) + (expanded ? d(HIDE_SIZE_DP + 6) : 0);
        int minX = rect[0];
        int maxX = Math.max(minX, rect[2] - width);
        int minY = rect[1];
        int maxY = Math.max(minY, rect[3] - d(BUBBLE_SIZE_DP));
        return new int[]{Math.max(minX, Math.min(x, maxX)), Math.max(minY, Math.min(y, maxY))};
    }

    private void updateHideButton() {
        if (hideBtn == null) return;
        hideBtn.setVisibility(expanded ? View.VISIBLE : View.GONE);
        if (container != null && params != null) {
            int[] c = clampPos(params.x, params.y);
            if (c[0] != params.x || c[1] != params.y) {
                params.x = c[0];
                params.y = c[1];
            }
            try {
                wm.updateViewLayout(container, params);
            } catch (Exception ignored) {
            }
        }
    }

    private void removeBubble() {
        handler.removeCallbacksAndMessages(null);
        if (container != null) {
            try {
                wm.removeView(container);
            } catch (Exception ignored) {
            }
        }
        container = null;
        bubble = null;
        hideBtn = null;
        expanded = false;
    }

    private void openPanel() {
        try {
            Intent i = new Intent(this, FloatingPanelActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Exception ignored) {
        }
    }

    private final class BubbleTouch implements View.OnTouchListener {
        private float downX, downY;
        private int startX, startY;
        private boolean dragged;

        @Override
        public boolean onTouch(View v, MotionEvent e) {
            if (params == null) return false;
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    v.setAlpha(0.85f);
                    downX = e.getRawX();
                    downY = e.getRawY();
                    startX = params.x;
                    startY = params.y;
                    dragged = false;
                    longPressFired = false;
                    if (longPressRunnable != null) handler.removeCallbacks(longPressRunnable);
                    longPressRunnable = () -> {
                        if (!dragged && container != null) {
                            longPressFired = true;
                            expanded = !expanded;
                            v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                            updateHideButton();
                        }
                    };
                    handler.postDelayed(longPressRunnable, 420);
                    return true;
                case MotionEvent.ACTION_MOVE:
                    float dx = e.getRawX() - downX;
                    float dy = e.getRawY() - downY;
                    if (!dragged && Math.hypot(dx, dy) > d(6)) {
                        dragged = true;
                        if (longPressRunnable != null) handler.removeCallbacks(longPressRunnable);
                    }
                    if (dragged && container != null) {
                        int[] c = clampPos(startX + (int) dx, startY + (int) dy);
                        params.x = c[0];
                        params.y = c[1];
                        try {
                            wm.updateViewLayout(container, params);
                        } catch (Exception ignored) {
                        }
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                    v.setAlpha(1f);
                    if (longPressRunnable != null) handler.removeCallbacks(longPressRunnable);
                    if (dragged) {
                        store.setBubblePos(params.x, params.y);
                    } else if (!longPressFired) {
                        openPanel();
                    }
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    v.setAlpha(1f);
                    if (longPressRunnable != null) handler.removeCallbacks(longPressRunnable);
                    if (dragged) store.setBubblePos(params.x, params.y);
                    return true;
                default:
                    return false;
            }
        }
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (container != null && params != null) {
            int[] c = clampPos(params.x, params.y);
            params.x = c[0];
            params.y = c[1];
            try {
                wm.updateViewLayout(container, params);
            } catch (Exception ignored) {
            }
        }
    }

    @Override
    public void onDestroy() {
        running = false;
        removeBubble();
        foreground = false;
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
