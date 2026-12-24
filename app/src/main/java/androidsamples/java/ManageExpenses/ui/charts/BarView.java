package androidsamples.java.ManageExpenses.ui.charts;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.ColorInt;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.R.attr;
import com.google.android.material.color.MaterialColors;

import androidsamples.java.ManageExpenses.logic.insights.ChartMath;

/**
 * One bar of a chart, or one that is divided into pieces. Grows from the start of the line; if the
 * chart has amounts below zero, those grow the other way from a line at zero. TalkBack skips it: the
 * amount must be there as text.
 */
public class BarView extends View {
    private static final long[] NOTHING = {0};

    private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float mDp = getResources().getDisplayMetrics().density;
    /** Of a single bar; null for one of pieces. */
    @Nullable private ChartMath.Range mRange = new ChartMath.Range(0, 0);
    private long[] mAmounts = NOTHING;
    private int[] mColours = {0};

    public BarView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    /** @param range the same for all bars that are compared */
    public void showAmount(long amount, @NonNull ChartMath.Range range, @ColorInt int colour) {
        mRange = range;
        mAmounts = new long[] {amount};
        mColours = new int[] {colour};
        invalidate();
    }

    /** Fills the whole width with the amounts above zero. Without any, only a frame is left. */
    public void showPieces(@NonNull long[] amounts, @NonNull int[] colours) {
        mRange = null;
        mAmounts = amounts;
        mColours = colours;
        invalidate();
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        if (getLayoutDirection() == LAYOUT_DIRECTION_RTL) canvas.scale(-1, 1, getWidth() / 2f, 0);
        if (mRange != null) drawAmount(canvas, mRange);
        else drawPieces(canvas);
    }

    private void drawAmount(Canvas canvas, ChartMath.Range range) {
        double[] bar = ChartMath.bar(mAmounts[0], range, getWidth(), 3 * mDp);
        if (bar[1] > bar[0]) {
            mPaint.setColor(mColours[0]);
            boolean left = mAmounts[0] < 0;
            drawRounded(canvas, (float) bar[0], (float) bar[1], left, !left);
        }
        float zero = (float) range.fraction(0) * getWidth();
        if (range.min < 0 || bar[1] == bar[0]) {
            mPaint.setColor(MaterialColors.getColor(this, attr.colorOutline));
            float x = Math.min(zero, getWidth() - mDp);
            canvas.drawRect(x, 0, x + mDp, getHeight(), mPaint);
        }
    }

    private void drawPieces(Canvas canvas) {
        double[][] pieces = ChartMath.pieces(mAmounts, getWidth(), 2 * mDp, 3 * mDp);
        boolean empty = true;
        for (int i = 0; i < pieces.length; i++) {
            if (pieces[i][1] == 0) continue;
            empty = false;
            mPaint.setColor(mColours[i]);
            drawRounded(canvas, (float) pieces[i][0], (float) pieces[i][1], pieces[i][0] == 0,
                pieces[i][1] > getWidth() - 1);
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
