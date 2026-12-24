package androidsamples.java.ManageExpenses.ui.charts;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.icu.math.BigDecimal;
import android.icu.text.CompactDecimalFormat;
import android.os.Bundle;
import android.util.AttributeSet;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.SeekBar;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.AccessibilityDelegateCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.RangeInfoCompat;

import com.google.android.material.R.attr;
import com.google.android.material.color.MaterialColors;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.function.IntConsumer;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.logic.insights.ChartMath;
import androidsamples.java.ManageExpenses.logic.insights.ChartShape;
import androidsamples.java.ManageExpenses.ui.motion.Motion;
import androidsamples.java.ManageExpenses.ui.motion.Tween;

/**
 * A chart with amounts at the side and a number of places from left to right, such as the days of a
 * month. The user chooses a place by moving a finger across, with the arrow keys, or with TalkBack
 * as on a slider; the screen then shows the amounts of that place as text.
 *
 * <p>Everything it draws is first worked out as a {@link ChartShape}. When the numbers change, the
 * chart moves from one shape to the next. What a finger hits is where things are going, not where
 * they are for a moment.
 */
public abstract class ChartView extends View {
    private static final int PERCENT = 100;

    /** A text below the chart, such as the name of a month. */
    static final class Label {
        final int place;
        final String text;
        final float y;
        final float halfWidth;
        final boolean isStrong;
        /** Not there before the present movement. */
        private boolean mIsNew;

        /** @param place the key of the place that it belongs to */
        Label(int place, @NonNull String text, float y, float halfWidth, boolean isStrong) {
            this.place = place;
            this.text = text;
            this.y = y;
            this.halfWidth = halfWidth;
            this.isStrong = isStrong;
        }

        private boolean isIn(List<Label> labels) {
            for (Label other : labels) {
                if (place == other.place && y == other.y && text.equals(other.text)) return true;
            }
            return false;
        }
    }

    final float mDp = getResources().getDisplayMetrics().density;
    final Paint mText = new Paint(Paint.ANTI_ALIAS_FLAG);
    final LineLook mLook = new LineLook(this);
    private final Paint mGrid = new Paint();
    final int mStrong = MaterialColors.getColor(this, attr.colorOnSurface);
    private final Path mPath = new Path();
    private final int mTouchSlop = ViewConfiguration.get(getContext()).getScaledTouchSlop();

    /** How many places there are. They count from 1. */
    int mPlaces = 1;
    /** What the texts are about: the place below the finger, else the chosen one, or 0 for all. */
    public int mPlace;
    /** Where a tap is that is being carried out; 0 without one. */
    private int mTapped;
    @Nullable private IntConsumer mOnChosen;

    /** What the chart looks like, or will when it has stopped. Null without a size or numbers. */
    @Nullable ChartShape mShape;
    /** From 0 to 1, how far it is on the way there. */
    private final Tween mProgress = new Tween(this);
    @Nullable private ChartShape.Move mMove;
    private List<Label> mLabels = Collections.emptyList();
    /** Those that go in the present movement. */
    private final List<Label> mGoingLabels = new ArrayList<>();

    // Where the chart itself is. Worked out in layOut.
    float mLeft;
    float mRight;
    float mTop;
    float mBottom;
    private final List<ChartShape.Tick> mTicks = new ArrayList<>();
    private double[] mTickAmounts = {};
    private ChartMath.Range mRange = new ChartMath.Range(0, 0);

    private float mDownX;
    private float mDownY;
    private boolean mDragging;

    ChartView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        mText.setTextSize(getResources().getDimension(R.dimen.chart_text));
        mText.setColor(MaterialColors.getColor(this, attr.colorOnSurfaceVariant));
        mGrid.setColor(MaterialColors.getColor(this, attr.colorOutlineVariant));
        mGrid.setStrokeWidth(mDp);
        setFocusable(true);
        ViewCompat.setAccessibilityDelegate(this, new Slider());
    }

    /**
     * Works out where everything goes, whenever the size or the numbers change. The view has a size.
     *
     * @param labels receives the texts below the chart
     * @return null if there is nothing to draw
     */
    @Nullable
    abstract ChartShape layOut(@NonNull List<Label> labels);

    /** The key of a place in the shape. */
    abstract int keyOf(int place);

    abstract int placeAt(float x);

    /** The place that is chosen, also while a finger reads another one. 0 for none. */
    public abstract int selected();

    /** Chooses a place, or none if this one is chosen already. */
    abstract void onTapped(int place);

    /** The finger moves across, and is at this place now. That chooses nothing. */
    abstract void read(int place);

    /** The finger went up after it had moved across, or left the chart. */
    abstract void onReleased();

    @Override
    protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        super.onSizeChanged(width, height, oldWidth, oldHeight);
        mMove = null; // nothing is where it was
        mShape = null;
        change();
    }

    // Moving

    /** The numbers have changed: moves to the new ones, if that would be seen. */
    void change() {
        List<Label> labels = new ArrayList<>();
        ChartShape next = getWidth() == 0 ? null : layOut(labels);
        if (next != null && mShape != null && next.isSame(mShape)) {
            if (!isMoving()) mLabels = labels;
            invalidate();
            return; // or go on with the present movement
        }
        moveTo(next);
        if (mMove != null) {
            for (Label label : mLabels) if (!label.isIn(labels)) mGoingLabels.add(label);
            for (Label label : labels) label.mIsNew = !label.isIn(mLabels);
        }
        mLabels = labels;
    }

    void moveTo(@Nullable ChartShape next) {
        ChartShape now = now();
        mShape = next;
        mMove = now == null || next == null || !Motion.canBeSeen(this) ? null : now.to(next);
        start();
        mGoingLabels.clear();
        for (Label label : mLabels) label.mIsNew = false;
    }

    /** Lets the bars grow and the lines be drawn, for the first time that the chart is seen. */
    public void grow() {
        if (mShape == null || isMoving()) return;
        mMove = mShape.growing();
        start();
    }

    private void start() {
        mProgress.set(mMove == null ? 1 : 0);
        mProgress.to(1);
    }

    public boolean isMoving() {
        return mMove != null && mProgress.isMoving();
    }

    /** What to draw at this moment. */
    @Nullable
    ChartShape now() {
        double part = mMove == null ? 1 : mProgress.now()[0];
        if (part < 1) return mMove.at(part);
        mMove = null;
        return mShape;
    }

    // The amounts at the side

    /** Chooses round amounts that enclose the range, and sets {@link #mLeft}. Needs top and bottom. */
    void setRange(@NonNull ChartMath.Range range) {
        int steps = (int) Math.max(
            2, Math.min(5, (mBottom - mTop) / (3 * mText.getTextSize())));
        mTickAmounts = ChartMath.ticks(range, steps);
        setTickLabels(shortAmounts(mTickAmounts), false);
    }

    /** From 0 to 100 percent. */
    void setPercentRange() {
        mTickAmounts = new double[] {0, PERCENT / 2f, PERCENT};
        NumberFormat format = NumberFormat.getPercentInstance(locale());
        String[] labels = new String[mTickAmounts.length];
        for (int i = 0; i < labels.length; i++) labels[i] = format.format(mTickAmounts[i] / PERCENT);
        setTickLabels(labels, true);
    }

    private void setTickLabels(String[] labels, boolean isPercent) {
        mRange = new ChartMath.Range(mTickAmounts[0], mTickAmounts[mTickAmounts.length - 1]);
        mTicks.clear();
        float widest = 0;
        for (int i = 0; i < labels.length; i++) {
            mTicks.add(new ChartShape.Tick(mTickAmounts[i], isPercent, labels[i]));
            widest = Math.max(widest, mText.measureText(labels[i]));
        }
        mLeft = widest + 8 * mDp;
    }

    /**
     * A shape with the scale of {@link #setRange}. The rest is still to be set.
     *
     * @param places the key of each
     * @param slot from one place to the next
     */
    @NonNull
    ChartShape newShape(boolean isPercent, @NonNull int[] places, @NonNull List<ChartShape.Part> parts,
                        float slot) {
        ChartShape shape = new ChartShape(isPercent, new ArrayList<>(mTicks), places, parts);
        shape.set(ChartShape.LEFT, mLeft);
        shape.set(ChartShape.RIGHT, mRight);
        shape.set(ChartShape.ZERO, y(0));
        // Not from y(): beside large amounts, a hundredth is less than a float can tell apart.
        shape.set(ChartShape.UNIT,
            ((double) mBottom - mTop) * (mRange.fraction(1) - mRange.fraction(0)));
        shape.set(ChartShape.SLOT, slot);
        for (int i = 0; i < mTickAmounts.length; i++) shape.setTick(i, y(mTickAmounts[i]), 1);
        for (int i = 0; i < places.length; i++) shape.setLook(i, 1, 0);
        for (int i = 0; i < parts.size(); i++) shape.setStrength(i, 1);
        return shape;
    }

    float y(double amount) {
        return mBottom - (mBottom - mTop) * (float) mRange.fraction(amount);
    }

    private Locale locale() {
        return getResources().getConfiguration().getLocales().get(0);
    }

    private String[] shortAmounts(double[] amounts) {
        String[] texts = new String[amounts.length];
        for (int i = 0; i < amounts.length; i++) {
            texts[i] = shortAmount(getContext(), Math.round(amounts[i]), 4);
        }
        return texts;
    }

    /**
     * An amount where there is no room for a large one, such as "20L" or "1.5K".
     *
     * @param digits how many of its digits count at most
     */
    @NonNull
    static String shortAmount(@NonNull Context context, long amountMinor, int digits) {
        Locale locale = context.getResources().getConfiguration().getLocales().get(0);
        CompactDecimalFormat format = CompactDecimalFormat.getInstance(
            locale, CompactDecimalFormat.CompactStyle.SHORT);
        format.setMaximumSignificantDigits(digits);
        return format.format(BigDecimal.valueOf(amountMinor).movePointLeft(2));
    }

    // Drawing

    void drawAmounts(@NonNull Canvas canvas, @NonNull ChartShape shape) {
        float middle = (mText.ascent() + mText.descent()) / 2;
        float left = (float) shape.get(ChartShape.LEFT);
        float right = (float) shape.get(ChartShape.RIGHT);
        mText.setTextAlign(Paint.Align.RIGHT);
        for (int i = 0; i < shape.ticks.size(); i++) {
            float y = (float) shape.tickY(i);
            double strength = shape.tickStrength(i);
            mGrid.setAlpha(LineLook.alpha(strength));
            canvas.drawLine(left, y, right, y, mGrid);
            // The old amounts are gone before the new ones come: percentages are at the same places.
            mText.setAlpha(LineLook.alpha(Math.max(0, 2 * strength - 1)));
            canvas.drawText(shape.ticks.get(i).label, left - 6 * mDp, y - middle, mText);
        }
        mText.setAlpha(255);
    }

    void drawLabels(@NonNull Canvas canvas, @NonNull ChartShape shape) {
        mText.setTextAlign(Paint.Align.CENTER);
        // The old ones are gone before the new ones come, as they would cover each other.
        double part = shape == mShape ? 1 : mProgress.now()[0];
        for (Label label : mGoingLabels) drawLabel(canvas, shape, label, 1 - 2 * part);
        for (Label label : mLabels) {
            drawLabel(canvas, shape, label, label.mIsNew ? 2 * part - 1 : 1);
        }
    }

    private void drawLabel(Canvas canvas, ChartShape shape, Label label, double strength) {
        int place = shape.indexOf(label.place);
        if (strength <= 0 || place < 0) return;
        float x = (float) shape.x(place);
        if (x < shape.get(ChartShape.LEFT) - mDp || x > shape.get(ChartShape.RIGHT) + mDp) return;
        int normal = mText.getColor();
        if (label.isStrong) {
            mText.setTypeface(Typeface.DEFAULT_BOLD);
            mText.setColor(mStrong);
        }
        mText.setAlpha(LineLook.alpha(strength));
        canvas.drawText(label.text, inside(x, label.halfWidth), label.y, mText);
        mText.setTypeface(null);
        mText.setColor(normal);
    }

    /** Keeps a centred label from being cut off at the edges. */
    float inside(float x, float half) {
        return Math.max(half, Math.min(getWidth() - half, x));
    }

    // One line of a shape. It is drawn as far as it has come, and then has a number at its end.

    void drawLine(@NonNull Canvas canvas, @NonNull ChartShape shape, int part) {
        mPath.reset();
        int first = shape.firstOf(part);
        for (int i = first; i <= shape.lastOf(part); i++) {
            float x = (float) shape.x(i);
            if (i == first) mPath.moveTo(x, (float) shape.end(part, i));
            else mPath.lineTo(x, (float) shape.end(part, i));
        }
        Paint paint = mLook.line(shape.parts.get(part).look, shape.strength(part));
        if (shape == mShape) {
            canvas.drawPath(mPath, paint);
            return;
        }
        canvas.save();
        canvas.clipRect((float) shape.get(ChartShape.LEFT) - 2 * mDp, 0,
            (float) shape.reach(part), getHeight());
        canvas.drawPath(mPath, paint);
        canvas.restore();
    }

    void drawLeader(@NonNull Canvas canvas, @NonNull ChartShape shape, int part) {
        int end = endOf(shape, part);
        canvas.drawLine((float) shape.x(end), (float) shape.end(part, end),
            (float) shape.numberX(part) - mLook.badge / 2, (float) shape.numberY(part),
            mLook.leader(shape.parts.get(part).look, numberStrength(shape, part)));
    }

    /** At the chosen place, or at the end of the line if none is. */
    void drawDot(@NonNull Canvas canvas, @NonNull ChartShape shape, int part) {
        int place = mPlace == 0 ? endOf(shape, part) : shape.indexOf(keyOf(mPlace));
        if (place < shape.firstOf(part) || place > endOf(shape, part)) return;
        mLook.drawDot(canvas, shape.parts.get(part).look, (float) shape.x(place),
            (float) shape.end(part, place), numberStrength(shape, part));
    }

    void drawNumber(@NonNull Canvas canvas, @NonNull ChartShape shape, int part) {
        mLook.drawNumber(canvas, shape.parts.get(part).look, (float) shape.numberX(part),
            (float) shape.numberY(part), numberStrength(shape, part));
    }

    private static double numberStrength(ChartShape shape, int part) {
        return shape.strength(part) * shape.numberStrength(part);
    }

    /** In a movement a line can still have places that it is about to lose. */
    private int endOf(ChartShape shape, int part) {
        int own = shape.parts.size() - part;
        if (mShape == null || shape == mShape || own > mShape.parts.size()) return shape.lastOf(part);
        return shape.indexOf(mShape.places[mShape.lastOf(mShape.parts.size() - own)]);
    }

    // Choosing a place

    /** @param action receives the place that the user has chosen, or 0 when none is any more */
    public void setOnChosen(@NonNull IntConsumer action) {
        mOnChosen = action;
    }

    /** @param place 0 for none */
    public void setPlace(int place) {
        mPlace = Math.min(place, mPlaces);
        invalidate();
    }

    public void choose(int place) {
        int valid = Math.max(0, Math.min(mPlaces, place));
        if (valid == mPlace) return;
        setPlace(valid);
        tellChosen();
    }

    void tellChosen() {
        if (mOnChosen != null) mOnChosen.accept(mPlace);
    }

    /** Up and down scrolls the screen; only a tap or a movement to the side is for the chart. */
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
                if (!mDragging && moved > mTouchSlop && moved > Math.abs(event.getY() - mDownY)) {
                    mDragging = true;
                    getParent().requestDisallowInterceptTouchEvent(true);
                }
                if (mDragging) read(placeAt(event.getX()));
                return true;
            case MotionEvent.ACTION_UP:
                if (mDragging) onReleased();
                else if (mShape != null) tap(placeAt(event.getX()));
                return true;
            case MotionEvent.ACTION_CANCEL:
                if (mDragging) onReleased();
                return true;
            default:
                return super.onTouchEvent(event);
        }
    }

    private void tap(int place) {
        mTapped = place;
        performClick();
        mTapped = 0;
    }

    /** The enter key and TalkBack have no place: they go back to all, or start with the last one. */
    @Override
    public boolean performClick() {
        super.performClick();
        onTapped(mTapped > 0 ? mTapped : selected() > 0 ? selected() : mPlaces);
        return true;
    }

    @Override
    public boolean onKeyDown(int keyCode, @NonNull KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT && mPlace != 1) {
            choose(previous());
        } else if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT && mPlace != mPlaces && mPlace != 0) {
            choose(mPlace + 1);
        } else {
            return super.onKeyDown(keyCode, event);
        }
        return true;
    }

    /** The place before the chosen one, or where to start if none is. */
    int previous() {
        return mPlace == 0 ? mPlaces : mPlace - 1;
    }

    /** Lets TalkBack use the chart like a slider. The state is set by the screen. */
    private final class Slider extends AccessibilityDelegateCompat {
        @Override
        public void onInitializeAccessibilityNodeInfo(@NonNull View host,
                                                      @NonNull AccessibilityNodeInfoCompat info) {
            super.onInitializeAccessibilityNodeInfo(host, info);
            info.setClassName(SeekBar.class.getName());
            info.addAction(new AccessibilityActionCompat(AccessibilityNodeInfoCompat.ACTION_CLICK,
                getResources().getString(
                    selected() > 0 ? R.string.chart_unselect : R.string.chart_select)));
            int place = mPlace == 0 ? mPlaces : mPlace;
            info.setRangeInfo(RangeInfoCompat.obtain(
                RangeInfoCompat.RANGE_TYPE_INT, 1, mPlaces, place));
            if (mPlace != 0 && mPlace < mPlaces) {
                info.addAction(AccessibilityActionCompat.ACTION_SCROLL_FORWARD);
            }
            if (mPlace != 1) info.addAction(AccessibilityActionCompat.ACTION_SCROLL_BACKWARD);
        }

        @Override
        public boolean performAccessibilityAction(@NonNull View host, int action,
                                                  @Nullable Bundle args) {
            if (action == AccessibilityNodeInfoCompat.ACTION_SCROLL_FORWARD) {
                if (mPlace != 0) choose(mPlace + 1);
                return true;
            }
            if (action == AccessibilityNodeInfoCompat.ACTION_SCROLL_BACKWARD) {
                choose(Math.max(1, previous()));
                return true;
            }
            return super.performAccessibilityAction(host, action, args);
        }
    }
}
