package androidsamples.java.ManageExpenses.ui.editor;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.util.TypedValue;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/** The sign of a currency with a small arrow, as the icon of a field in which it can be chosen. */
final class SymbolDrawable extends Drawable {
    private static final int HEIGHT_DP = 24;
    private static final int ARROW_DP = 8;
    private static final int GAP_DP = 3;

    private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path mArrow = new Path();
    private final String mSymbol;
    private final float mTextWidth;
    private final float mDp;
    @Nullable private ColorStateList mTint;

    SymbolDrawable(@NonNull Context context, @NonNull String symbol) {
        mSymbol = symbol;
        mDp = context.getResources().getDisplayMetrics().density;
        mPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        // Longer ones, such as "CHF", are smaller, so that they leave room for the amount.
        mPaint.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP,
            symbol.length() > 2 ? 12 : 16, context.getResources().getDisplayMetrics()));
        mTextWidth = mPaint.measureText(symbol);
    }

    @Override
    public int getIntrinsicWidth() {
        return Math.round(mTextWidth + (GAP_DP + ARROW_DP) * mDp);
    }

    @Override
    public int getIntrinsicHeight() {
        return Math.round(HEIGHT_DP * mDp);
    }

    @Override
    public void draw(@NonNull Canvas canvas) {
        Rect bounds = getBounds();
        Paint.FontMetrics font = mPaint.getFontMetrics();
        float middle = bounds.exactCenterY();
        canvas.drawText(mSymbol, bounds.left, middle - (font.ascent + font.descent) / 2, mPaint);
        float left = bounds.left + mTextWidth + GAP_DP * mDp;
        float size = ARROW_DP * mDp;
        mArrow.rewind();
        mArrow.moveTo(left, middle - size / 4);
        mArrow.lineTo(left + size, middle - size / 4);
        mArrow.lineTo(left + size / 2, middle + size / 4);
        mArrow.close();
        canvas.drawPath(mArrow, mPaint);
    }

    @Override
    public void setTintList(@Nullable ColorStateList tint) {
        mTint = tint;
        onStateChange(getState());
    }

    @Override
    public boolean isStateful() {
        return mTint != null && mTint.isStateful();
    }

    @Override
    protected boolean onStateChange(@NonNull int[] state) {
        if (mTint == null) return false;
        int colour = mTint.getColorForState(state, mTint.getDefaultColor());
        if (colour == mPaint.getColor()) return false;
        mPaint.setColor(colour);
        invalidateSelf();
        return true;
    }

    @Override
    public void setAlpha(int alpha) {
        mPaint.setAlpha(alpha);
    }

    @Override
    public void setColorFilter(@Nullable ColorFilter filter) {
        mPaint.setColorFilter(filter);
    }

    @Override
    @SuppressWarnings("deprecation") // still abstract
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
