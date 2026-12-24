package androidsamples.java.ManageExpenses.ui.charts;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.icu.math.BigDecimal;
import android.icu.text.CompactDecimalFormat;
import android.os.Bundle;
import android.util.AttributeSet;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.SeekBar;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.AccessibilityDelegateCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.RangeInfoCompat;

import com.google.android.material.R.attr;
import com.google.android.material.color.MaterialColors;

import java.text.NumberFormat;
import java.util.Locale;
import java.util.function.IntConsumer;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.logic.insights.ChartMath;

/**
 * A chart with amounts at the side and a number of places from left to right, such as the days of a
 * month. The user chooses a place by moving a finger across, with the arrow keys, or with TalkBack
 * as on a slider; the screen then shows the amounts of that place as text.
 */
public abstract class ChartView extends View {
    private static final int PERCENT = 100;

    final float mDp = getResources().getDisplayMetrics().density;
    final Paint mText = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mGrid = new Paint();
    private final int mTouchSlop = ViewConfiguration.get(getContext()).getScaledTouchSlop();

    /** How many places there are. They count from 1. */
    int mPlaces = 1;
    /** 0 if none is chosen. */
    public int mPlace;
    @Nullable private IntConsumer mOnChosen;

    // Where the chart itself is. Worked out in arrange.
    float mLeft;
    float mRight;
    float mTop;
    float mBottom;
    private double[] mTicks = {};
    private String[] mTickLabels = {};
    private ChartMath.Range mRange = new ChartMath.Range(0, 0);

    private float mDownX;
    private float mDownY;
    private boolean mDragging;

    ChartView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        mText.setTextSize(getResources().getDimension(R.dimen.chart_text));
        mText.setColor(MaterialColors.getColor(this, attr.colorOnSurfaceVariant));
        mGrid.setColor(MaterialColors.getColor(this, attr.colorOutlineVariant));
        mGrid.setStrokeWidth(mDp);
        setFocusable(true);
        ViewCompat.setAccessibilityDelegate(this, new Slider());
    }

    /** Works out where everything goes, whenever the size or the numbers change. */
    abstract void arrange();

    abstract int placeAt(float x);

    /** The finger went up where it had come down. */
    abstract void onTapped(float x, float y);

    /** The finger went up after it had moved across, or left the chart. */
    void onReleased() {}

    @Override
    protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        super.onSizeChanged(width, height, oldWidth, oldHeight);
        arrange();
    }

    // The amounts at the side

    /** Chooses round amounts that enclose the range, and sets {@link #mLeft}. Needs top and bottom. */
    void setRange(@NonNull ChartMath.Range range) {
        int steps = (int) Math.max(
            2, Math.min(5, (mBottom - mTop) / (3 * mText.getTextSize())));
        mTicks = ChartMath.ticks(range, steps);
        setTickLabels(shortAmounts(mTicks));
    }

    /** From 0 to 100 percent. */
    void setPercentRange() {
        mTicks = new double[] {0, PERCENT / 2f, PERCENT};
        NumberFormat format = NumberFormat.getPercentInstance(locale());
        String[] labels = new String[mTicks.length];
        for (int i = 0; i < labels.length; i++) labels[i] = format.format(mTicks[i] / PERCENT);
        setTickLabels(labels);
    }

    private void setTickLabels(String[] labels) {
        mRange = new ChartMath.Range(mTicks[0], mTicks[mTicks.length - 1]);
        mTickLabels = labels;
        float widest = 0;
        for (String label : labels) widest = Math.max(widest, mText.measureText(label));
        mLeft = widest + 8 * mDp;
    }

    float y(double amount) {
        return mBottom - (mBottom - mTop) * (float) mRange.fraction(amount);
    }

    private Locale locale() {
        return getResources().getConfiguration().getLocales().get(0);
    }

    private String[] shortAmounts(double[] amounts) {
        String[] texts = new String[amounts.length];
        for (int i = 0; i < amounts.length; i++) {
            texts[i] = shortAmount(getContext(), Math.round(amounts[i]), 4);
        }
        return texts;
    }

    /**
     * An amount where there is no room for a large one, such as "20L" or "1.5K".
     *
     * @param digits how many of its digits count at most
     */
    @NonNull
    static String shortAmount(@NonNull Context context, long amountMinor, int digits) {
        Locale locale = context.getResources().getConfiguration().getLocales().get(0);
        CompactDecimalFormat format = CompactDecimalFormat.getInstance(
            locale, CompactDecimalFormat.CompactStyle.SHORT);
        format.setMaximumSignificantDigits(digits);
        return format.format(BigDecimal.valueOf(amountMinor).movePointLeft(2));
    }

    void drawAmounts(@NonNull Canvas canvas) {
        float middle = (mText.ascent() + mText.descent()) / 2;
        mText.setTextAlign(Paint.Align.RIGHT);
        for (int i = 0; i < mTicks.length; i++) {
            float y = y(mTicks[i]);
            canvas.drawLine(mLeft, y, mRight, y, mGrid);
            canvas.drawText(mTickLabels[i], mLeft - 6 * mDp, y - middle, mText);
        }
    }

    // Choosing a place

    /** @param action receives the place that the user has chosen, or 0 when none is any more */
    public void setOnChosen(@NonNull IntConsumer action) {
        mOnChosen = action;
    }

    /** @param place 0 for none */
    public void setPlace(int place) {
        mPlace = Math.min(place, mPlaces);
        invalidate();
    }

    public void choose(int place) {
        int valid = Math.max(0, Math.min(mPlaces, place));
        if (valid == mPlace) return;
        setPlace(valid);
        if (mOnChosen != null) mOnChosen.accept(valid);
    }

    /** Up and down scrolls the screen; only a tap or a movement to the side is for the chart. */
    @Override
    public boolean onTouchEvent(@NonNull MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                mDownX = event.getX();
                mDownY = event.getY();
                mDragging = false;
                return true;
            case MotionEvent.ACTION_MOVE:
                float moved = Math.abs(event.getX() - mDownX);
                if (!mDragging && moved > mTouchSlop && moved > Math.abs(event.getY() - mDownY)) {
                    mDragging = true;
                    getParent().requestDisallowInterceptTouchEvent(true);
                }
                if (mDragging) choose(placeAt(event.getX()));
                return true;
            case MotionEvent.ACTION_UP:
                if (mDragging) onReleased();
                else onTapped(event.getX(), event.getY());
                return true;
            case MotionEvent.ACTION_CANCEL:
                if (mDragging) onReleased();
                return true;
            default:
                return super.onTouchEvent(event);
        }
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }

    @Override
    public boolean onKeyDown(int keyCode, @NonNull KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT && mPlace != 1) {
            choose(previous());
        } else if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT && mPlace != mPlaces && mPlace != 0) {
            choose(mPlace + 1);
        } else {
            return super.onKeyDown(keyCode, event);
        }
        return true;
    }

    /** The place before the chosen one, or where to start if none is. */
    int previous() {
        return mPlace == 0 ? mPlaces : mPlace - 1;
    }

    /** Lets TalkBack use the chart like a slider. The state is set by the screen. */
    private final class Slider extends AccessibilityDelegateCompat {
        @Override
        public void onInitializeAccessibilityNodeInfo(@NonNull View host,
                                                      @NonNull AccessibilityNodeInfoCompat info) {
            super.onInitializeAccessibilityNodeInfo(host, info);
            info.setClassName(SeekBar.class.getName());
            int place = mPlace == 0 ? mPlaces : mPlace;
            info.setRangeInfo(RangeInfoCompat.obtain(
                RangeInfoCompat.RANGE_TYPE_INT, 1, mPlaces, place));
            if (mPlace != 0 && mPlace < mPlaces) {
                info.addAction(AccessibilityActionCompat.ACTION_SCROLL_FORWARD);
            }
            if (mPlace != 1) info.addAction(AccessibilityActionCompat.ACTION_SCROLL_BACKWARD);
        }

        @Override
        public boolean performAccessibilityAction(@NonNull View host, int action,
                                                  @Nullable Bundle args) {
            if (action == AccessibilityNodeInfoCompat.ACTION_SCROLL_FORWARD) {
                if (mPlace != 0) choose(mPlace + 1);
                return true;
            }
            if (action == AccessibilityNodeInfoCompat.ACTION_SCROLL_BACKWARD) {
                choose(Math.max(1, previous()));
                return true;
            }
            return super.performAccessibilityAction(host, action, args);
        }
    }
}
