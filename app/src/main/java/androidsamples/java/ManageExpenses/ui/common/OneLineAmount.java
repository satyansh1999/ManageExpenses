package androidsamples.java.ManageExpenses.ui.common;

import android.content.Context;
import android.graphics.Paint;
import android.text.TextPaint;
import android.util.AttributeSet;
import android.util.TypedValue;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import androidsamples.java.ManageExpenses.ui.motion.RollingTextView;

/**
 * A large amount as wide as its row. A long one is smaller, so that it always fits on one line. The
 * height stays the same, so that nothing below it moves when the amount is another.
 */
public class OneLineAmount extends RollingTextView {
    private final TextPaint mLargest;

    public OneLineAmount(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        mLargest = new TextPaint(getPaint());
    }

    @Override
    protected void onTextChanged(CharSequence text, int start, int before, int after) {
        super.onTextChanged(text, start, before, after);
        requestLayout(); // the text view would not ask for it, as its own size stays the same
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        float room = MeasureSpec.getSize(widthMeasureSpec) - getPaddingLeft() - getPaddingRight();
        float width = mLargest.measureText(getText().toString());
        float size = mLargest.getTextSize();
        // A little less, because letters do not get smaller in exact proportion.
        if (width > room && room > 0) size *= room / width * 0.98f;
        if (size != getTextSize()) setTextSize(TypedValue.COMPLEX_UNIT_PX, size);
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
        Paint.FontMetricsInt line = mLargest.getFontMetricsInt();
        int height = line.bottom - line.top + getPaddingTop() + getPaddingBottom();
        setMeasuredDimension(getMeasuredWidth(), Math.max(height, getMeasuredHeight()));
    }
}
