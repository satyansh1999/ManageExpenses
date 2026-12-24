package androidsamples.java.ManageExpenses.ui.charts;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import androidsamples.java.ManageExpenses.logic.insights.ChartMath;
import androidsamples.java.ManageExpenses.logic.insights.Comparison;

/**
 * What was spent until each day of the month: one line per group, see {@link Comparison#cumulative}.
 * The places are the days. A tap chooses a day as well.
 */
public class DayChartView extends ChartView {
    /** Lines at least this long end near the right edge and have their numbers beside it. */
    private static final int SHORTEST_MONTH = 28;

    private final LineLook mLook = new LineLook(this);

    private List<long[]> mLines = Collections.emptyList();

    // Worked out in arrange, whenever the size or the lines change.
    private final List<Path> mPaths = new ArrayList<>();
    /** Centre of the number of each line. */
    private float[][] mNumbers = {};

    public DayChartView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        mText.setStrokeWidth(1.5f * mDp); // for the line at the chosen day
    }

    /**
     * @param lines see {@link Comparison#cumulative}
     * @param days number of days of the longest month
     */
    public void setLines(@NonNull List<long[]> lines, int days) {
        mLines = lines;
        mPlaces = days;
        requestLayout(); // the height depends on the number of lines
        arrange();
        invalidate();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        float text = mText.getTextSize();
        // Room for the numbers of all lines below each other.
        float height = Math.max(200 * mDp, mLines.size() * mLook.badge) + mLook.badge + 2.5f * text;
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), Math.round(height));
    }

    @Override
    void arrange() {
        if (getWidth() == 0) return;
        float text = mText.getTextSize();
        mTop = mLook.badge / 2;
        mBottom = getHeight() - 2.5f * text;
        setRange(ChartMath.Range.of(mLines));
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
        return mLeft + (mRight - mLeft) * (float) ChartMath.dayFraction(day, mPlaces);
    }

    private float xOfEnd(int line) {
        return x(mLines.get(line).length);
    }

    private float yOfEnd(int line) {
        long[] amounts = mLines.get(line);
        return y(amounts[amounts.length - 1]);
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        drawAmounts(canvas);
        drawDays(canvas);
        if (mPlace > 0) canvas.drawLine(x(mPlace), mTop, x(mPlace), mBottom, mText);

        for (int i = 0; i < mPaths.size(); i++) canvas.drawPath(mPaths.get(i), mLook.line(i));
        for (int i = 0; i < mPaths.size(); i++) {
            long[] line = mLines.get(i);
            if (line.length == 0) continue;
            canvas.drawLine(xOfEnd(i), yOfEnd(i), mNumbers[i][0] - mLook.badge / 2, mNumbers[i][1],
                mLook.leader(i));
            if (mPlace == 0) mLook.drawDot(canvas, i, xOfEnd(i), yOfEnd(i));
            else if (mPlace <= line.length) mLook.drawDot(canvas, i, x(mPlace), y(line[mPlace - 1]));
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
        for (int day = 1; day <= mPlaces; day = day == 1 ? step : day + step) {
            if (x(day) - room / 2 < end) continue;
            canvas.drawText(String.valueOf(day), x(day), y, mText);
            end = x(day) + room / 2;
        }
    }

    @Override
    int placeAt(float x) {
        return ChartMath.dayAt((x - mLeft) / (mRight - mLeft), mPlaces);
    }

    @Override
    void onTapped(float x, float y) {
        choose(placeAt(x));
        performClick();
    }

    /** Without a chosen day the chart shows the whole month, which is its last day. */
    @Override
    int previous() {
        return (mPlace == 0 ? mPlaces : mPlace) - 1;
    }
}
