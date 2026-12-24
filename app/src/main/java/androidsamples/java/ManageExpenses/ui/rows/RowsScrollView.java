package androidsamples.java.ManageExpenses.ui.rows;

import android.content.Context;
import android.util.AttributeSet;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.widget.NestedScrollView;

/**
 * The list of {@link ExpenseRowsFragment}. When the keyboard opens on a low screen, nothing is left
 * for the list until the bars above it have made way. Android takes the focus away from a field
 * inside a view without a height, which would close the keyboard again. So one pixel remains.
 */
public class RowsScrollView extends NestedScrollView {
    public RowsScrollView(@NonNull Context context, @Nullable AttributeSet attributes) {
        super(context, attributes);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
        if (getMeasuredHeight() == 0) setMeasuredDimension(getMeasuredWidthAndState(), 1);
    }
}
