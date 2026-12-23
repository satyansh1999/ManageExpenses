package androidsamples.java.ManageExpenses;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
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

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.function.IntConsumer;

/**
 * What was spent until each day of the month: one line per group, see {@link Comparison#cumulative}.
 * The user chooses a day by touching the chart, with the arrow keys, or with TalkBack as on a
 * slider; the screen then shows the amounts of that day as text.
 */
public class DayChartView extends View {
    /** Lines at least this long end near the right edge and have their numbers beside it. */
    private static final int SHORTEST_MONTH = 28;

    private final float mDp = getResources().getDisplayMetrics().density;
    private final LineLook mLook = new LineLook(this);
    private final Paint mText = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mGrid = new Paint();
    private final int mTouchSlop = ViewConfiguration.get(getContext()).getScaledTouchSlop();

    private List<long[]> mLines = Collections.emptyList();
    private int mDays = 31;
    /** 0 if no day is chosen. */
    private int mDay;
    @Nullable private IntConsumer mOnDayChosen;

    // Worked out in arrange, whenever the size or the lines change.
    private double[] mTicks = {};
    private String[] mTickLabels = {};
    private ChartMath.Range mRange = new ChartMath.Range(0, 0);
    private float mLeft;
    private float mRight;
    private float mTop;
    private float mBottom;
    private final List<Path> mPaths = new ArrayList<>();
    /** Centre of the number of each line. */
    private float[][] mNumbers = {};

    private float mDownX;
    private float mDownY;
    private boolean mDragging;

    public DayChartView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        mText.setTextSize(getResources().getDimension(R.dimen.chart_text));
        mText.setColor(MaterialColors.getColor(this, attr.colorOnSurfaceVariant));
        mText.setStrokeWidth(1.5f * mDp); // for the line at the chosen day
        mGrid.setColor(MaterialColors.getColor(this, attr.colorOutlineVariant));
        mGrid.setStrokeWidth(mDp);
        setFocusable(true);
        ViewCompat.setAccessibilityDelegate(this, new Slider());
    }

    /**
     * @param lines see {@link Comparison#cumulative}
     * @param days number of days of the longest month
     */
    void setLines(@NonNull List<long[]> lines, int days) {
        mLines = lines;
        mDays = days;
        requestLayout(); // the height depends on the number of lines
        arrange();
        invalidate();
    }

    /** @param day 0 for none */
    void setDay(int day) {
        mDay = Math.min(day, mDays);
        invalidate();
    }

    void setOnDayChosen(@NonNull IntConsumer action) {
        mOnDayChosen = action;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        float text = mText.getTextSize();
        // Room for the numbers of all lines below each other.
        float height = Math.max(200 * mDp, mLines.size() * mLook.badge) + mLook.badge + 2.5f * text;
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), Math.round(height));
    }

    @Override
    protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        super.onSizeChanged(width, height, oldWidth, oldHeight);
        arrange();
    }

    private void arrange() {
        if (getWidth() == 0) return;
        float text = mText.getTextSize();
        mTop = mLook.badge / 2;
        mBottom = getHeight() - 2.5f * text;
        int steps = (int) Math.max(2, Math.min(5, (mBottom - mTop) / (3 * text)));
        mTicks = ChartMath.ticks(ChartMath.Range.of(mLines), steps);
        mRange = new ChartMath.Range(mTicks[0], mTicks[mTicks.length - 1]);
        mTickLabels = labels(mTicks);
        float widest = 0;
        for (String label : mTickLabels) widest = Math.max(widest, mText.measureText(label));
        mLeft = widest + 8 * mDp;
        mRight = getWidth() - mLook.badge - 14 * mDp;

        mPaths.clear();
        for (long[] line : mLines) {
            Path path = new Path();
            for (int i = 0; i < line.length; i++) {
                if (i == 0) path.moveTo(x(1), y(line[0]));
                else path.lineTo(x(i + 1), y(line[i]));
            }
            mPaths.add(path);
        }
        placeNumbers();
    }

    private void placeNumbers() {
        mNumbers = new float[mLines.size()][2];
        List<Integer> atTheEdge = new ArrayList<>();
        List<Integer> inside = new ArrayList<>();
        for (int i = 0; i < mLines.size(); i++) {
            int length = mLines.get(i).length;
            if (length >= SHORTEST_MONTH) atTheEdge.add(i);
            else if (length > 0) inside.add(i);
        }
        spread(atTheEdge, getWidth() - mLook.badge / 2);
        // Only numbers of lines that end near each other can cover each other.
        Collections.sort(inside,
            (a, b) -> Integer.compare(mLines.get(a).length, mLines.get(b).length));
        for (int from = 0; from < inside.size(); ) {
            int to = from + 1;
            while (to < inside.size() && xOfEnd(inside.get(to)) - xOfEnd(inside.get(to - 1))
                < mLook.badge) to++;
            spread(inside.subList(from, to), xOfEnd(inside.get(to - 1)) + mLook.badge / 2 + 8 * mDp);
            from = to;
        }
    }

    private void spread(List<Integer> lines, float x) {
        double[] wanted = new double[lines.size()];
        for (int i = 0; i < wanted.length; i++) wanted[i] = yOfEnd(lines.get(i));
        double[] centres =
            ChartMath.spread(wanted, mLook.badge, 0, mBottom + mLook.badge / 2);
        for (int i = 0; i < wanted.length; i++) {
            mNumbers[lines.get(i)] = new float[] {x, (float) centres[i]};
        }
    }

    private float x(int day) {
        return mLeft + (mRight - mLeft) * (float) ChartMath.dayFraction(day, mDays);
    }

    private float y(double amount) {
        return mBottom - (mBottom - mTop) * (float) mRange.fraction(amount);
    }

    private float xOfEnd(int line) {
        return x(mLines.get(line).length);
    }

    private float yOfEnd(int line) {
        long[] amounts = mLines.get(line);
        return y(amounts[amounts.length - 1]);
    }

    /** Short, such as "20L" or "1.5K", as there is no room for a large amount. */
    private String[] labels(double[] ticks) {
        Locale locale = getResources().getConfiguration().getLocales().get(0);
        CompactDecimalFormat format = CompactDecimalFormat.getInstance(
            locale, CompactDecimalFormat.CompactStyle.SHORT);
        format.setMaximumSignificantDigits(4);
        String[] labels = new String[ticks.length];
        for (int i = 0; i < ticks.length; i++) {
            labels[i] = format.format(BigDecimal.valueOf(Math.round(ticks[i])).movePointLeft(2));
        }
        return labels;
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        float middle = (mText.ascent() + mText.descent()) / 2;
        for (int i = 0; i < mTicks.length; i++) {
            float y = y(mTicks[i]);
            canvas.drawLine(mLeft, y, mRight, y, mGrid);
            mText.setTextAlign(Paint.Align.RIGHT);
            canvas.drawText(mTickLabels[i], mLeft - 6 * mDp, y - middle, mText);
        }
        drawDays(canvas);
        if (mDay > 0) canvas.drawLine(x(mDay), mTop, x(mDay), mBottom, mText);

        for (int i = 0; i < mPaths.size(); i++) canvas.drawPath(mPaths.get(i), mLook.line(i));
        for (int i = 0; i < mPaths.size(); i++) {
            long[] line = mLines.get(i);
            if (line.length == 0) continue;
            canvas.drawLine(xOfEnd(i), yOfEnd(i), mNumbers[i][0] - mLook.badge / 2, mNumbers[i][1],
                mLook.leader(i));
            if (mDay == 0) mLook.drawDot(canvas, i, xOfEnd(i), yOfEnd(i));
            else if (mDay <= line.length) mLook.drawDot(canvas, i, x(mDay), y(line[mDay - 1]));
        }
        for (int i = 0; i < mPaths.size(); i++) {
            if (mLines.get(i).length > 0) {
                mLook.drawNumber(canvas, i, mNumbers[i][0], mNumbers[i][1]);
            }
        }
    }

    /** 1, 5, 10 and so on, or fewer in a large font. */
    private void drawDays(Canvas canvas) {
        mText.setTextAlign(Paint.Align.CENTER);
        float y = getHeight() - mText.descent() - 2 * mDp;
        float room = mText.measureText("30") + 8 * mDp;
        int step = 5;
        while (x(1 + step) - x(1) < room && step < 30) step += 5;
        float end = Float.NEGATIVE_INFINITY;
        for (int day = 1; day <= mDays; day = day == 1 ? step : day + step) {
            if (x(day) - room / 2 < end) continue;
            canvas.drawText(String.valueOf(day), x(day), y, mText);
            end = x(day) + room / 2;
        }
    }

    // Choosing a day

    private void choose(int day) {
        int valid = Math.max(1, Math.min(mDays, day));
        if (valid == mDay) return;
        setDay(valid);
        if (mOnDayChosen != null) mOnDayChosen.accept(valid);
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
                if (mDragging) choose(dayAt(event.getX()));
                return true;
            case MotionEvent.ACTION_UP:
                if (!mDragging) {
                    choose(dayAt(event.getX()));
                    performClick();
                }
                return true;
            default:
                return super.onTouchEvent(event);
        }
    }

    private int dayAt(float x) {
        return ChartMath.dayAt((x - mLeft) / (mRight - mLeft), mDays);
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }

    @Override
    public boolean onKeyDown(int keyCode, @NonNull KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT && mDay != 1) {
            step(-1);
        } else if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT && mDay != mDays && mDay != 0) {
            step(1);
        } else {
            return super.onKeyDown(keyCode, event);
        }
        return true;
    }

    /** From the end of the month if no day is chosen, as that is what the screen then shows. */
    private void step(int by) {
        choose((mDay == 0 ? mDays : mDay) + by);
    }

    /** Lets TalkBack use the chart like a slider. The state is set by the screen. */
    private final class Slider extends AccessibilityDelegateCompat {
        @Override
        public void onInitializeAccessibilityNodeInfo(@NonNull View host,
                                                      @NonNull AccessibilityNodeInfoCompat info) {
            super.onInitializeAccessibilityNodeInfo(host, info);
            info.setClassName(SeekBar.class.getName());
            int day = mDay == 0 ? mDays : mDay;
            info.setRangeInfo(RangeInfoCompat.obtain(
                RangeInfoCompat.RANGE_TYPE_INT, 1, mDays, day));
            if (day < mDays) info.addAction(AccessibilityActionCompat.ACTION_SCROLL_FORWARD);
            if (day > 1) info.addAction(AccessibilityActionCompat.ACTION_SCROLL_BACKWARD);
        }

        @Override
        public boolean performAccessibilityAction(@NonNull View host, int action,
                                                  @Nullable Bundle args) {
            if (action == AccessibilityNodeInfoCompat.ACTION_SCROLL_FORWARD) {
                step(1);
                return true;
            }
            if (action == AccessibilityNodeInfoCompat.ACTION_SCROLL_BACKWARD) {
                step(-1);
                return true;
            }
            return super.performAccessibilityAction(host, action, args);
        }
    }
}
