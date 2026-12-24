package androidsamples.java.ManageExpenses.ui.charts;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.text.format.DateFormat;
import android.util.AttributeSet;

import androidx.annotation.ColorInt;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.ColorUtils;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat;

import com.google.android.material.R.attr;
import com.google.android.material.color.MaterialColors;

import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.logic.insights.ChartMath;
import androidsamples.java.ManageExpenses.logic.insights.ChartShape;
import androidsamples.java.ManageExpenses.logic.insights.MonthChoice;
import androidsamples.java.ManageExpenses.ui.motion.Haptics;

/**
 * Amounts by month: as bars, as bars that are divided into parts, as pairs of bars, or as one line
 * per part. The places are the months. What is chosen, and how, is in {@link MonthChoice}: one month,
 * and one part that is followed through all of them. The others stand back then.
 */
public class MonthChartView extends ChartView {
    public enum Kind {
        /** One bar per month, for the sum. Its parts are only seen when one is followed. */
        BARS,
        /** The parts of a month on top of each other, together as high as their sum. */
        STACKS,
        /** As above, but all of the same height. */
        SHARES,
        /** Two bars per month, the first part on the left; see {@link #showPairs}. */
        PAIRS,
        LINES
    }

    /** A category or a type, with an amount for each month. */
    public static final class Part {
        final String mKey;
        final long[] mAmounts;
        @ColorInt final int mColour;

        /**
         * @param key says in another time or kind that it is the same part
         * @param colour not used for lines, which look as in {@link LineKeyView}
         */
        public Part(@NonNull String key, @NonNull long[] amounts, @ColorInt int colour) {
            mKey = key;
            mAmounts = amounts;
            mColour = colour;
        }
    }

    /** Strength of the bar of a month that is not over. */
    private static final int UNFINISHED_ALPHA = 70;
    /** Strength of the months beside the chosen one. */
    private static final double OTHER_MONTH = 0.5;
    /** Strength of the parts beside the one that is followed, and of the average, which is not its. */
    private static final double OTHER_PART = 0.2;
    /** Of the only bar of a month. */
    private static final String SUM = "sum";

    private final Paint mFill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mShare = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path mPath = new Path();
    private final float[] mCorners = new float[8];
    private final int mHighlight = MaterialColors.getColor(this, attr.colorSurfaceContainerHighest);
    /** Of the card around the chart. */
    private final int mCard = MaterialColors.getColor(this, attr.colorSurfaceContainer);

    private final DashPathEffect mDashes =
        new DashPathEffect(new float[] {6 * mDp, 4 * mDp}, 0);

    private final MonthChoice mChoice = new MonthChoice();
    private Kind mKind = Kind.BARS;
    private List<YearMonth> mMonths = Collections.emptyList();
    /** The key of the month that is not over yet, or 0. */
    private int mCurrent;
    /** The first month that has both bars of a pair. */
    private int mFirstPair;
    private List<Part> mParts = Collections.emptyList();
    /** For {@link Kind#BARS}. */
    private Part mSum = new Part(SUM, new long[0], 0);
    @Nullable private Long mAverage;

    // Worked out in layOut
    private float mSlot;
    private float mBar;
    /** By month, then by part in the order of the shape: with and without the sign. */
    private String[][] mShares = {};

    /** Where a finger was the reason for {@link #performClick}; 0 if it was not. */
    private int mTapped;

    public MonthChartView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        mStroke.setStyle(Paint.Style.STROKE);
        mShare.setTextSize(mText.getTextSize());
        mShare.setTextAlign(Paint.Align.CENTER);
        mShare.setTypeface(Typeface.DEFAULT_BOLD);
        setClickable(true);
    }

    /**
     * Any kind but {@link Kind#BARS} and {@link Kind#PAIRS}.
     *
     * @param current index of the month that is not over yet, or -1
     */
    public void show(@NonNull Kind kind, @NonNull List<YearMonth> months, int current,
                     @NonNull List<Part> parts) {
        mAverage = null;
        show(kind, months, current, parts, parts);
    }

    /**
     * One bar for each month.
     *
     * @param current as in {@link #show}
     * @param parts what can be followed, if there is more than one
     * @param average for a dashed line, or null
     */
    public void showBars(@NonNull List<YearMonth> months, int current, @NonNull long[] amounts,
                         @ColorInt int colour, @NonNull List<Part> parts, @Nullable Long average) {
        mSum = new Part(SUM, amounts, colour);
        mAverage = average;
        show(Kind.BARS, months, current, parts, parts);
    }

    /**
     * Two bars for each month: what it is compared with, and the month itself.
     *
     * @param current as in {@link #show}; both of its bars are not over yet
     * @param firstPair the first month with something to compare with. Those before it have only
     *     their own bar, at its usual place
     */
    public void showPairs(@NonNull List<YearMonth> months, int current, int firstPair,
                          @NonNull long[] before, @NonNull long[] own, @ColorInt int beforeColour,
                          @ColorInt int ownColour) {
        mFirstPair = firstPair;
        mAverage = null;
        show(Kind.PAIRS, months, current, Arrays.asList(new Part("before", before, beforeColour),
            new Part("own", own, ownColour)), Collections.emptyList());
    }

    private void show(Kind kind, List<YearMonth> months, int current, List<Part> parts,
                      List<Part> canBeFollowed) {
        List<String> keys = new ArrayList<>();
        for (Part part : canBeFollowed) keys.add(part.mKey);
        mChoice.setMonths(months, keys);
        mKind = kind;
        mMonths = months;
        mCurrent = current < 0 ? 0 : ChartShape.keyOf(months.get(current));
        mParts = parts;
        mPlaces = months.size();
        mPlace = mChoice.shown();
        change();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        float height = 170 * mDp + 4 * mText.getTextSize() + mLook.badge / 2;
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), Math.round(height));
    }

    // Where everything goes

    @Nullable
    @Override
    ChartShape layOut(@NonNull List<Label> labels) {
        if (mMonths.isEmpty()) return null;
        boolean lines = mKind == Kind.LINES;
        mTop = mLook.badge / 2;
        mBottom = getHeight() - 3.5f * mText.getTextSize(); // two lines: months and years
        mRight = getWidth() - (lines ? mLook.badge + 14 * mDp : 0);
        if (mKind == Kind.SHARES) setPercentRange();
        else setRange(range());
        mSlot = (mRight - mLeft) / mMonths.size();
        mBar = Math.min(40 * mDp, mSlot * (mSlot < 12 * mDp ? 0.85f : 0.7f));
        addLabels(labels);

        int[] places = new int[mMonths.size()];
        for (int i = 0; i < places.length; i++) places[i] = ChartShape.keyOf(mMonths.get(i));
        List<Integer> order = order();
        List<ChartShape.Part> parts = new ArrayList<>();
        for (int i : order) {
            Part part = i < 0 ? mSum : mParts.get(i);
            parts.add(new ChartShape.Part(part.mKey, lines, lines ? i : part.mColour));
        }
        ChartShape shape = newShape(mKind == Kind.SHARES, places, parts, mSlot);
        for (int i = 0; i < places.length; i++) shape.setX(i, mLeft + mSlot * (i + 0.5f));
        shape.set(ChartShape.BAR, mBar);
        shape.set(ChartShape.ZERO_LINE, lines ? 0 : 1);
        shape.set(ChartShape.PERCENTAGES, mKind == Kind.SHARES ? 1 : 0);
        String followed = mChoice.followed();
        if (mAverage != null) {
            shape.set(ChartShape.AVERAGE, y(mAverage));
            shape.set(ChartShape.AVERAGE_LINE, followed == null ? 1 : OTHER_PART);
        }
        if (followed != null) {
            for (int i = 0; i < parts.size() - 1; i++) shape.setStrength(i, OTHER_PART);
        }
        if (lines) placeLines(shape);
        else if (mKind == Kind.STACKS || mKind == Kind.SHARES) placeStacks(shape, order);
        else placeBars(shape, order);
        mark(shape);
        return shape;
    }

    /** The parts to draw, by their index, with -1 for the sum. The one that is followed is on top. */
    private List<Integer> order() {
        List<Integer> order = new ArrayList<>();
        int followed = indexOfFollowed();
        if (mKind == Kind.BARS) order.add(-1);
        else for (int i = 0; i < mParts.size(); i++) if (i != followed) order.add(i);
        if (followed >= 0) order.add(followed);
        return order;
    }

    private ChartMath.Range range() {
        List<long[]> amounts = new ArrayList<>();
        if (mKind == Kind.STACKS) amounts.add(sums());
        else if (mKind == Kind.BARS) amounts.add(mSum.mAmounts);
        else for (Part part : mParts) amounts.add(part.mAmounts);
        // If something came back, a part can be more than the sum.
        if (indexOfFollowed() >= 0) amounts.add(mParts.get(indexOfFollowed()).mAmounts);
        return ChartMath.Range.of(amounts);
    }

    private long[] sums() {
        long[] sums = new long[mMonths.size()];
        for (Part part : mParts) {
            for (int month = 0; month < sums.length; month++) sums[month] += part.mAmounts[month];
        }
        return sums;
    }

    private void placeBars(ChartShape shape, List<Integer> order) {
        for (int part = 0; part < order.size(); part++) {
            int index = order.get(part);
            long[] amounts = index < 0 ? mSum.mAmounts : mParts.get(index).mAmounts;
            for (int month = 0; month < amounts.length; month++) {
                boolean isThere = mKind != Kind.PAIRS || index == 1 || month >= mFirstPair;
                shape.setPiece(part, month, y(0), endOf(isThere ? amounts[month] : 0), 1);
            }
        }
    }

    /** A small amount beside a very large one is still seen. */
    private float endOf(long amount) {
        float zero = y(0);
        return amount == 0 ? zero : amount > 0 ? Math.min(y(amount), zero - 2 * mDp)
            : Math.max(y(amount), zero + 2 * mDp);
    }

    private void placeStacks(ChartShape shape, List<Integer> order) {
        long[] amounts = new long[mParts.size()];
        mShares = new String[mMonths.size()][2 * amounts.length];
        for (int month = 0; month < mMonths.size(); month++) {
            for (int i = 0; i < amounts.length; i++) amounts[i] = mParts.get(i).mAmounts[month];
            float[][] pieces = pieces(amounts);
            int[] percents = ChartMath.percents(amounts);
            int last = -1;
            for (int i = 0; i < pieces.length; i++) if (pieces[i] != null) last = i;
            for (int part = 0; part < pieces.length; part++) {
                int i = order.get(part);
                if (i == indexOfFollowed()) {
                    shape.setPiece(part, month, y(0), endOfFollowed(amounts, i), 1);
                } else if (pieces[i] == null) {
                    shape.setPiece(part, month, y(0), y(0), 0);
                } else {
                    shape.setPiece(part, month, pieces[i][0], pieces[i][1], i == last ? 1 : 0);
                }
                mShares[month][2 * part] = percents[i] + "%";
                mShares[month][2 * part + 1] = String.valueOf(percents[i]);
            }
        }
    }

    /** From the zero line, so that the months can be compared. */
    private float endOfFollowed(long[] amounts, int part) {
        if (mKind == Kind.STACKS) return endOf(amounts[part]);
        if (amounts[part] <= 0) return y(0);
        double sum = 0;
        for (long amount : amounts) sum += Math.max(0, amount);
        return Math.min(y(100 * (amounts[part] / sum)), y(0) - 2 * mDp);
    }

    /**
     * Where the parts of a month are, from zero away; null for a part without room. The month is as
     * high as its sum, so what came back makes the others shorter. If more came back than was spent,
     * the month goes down from zero and shows the parts that did.
     */
    private float[][] pieces(long[] amounts) {
        long sum = 0;
        for (long amount : amounts) sum += amount;
        float[][] pieces = new float[amounts.length][];
        boolean shares = mKind == Kind.SHARES;
        if (sum == 0 && !shares) return pieces;
        boolean up = sum > 0 || shares;
        long[] drawn = amounts.clone();
        if (!up) for (int i = 0; i < drawn.length; i++) drawn[i] = -drawn[i];
        float zero = y(0);
        float height = Math.max(2 * mDp, shares ? zero - y(100) : Math.abs(y(sum) - zero));
        double[][] places = ChartMath.pieces(drawn, height, mDp, mDp);
        for (int i = 0; i < pieces.length; i++) {
            if (drawn[i] <= 0) continue;
            float sign = up ? -1 : 1;
            pieces[i] = new float[] {
                zero + sign * (float) places[i][0], zero + sign * (float) places[i][1]};
        }
        return pieces;
    }

    private void placeLines(ChartShape shape) {
        int last = mMonths.size() - 1;
        double[] ends = new double[mParts.size()];
        for (int i = 0; i < ends.length; i++) ends[i] = y(mParts.get(i).mAmounts[last]);
        double[] numbers = ChartMath.spread(ends, mLook.badge, 0, mBottom + mLook.badge / 2);
        for (int part = 0; part < shape.parts.size(); part++) {
            int index = shape.parts.get(part).look;
            long[] amounts = mParts.get(index).mAmounts;
            for (int i = 0; i <= last; i++) shape.setPiece(part, i, y(amounts[i]), y(amounts[i]), 0);
            shape.setLine(part, last, getWidth(), getWidth() - mLook.badge / 2, numbers[index]);
        }
    }

    /** Lets the chosen month stand out. */
    private void mark(ChartShape shape) {
        for (int i = 0; i < shape.places.length; i++) {
            boolean isChosen = i == mPlace - 1;
            shape.setLook(i, mPlace == 0 || isChosen ? 1 : OTHER_MONTH, isChosen ? 1 : 0);
        }
    }

    /** As many months as there is room for, always with the last, and below them the years. */
    private void addLabels(List<Label> labels) {
        Locale locale = getResources().getConfiguration().getLocales().get(0);
        DateTimeFormatter name = DateTimeFormatter.ofPattern("LLL", locale);
        DateTimeFormatter year =
            DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "y"), locale);
        List<String> names = new ArrayList<>();
        float widest = 0;
        mText.setTypeface(Typeface.DEFAULT_BOLD); // as the current month
        for (YearMonth month : mMonths) {
            names.add(name.format(month));
            widest = Math.max(widest, mText.measureText(names.get(names.size() - 1)));
        }
        mText.setTypeface(null);
        int step = 1;
        while (mSlot * step < widest + 4 * mDp && step < mMonths.size()) step++;
        float monthLine = mBottom + 1.5f * mText.getTextSize();
        float yearLine = mBottom + 2.8f * mText.getTextSize();
        int shownYear = 0;
        float yearEnd = Float.NEGATIVE_INFINITY;
        for (int i = (mMonths.size() - 1) % step; i < mMonths.size(); i += step) {
            YearMonth month = mMonths.get(i);
            int key = ChartShape.keyOf(month);
            boolean current = key == mCurrent;
            mText.setTypeface(current ? Typeface.DEFAULT_BOLD : null);
            labels.add(new Label(
                key, names.get(i), monthLine, mText.measureText(names.get(i)) / 2, current));
            mText.setTypeface(null);
            if (month.getYear() == shownYear) continue;
            String label = year.format(month);
            float yearHalf = mText.measureText(label) / 2;
            float x = inside(mLeft + mSlot * (i + 0.5f), yearHalf);
            if (x - yearHalf < yearEnd + 4 * mDp) continue;
            labels.add(new Label(key, label, yearLine, yearHalf, false));
            yearEnd = x + yearHalf;
            shownYear = month.getYear();
        }
    }

    // Drawing

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        ChartShape shape = now();
        if (shape == null) return;
        for (int i = 0; i < shape.places.length; i++) drawMark(canvas, shape, i);
        drawAmounts(canvas, shape);
        drawLabels(canvas, shape);
        canvas.save();
        // Months that come or go do so behind the edge.
        if (shape != mShape) {
            canvas.clipRect((float) shape.get(ChartShape.LEFT), 0, getWidth(), getHeight());
        }
        drawBars(canvas, shape);
        canvas.restore();
        drawAverage(canvas, shape);
        for (int i = 0; i < shape.parts.size(); i++) {
            if (!shape.parts.get(i).isLine) continue;
            drawLine(canvas, shape, i);
            drawLeader(canvas, shape, i);
        }
        for (int i = 0; i < shape.parts.size(); i++) {
            if (!shape.parts.get(i).isLine) continue;
            drawDot(canvas, shape, i);
            drawNumber(canvas, shape, i);
        }
    }

    private void drawMark(Canvas canvas, ChartShape shape, int place) {
        double strength = shape.mark(place);
        if (strength == 0) return;
        float half = (float) shape.get(ChartShape.SLOT) / 2;
        float x = (float) shape.x(place);
        mFill.setColor(mHighlight);
        mFill.setAlpha(LineLook.alpha(strength));
        canvas.drawRoundRect(x - half, 0, x + half, mBottom, 4 * mDp, 4 * mDp, mFill);
    }

    private void drawBars(Canvas canvas, ChartShape shape) {
        for (int part = 0; part < shape.parts.size(); part++) {
            if (shape.parts.get(part).isLine) continue;
            for (int place = 0; place < shape.places.length; place++) {
                drawBar(canvas, shape, part, place);
            }
        }
        // Where bars go up and down from.
        float zero = (float) shape.get(ChartShape.ZERO);
        mStroke.setColor(mText.getColor());
        mStroke.setAlpha(LineLook.alpha(shape.get(ChartShape.ZERO_LINE)));
        mStroke.setStrokeWidth(mDp);
        canvas.drawLine((float) shape.get(ChartShape.LEFT), zero,
            (float) shape.get(ChartShape.RIGHT), zero, mStroke);
    }

    private void drawBar(Canvas canvas, ChartShape shape, int part, int place) {
        float from = (float) shape.start(part, place);
        float to = (float) shape.end(part, place);
        if (Math.abs(to - from) < 0.01f) return;
        float bar = (float) shape.get(ChartShape.BAR);
        float x = (float) shape.x(place);
        float left = x - bar / 2;
        float right = x + bar / 2;
        if (mKind == Kind.PAIRS) {
            // Together as wide as a single bar.
            float width = (bar - mDp) / 2;
            if (part == 0) right = left + width;
            else left = right - width;
        }
        double strength = shape.strength(part) * shape.strengthAt(place);
        double round = shape.round(part, place);
        int colour = shape.parts.get(part).look;
        mFill.setColor(colour);
        boolean isUnfinished = (mKind == Kind.PAIRS || mKind == Kind.BARS)
            && shape.places[place] == mCurrent;
        mFill.setAlpha((int) Math.round((isUnfinished ? UNFINISHED_ALPHA : 255) * strength));
        drawPiece(canvas, left, right, from, to, round, mFill);
        if (isUnfinished) {
            // The month is not over: its bar is an outline that is still being filled.
            mStroke.setColor(colour);
            mStroke.setAlpha(LineLook.alpha(strength));
            mStroke.setStrokeWidth(1.5f * mDp);
            if (Math.abs(to - from) >= 1.5f * mDp) {
                drawPiece(canvas, left, right, from, to, round, mStroke);
            }
        }
        if (mKind == Kind.SHARES) drawShare(canvas, shape, part, place, strength);
    }

    /** @param round from 0 to 1, how much the end away from zero is */
    private void drawPiece(Canvas canvas, float left, float right, float from, float to,
                           double round, Paint paint) {
        float inset = paint == mStroke ? paint.getStrokeWidth() / 2 : 0;
        float corner = (float) round
            * Math.min(4 * mDp, Math.min((right - left) / 2, Math.abs(to - from)));
        Arrays.fill(mCorners, 0, 4, to < from ? corner : 0);
        Arrays.fill(mCorners, 4, 8, to < from ? 0 : corner);
        mPath.reset();
        mPath.addRoundRect(left + inset, Math.min(from, to) + inset, right - inset,
            Math.max(from, to) - inset, mCorners, Path.Direction.CW);
        canvas.drawPath(mPath, paint);
    }

    /** Only where there is room; the text below the chart has all of them. */
    private void drawShare(Canvas canvas, ChartShape shape, int part, int place, double strength) {
        int month = mShape == null ? -1 : mShape.indexOf(shape.places[place]);
        int own = mShape == null ? -1 : part - (shape.parts.size() - mShape.parts.size());
        if (month < 0 || own < 0 || (mChoice.followed() != null && own < mShape.parts.size() - 1)) {
            return;
        }
        float bar = (float) shape.get(ChartShape.BAR);
        String text = mShares[month][2 * own];
        if (mShare.measureText(text) > bar - 2 * mDp) text = mShares[month][2 * own + 1];
        double height = Math.abs(shape.end(part, place) - shape.start(part, place));
        if (height < mShare.getTextSize() + 2 * mDp || mShare.measureText(text) > bar) return;
        int background = place == mPlace - 1 ? mHighlight : mCard;
        mShare.setColor(textOn(
            ColorUtils.blendARGB(background, shape.parts.get(part).look, (float) strength)));
        mShare.setAlpha(LineLook.alpha(shape.get(ChartShape.PERCENTAGES)));
        float middle = (mShare.ascent() + mShare.descent()) / 2;
        canvas.drawText(text, (float) shape.x(place),
            (float) (shape.start(part, place) + shape.end(part, place)) / 2 - middle, mShare);
    }

    /** Black or white, whichever is easier to read. */
    @ColorInt
    static int textOn(@ColorInt int background) {
        return ColorUtils.calculateContrast(Color.BLACK, background)
            > ColorUtils.calculateContrast(Color.WHITE, background) ? Color.BLACK : Color.WHITE;
    }

    private void drawAverage(Canvas canvas, ChartShape shape) {
        int alpha = LineLook.alpha(shape.get(ChartShape.AVERAGE_LINE));
        if (alpha == 0) return;
        float left = (float) shape.get(ChartShape.LEFT);
        float right = (float) shape.get(ChartShape.RIGHT);
        float y = (float) shape.get(ChartShape.AVERAGE);
        // On a light line, because the dashes can have the colour of the bars.
        mStroke.setColor(mCard);
        mStroke.setAlpha(alpha);
        mStroke.setStrokeWidth(3.5f * mDp);
        canvas.drawLine(left, y, right, y, mStroke);
        mStroke.setColor(mStrong);
        mStroke.setAlpha(alpha);
        mStroke.setStrokeWidth(1.5f * mDp);
        mStroke.setPathEffect(mDashes);
        canvas.drawLine(left, y, right, y, mStroke);
        mStroke.setPathEffect(null);
    }

    // What is chosen

    /** As it was before the view was made anew. Call it before the first numbers. */
    public void restore(@Nullable YearMonth selected, @Nullable String followed) {
        mChoice.restore(selected, followed);
    }

    /** The month that was tapped, whatever a finger reads at the moment. */
    @Nullable
    public YearMonth selectedMonth() {
        return mChoice.selectedMonth();
    }

    /** Its index, or -1 for all. */
    public int selectedIndex() {
        return mChoice.selected() - 1;
    }

    /** The key of the part that is followed. */
    @Nullable
    public String followed() {
        return mChoice.followed();
    }

    /** Its index, or -1 if none is. */
    public int indexOfFollowed() {
        for (int i = 0; i < mParts.size(); i++) {
            if (mParts.get(i).mKey.equals(mChoice.followed())) return i;
        }
        return -1;
    }

    /** Lets a part stand on the zero line, or back to the others if it does already. */
    public void follow(@NonNull String key) {
        mChoice.follow(key);
        change();
        tellChosen();
    }

    /** Whether a finger moves across at the moment. */
    public boolean isBeingRead() {
        return mChoice.isBeingRead();
    }

    @Override
    public void setPlace(int place) {
        mChoice.select(place);
        showChosen();
    }

    @Override
    public void choose(int place) {
        mChoice.select(Math.max(0, Math.min(mPlaces, place)));
        chosen();
    }

    @Override
    void read(int place) {
        if (mChoice.isBeingRead() && place == mPlace) return;
        mChoice.read(place);
        Haptics.step(this);
        chosen();
    }

    @Override
    void onReleased() {
        mChoice.letGo();
        chosen();
    }

    private void chosen() {
        showChosen();
        tellChosen();
    }

    private void showChosen() {
        mPlace = mChoice.shown();
        if (mShape == null) return;
        ChartShape next = mShape.copy(); // only the look of the months is another
        mark(next);
        if (!next.isSame(mShape)) moveTo(next);
    }

    @Override
    int keyOf(int place) {
        return ChartShape.keyOf(mMonths.get(place - 1));
    }

    @Override
    int placeAt(float x) {
        return (int) Math.max(1, Math.min(mPlaces, Math.floor((x - mLeft) / mSlot) + 1));
    }

    @Override
    void onTapped(float x, float y) {
        if (mMonths.isEmpty()) return;
        mTapped = placeAt(x);
        performClick();
        mTapped = 0;
    }

    /**
     * Also for TalkBack and the enter key, which have no place: goes back to all months, or starts
     * with the last one.
     */
    @Override
    public boolean performClick() {
        super.performClick();
        mChoice.tap(mTapped > 0 ? mTapped : mChoice.selected() > 0 ? mChoice.selected() : mPlaces);
        chosen();
        return true;
    }

    @Override
    void describeClick(@NonNull AccessibilityNodeInfoCompat info) {
        info.addAction(new AccessibilityActionCompat(AccessibilityNodeInfoCompat.ACTION_CLICK,
            getResources().getString(mChoice.selected() > 0
                ? R.string.insights_show_all_months : R.string.insights_choose_last_month)));
    }
}
