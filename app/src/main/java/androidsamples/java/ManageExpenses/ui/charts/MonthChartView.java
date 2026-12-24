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

import com.google.android.material.R.attr;
import com.google.android.material.color.MaterialColors;

import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import androidsamples.java.ManageExpenses.logic.insights.ChartMath;

/**
 * Amounts by month: as bars, as bars that are divided into parts, as pairs of bars, or as one line
 * per part. The places are the months. A tap opens the expenses of a month; the month that the finger
 * moves across is chosen until it goes up.
 */
public class MonthChartView extends ChartView {
    public enum Kind {
        /** One bar per month. There is only one part. */
        BARS,
        /** The parts of a month on top of each other, together as high as their sum. */
        STACKS,
        /** As above, but all of the same height. */
        SHARES,
        /** Two bars per month, the first part on the left; see {@link #showPairs}. */
        PAIRS,
        LINES
    }

    public interface OnOpen {
        /**
         * @param month index of the month, or -1 for all
         * @param part index of the part that was tapped, or -1 for all
         */
        void open(int month, int part);
    }

    private static final int ALL = -1;
    /** Strength of the bar of a month that is not over. */
    private static final int UNFINISHED_ALPHA = 70;

    private final LineLook mLook = new LineLook(this);
    private final Paint mFill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mShare = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path mPath = new Path();
    private final int mHighlight = MaterialColors.getColor(this, attr.colorSurfaceContainerHighest);
    /** Of the card around the chart. */
    private final int mCard = MaterialColors.getColor(this, attr.colorSurfaceContainer);
    private final int mStrong = MaterialColors.getColor(this, attr.colorOnSurface);

    private final DashPathEffect mDashes =
        new DashPathEffect(new float[] {6 * mDp, 4 * mDp}, 0);

    private Kind mKind = Kind.BARS;
    private List<YearMonth> mMonths = Collections.emptyList();
    private int mCurrent = ALL;
    /** The first month that has both bars of a pair. */
    private int mFirstPair;
    /** By part, then by month. */
    private List<long[]> mParts = Collections.emptyList();
    private int[] mColours = {};
    @Nullable private Long mAverage;
    @Nullable private OnOpen mOnOpen;

    // Worked out in arrange.
    /** By month: the amounts of its parts, as they are drawn. */
    private long[][] mStacks = {};
    private float mSlot;
    private float mBar;
    /** Centres of the numbers at the end of the lines. */
    private double[] mNumbers = {};

    /** What {@link #performClick} opens, if a finger is the reason for it. */
    @Nullable private int[] mTapped;

    public MonthChartView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        mStroke.setStyle(Paint.Style.STROKE);
        mShare.setTextSize(mText.getTextSize());
        mShare.setTextAlign(Paint.Align.CENTER);
        mShare.setTypeface(Typeface.DEFAULT_BOLD);
        setClickable(true);
    }

    /**
     * @param current index of the month that is not over yet, or -1
     * @param parts one array per part, with an amount for each month
     * @param colours one per part; not used for lines, which look as in {@link LineKeyView}
     * @param average for a dashed line, or null
     */
    public void show(@NonNull Kind kind, @NonNull List<YearMonth> months, int current,
                     @NonNull List<long[]> parts, @NonNull int[] colours, @Nullable Long average) {
        mKind = kind;
        mMonths = months;
        mCurrent = current;
        mParts = parts;
        mColours = colours;
        mAverage = average;
        mPlaces = months.size();
        mPlace = Math.min(mPlace, mPlaces);
        arrange();
        invalidate();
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
        show(Kind.PAIRS, months, current, Arrays.asList(before, own),
            new int[] {beforeColour, ownColour}, null);
    }

    public void setOnOpen(@NonNull OnOpen action) {
        mOnOpen = action;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        float height = 170 * mDp + 4 * mText.getTextSize() + mLook.badge / 2;
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), Math.round(height));
    }

    @Override
    void arrange() {
        if (getWidth() == 0 || mMonths.isEmpty()) return;
        boolean lines = mKind == Kind.LINES;
        boolean apart = lines || mKind == Kind.PAIRS; // each amount for itself, not their sum
        mTop = mLook.badge / 2;
        mBottom = getHeight() - 3.5f * mText.getTextSize(); // two lines: months and years
        mRight = getWidth() - (lines ? mLook.badge + 14 * mDp : 0);
        mStacks = new long[mMonths.size()][mParts.size()];
        double min = 0;
        double max = 0;
        for (int month = 0; month < mStacks.length; month++) {
            long sum = 0;
            for (int part = 0; part < mParts.size(); part++) {
                long amount = mParts.get(part)[month];
                mStacks[month][part] = amount;
                sum += amount;
                if (apart) {
                    min = Math.min(min, amount);
                    max = Math.max(max, amount);
                }
            }
            if (!apart) {
                min = Math.min(min, sum);
                max = Math.max(max, sum);
            }
        }
        if (mKind == Kind.SHARES) setPercentRange();
        else setRange(new ChartMath.Range(min, max));
        mSlot = (mRight - mLeft) / mMonths.size();
        mBar = Math.min(40 * mDp, mSlot * (mSlot < 12 * mDp ? 0.85f : 0.7f));
        if (!lines) return;
        double[] ends = new double[mParts.size()];
        for (int i = 0; i < ends.length; i++) ends[i] = y(mParts.get(i)[mMonths.size() - 1]);
        mNumbers = ChartMath.spread(ends, mLook.badge, 0, mBottom + mLook.badge / 2);
    }

    /** Centre of a month. */
    private float x(int month) {
        return mLeft + mSlot * (month + 0.5f);
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        if (mMonths.isEmpty()) return;
        if (mPlace > 0) {
            mFill.setColor(mHighlight);
            float left = mLeft + mSlot * (mPlace - 1);
            canvas.drawRoundRect(left, 0, left + mSlot, mBottom, 4 * mDp, 4 * mDp, mFill);
        }
        drawAmounts(canvas);
        drawMonths(canvas);
        if (mKind == Kind.LINES) {
            drawLines(canvas);
        } else {
            for (int month = 0; month < mStacks.length; month++) {
                if (mKind == Kind.BARS) {
                    drawBar(canvas, month, 0, x(month) - mBar / 2, x(month) + mBar / 2);
                } else if (mKind == Kind.PAIRS) {
                    drawPair(canvas, month);
                } else {
                    drawStack(canvas, month);
                }
            }
            // Where bars go up and down from.
            mStroke.setColor(mText.getColor());
            mStroke.setStrokeWidth(mDp);
            canvas.drawLine(mLeft, y(0), mRight, y(0), mStroke);
        }
        if (mAverage != null) {
            // On a light line, because the dashes can have the colour of the bars.
            mStroke.setColor(mCard);
            mStroke.setStrokeWidth(3.5f * mDp);
            canvas.drawLine(mLeft, y(mAverage), mRight, y(mAverage), mStroke);
            mStroke.setColor(mStrong);
            mStroke.setStrokeWidth(1.5f * mDp);
            mStroke.setPathEffect(mDashes);
            canvas.drawLine(mLeft, y(mAverage), mRight, y(mAverage), mStroke);
            mStroke.setPathEffect(null);
        }
    }

    /** Together as wide as a single bar. */
    private void drawPair(Canvas canvas, int month) {
        float left = x(month) - mBar / 2;
        float right = x(month) + mBar / 2;
        float width = (mBar - mDp) / 2;
        if (month >= mFirstPair) drawBar(canvas, month, 0, left, left + width);
        drawBar(canvas, month, 1, right - width, right);
    }

    private void drawBar(Canvas canvas, int month, int part, float left, float right) {
        long amount = mStacks[month][part];
        if (amount == 0) return;
        float zero = y(0);
        // A small amount beside a very large one is still seen.
        float end = amount > 0 ? Math.min(y(amount), zero - 2 * mDp)
            : Math.max(y(amount), zero + 2 * mDp);
        if (month != mCurrent) {
            mFill.setColor(mColours[part]);
            drawPiece(canvas, left, right, zero, end, true, mFill);
            return;
        }
        // The month is not over: its bar is an outline that is still being filled.
        mFill.setColor(ColorUtils.setAlphaComponent(mColours[part], UNFINISHED_ALPHA));
        drawPiece(canvas, left, right, zero, end, true, mFill);
        mStroke.setColor(mColours[part]);
        mStroke.setStrokeWidth(1.5f * mDp);
        drawPiece(canvas, left, right, zero, end, true, mStroke);
    }

    /** @param round whether the end away from zero is */
    private void drawPiece(Canvas canvas, float left, float right, float from, float to,
                           boolean round, Paint paint) {
        float inset = paint == mStroke ? paint.getStrokeWidth() / 2 : 0;
        float corner = round
            ? Math.min(4 * mDp, Math.min((right - left) / 2, Math.abs(to - from))) : 0;
        float up = to < from ? corner : 0;
        float down = to < from ? 0 : corner;
        mPath.reset();
        mPath.addRoundRect(left + inset, Math.min(from, to) + inset, right - inset,
            Math.max(from, to) - inset, new float[] {up, up, up, up, down, down, down, down},
            Path.Direction.CW);
        canvas.drawPath(mPath, paint);
    }

    private void drawStack(Canvas canvas, int month) {
        float[][] pieces = pieces(month);
        int[] percents = mKind == Kind.SHARES ? ChartMath.percents(mStacks[month]) : null;
        int last = -1;
        for (int i = 0; i < pieces.length; i++) if (pieces[i] != null) last = i;
        for (int i = 0; i < pieces.length; i++) {
            if (pieces[i] == null) continue;
            mFill.setColor(mColours[i]);
            drawPiece(canvas, x(month) - mBar / 2, x(month) + mBar / 2, pieces[i][0], pieces[i][1],
                i == last, mFill);
            if (percents != null) drawShare(canvas, month, pieces[i], percents[i], mColours[i]);
        }
    }

    /**
     * Where the parts of a month are, from zero away; null for a part without room. The month is as
     * high as its sum, so what came back makes the others shorter. If more came back than was spent,
     * the month goes down from zero and shows the parts that did.
     */
    private float[][] pieces(int month) {
        long[] amounts = mStacks[month];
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

    /** Only where there is room; the text below the chart has all of them. */
    private void drawShare(Canvas canvas, int month, float[] piece, int percent,
                           @ColorInt int colour) {
        float height = Math.abs(piece[1] - piece[0]);
        String text = percent + "%";
        if (mShare.measureText(text) > mBar - 2 * mDp) text = String.valueOf(percent);
        if (height < mShare.getTextSize() + 2 * mDp || mShare.measureText(text) > mBar) return;
        mShare.setColor(textOn(colour));
        float middle = (mShare.ascent() + mShare.descent()) / 2;
        canvas.drawText(text, x(month), (piece[0] + piece[1]) / 2 - middle, mShare);
    }

    /** Black or white, whichever is easier to read. */
    @ColorInt
    static int textOn(@ColorInt int background) {
        return ColorUtils.calculateContrast(Color.BLACK, background)
            > ColorUtils.calculateContrast(Color.WHITE, background) ? Color.BLACK : Color.WHITE;
    }

    private void drawLines(Canvas canvas) {
        int last = mMonths.size() - 1;
        for (int i = 0; i < mParts.size(); i++) {
            long[] amounts = mParts.get(i);
            mPath.reset();
            for (int month = 0; month <= last; month++) {
                if (month == 0) mPath.moveTo(x(0), y(amounts[0]));
                else mPath.lineTo(x(month), y(amounts[month]));
            }
            canvas.drawPath(mPath, mLook.line(i));
            float number = (float) mNumbers[i];
            canvas.drawLine(x(last), y(amounts[last]), getWidth() - mLook.badge, number,
                mLook.leader(i));
        }
        int dots = mPlace == 0 ? last : mPlace - 1;
        for (int i = 0; i < mParts.size(); i++) {
            mLook.drawDot(canvas, i, x(dots), y(mParts.get(i)[dots]));
            mLook.drawNumber(canvas, i, getWidth() - mLook.badge / 2, (float) mNumbers[i]);
        }
    }

    /** As many months as there is room for, always with the last, and below them the years. */
    private void drawMonths(Canvas canvas) {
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
        float text = mText.getTextSize();
        float monthLine = mBottom + 1.5f * text;
        float yearLine = mBottom + 2.8f * text;
        mText.setTextAlign(Paint.Align.CENTER);
        int normal = mText.getColor();
        int shownYear = 0;
        float yearEnd = Float.NEGATIVE_INFINITY;
        for (int i = (mMonths.size() - 1) % step; i < mMonths.size(); i += step) {
            YearMonth month = mMonths.get(i);
            boolean current = i == mCurrent;
            mText.setTypeface(current ? Typeface.DEFAULT_BOLD : null);
            mText.setColor(current ? mStrong : normal);
            float half = mText.measureText(names.get(i)) / 2;
            canvas.drawText(names.get(i), inside(x(i), half), monthLine, mText);
            mText.setTypeface(null);
            mText.setColor(normal);
            if (month.getYear() == shownYear) continue;
            String label = year.format(month);
            float yearHalf = mText.measureText(label) / 2;
            float x = inside(x(i), yearHalf);
            if (x - yearHalf < yearEnd + 4 * mDp) continue;
            canvas.drawText(label, x, yearLine, mText);
            yearEnd = x + yearHalf;
            shownYear = month.getYear();
        }
    }

    /** Keeps a centred label from being cut off at the edges. */
    private float inside(float x, float half) {
        return Math.max(half, Math.min(getWidth() - half, x));
    }

    // Taps

    /** Opens the expenses of a part: those of the chosen month, or of all months. */
    public void open(int part) {
        if (mOnOpen != null) mOnOpen.open(mPlace == 0 ? ALL : mPlace - 1, part);
    }

    @Override
    int placeAt(float x) {
        return (int) Math.max(1, Math.min(mPlaces, Math.floor((x - mLeft) / mSlot) + 1));
    }

    @Override
    void onReleased() {
        choose(0);
    }

    @Override
    void onTapped(float x, float y) {
        int month = placeAt(x) - 1;
        int tapped = ALL;
        if (mKind == Kind.STACKS || mKind == Kind.SHARES) {
            float[][] pieces = pieces(month);
            for (int i = 0; i < pieces.length; i++) {
                if (pieces[i] != null && y >= Math.min(pieces[i][0], pieces[i][1])
                    && y <= Math.max(pieces[i][0], pieces[i][1])) tapped = i;
            }
        }
        mTapped = new int[] {month, tapped};
        performClick();
        mTapped = null;
    }

    /** Also for TalkBack and the enter key: opens the chosen month, or all if none is chosen. */
    @Override
    public boolean performClick() {
        super.performClick();
        if (mOnOpen == null) return false;
        if (mTapped != null) mOnOpen.open(mTapped[0], mTapped[1]);
        else mOnOpen.open(mPlace == 0 ? ALL : mPlace - 1, ALL);
        return true;
    }
}
