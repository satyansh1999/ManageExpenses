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
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.accessibility.AccessibilityEvent;
import android.widget.Button;

import androidx.annotation.ColorInt;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.ColorUtils;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat;
import androidx.customview.widget.ExploreByTouchHelper;

import com.google.android.material.R.attr;
import com.google.android.material.color.MaterialColors;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.TextStyle;
import java.time.temporal.ChronoField;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.IntFunction;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.logic.insights.Insights;
import androidsamples.java.ManageExpenses.ui.motion.Haptics;
import androidsamples.java.ManageExpenses.ui.motion.Tween;

/**
 * A month as a calendar: the more was spent on a day, the darker it is. Each day also has its amount
 * in short, where there is room. For TalkBack and the keyboard every day is a button.
 *
 * <p>A tap chooses a day. A finger that stays on a day and then moves looks at one after the other,
 * and one that moves to the side at once pulls in the month beside. That needs no key and no action
 * of its own, because the screen also has buttons for it.
 */
public class HeatmapView extends View {
    /** What the user does with the calendar. Days are counted from 1. */
    public interface Listener {
        /** @param day 0 if none is chosen any more */
        void onChosen(int day);

        /**
         * The finger is on another day, but has not chosen it.
         *
         * @param day 0 when it lets go
         */
        void onLookedAt(int day);

        /** The user wants to see the expenses of a day. */
        void onOpen(int day);

        /**
         * The finger has pulled in the month beside. Call {@link #show} with that month.
         *
         * @param months 1 for the next one, -1 for the previous one
         */
        void onSwiped(int months);
    }

    private static final int COLUMNS = 7;
    private static final int MAX_WEEKS = 6;
    private static final int MAX_DAYS = 31;
    /** Of the days, so that not every frame makes them anew. */
    private static final String[] NUMBERS = new String[MAX_DAYS + 1];
    /** How much of the main colour each level has, in percent. The first is a day without spending. */
    private static final int[] STRENGTHS = {0, 18, 36, 56, 78, 100};
    private static final float MIN_CONTRAST = 4.5f;
    /** Height of a digit, and the space between a day and its amount, as parts of the text size. */
    private static final float DIGITS = 0.72f;
    private static final float GAP = 0.5f;
    private static final int FUTURE_ALPHA = 110;
    /** How much days that are not chosen lose of their colour. */
    private static final float FADED = 0.6f;
    /** From here on letting go goes to the month beside, as a part of the width. */
    private static final float ENOUGH = 1 / 3f;
    /** A quick swipe can be shorter; in dp per second. */
    private static final float QUICK = 300;
    /** How much harder it is to pull where there is no month. */
    private static final float RESISTANCE = 6;

    static {
        for (int i = 0; i < NUMBERS.length; i++) NUMBERS[i] = String.valueOf(i);
    }

    private enum Touch {
        /** Nothing, or a movement that is not for the calendar. */
        NONE,
        /** Down, and not known yet what it will be. */
        DOWN,
        SWIPE,
        LOOK
    }

    /** A month, ready to be drawn. */
    private static final class Page {
        final Insights.CalendarMonth month;
        /** Counted from the year 0, so that months can be added and compared. */
        final int number;
        /** Empty cells before the first day. */
        final int before;
        final String[] amounts;

        Page(Context context, Insights.CalendarMonth month, DayOfWeek firstDay) {
            this.month = month;
            number = (int) month.month.getLong(ChronoField.PROLEPTIC_MONTH);
            before = Math.floorMod(
                month.month.atDay(1).getDayOfWeek().getValue() - firstDay.getValue(), COLUMNS);
            amounts = new String[month.amounts.length];
            for (int i = 0; i < amounts.length; i++) {
                amounts[i] = month.amounts[i] == 0 ? ""
                    : ChartView.shortAmount(context, month.amounts[i], 2);
            }
        }

        int days() {
            return amounts.length;
        }

        int weeks() {
            return (before + days() + COLUMNS - 1) / COLUMNS;
        }
    }

    private final float mDp = getResources().getDisplayMetrics().density;
    private final int mTouchSlop = ViewConfiguration.get(getContext()).getScaledTouchSlop();
    private final Paint mFill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mRing = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mDay = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mAmount = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int mQuiet = MaterialColors.getColor(this, attr.colorOnSurfaceVariant);
    private final int mStrong = MaterialColors.getColor(this, attr.colorOnSurface);
    private final int mCard = MaterialColors.getColor(this, attr.colorSurfaceContainer);
    private final int mEmpty = MaterialColors.getColor(this, attr.colorSurfaceContainerHighest);
    private final int mMain =
        MaterialColors.getColor(this, androidx.appcompat.R.attr.colorPrimary);
    private final Days mDays = new Days();

    // What it shows

    @Nullable private Page mMonth;
    /** This month and those near it, from which it may still be on its way. */
    private final List<Page> mPages = new ArrayList<>();
    private LocalDate mToday = LocalDate.MIN;
    private DayOfWeek mFirstDay = DayOfWeek.MONDAY;
    @Nullable private IntFunction<String> mDescribe;
    @Nullable private Listener mListener;
    /** 0 for none. */
    private int mChosen;
    /** The day below a finger that looks at one after the other, or 0. */
    private int mLookedAt;
    /** The names of the days of the week, as long as there is room. Null until it is known. */
    @Nullable private String[] mNames;

    // What is on its way

    /** The {@link Page#number} in the middle of the view; in between two of them while it moves. */
    private final Tween mAt = new Tween(this);
    /** How much of the main colour each day of the month has, from 0 to 1. */
    private final Tween mStrengths = new Tween(this);
    /** How far each day has stepped back behind the chosen one. */
    private final Tween mFades = new Tween(this);
    /** From 0 to 1 while the days get their colour one after the other. */
    private final Tween mWave = new Tween(this);

    // The finger

    private Touch mTouch = Touch.NONE;
    private final Runnable mStartLooking = this::startLooking;
    @Nullable private VelocityTracker mSpeed;
    private float mDownX;
    private float mDownY;
    private boolean mCanSwipe;
    /** Where the swipe has begun, and at which {@link #mAt}. */
    private float mSwipeX;
    private double mSwipeAt;
    /** Whether letting go would go to another month. */
    private boolean mIsEnough;

    private final Rect mCell = new Rect();

    public HeatmapView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        float text = getResources().getDimension(R.dimen.chart_text);
        mDay.setTextSize(text);
        mDay.setTextAlign(Paint.Align.CENTER);
        mAmount.setTextSize(text * 0.83f);
        mAmount.setTextAlign(Paint.Align.CENTER);
        mRing.setStyle(Paint.Style.STROKE);
        mRing.setStrokeWidth(2 * mDp);
        mWave.set(1);
        setFocusable(true);
        ViewCompat.setAccessibilityDelegate(this, mDays);
    }

    /**
     * Shows a month. Another one than before comes from its side.
     *
     * @param before the month before, for a finger that pulls it in; null if there is none
     * @param after the same for the month after
     * @param chosen a day, or 0
     * @param describe says a day and its amount, for TalkBack
     */
    public void show(@NonNull Insights.CalendarMonth month, @Nullable Insights.CalendarMonth before,
                     @Nullable Insights.CalendarMonth after, @NonNull LocalDate today,
                     @NonNull DayOfWeek firstDay, int chosen,
                     @NonNull IntFunction<String> describe) {
        Page last = mMonth;
        Page page = new Page(getContext(), month, firstDay);
        boolean isOther = last == null || last.number != page.number;
        mMonth = page;
        mToday = today;
        mFirstDay = firstDay;
        mDescribe = describe;
        mChosen = chosen;
        mNames = null;
        mPages.removeIf(old -> Math.abs(old.number - page.number) > 2);
        keep(page);
        if (before != null) keep(new Page(getContext(), before, firstDay));
        if (after != null) keep(new Page(getContext(), after, firstDay));

        double[] strengths = new double[MAX_DAYS];
        for (int day = 1; day <= page.days(); day++) strengths[day - 1] = strength(page, day);
        if (isOther) {
            boolean isNear = last != null && Math.abs(last.number - page.number) <= 2;
            boolean isPulled = mTouch == Touch.SWIPE;
            endTouch();
            mStrengths.set(strengths);
            mFades.set(fades());
            if (isNear) {
                mAt.to(page.number);
                if (!isPulled) darken();
            } else {
                mAt.set(page.number);
            }
        } else {
            mStrengths.to(strengths);
            mFades.to(fades());
        }
        if (last == null || last.weeks() != page.weeks()) requestLayout();
        mDays.invalidateRoot();
        invalidate();
    }

    private void keep(Page page) {
        mPages.removeIf(old -> old.number == page.number);
        mPages.add(page);
    }

    public void setListener(@NonNull Listener listener) {
        mListener = listener;
    }

    /** The days get their colour one after the other, from the first corner to the last. */
    public void darken() {
        mWave.set(0);
        mWave.to(1);
    }

    /** The colour of a level, for the key below the calendar as well. */
    @ColorInt
    public static int colourOf(@NonNull View view, int level) {
        int background = MaterialColors.getColor(view, attr.colorSurfaceContainerHighest);
        int main = MaterialColors.getColor(view, androidx.appcompat.R.attr.colorPrimary);
        return ColorUtils.blendARGB(background, main, strengthOf(level));
    }

    /**
     * Of two colours without transparency. In between, rounding can make the result of ColorUtils
     * one step transparent, and then it refuses to work out a contrast.
     */
    @ColorInt
    static int blend(@ColorInt int from, @ColorInt int to, float part) {
        return ColorUtils.setAlphaComponent(ColorUtils.blendARGB(from, to, part), 255);
    }

    /** How much of the main colour a level has, from 0 to 1. */
    static float strengthOf(int level) {
        return STRENGTHS[level] / 100f;
    }

    private static float strength(Page page, int day) {
        return strengthOf(page.month.levels[day - 1]);
    }

    // Where everything is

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
        int weeks = mMonth == null ? 0 : mMonth.weeks();
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec),
            Math.round(header() + weeks * rowHeight()));
    }

    @Override
    protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        super.onSizeChanged(width, height, oldWidth, oldHeight);
        mNames = null;
    }

    private boolean isRtl() {
        return getLayoutDirection() == LAYOUT_DIRECTION_RTL;
    }

    private void placeCell(Page page, int day, Rect cell) {
        int index = page.before + day - 1;
        int column = index % COLUMNS;
        if (isRtl()) column = COLUMNS - 1 - column;
        float width = getWidth() / (float) COLUMNS;
        float top = header() + index / COLUMNS * rowHeight();
        cell.set(Math.round(column * width), Math.round(top),
            Math.round((column + 1) * width), Math.round(top + rowHeight()));
    }

    /** Of the month that it shows, or is on the way to. @return 0 if there is none */
    private int dayAt(float x, float y) {
        for (int day = 1; mMonth != null && day <= mMonth.days(); day++) {
            placeCell(mMonth, day, mCell);
            if (mCell.contains((int) x, (int) y)) return day;
        }
        return 0;
    }

    /** From the middle of one month to that of the next. Negative if later months are on the left. */
    private float pageWidth() {
        float width = getWidth() + 8 * mDp;
        return isRtl() ? -width : width;
    }

    // Drawing

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        if (mMonth == null || getWidth() == 0) return;
        float width = getWidth() / (float) COLUMNS;
        if (mNames == null) mNames = names(width);
        mDay.setColor(mQuiet);
        mDay.setAlpha(255);
        for (int i = 0; i < COLUMNS; i++) {
            canvas.drawText(mNames[i], width * ((isRtl() ? COLUMNS - 1 - i : i) + 0.5f),
                1.2f * mDay.getTextSize(), mDay);
        }
        canvas.save();
        canvas.clipRect(0, 0, getWidth(), getHeight());
        double at = mAt.now()[0];
        for (int i = 0; i < mPages.size(); i++) {
            Page page = mPages.get(i);
            float x = (float) ((page.number - at) * pageWidth());
            if (Math.abs(x) >= getWidth()) continue;
            canvas.translate(x, 0);
            for (int day = 1; day <= page.days(); day++) drawDay(canvas, page, day);
            canvas.translate(-x, 0);
        }
        canvas.restore();
    }

    /** Short names can be too long for a large font; then one letter has to do. */
    private String[] names(float width) {
        Locale locale = getResources().getConfiguration().getLocales().get(0);
        TextStyle style = TextStyle.SHORT_STANDALONE;
        for (DayOfWeek day : DayOfWeek.values()) {
            if (mDay.measureText(day.getDisplayName(TextStyle.SHORT_STANDALONE, locale))
                > width - 4 * mDp) style = TextStyle.NARROW_STANDALONE;
        }
        String[] names = new String[COLUMNS];
        for (int i = 0; i < COLUMNS; i++) names[i] = mFirstDay.plus(i).getDisplayName(style, locale);
        return names;
    }

    private void drawDay(Canvas canvas, Page page, int day) {
        placeCell(page, day, mCell);
        Rect cell = mCell;
        float gap = 1.5f * mDp;
        float corner = 6 * mDp;
        boolean isShown = page == mMonth;
        // Compares numbers: a date for each day and frame would be a lot of objects.
        int fromToday = page.number == mToday.getLong(ChronoField.PROLEPTIC_MONTH)
            ? day - mToday.getDayOfMonth()
            : page.number > mToday.getLong(ChronoField.PROLEPTIC_MONTH) ? 1 : -1;
        boolean isToday = fromToday == 0;
        int alpha = fromToday > 0 ? FUTURE_ALPHA : 255;
        float strength = isShown ? (float) mStrengths.now()[day - 1] * wave(page, day)
            : strength(page, day);
        int colour = blend(mEmpty, mMain, strength);
        float fade = isShown ? (float) mFades.now()[day - 1] : 0;
        if (fade > 0) colour = blend(colour, mCard, FADED * fade);
        mFill.setColor(colour);
        mFill.setAlpha(alpha);
        canvas.drawRoundRect(cell.left + gap, cell.top + gap, cell.right - gap, cell.bottom - gap,
            corner, corner, mFill);
        int text = textOn(colour);
        if (isShown && day == marked()) {
            mRing.setColor(mStrong);
            canvas.drawRoundRect(cell.left + gap, cell.top + gap, cell.right - gap,
                cell.bottom - gap, corner, corner, mRing);
        }
        if (isToday || (isShown && mDays.getKeyboardFocusedVirtualViewId() == day)) {
            float inset = gap + 2.5f * mDp;
            mRing.setColor(text); // seen on every level
            canvas.drawRoundRect(cell.left + inset, cell.top + inset, cell.right - inset,
                cell.bottom - inset, corner - mDp, corner - mDp, mRing);
        }
        String amount = page.amounts[day - 1];
        boolean fits = !amount.isEmpty() && mAmount.measureText(amount) < cell.width() - 11 * mDp;
        float digits = DIGITS * mDay.getTextSize();
        mDay.setColor(text);
        mDay.setAlpha(alpha);
        mDay.setTypeface(isToday ? Typeface.DEFAULT_BOLD : null);
        float top = cell.exactCenterY() - (fits ? textHeight() : digits) / 2;
        canvas.drawText(NUMBERS[day], cell.exactCenterX(), top + digits, mDay);
        mDay.setTypeface(null);
        if (!fits) return;
        mAmount.setColor(text);
        mAmount.setAlpha(alpha);
        canvas.drawText(amount, cell.exactCenterX(), top + textHeight(), mAmount);
    }

    /** How much of its colour a day has got so far: those further down and to the end later. */
    private float wave(Page page, int day) {
        float wave = (float) mWave.now()[0];
        if (wave == 1) return 1;
        int index = page.before + day - 1;
        float place = (index / COLUMNS + index % COLUMNS) / (float) (MAX_WEEKS + COLUMNS - 2);
        return Math.max(0, Math.min(1, 2 * wave - place));
    }

    /** The colour for texts if it can be read there, else black or white. */
    @ColorInt
    private int textOn(@ColorInt int background) {
        return ColorUtils.calculateContrast(mStrong, background) >= MIN_CONTRAST
            ? mStrong : MonthChartView.textOn(background);
    }

    // Choosing

    /** The day that is chosen or looked at, or 0. */
    private int marked() {
        return mLookedAt != 0 ? mLookedAt : mChosen;
    }

    private double[] fades() {
        double[] fades = new double[MAX_DAYS];
        if (marked() != 0) {
            Arrays.fill(fades, 1);
            fades[marked() - 1] = 0;
        }
        return fades;
    }

    /** A second time takes the choice back. */
    private void choose(int day) {
        mChosen = day == mChosen ? 0 : day;
        mFades.to(fades());
        invalidate();
        mDays.invalidateRoot();
        if (mListener != null) mListener.onChosen(mChosen);
    }

    private void lookAt(int day) {
        if (day == mLookedAt) return;
        mLookedAt = day;
        mFades.to(fades());
        invalidate();
        if (day != 0) Haptics.smallStep(this);
        if (mListener != null) mListener.onLookedAt(day);
    }

    // The finger

    @Override
    public boolean onTouchEvent(@NonNull MotionEvent event) {
        if (mSpeed != null) mSpeed.addMovement(event);
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                endTouch();
                mTouch = Touch.DOWN;
                mDownX = event.getX();
                mDownY = event.getY();
                mCanSwipe = !isAtTheEdge(event.getX());
                mSpeed = VelocityTracker.obtain();
                mSpeed.addMovement(event);
                postDelayed(mStartLooking, ViewConfiguration.getLongPressTimeout());
                return true;
            case MotionEvent.ACTION_MOVE:
                onMoved(event.getX(), event.getY());
                return true;
            case MotionEvent.ACTION_UP:
                onLetGo(event.getX(), event.getY());
                return true;
            case MotionEvent.ACTION_POINTER_DOWN: // a second finger is a mistake
            case MotionEvent.ACTION_CANCEL:
                stopSwipe();
                endTouch();
                return true;
            default:
                return super.onTouchEvent(event);
        }
    }

    /** There a movement to the side is the back gesture of the phone. */
    private boolean isAtTheEdge(float x) {
        WindowInsetsCompat insets = ViewCompat.getRootWindowInsets(this);
        if (insets == null) return false;
        Insets edges = insets.getInsets(WindowInsetsCompat.Type.systemGestures());
        int[] place = new int[2];
        getLocationInWindow(place);
        float inWindow = place[0] + x;
        return inWindow < edges.left || inWindow > getRootView().getWidth() - edges.right;
    }

    private void onMoved(float x, float y) {
        if (mTouch == Touch.DOWN) {
            float aside = Math.abs(x - mDownX);
            float along = Math.abs(y - mDownY);
            if (Math.max(aside, along) <= mTouchSlop) return;
            removeCallbacks(mStartLooking);
            // Up and down scrolls the screen, which then takes the finger away.
            mTouch = mCanSwipe && aside > along ? Touch.SWIPE : Touch.NONE;
            if (mTouch == Touch.NONE) return;
            getParent().requestDisallowInterceptTouchEvent(true);
            mSwipeX = x; // not from where it was down, or the month would jump
            mSwipeAt = mAt.now()[0];
            mIsEnough = isEnough(mSwipeAt - (mMonth == null ? 0 : mMonth.number));
        }
        if (mTouch == Touch.SWIPE) swipe(x);
        else if (mTouch == Touch.LOOK) {
            int day = dayAt(x, y);
            if (day != 0) lookAt(day); // beside the days it stays with the last one
        }
    }

    private void swipe(float x) {
        if (mMonth == null) return;
        double way = mSwipeAt - (x - mSwipeX) / pageWidth() - mMonth.number;
        way = Math.max(-1, Math.min(1, way));
        mAt.set(mMonth.number + (canGo(way) ? way : way / RESISTANCE));
        boolean isEnough = isEnough(way);
        if (isEnough != mIsEnough) Haptics.threshold(this, isEnough);
        mIsEnough = isEnough;
    }

    /** Whether there is a month in this direction. */
    private boolean canGo(double way) {
        return mMonth != null && (way < 0 ? mMonth.month.hasPrevious : mMonth.month.hasNext);
    }

    private boolean isEnough(double way) {
        return canGo(way) && Math.abs(way) > ENOUGH;
    }

    private void onLetGo(float x, float y) {
        if (mTouch == Touch.SWIPE && mMonth != null) {
            double way = mAt.now()[0] - mMonth.number;
            int months = way < 0 ? -1 : 1;
            // For a quick one only the finger counts: the month can still be coming in from the last.
            int flick = (mDownX - x) * pageWidth() < 0 ? -1 : 1;
            if (isQuick(flick)) months = flick;
            else if (!mIsEnough || isQuick(-months)) months = 0;
            if (months != 0 && canGo(months) && mListener != null) mListener.onSwiped(months);
            stopSwipe();
        } else if (mTouch == Touch.DOWN) {
            int day = dayAt(x, y);
            endTouch();
            if (day != 0 && day == dayAt(mDownX, mDownY)) {
                performClick();
                choose(day);
            }
        }
        endTouch();
    }

    /** Whether the finger was let go in a quick movement that pulls in the month on that side. */
    private boolean isQuick(int months) {
        if (mSpeed == null) return false;
        mSpeed.computeCurrentVelocity(1_000);
        return -mSpeed.getXVelocity() * Math.signum(pageWidth()) * months > QUICK * mDp;
    }

    /** Back to the month, unless it is on its way to another one already. */
    private void stopSwipe() {
        if (mTouch == Touch.SWIPE && mMonth != null) mAt.to(mMonth.number);
    }

    private void startLooking() {
        int day = dayAt(mDownX, mDownY);
        if (mTouch != Touch.DOWN || day == 0) return;
        mTouch = Touch.LOOK;
        getParent().requestDisallowInterceptTouchEvent(true);
        lookAt(day);
    }

    /** Whatever the finger does from now on is not for the calendar. */
    private void endTouch() {
        removeCallbacks(mStartLooking);
        mTouch = Touch.NONE;
        if (mSpeed != null) mSpeed.recycle();
        mSpeed = null;
        lookAt(0);
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        stopSwipe();
        endTouch();
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }

    // Keyboard and screen readers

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
            for (int day = 1; mMonth != null && day <= mMonth.days(); day++) ids.add(day);
        }

        @Override
        protected void onPopulateNodeForVirtualView(int day,
                                                    @NonNull AccessibilityNodeInfoCompat node) {
            boolean exists = mMonth != null && mDescribe != null && day >= 1 && day <= mMonth.days();
            // The helper asks for days that are gone, and wants an answer.
            node.setContentDescription(exists ? mDescribe.apply(day) : "");
            node.setClassName(Button.class.getName());
            node.setClickable(true);
            node.setSelected(exists && day == mChosen);
            Rect cell = new Rect(0, 0, 1, 1);
            if (exists) placeCell(mMonth, day, cell);
            node.setBoundsInParent(cell);
            node.addAction(new AccessibilityActionCompat(AccessibilityNodeInfoCompat.ACTION_CLICK,
                getContext().getString(
                    day == mChosen ? R.string.chart_unselect : R.string.chart_select)));
            node.addAction(new AccessibilityActionCompat(
                R.id.see_expenses, getContext().getString(R.string.see_expenses)));
        }

        @Override
        protected boolean onPerformActionForVirtualView(int day, int action,
                                                        @Nullable Bundle arguments) {
            if (mMonth == null || day < 1 || day > mMonth.days()) return false;
            if (action == R.id.see_expenses) {
                if (mListener != null) mListener.onOpen(day);
                return true;
            }
            if (action != AccessibilityNodeInfoCompat.ACTION_CLICK) return false;
            sendEventForVirtualView(day, AccessibilityEvent.TYPE_VIEW_CLICKED);
            choose(day);
            return true;
        }

        @Override
        protected void onVirtualViewKeyboardFocusChanged(int day, boolean hasFocus) {
            invalidate(); // moves the ring
        }
    }
}
