package androidsamples.java.ManageExpenses.ui.charts;

import android.content.Context;
import android.graphics.Canvas;
import android.util.AttributeSet;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import androidsamples.java.ManageExpenses.logic.insights.ChartMath;
import androidsamples.java.ManageExpenses.logic.insights.ChartShape;
import androidsamples.java.ManageExpenses.logic.insights.Comparison;
import androidsamples.java.ManageExpenses.logic.insights.MonthChoice;
import androidsamples.java.ManageExpenses.ui.motion.Haptics;

/**
 * What was spent until each day of the month: one line per group, see {@link Comparison#cumulative}.
 * The places are the days. What is chosen follows the rules of {@link MonthChoice}.
 */
public class DayChartView extends ChartView {
    /** Lines at least this long end near the right edge and have their numbers beside it. */
    private static final int SHORTEST_MONTH = 28;

    private List<long[]> mLines = Collections.emptyList();
    private List<?> mKeys = Collections.emptyList();
    /** The day that stays when the finger goes up; 0 for none. */
    private int mSelected;

    // Worked out in layOut
    /** Centre of the number of each line. */
    private float[][] mNumbers = {};

    public DayChartView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        mText.setStrokeWidth(1.5f * mDp); // for the line at the chosen day
    }

    /**
     * @param lines see {@link Comparison#cumulative}
     * @param days number of days of the longest month
     * @param keys one per line, for what it is about. When the lines change, one with the same key
     *     moves, and the others go or are drawn anew
     */
    public void setLines(@NonNull List<long[]> lines, int days, @NonNull List<?> keys) {
        if (lines.size() != mLines.size()) requestLayout(); // the height depends on their number
        mLines = lines;
        mKeys = keys;
        mPlaces = days;
        change();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        float text = mText.getTextSize();
        // Room for the numbers of all lines below each other.
        float height = Math.max(200 * mDp, mLines.size() * mLook.badge) + mLook.badge + 2.5f * text;
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), Math.round(height));
    }

    @Nullable
    @Override
    ChartShape layOut(@NonNull List<Label> labels) {
        mTop = mLook.badge / 2;
        mBottom = getHeight() - 2.5f * mText.getTextSize();
        setRange(ChartMath.Range.of(mLines));
        mRight = getWidth() - mLook.badge - 14 * mDp;
        placeNumbers();
        addLabels(labels);

        int[] days = new int[mPlaces];
        for (int i = 0; i < days.length; i++) days[i] = i + 1;
        List<ChartShape.Part> parts = new ArrayList<>();
        for (int i = 0; i < mLines.size(); i++) {
            if (mLines.get(i).length > 0) parts.add(new ChartShape.Part(mKeys.get(i).toString(), true, i));
        }
        ChartShape shape =
            newShape(false, days, parts, (mRight - mLeft) / Math.max(1, mPlaces - 1));
        for (int i = 0; i < days.length; i++) shape.setX(i, x(i + 1));
        for (int part = 0; part < parts.size(); part++) {
            int index = parts.get(part).look;
            long[] line = mLines.get(index);
            for (int i = 0; i < line.length; i++) shape.setPiece(part, i, y(line[i]), y(line[i]), 0);
            shape.setLine(
                part, line.length - 1, getWidth(), mNumbers[index][0], mNumbers[index][1]);
        }
        return shape;
    }

    @Override
    int keyOf(int place) {
        return place;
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
        ChartShape shape = now();
        if (shape == null) return;
        drawAmounts(canvas, shape);
        drawLabels(canvas, shape);
        int chosen = mPlace == 0 ? -1 : shape.indexOf(mPlace);
        if (chosen >= 0) {
            float x = (float) shape.x(chosen);
            canvas.drawLine(x, mTop, x, mBottom, mText);
        }
        int parts = shape.parts.size();
        for (int i = 0; i < parts; i++) drawLine(canvas, shape, i);
        for (int i = 0; i < parts; i++) {
            drawLeader(canvas, shape, i);
            drawDot(canvas, shape, i);
        }
        for (int i = 0; i < parts; i++) drawNumber(canvas, shape, i);
    }

    /** 1, 5, 10 and so on, or fewer in a large font. */
    private void addLabels(List<Label> labels) {
        float y = getHeight() - mText.descent() - 2 * mDp;
        float room = mText.measureText("30") + 8 * mDp;
        int step = 5;
        while (x(1 + step) - x(1) < room && step < 30) step += 5;
        float end = Float.NEGATIVE_INFINITY;
        for (int day = 1; day <= mPlaces; day = day == 1 ? step : day + step) {
            if (x(day) - room / 2 < end) continue;
            labels.add(new Label(day, String.valueOf(day), y, 0, false));
            end = x(day) + room / 2;
        }
    }

    @Override
    int placeAt(float x) {
        return ChartMath.dayAt((x - mLeft) / (mRight - mLeft), mPlaces);
    }

    @Override
    public void setPlace(int place) {
        super.setPlace(place);
        mSelected = mPlace;
    }

    @Override
    public int selected() {
        return mSelected;
    }

    @Override
    void onTapped(int place) {
        choose(place == mSelected ? 0 : place);
    }

    @Override
    void read(int place) {
        if (place == mPlace) return;
        mPlace = place;
        invalidate();
        Haptics.smallStep(this);
        tellChosen();
    }

    @Override
    void onReleased() {
        mPlace = mSelected;
        invalidate();
        tellChosen();
    }

    /** Without a chosen day the chart shows the whole month, which is its last day. */
    @Override
    int previous() {
        return (mPlace == 0 ? mPlaces : mPlace) - 1;
    }
}
