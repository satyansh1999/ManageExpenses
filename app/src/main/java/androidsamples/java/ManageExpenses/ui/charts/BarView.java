package androidsamples.java.ManageExpenses.ui.charts;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.ColorInt;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.OneShotPreDrawListener;

import com.google.android.material.R.attr;
import com.google.android.material.color.MaterialColors;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import androidsamples.java.ManageExpenses.logic.insights.ChartMath;
import androidsamples.java.ManageExpenses.ui.motion.Motion;
import androidsamples.java.ManageExpenses.ui.motion.Tween;

/**
 * One bar of a chart, or one that is divided into pieces. Grows from the start of the line; if the
 * chart has amounts below zero, those grow the other way from a line at zero. TalkBack skips it: the
 * amount must be there as text.
 *
 * <p>When the numbers change, its ends move to their new places. The first numbers are there at once,
 * also those that it gets while it is not on the screen, such as a row that a list uses again for
 * something else.
 */
public class BarView extends View {
    /** Of a bar that steps back behind the chosen one. */
    private static final float FADED = 0.35f;

    private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float mDp = getResources().getDisplayMetrics().density;

    // What to show

    /** Of a single bar; null for one of pieces. */
    @Nullable private ChartMath.Range mRange;
    /** Null until it gets some. */
    @Nullable private long[] mAmounts;
    private int[] mColours = {};
    private List<?> mKeys = Collections.emptyList();

    // What is drawn, in pixels

    /**
     * Of a single bar where it starts, where it ends and where zero is; of pieces the left and right
     * end of each.
     */
    private final Tween mEnds = new Tween(this);
    /** The pieces, and first those on their way out. Null for a single bar. */
    @Nullable private List<Object> mDrawn;
    private int[] mDrawnColours = {};
    /** Whether the numbers have changed since they were arranged. */
    private boolean mWaiting;
    /** Whether nothing was drawn before from which it could move. */
    private boolean mStarts = true;
    private boolean mGrows;

    public BarView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    /** @param range the same for all bars that are compared */
    public void showAmount(long amount, @NonNull ChartMath.Range range, @ColorInt int colour) {
        mRange = range;
        mAmounts = new long[] {amount};
        mColours = new int[] {colour};
        onChanged();
    }

    /** As below, if the pieces are always the same and in the same order. */
    public void showPieces(@NonNull long[] amounts, @NonNull int[] colours) {
        List<Integer> places = new ArrayList<>();
        for (int i = 0; i < amounts.length; i++) places.add(i);
        showPieces(amounts, colours, places);
    }

    /**
     * Fills the whole width with the amounts above zero. Without any, only a frame is left.
     *
     * @param keys what each piece is, so that it is found again when the pieces change
     */
    public void showPieces(@NonNull long[] amounts, @NonNull int[] colours, @NonNull List<?> keys) {
        mRange = null;
        mAmounts = amounts;
        mColours = colours;
        mKeys = keys;
        onChanged();
    }

    /** Lets the bar grow from zero, now if it has its numbers, else as soon as it gets them. */
    public void grow() {
        mGrows = true;
        if (!mWaiting) arrange();
    }

    /** Lets it step back, because the user has chosen another one. */
    public void setFaded(boolean faded) {
        float alpha = faded ? FADED : 1;
        animate().cancel();
        if (Motion.canBeSeen(this)) {
            animate().alpha(alpha).setDuration(Motion.CHANGE).setInterpolator(Motion.GLIDE);
        } else {
            setAlpha(alpha);
        }
    }

    // Where the ends are

    /** They are arranged right before drawing, when the layout is done. */
    private void onChanged() {
        if (!isAttachedToWindow()) mStarts = true;
        invalidate();
        if (mWaiting) return;
        mWaiting = true;
        OneShotPreDrawListener.add(this, () -> {
            if (mWaiting) arrange();
        });
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        onChanged();
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        mWaiting = false; // the listener goes as well
        mStarts = true;
    }

    /** Also when it was hidden: it does not come back with a movement. */
    @Override
    public void onVisibilityAggregated(boolean isVisible) {
        super.onVisibilityAggregated(isVisible);
        if (!isVisible) mStarts = true;
    }

    @Override
    protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        super.onSizeChanged(width, height, oldWidth, oldHeight);
        if (mWaiting) return;
        mStarts = true;
        arrange();
    }

    private void arrange() {
        mWaiting = false;
        if (getWidth() == 0 || mAmounts == null) return;
        if (mRange != null) arrangeAmount(mAmounts[0], mRange);
        else arrangePieces(mAmounts);
        mStarts = false;
        mGrows = false;
    }

    private void arrangeAmount(long amount, ChartMath.Range range) {
        double[] bar = ChartMath.bar(amount, range, getWidth(), 3 * mDp);
        boolean isBelow = amount < 0;
        double start = bar[isBelow ? 1 : 0];
        double zero = range.fraction(0) * getWidth();
        double[] ends = {start, bar[isBelow ? 0 : 1], zero};
        if (mGrows) mEnds.set(start, start, zero);
        else if (mStarts || mDrawn != null) mEnds.set(ends);
        mDrawn = null;
        mDrawnColours = mColours;
        mEnds.to(ends);
    }

    private void arrangePieces(long[] amounts) {
        double[][] pieces = ChartMath.pieces(amounts, getWidth(), 2 * mDp, 3 * mDp);
        List<Object> before = mDrawn == null || mStarts || mGrows
            ? Collections.emptyList() : mDrawn;
        double[] now = mEnds.now();
        List<Object> drawn = new ArrayList<>();
        // The others close the gap above those that have gone.
        for (int i = 0; i < before.size(); i++) {
            if (!mKeys.contains(before.get(i)) && isThere(now, i)) drawn.add(before.get(i));
        }
        int gone = drawn.size();
        drawn.addAll(mKeys);
        int[] colours = new int[drawn.size()];
        double[] from = new double[2 * drawn.size()];
        double[] to = new double[2 * drawn.size()];
        for (int i = 0; i < drawn.size(); i++) {
            int old = before.indexOf(drawn.get(i));
            boolean wasThere = old >= 0 && isThere(now, old);
            if (wasThere) System.arraycopy(now, 2 * old, from, 2 * i, 2);
            if (i >= gone) System.arraycopy(pieces[i - gone], 0, to, 2 * i, 2);
            // One that comes or goes does so in the middle of its place.
            if (!isThere(to, i)) to[2 * i] = to[2 * i + 1] = (from[2 * i] + from[2 * i + 1]) / 2;
            if (!wasThere && !mGrows) {
                from[2 * i] = from[2 * i + 1] = (to[2 * i] + to[2 * i + 1]) / 2;
            }
            colours[i] = i >= gone ? mColours[i - gone] : mDrawnColours[old];
        }
        boolean isSame = !mStarts && !mGrows && drawn.equals(mDrawn);
        mDrawn = drawn;
        mDrawnColours = colours;
        if (!isSame) mEnds.set(mStarts && !mGrows ? to : from);
        mEnds.to(to);
    }

    private static boolean isThere(double[] ends, int piece) {
        return ends[2 * piece + 1] > ends[2 * piece];
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        if (mWaiting) arrange(); // drawn without a window, for a picture
        double[] ends = mEnds.now();
        if (ends.length == 0) return;
        if (getLayoutDirection() == LAYOUT_DIRECTION_RTL) canvas.scale(-1, 1, getWidth() / 2f, 0);
        if (mDrawn == null) drawAmount(canvas, ends);
        else drawPieces(canvas, ends);
    }

    private void drawAmount(Canvas canvas, double[] ends) {
        if (ends[0] != ends[1]) {
            mPaint.setColor(mDrawnColours[0]);
            boolean isBelow = ends[1] < ends[0];
            drawRounded(canvas, (float) Math.min(ends[0], ends[1]),
                (float) Math.max(ends[0], ends[1]), isBelow, !isBelow);
        }
        if ((mRange != null && mRange.min < 0) || (mAmounts != null && mAmounts[0] == 0)) {
            mPaint.setColor(MaterialColors.getColor(this, attr.colorOutline));
            float x = Math.min((float) ends[2], getWidth() - mDp);
            canvas.drawRect(x, 0, x + mDp, getHeight(), mPaint);
        }
    }

    private void drawPieces(Canvas canvas, double[] ends) {
        boolean empty = true;
        for (int i = 0; i < mDrawnColours.length; i++) {
            if (!isThere(ends, i)) continue;
            empty = false;
            mPaint.setColor(mDrawnColours[i]);
            float left = (float) ends[2 * i];
            float right = (float) ends[2 * i + 1];
            drawRounded(canvas, left, right, left < 1, right > getWidth() - 1);
        }
        if (!empty) return;
        mPaint.setColor(MaterialColors.getColor(this, attr.colorOutline));
        mPaint.setStyle(Paint.Style.STROKE);
        mPaint.setStrokeWidth(mDp);
        float corner = 4 * mDp;
        canvas.drawRoundRect(mDp / 2, mDp / 2, getWidth() - mDp / 2, getHeight() - mDp / 2,
            corner, corner, mPaint);
        mPaint.setStyle(Paint.Style.FILL);
    }

    /** Square at the ends that are not rounded, as a bar is at zero. */
    private void drawRounded(Canvas canvas, float left, float right, boolean roundLeft,
                             boolean roundRight) {
        float corner = Math.min(4 * mDp, Math.min(getHeight(), right - left) / 2f);
        canvas.drawRoundRect(left, 0, right, getHeight(), corner, corner, mPaint);
        if (!roundLeft) canvas.drawRect(left, 0, left + corner, getHeight(), mPaint);
        if (!roundRight) canvas.drawRect(right - corner, 0, right, getHeight(), mPaint);
    }
}
