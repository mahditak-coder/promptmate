package ir.promptmate.app;

import android.app.Activity;
import android.app.Application;
import android.os.Bundle;

/**
 * Watches which PromptMate screens are visible. The floating bubble is meant for other apps,
 * so it is hidden while any PromptMate screen is in front and shown again after the app leaves
 * the front, unless the user hid or disabled it.
 */
public class PromptMateApp extends Application implements Application.ActivityLifecycleCallbacks {
    private int started = 0;

    @Override
    public void onCreate() {
        super.onCreate();
        registerActivityLifecycleCallbacks(this);
    }

    @Override
    public void onActivityStarted(Activity activity) {
        started++;
        FloatingService.setAppVisible(true);
        if (FloatingService.isRunning()) BubbleController.suspendBubble(this);
    }

    @Override
    public void onActivityStopped(Activity activity) {
        started = Math.max(0, started - 1);
        if (started > 0) return;
        FloatingService.setAppVisible(false);
        if (FloatingService.isRunning()) BubbleController.resumeBubble(this);
    }

    @Override
    public void onActivityCreated(Activity activity, Bundle savedInstanceState) {
    }

    @Override
    public void onActivityResumed(Activity activity) {
    }

    @Override
    public void onActivityPaused(Activity activity) {
    }

    @Override
    public void onActivitySaveInstanceState(Activity activity, Bundle outState) {
    }

    @Override
    public void onActivityDestroyed(Activity activity) {
    }
}
