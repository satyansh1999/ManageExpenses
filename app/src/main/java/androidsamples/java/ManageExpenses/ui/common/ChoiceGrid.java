package androidsamples.java.ManageExpenses.ui.common;

import android.content.Context;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.RadioButton;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.content.res.AppCompatResources;
import androidx.core.view.AccessibilityDelegateCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat;

import java.util.function.IntConsumer;

import androidsamples.java.ManageExpenses.R;

/**
 * Small pictures to choose one of, such as icons or colours, in as many columns as fit. A ring marks
 * the chosen one, and TalkBack reads them as radio buttons with their names.
 */
public class ChoiceGrid extends ViewGroup {
    /** Side of the square that can be tapped, in dp. Six fit beside each other on a small phone. */
    private static final int CELL = 52;
    private static final int PICTURE = 40;

    private final int mCell;
    private int mColumns = 1;
    private int mChosen = -1;

    public ChoiceGrid(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        mCell = dp(CELL);
    }

    /** Adds a choice. It gets the next index, counted from 0. */
    public void add(@NonNull View picture, @NonNull CharSequence name, @NonNull IntConsumer onTapped) {
        int index = getChildCount();
        FrameLayout cell = new FrameLayout(getContext());
        cell.addView(picture,
            new FrameLayout.LayoutParams(dp(PICTURE), dp(PICTURE), Gravity.CENTER));
        cell.setBackgroundResource(R.drawable.choice_ring);
        TypedValue ripple = new TypedValue();
        getContext().getTheme().resolveAttribute(
            android.R.attr.selectableItemBackgroundBorderless, ripple, true);
        cell.setForeground(AppCompatResources.getDrawable(getContext(), ripple.resourceId));
        cell.setContentDescription(name);
        cell.setFocusable(true);
        cell.setOnClickListener(v -> onTapped.accept(index));
        ViewCompat.setAccessibilityDelegate(cell, new AccessibilityDelegateCompat() {
            @Override
            public void onInitializeAccessibilityNodeInfo(
                @NonNull View host, @NonNull AccessibilityNodeInfoCompat info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName(RadioButton.class.getName());
                info.setCheckable(true);
                info.setChecked(index == mChosen);
                info.setSelected(false); // would be read in addition to "checked"
            }
        });
        addView(cell);
    }

    public void setChosen(int index) {
        mChosen = index;
        for (int i = 0; i < getChildCount(); i++) getChildAt(i).setSelected(i == index);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = MeasureSpec.getSize(widthMeasureSpec);
        mColumns = Math.max(1, width / mCell);
        int cell = MeasureSpec.makeMeasureSpec(mCell, MeasureSpec.EXACTLY);
        for (int i = 0; i < getChildCount(); i++) getChildAt(i).measure(cell, cell);
        int rows = (getChildCount() + mColumns - 1) / mColumns;
        setMeasuredDimension(width, resolveSize(rows * mCell, heightMeasureSpec));
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        boolean leftToRight = getLayoutDirection() == LAYOUT_DIRECTION_LTR;
        // The first and the last column touch the edges, so that the grid lines up with the rest.
        float step = mColumns == 1 ? 0 : (getWidth() - mCell) / (float) (mColumns - 1);
        for (int i = 0; i < getChildCount(); i++) {
            int x = Math.round(i % mColumns * step);
            if (!leftToRight) x = getWidth() - mCell - x;
            int y = i / mColumns * mCell;
            getChildAt(i).layout(x, y, x + mCell, y + mCell);
        }
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
