package androidsamples.java.ManageExpenses.ui.charts;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.os.Bundle;
import android.util.AttributeSet;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.accessibility.AccessibilityEvent;
import android.widget.Button;

import androidx.annotation.ColorInt;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.ColorUtils;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat;
import androidx.customview.widget.ExploreByTouchHelper;

import com.google.android.material.R.attr;
import com.google.android.material.color.MaterialColors;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.TextStyle;
import java.util.List;
import java.util.Locale;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.logic.insights.Insights;

/**
 * A month as a calendar: the more was spent on a day, the darker it is. Each day also has its amount
 * in short, where there is room. For TalkBack and the keyboard every day is a button.
 */
public class HeatmapView extends View {
    private static final int COLUMNS = 7;
    /** How much of the main colour each level has, in percent. The first is a day without spending. */
    private static final int[] STRENGTHS = {0, 18, 36, 56, 78, 100};
    private static final float MIN_CONTRAST = 4.5f;
    /** Height of a digit, and the space between a day and its amount, as parts of the text size. */
    private static final float DIGITS = 0.72f;
    private static final float GAP = 0.5f;
    private static final int FUTURE_ALPHA = 110;

    private final float mDp = getResources().getDisplayMetrics().density;
    private final Paint mFill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mRing = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mDay = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mAmount = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int mQuiet = MaterialColors.getColor(this, attr.colorOnSurfaceVariant);
    private final int mStrong = MaterialColors.getColor(this, attr.colorOnSurface);
    private final Days mDays = new Days();

    @Nullable private Insights.CalendarMonth mMonth;
    private LocalDate mToday = LocalDate.MIN;
    private DayOfWeek mFirstDay = DayOfWeek.MONDAY;
    private String[] mAmounts = {};
    /** Empty cells before the first day. */
    private int mBefore;
    @Nullable private IntFunction<String> mDescribe;
    @Nullable private IntConsumer mOnOpen;
    private float mDownX;
    private float mDownY;

    public HeatmapView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        float text = getResources().getDimension(R.dimen.chart_text);
        mDay.setTextSize(text);
        mDay.setTextAlign(Paint.Align.CENTER);
        mAmount.setTextSize(text * 0.83f);
        mAmount.setTextAlign(Paint.Align.CENTER);
        mRing.setStyle(Paint.Style.STROKE);
        mRing.setStrokeWidth(2 * mDp);
        setFocusable(true);
        ViewCompat.setAccessibilityDelegate(this, mDays);
    }

    /** @param describe says a day and its amount, for TalkBack */
    public void show(@NonNull Insights.CalendarMonth month, @NonNull LocalDate today,
                     @NonNull DayOfWeek firstDay, @NonNull IntFunction<String> describe) {
        boolean other = mMonth == null || !mMonth.month.equals(month.month);
        mMonth = month;
        mToday = today;
        mFirstDay = firstDay;
        mDescribe = describe;
        mBefore = Math.floorMod(
            month.month.atDay(1).getDayOfWeek().getValue() - firstDay.getValue(), COLUMNS);
        mAmounts = new String[month.amounts.length];
        for (int i = 0; i < mAmounts.length; i++) {
            mAmounts[i] = month.amounts[i] == 0 ? ""
                : ChartView.shortAmount(getContext(), month.amounts[i], 2);
        }
        if (other) requestLayout(); // months have 4 to 6 weeks
        mDays.invalidateRoot();
        invalidate();
    }

    /** @param action receives the day that was tapped */
    public void setOnOpen(@NonNull IntConsumer action) {
        mOnOpen = action;
    }

    /** The colour of a level, for the key below the calendar as well. */
    @ColorInt
    public static int colourOf(@NonNull View view, int level) {
        int background = MaterialColors.getColor(view, attr.colorSurfaceContainerHighest);
        int main = MaterialColors.getColor(view, androidx.appcompat.R.attr.colorPrimary);
        return ColorUtils.blendARGB(background, main, STRENGTHS[level] / 100f);
    }

    private int weeks() {
        int days = mMonth == null ? 0 : mMonth.amounts.length;
        return (mBefore + days + COLUMNS - 1) / COLUMNS;
    }

    private float header() {
        return 2 * mDay.getTextSize();
    }

    private float rowHeight() {
        return Math.max(44 * mDp, textHeight() + 18 * mDp);
    }

    /** From the top of a day to the bottom of its amount. */
    private float textHeight() {
        return DIGITS * mDay.getTextSize() + GAP * mAmount.getTextSize()
            + DIGITS * mAmount.getTextSize();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec),
            Math.round(header() + weeks() * rowHeight()));
    }

    private Rect cell(int day) {
        int index = mBefore + day - 1;
        int column = index % COLUMNS;
        if (getLayoutDirection() == LAYOUT_DIRECTION_RTL) column = COLUMNS - 1 - column;
        float width = getWidth() / (float) COLUMNS;
        float top = header() + index / COLUMNS * rowHeight();
        return new Rect(Math.round(column * width), Math.round(top),
            Math.round((column + 1) * width), Math.round(top + rowHeight()));
    }

    /** @return 0 if there is none */
    private int dayAt(float x, float y) {
        for (int day = 1; mMonth != null && day <= mMonth.amounts.length; day++) {
            if (cell(day).contains((int) x, (int) y)) return day;
        }
        return 0;
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        if (mMonth == null) return;
        Locale locale = getResources().getConfiguration().getLocales().get(0);
        float width = getWidth() / (float) COLUMNS;
        boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
        mDay.setColor(mQuiet);
        mDay.setAlpha(255);
        // Short names can be too long for a large font; then one letter has to do.
        TextStyle style = TextStyle.SHORT_STANDALONE;
        for (DayOfWeek day : DayOfWeek.values()) {
            if (mDay.measureText(day.getDisplayName(TextStyle.SHORT_STANDALONE, locale))
                > width - 4 * mDp) style = TextStyle.NARROW_STANDALONE;
        }
        for (int i = 0; i < COLUMNS; i++) {
            canvas.drawText(mFirstDay.plus(i).getDisplayName(style, locale),
                width * ((rtl ? COLUMNS - 1 - i : i) + 0.5f), 1.2f * mDay.getTextSize(), mDay);
        }
        for (int day = 1; day <= mMonth.amounts.length; day++) drawDay(canvas, mMonth, day);
    }

    private void drawDay(Canvas canvas, Insights.CalendarMonth month, int day) {
        Rect cell = cell(day);
        float gap = 1.5f * mDp;
        float corner = 6 * mDp;
        LocalDate date = month.month.atDay(day);
        int alpha = date.isAfter(mToday) ? FUTURE_ALPHA : 255;
        int colour = colourOf(this, month.levels[day - 1]);
        mFill.setColor(colour);
        mFill.setAlpha(alpha);
        canvas.drawRoundRect(cell.left + gap, cell.top + gap, cell.right - gap, cell.bottom - gap,
            corner, corner, mFill);
        int text = textOn(colour);
        if (date.equals(mToday) || mDays.getKeyboardFocusedVirtualViewId() == day) {
            float inset = gap + 2.5f * mDp;
            mRing.setColor(text); // seen on every level
            canvas.drawRoundRect(cell.left + inset, cell.top + inset, cell.right - inset,
                cell.bottom - inset, corner - mDp, corner - mDp, mRing);
        }
        String amount = mAmounts[day - 1];
        boolean fits = !amount.isEmpty() && mAmount.measureText(amount) < cell.width() - 11 * mDp;
        float digits = DIGITS * mDay.getTextSize();
        mDay.setColor(text);
        mDay.setAlpha(alpha);
        mDay.setTypeface(date.equals(mToday) ? Typeface.DEFAULT_BOLD : null);
        float top = cell.exactCenterY() - (fits ? textHeight() : digits) / 2;
        canvas.drawText(String.valueOf(day), cell.exactCenterX(), top + digits, mDay);
        mDay.setTypeface(null);
        if (!fits) return;
        mAmount.setColor(text);
        mAmount.setAlpha(alpha);
        canvas.drawText(amount, cell.exactCenterX(), top + textHeight(), mAmount);
    }

    /** The colour for texts if it can be read there, else black or white. */
    @ColorInt
    private int textOn(@ColorInt int background) {
        return ColorUtils.calculateContrast(mStrong, background) >= MIN_CONTRAST
            ? mStrong : MonthChartView.textOn(background);
    }

    // Taps

    @Override
    public boolean onTouchEvent(@NonNull MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                mDownX = event.getX();
                mDownY = event.getY();
                return true;
            case MotionEvent.ACTION_UP:
                int day = dayAt(event.getX(), event.getY());
                if (day != 0 && day == dayAt(mDownX, mDownY)) {
                    performClick();
                    open(day);
                }
                return true;
            default:
                return super.onTouchEvent(event);
        }
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }

    private void open(int day) {
        if (mOnOpen != null) mOnOpen.accept(day);
    }

    @Override
    protected boolean dispatchHoverEvent(@NonNull MotionEvent event) {
        return mDays.dispatchHoverEvent(event) || super.dispatchHoverEvent(event);
    }

    @Override
    public boolean dispatchKeyEvent(@NonNull KeyEvent event) {
        return mDays.dispatchKeyEvent(event) || super.dispatchKeyEvent(event);
    }

    @Override
    protected void onFocusChanged(boolean gainFocus, int direction,
                                  @Nullable Rect previouslyFocusedRect) {
        super.onFocusChanged(gainFocus, direction, previouslyFocusedRect);
        mDays.onFocusChanged(gainFocus, direction, previouslyFocusedRect);
    }

    /** The days, each as a button of its own. Their ids are the days. */
    private final class Days extends ExploreByTouchHelper {
        Days() {
            super(HeatmapView.this);
        }

        @Override
        protected int getVirtualViewAt(float x, float y) {
            int day = dayAt(x, y);
            return day == 0 ? HOST_ID : day;
        }

        @Override
        protected void getVisibleVirtualViews(List<Integer> ids) {
            for (int day = 1; mMonth != null && day <= mMonth.amounts.length; day++) ids.add(day);
        }

        @Override
        protected void onPopulateNodeForVirtualView(int day,
                                                    @NonNull AccessibilityNodeInfoCompat node) {
            boolean exists = mMonth != null && mDescribe != null && day >= 1
                && day <= mMonth.amounts.length;
            // The helper asks for days that are gone, and wants an answer.
            node.setContentDescription(exists ? mDescribe.apply(day) : "");
            node.setClassName(Button.class.getName());
            node.setClickable(true);
            node.setBoundsInParent(exists ? cell(day) : new Rect(0, 0, 1, 1));
            node.addAction(new AccessibilityNodeInfoCompat.AccessibilityActionCompat(
                AccessibilityNodeInfoCompat.ACTION_CLICK,
                getContext().getString(R.string.show_expenses)));
        }

        @Override
        protected boolean onPerformActionForVirtualView(int day, int action,
                                                        @Nullable Bundle arguments) {
            if (action != AccessibilityNodeInfoCompat.ACTION_CLICK) return false;
            invalidateVirtualView(day);
            sendEventForVirtualView(day, AccessibilityEvent.TYPE_VIEW_CLICKED);
            open(day);
            return true;
        }

        @Override
        protected void onVirtualViewKeyboardFocusChanged(int day, boolean hasFocus) {
            invalidate(); // moves the ring
        }
    }
}
