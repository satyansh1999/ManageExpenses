package androidsamples.java.ManageExpenses.ui.common;

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Puts an amount at the end of a row. Has two children: the texts and the amount. The amount goes
 * below the texts when it would need more than half of the width, as large amounts in a large font
 * do; the texts would otherwise be squeezed to nothing.
 */
public class AmountRow extends ViewGroup {
    private boolean mBelow;

    public AmountRow(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        View texts = getChildAt(0);
        View amount = getChildAt(1);
        int width = MeasureSpec.getSize(widthMeasureSpec);
        int room = Math.max(0, width - getPaddingLeft() - getPaddingRight());
        int unlimited = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED);
        int amountWidth = 0;
        int amountHeight = 0;
        if (amount.getVisibility() != GONE) {
            amount.measure(MeasureSpec.makeMeasureSpec(room, MeasureSpec.AT_MOST), unlimited);
            amountWidth = amount.getMeasuredWidth() + startMargin(amount);
            amountHeight = amount.getMeasuredHeight();
        }
        boolean hasTexts = texts.getVisibility() != GONE;
        mBelow = hasTexts && amountWidth > room / 2;
        int textsWidth = mBelow ? room : room - amountWidth;
        texts.measure(MeasureSpec.makeMeasureSpec(textsWidth, MeasureSpec.EXACTLY),
            hasTexts ? unlimited : MeasureSpec.makeMeasureSpec(0, MeasureSpec.EXACTLY));
        int height = mBelow ? texts.getMeasuredHeight() + amountHeight
            : Math.max(texts.getMeasuredHeight(), amountHeight);
        height = Math.max(height + getPaddingTop() + getPaddingBottom(), getSuggestedMinimumHeight());
        setMeasuredDimension(width, resolveSize(height, heightMeasureSpec));
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        View texts = getChildAt(0);
        View amount = getChildAt(1);
        int content = mBelow ? texts.getMeasuredHeight() + amount.getMeasuredHeight()
            : texts.getMeasuredHeight();
        int free = getHeight() - getPaddingTop() - getPaddingBottom();
        int y = getPaddingTop() + (free - content) / 2;
        place(texts, true, y);
        if (amount.getVisibility() == GONE) return;
        place(amount, false, mBelow ? y + texts.getMeasuredHeight()
            : getPaddingTop() + (free - amount.getMeasuredHeight()) / 2);
    }

    private void place(View child, boolean atStart, int y) {
        boolean atLeft = atStart == (getLayoutDirection() == LAYOUT_DIRECTION_LTR);
        int x = atLeft ? getPaddingLeft()
            : getWidth() - getPaddingRight() - child.getMeasuredWidth();
        child.layout(x, y, x + child.getMeasuredWidth(), y + child.getMeasuredHeight());
    }

    private static int startMargin(View child) {
        return ((MarginLayoutParams) child.getLayoutParams()).getMarginStart();
    }

    @Override
    public LayoutParams generateLayoutParams(AttributeSet attrs) {
        return new MarginLayoutParams(getContext(), attrs);
    }

    @Override
    protected LayoutParams generateLayoutParams(LayoutParams params) {
        return new MarginLayoutParams(params);
    }

    @Override
    protected LayoutParams generateDefaultLayoutParams() {
        return new MarginLayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
    }

    @Override
    protected boolean checkLayoutParams(LayoutParams params) {
        return params instanceof MarginLayoutParams;
    }
}
