package ir.promptmate.app;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;

import ir.promptmate.app.data.SettingsStore;

/** Starts, shows and stops the floating service in a consistent way. */
public final class BubbleController {
    private BubbleController() {
    }

    public static boolean canDrawOverlays(Context c) {
        return Settings.canDrawOverlays(c);
    }

    public static Intent overlayPermissionIntent(Context c) {
        return new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + c.getPackageName()));
    }

    public static void openOverlayPermission(Context c) {
        try {
            c.startActivity(overlayPermissionIntent(c));
        } catch (Exception e) {
            try {
                c.startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION));
            } catch (Exception ignored) {
                ir.promptmate.app.ui.Ui.toast(c, "تنظیمات مجوز نمایش باز نشد. آن را دستی در تنظیمات برنامه فعال کنید.");
            }
        }
    }

    public static void enable(Context c) {
        SettingsStore s = new SettingsStore(c);
        s.setBubbleEnabled(true);
        s.setBubbleHidden(false);
        send(c, FloatingService.ACTION_SHOW);
    }

    public static void restoreBubble(Context c) {
        new SettingsStore(c).setBubbleHidden(false);
        send(c, FloatingService.ACTION_SHOW_BUBBLE);
    }

    public static void disable(Context c) {
        new SettingsStore(c).setBubbleEnabled(false);
        send(c, FloatingService.ACTION_STOP);
    }

    /** Hides the bubble while a PromptMate screen is in front; the user's setting is kept. */
    public static void suspendBubble(Context c) {
        send(c, FloatingService.ACTION_SUSPEND);
    }

    /** Shows the bubble again after PromptMate leaves the front, unless the user hid or disabled it. */
    public static void resumeBubble(Context c) {
        send(c, FloatingService.ACTION_RESUME);
    }

    private static void send(Context c, String action) {
        Intent i = new Intent(c, FloatingService.class).setAction(action);
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                c.startForegroundService(i);
            } else {
                c.startService(i);
            }
        } catch (Exception e) {
            // On Android 12+ a foreground service can still start while the app is visible.
            try {
                c.startService(i);
            } catch (Exception ignored) {
            }
        }
    }
}
