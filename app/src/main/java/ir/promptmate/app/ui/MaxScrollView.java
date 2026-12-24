package ir.promptmate.app.ui;

import android.content.Context;
import android.widget.ScrollView;

/** A ScrollView whose height is capped at a share of the screen. Used inside the floating panel. */
public class MaxScrollView extends ScrollView {
    private float maxHeightFraction = 0.64f;

    public MaxScrollView(Context context) {
        super(context);
    }

    public void setMaxHeightFraction(float f) {
        this.maxHeightFraction = f;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int screen = getResources().getDisplayMetrics().heightPixels;
        int cap = (int) (screen * maxHeightFraction);
        int mode = MeasureSpec.getMode(heightMeasureSpec);
        int size = MeasureSpec.getSize(heightMeasureSpec);
        if (mode == MeasureSpec.UNSPECIFIED) {
            heightMeasureSpec = MeasureSpec.makeMeasureSpec(cap, MeasureSpec.AT_MOST);
        } else if (mode == MeasureSpec.AT_MOST) {
            heightMeasureSpec = MeasureSpec.makeMeasureSpec(Math.min(size, cap), MeasureSpec.AT_MOST);
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
    }
}
