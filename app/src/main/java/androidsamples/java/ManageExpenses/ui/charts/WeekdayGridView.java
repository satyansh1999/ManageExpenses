package androidsamples.java.ManageExpenses.ui.charts;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.os.Build;
import android.os.Bundle;
import android.util.AttributeSet;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;

import androidx.annotation.ColorInt;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.ColorUtils;
import androidx.core.view.AccessibilityDelegateCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat;
import androidx.customview.widget.ExploreByTouchHelper;

import com.google.android.material.R.attr;
import com.google.android.material.color.MaterialColors;

import java.time.DayOfWeek;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.logic.insights.CategoryWeekdays;
import androidsamples.java.ManageExpenses.logic.money.Currencies;

/**
 * A grid of categories and the seven days of the week: the larger the amount of a cell, the darker it
 * is, in the shades of {@link HeatmapView}. It has its amount in short where there is room.
 *
 * <p>A cell only shows its amount, so it is chosen, not opened: with a tap, by moving the finger to
 * the side, or with the arrow keys. TalkBack finds each cell as an element of its own. The name of a
 * row is a button. It is beside its cells, or above them if a word of a name or the cells would have
 * too little room.
 *
 * <p>Cells are numbered from 1, row by row and from Monday on; 0 is none.
 */
public class WeekdayGridView extends ViewGroup {
    private static final int COLUMNS = 7;
    /** Beside the cells. A long word gets more if there is room. */
    private static final float NAME_WIDTH = 96;
    private static final float MIN_CELL_WIDTH = 28;
    private static final float CELL_HEIGHT = 48;
    /** With a larger font a name has no room beside its cells. */
    private static final float MAX_FONT_BESIDE = 1.3f;
    private static final int MAX_LINES_BESIDE = 2;
    /** Size of the amounts, as a part of that of the days. */
    private static final float AMOUNT_SIZE = 0.83f;
    /** What an amount needs around it, so that the ring does not touch it. */
    private static final float AMOUNT_MARGIN = 11;
    private static final float MIN_CONTRAST = 4.5f;

    private final float mDp = getResources().getDisplayMetrics().density;
    private final int mTouchSlop = ViewConfiguration.get(getContext()).getScaledTouchSlop();
    private final Paint mFill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mRing = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mDay = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mAmount = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final List<TextView> mNames = new ArrayList<>();
    private final List<Cells> mCells = new ArrayList<>();

    private List<CategoryWeekdays.Row> mRows = Collections.emptyList();
    private DayOfWeek mFirstDay = DayOfWeek.MONDAY;
    @Nullable private IntFunction<String> mDescribe;
    @Nullable private IntConsumer mOnChosen;
    @Nullable private IntConsumer mOnOpen;
    private int mChosen;
    /** Whether the names are beside the cells. Known when it is measured. */
    private boolean mBeside;

    public WeekdayGridView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        setWillNotDraw(false); // the days at the top
        float text = getResources().getDimension(R.dimen.chart_text);
        mDay.setTextSize(text);
        mDay.setTextAlign(Paint.Align.CENTER);
        mDay.setColor(MaterialColors.getColor(this, attr.colorOnSurfaceVariant));
        mAmount.setTextSize(text * AMOUNT_SIZE);
        mAmount.setTextAlign(Paint.Align.CENTER);
        mRing.setStyle(Paint.Style.STROKE);
        mRing.setStrokeWidth(2 * mDp);
    }

    public static int rowOf(int cell) {
        return (cell - 1) / COLUMNS;
    }

    @NonNull
    public static DayOfWeek dayOf(int cell) {
        return DayOfWeek.of((cell - 1) % COLUMNS + 1);
    }

    /**
     * @param names one for each row
     * @param chosen a cell, or 0
     * @param describe says a cell and its amount, for TalkBack
     */
    public void show(@NonNull List<CategoryWeekdays.Row> rows, @NonNull List<String> names,
                     @NonNull DayOfWeek firstDay, int chosen, @NonNull IntFunction<String> describe) {
        mRows = rows;
        mFirstDay = firstDay;
        mDescribe = describe;
        mChosen = chosen;
        while (mNames.size() < rows.size()) addRow();
        while (mNames.size() > rows.size()) {
            removeView(mNames.remove(mNames.size() - 1));
            removeView(mCells.remove(mCells.size() - 1));
        }
        for (int i = 0; i < rows.size(); i++) {
            mNames.get(i).setText(names.get(i));
            mCells.get(i).update();
        }
        requestLayout(); // names and amounts can need another width
    }

    private void addRow() {
        int row = mNames.size();
        TextView name = (TextView) LayoutInflater.from(getContext()).inflate(
            R.layout.item_insights_category_weekdays_name, this, false);
        name.setMaxLines(mBeside ? MAX_LINES_BESIDE : Integer.MAX_VALUE);
        name.setOnClickListener(v -> {
            if (mOnOpen != null) mOnOpen.accept(row);
        });
        ViewCompat.setAccessibilityDelegate(name, new AccessibilityDelegateCompat() {
            @Override
            public void onInitializeAccessibilityNodeInfo(
                    @NonNull View host, @NonNull AccessibilityNodeInfoCompat info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName(Button.class.getName());
            }
        });
        ViewCompat.replaceAccessibilityAction(name, AccessibilityActionCompat.ACTION_CLICK,
            getContext().getString(R.string.show_expenses), null);
        Cells cells = new Cells(getContext(), row);
        mNames.add(name);
        mCells.add(cells);
        addView(name);
        addView(cells);
    }

    /** @param action receives the cell that the user has chosen */
    public void setOnChosen(@NonNull IntConsumer action) {
        mOnChosen = action;
    }

    /** @param action receives the row whose name was tapped */
    public void setOnOpen(@NonNull IntConsumer action) {
        mOnOpen = action;
    }

    private void choose(int cell) {
        if (cell == mChosen) return;
        mChosen = cell;
        for (Cells cells : mCells) cells.invalidate();
        if (mOnChosen != null) mOnChosen.accept(cell);
    }

    // Where everything is

    private float header() {
        return 2 * mDay.getTextSize();
    }

    private int cellHeight() {
        float text = getResources().getDimension(R.dimen.chart_text);
        return Math.round(Math.max(CELL_HEIGHT * mDp, text + 18 * mDp));
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = MeasureSpec.getSize(widthMeasureSpec);
        int room = Math.max(0, width - getPaddingLeft() - getPaddingRight());
        int nameWidth = Math.max(Math.round(NAME_WIDTH * mDp), longestWord());
        boolean beside = getResources().getConfiguration().fontScale <= MAX_FONT_BESIDE
            && room - nameWidth >= COLUMNS * MIN_CELL_WIDTH * mDp;
        fitAmounts((beside ? room - nameWidth : room) / (float) COLUMNS);
        if (beside != mBeside) {
            mBeside = beside;
            for (TextView name : mNames) {
                name.setMaxLines(beside ? MAX_LINES_BESIDE : Integer.MAX_VALUE);
            }
        }
        float height = getPaddingTop() + header() + getPaddingBottom();
        int unlimited = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED);
        for (int i = 0; i < mNames.size(); i++) {
            TextView name = mNames.get(i);
            name.measure(exactly(beside ? nameWidth : room), unlimited);
            int row = beside ? Math.max(cellHeight(), name.getMeasuredHeight()) : cellHeight();
            if (beside) name.measure(exactly(nameWidth), exactly(row));
            else height += name.getMeasuredHeight();
            mCells.get(i).measure(exactly(beside ? room - nameWidth : room), exactly(row));
            height += row;
        }
        setMeasuredDimension(width, resolveSize(Math.round(height), heightMeasureSpec));
    }

    /** The width that the names need so that no word is divided. */
    private int longestWord() {
        float longest = 0;
        for (TextView name : mNames) {
            for (String word : name.getText().toString().split("\\s+")) {
                longest = Math.max(longest, name.getPaint().measureText(word)
                    + name.getPaddingLeft() + name.getPaddingRight());
            }
        }
        return (int) Math.ceil(longest);
    }

    /**
     * Makes the amounts smaller if they need it, all alike, but never smaller than with the normal
     * font. In a large font there would otherwise be no room for the largest ones.
     */
    private void fitAmounts(float cellWidth) {
        float size = getResources().getDimension(R.dimen.chart_text) * AMOUNT_SIZE;
        float smallest = Math.min(size, size / getResources().getConfiguration().fontScale);
        // Step by step, because digits are as wide as whole pixels.
        for (; ; size = Math.max(smallest, size - 1)) {
            mAmount.setTextSize(size);
            if (size == smallest || widestAmount() < Math.floor(cellWidth) - AMOUNT_MARGIN * mDp) {
                return;
            }
        }
    }

    private float widestAmount() {
        float widest = 0;
        for (Cells cells : mCells) {
            for (String amount : cells.mAmounts) {
                widest = Math.max(widest, mAmount.measureText(amount));
            }
        }
        return widest;
    }

    private static int exactly(int size) {
        return MeasureSpec.makeMeasureSpec(size, MeasureSpec.EXACTLY);
    }

    private boolean isRtl() {
        return getLayoutDirection() == LAYOUT_DIRECTION_RTL;
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        int y = getPaddingTop() + Math.round(header());
        for (int i = 0; i < mNames.size(); i++) {
            View name = mNames.get(i);
            View cells = mCells.get(i);
            place(name, true, y);
            if (!mBeside) y += name.getMeasuredHeight();
            place(cells, false, y);
            y += cells.getMeasuredHeight();
        }
    }

    private void place(View child, boolean atStart, int y) {
        int x = atStart != isRtl() ? getPaddingLeft()
            : getWidth() - getPaddingRight() - child.getMeasuredWidth();
        child.layout(x, y, x + child.getMeasuredWidth(), y + child.getMeasuredHeight());
    }

    /** The place of a day from the left, counted from 0, or the other way round. */
    private int mirrored(int column) {
        return isRtl() ? COLUMNS - 1 - column : column;
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        if (mCells.isEmpty()) return;
        View cells = mCells.get(0);
        float width = cells.getWidth() / (float) COLUMNS;
        Locale locale = Currencies.locale(getContext());
        // Short names can be too long for a large font; then one letter has to do.
        TextStyle style = TextStyle.SHORT_STANDALONE;
        for (DayOfWeek day : DayOfWeek.values()) {
            if (mDay.measureText(day.getDisplayName(TextStyle.SHORT_STANDALONE, locale))
                > width - 4 * mDp) style = TextStyle.NARROW_STANDALONE;
        }
        for (int i = 0; i < COLUMNS; i++) {
            canvas.drawText(mFirstDay.plus(i).getDisplayName(style, locale),
                cells.getLeft() + width * (mirrored(i) + 0.5f),
                getPaddingTop() + 1.2f * mDay.getTextSize(), mDay);
        }
    }

    /** The colour of the amount and of the ring on a shade: that for texts if it can be read there. */
    @ColorInt
    public static int textOn(@NonNull View view, @ColorInt int background) {
        int text = MaterialColors.getColor(view, attr.colorOnSurface);
        return ColorUtils.calculateContrast(text, background) >= MIN_CONTRAST
            ? text : MonthChartView.textOn(background);
    }

    /** The seven cells of a row. */
    @SuppressLint("ViewConstructor") // only made here
    private final class Cells extends View {
        private final int mRow;
        private final String[] mAmounts = new String[COLUMNS];
        private final Nodes mNodes = new Nodes(this);
        private float mDownX;
        private float mDownY;
        private boolean mDragging;

        Cells(Context context, int row) {
            super(context);
            mRow = row;
            setFocusable(true);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                setDefaultFocusHighlightEnabled(false); // the ring says where the focus is
            }
            ViewCompat.setAccessibilityDelegate(this, mNodes);
        }

        /** After the rows have changed. */
        void update() {
            for (DayOfWeek day : DayOfWeek.values()) {
                long amount = mRows.get(mRow).average(day);
                mAmounts[day.ordinal()] =
                    amount == 0 ? "" : ChartView.shortAmount(getContext(), amount, 2);
            }
            mNodes.invalidateRoot();
            invalidate();
        }

        /** @param column from the start of the week */
        private DayOfWeek day(int column) {
            return mFirstDay.plus(column);
        }

        private int cell(int column) {
            return 1 + mRow * COLUMNS + day(column).ordinal();
        }

        private Rect bounds(int column) {
            float width = getWidth() / (float) COLUMNS;
            int place = mirrored(column);
            return new Rect(Math.round(place * width), 0, Math.round((place + 1) * width),
                getHeight());
        }

        private int columnAt(float x) {
            int place = (int) Math.floor(x * COLUMNS / Math.max(1, getWidth()));
            return mirrored(Math.max(0, Math.min(COLUMNS - 1, place)));
        }

        @Override
        protected void onDraw(@NonNull Canvas canvas) {
            super.onDraw(canvas);
            float gap = 1.5f * mDp;
            float corner = 6 * mDp;
            for (int column = 0; column < COLUMNS; column++) {
                Rect cell = bounds(column);
                int colour = HeatmapView.colourOf(this, mRows.get(mRow).level(day(column)));
                mFill.setColor(colour);
                canvas.drawRoundRect(cell.left + gap, cell.top + gap, cell.right - gap,
                    cell.bottom - gap, corner, corner, mFill);
                int text = textOn(this, colour);
                if (cell(column) == mChosen) {
                    float inset = gap + 1.5f * mDp;
                    mRing.setColor(text); // seen on every shade
                    canvas.drawRoundRect(cell.left + inset, cell.top + inset, cell.right - inset,
                        cell.bottom - inset, corner - mDp, corner - mDp, mRing);
                }
                String amount = mAmounts[day(column).ordinal()];
                if (mAmount.measureText(amount) >= cell.width() - AMOUNT_MARGIN * mDp) continue;
                mAmount.setColor(text);
                canvas.drawText(amount, cell.exactCenterX(),
                    cell.exactCenterY() - (mAmount.ascent() + mAmount.descent()) / 2, mAmount);
            }
        }

        /** As in the charts: up and down scrolls the screen, a movement to the side is for the cells. */
        @Override
        public boolean onTouchEvent(@NonNull MotionEvent event) {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    mDownX = event.getX();
                    mDownY = event.getY();
                    mDragging = false;
                    return true;
                case MotionEvent.ACTION_MOVE:
                    float moved = Math.abs(event.getX() - mDownX);
                    if (!mDragging && moved > mTouchSlop
                        && moved > Math.abs(event.getY() - mDownY)) {
                        mDragging = true;
                        getParent().requestDisallowInterceptTouchEvent(true);
                    }
                    if (mDragging) choose(cell(columnAt(event.getX())));
                    return true;
                case MotionEvent.ACTION_UP:
                    if (!mDragging) {
                        performClick();
                        choose(cell(columnAt(event.getX())));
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

        @Override
        protected boolean dispatchHoverEvent(@NonNull MotionEvent event) {
            return mNodes.dispatchHoverEvent(event) || super.dispatchHoverEvent(event);
        }

        @Override
        public boolean dispatchKeyEvent(@NonNull KeyEvent event) {
            return mNodes.dispatchKeyEvent(event) || super.dispatchKeyEvent(event);
        }

        @Override
        protected void onFocusChanged(boolean gainFocus, int direction,
                                      @Nullable Rect previouslyFocusedRect) {
            super.onFocusChanged(gainFocus, direction, previouslyFocusedRect);
            mNodes.onFocusChanged(gainFocus, direction, previouslyFocusedRect);
        }

        /** The cell with the focus, so that up and down stay in its column. */
        @Override
        public void getFocusedRect(@NonNull Rect rect) {
            int column = mNodes.getKeyboardFocusedVirtualViewId();
            if (column >= 0 && column < COLUMNS) rect.set(bounds(column));
            else super.getFocusedRect(rect);
        }
    }

    /** The cells of a row, each as an element of its own. Their ids are the columns. */
    private final class Nodes extends ExploreByTouchHelper {
        private final Cells mHost;

        Nodes(Cells host) {
            super(host);
            mHost = host;
        }

        @Override
        protected int getVirtualViewAt(float x, float y) {
            return mHost.columnAt(x);
        }

        @Override
        protected void getVisibleVirtualViews(List<Integer> ids) {
            for (int column = 0; column < COLUMNS; column++) ids.add(column);
        }

        @Override
        protected void onPopulateNodeForVirtualView(int column,
                                                    @NonNull AccessibilityNodeInfoCompat node) {
            // The helper also asks for a row that is gone, and wants an answer.
            boolean exists = mDescribe != null && mHost.mRow < mRows.size()
                && column >= 0 && column < COLUMNS;
            node.setContentDescription(exists ? mDescribe.apply(mHost.cell(column)) : "");
            node.setBoundsInParent(exists ? mHost.bounds(column) : new Rect(0, 0, 1, 1));
        }

        @Override
        protected boolean onPerformActionForVirtualView(int column, int action,
                                                        @Nullable Bundle arguments) {
            return false; // there is nothing to open
        }

        @Override
        protected void onVirtualViewKeyboardFocusChanged(int column, boolean hasFocus) {
            if (hasFocus && column >= 0) choose(mHost.cell(column));
        }
    }
}
