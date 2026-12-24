package androidsamples.java.ManageExpenses.ui.charts;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Path;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/** A piece of the line of a group with its number, for the legend below {@link DayChartView}. */
public class LineKeyView extends View {
    private final LineLook mLook = new LineLook(this);
    private final Path mPath = new Path();
    private final float mDp = getResources().getDisplayMetrics().density;
    private int mIndex;

    public LineKeyView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO); // the name is beside it
    }

    public void setIndex(int index) {
        mIndex = index;
        invalidate();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        setMeasuredDimension(
            (int) Math.ceil(mLook.badge + 28 * mDp), (int) Math.ceil(mLook.badge));
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        float middle = getHeight() / 2f;
        mPath.reset();
        mPath.moveTo(0, middle);
        mPath.lineTo(getWidth() - mLook.badge, middle);
        canvas.drawPath(mPath, mLook.line(mIndex, 1));
        mLook.drawNumber(canvas, mIndex, getWidth() - mLook.badge / 2, middle, 1);
    }
}
