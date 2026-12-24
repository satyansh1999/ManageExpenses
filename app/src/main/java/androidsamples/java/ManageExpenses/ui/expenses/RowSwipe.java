package androidsamples.java.ManageExpenses.ui.expenses;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ObjectAnimator;
import android.animation.TimeInterpolator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;
import android.text.TextPaint;
import android.util.TypedValue;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.content.res.AppCompatResources;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.card.MaterialCardView;
import com.google.android.material.color.MaterialColors;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.model.ExpenseItem;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.data.repository.UndoToken;
import androidsamples.java.ManageExpenses.ui.common.Undo;
import androidsamples.java.ManageExpenses.ui.motion.Haptics;
import androidsamples.java.ManageExpenses.ui.motion.Motion;

/**
 * Deletes an expense when its row is swiped away to the left, or to the right in a language that is
 * written from there. Asks nothing, but offers Undo. The Delete key and an action for screen
 * readers do the same; see {@link ExpenseAdapter#setOnDelete}.
 *
 * <p>Nothing may go by accident, so this does not use ItemTouchHelper: that one takes a gesture
 * which Android has taken away, for example for "back", for one that the user has finished. Here
 * only a finger that is lifted deletes, only what it has held since it came down, and only if it is
 * far enough or clearly fast.
 */
public final class RowSwipe extends RecyclerView.ItemDecoration
        implements RecyclerView.OnItemTouchListener, RecyclerView.OnChildAttachStateChangeListener {
    /** From this part of the width of the row, lifting the finger deletes. */
    private static final float PART = 0.4f;
    /** But no further than this on a wide screen, in dp. */
    private static final int FAR = 200;
    /** For a quick swipe: how far at least, in dp, and how fast, in dp per second. */
    private static final int NEAR = 64;
    private static final int FAST = 800;
    /** Who lifts a finger that moves back faster than this, in dp per second, wants no more. */
    private static final int BACK = 200;
    /** How much more sideways than up or down it has to be. */
    private static final float SIDEWAYS = 1.5f;
    private static final int LEAVE = 200;
    /**
     * If the list still has a row so long after its expense was deleted, that has come back at
     * once, and the list has never been without it.
     */
    private static final int CAME_BACK = 1_000;

    private enum State {
        /** The gesture is not about a row, or not any more. */
        OFF,
        /** It may become a swipe, a scroll or a tap. */
        OPEN,
        SWIPING
    }

    private final Fragment mScreen;
    private final RecyclerView mList;
    private final ExpenseAdapter mAdapter;
    private final int mSlop;
    private final float mDensity;
    /** -1 to the left, 1 to the right. */
    private final int mDirection;

    private State mState = State.OFF;
    @Nullable private ExpenseAdapter.Holder mRow;
    /** The expense of the row when the finger came down. */
    @Nullable private UUID mExpense;
    private float mDownX;
    private float mDownY;
    /** Where the row was when the swipe began: it may have been on its way back. */
    private float mStart;
    private boolean mPassed;
    @Nullable private VelocityTracker mSpeed;

    /** The rows that are not in their place, held or on their own, with their movement if any. */
    private final Map<View, ObjectAnimator> mAway = new HashMap<>();
    /** Those of them whose expense is being deleted. */
    private final Map<View, UUID> mLeaving = new HashMap<>();

    private final Paint mGround = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint mText = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Drawable mBin;
    private final String mLabel;
    private final int mCalmGround;
    private final int mCalmText;
    private final int mPassedGround;
    private final int mPassedText;

    private RowSwipe(Fragment screen, RecyclerView list, ExpenseAdapter adapter) {
        mScreen = screen;
        mList = list;
        mAdapter = adapter;
        Context context = list.getContext();
        mSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        mDensity = context.getResources().getDisplayMetrics().density;
        mDirection = context.getResources().getConfiguration().getLayoutDirection()
            == View.LAYOUT_DIRECTION_RTL ? 1 : -1;
        mBin = AppCompatResources.getDrawable(context, R.drawable.ic_delete).mutate();
        mLabel = context.getString(R.string.delete);
        mText.setTextSize(TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_SP, 14, context.getResources().getDisplayMetrics()));
        mCalmGround = colour(com.google.android.material.R.attr.colorSurfaceContainerHighest);
        mCalmText = colour(com.google.android.material.R.attr.colorOnSurfaceVariant);
        mPassedGround = colour(com.google.android.material.R.attr.colorErrorContainer);
        mPassedText = colour(com.google.android.material.R.attr.colorOnErrorContainer);
    }

    private int colour(int role) {
        return MaterialColors.getColor(mList, role, Color.GRAY);
    }

    /** Call in {@code onViewCreated}, after {@link ExpenseSelection#attach}. */
    public static void attach(@NonNull Fragment screen, @NonNull RecyclerView list,
                              @NonNull ExpenseAdapter adapter) {
        RowSwipe swipe = new RowSwipe(screen, list, adapter);
        list.addOnItemTouchListener(swipe);
        list.addOnChildAttachStateChangeListener(swipe);
        list.addItemDecoration(swipe);
        adapter.setOnDelete(id -> swipe.delete(id, null));
    }

    // The finger

    @Override
    public boolean onInterceptTouchEvent(@NonNull RecyclerView list, @NonNull MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                return begin(event);
            case MotionEvent.ACTION_MOVE:
                watch(event);
                break;
            default: // also a second finger
                stop();
        }
        return mState == State.SWIPING;
    }

    /** @return whether to keep the gesture away from the row, because that is leaving */
    private boolean begin(MotionEvent event) {
        stop();
        // A finger that stops a moving list wants nothing from the row below it.
        if (!mAdapter.canDelete() || mList.getScrollState() != RecyclerView.SCROLL_STATE_IDLE) {
            return false;
        }
        View view = mList.findChildViewUnder(event.getX(), event.getY());
        if (view == null) return false;
        if (mLeaving.containsKey(view)) return true;
        RecyclerView.ViewHolder holder = mList.getChildViewHolder(view);
        if (!(holder instanceof ExpenseAdapter.Holder) || isAtEdge(event)) return false;
        mRow = (ExpenseAdapter.Holder) holder;
        mExpense = mRow.expenseId;
        mDownX = event.getX();
        mDownY = event.getY();
        mSpeed = VelocityTracker.obtain();
        track(event);
        mState = State.OPEN;
        return false;
    }

    private boolean isAtEdge(MotionEvent event) {
        WindowInsetsCompat insets = ViewCompat.getRootWindowInsets(mList);
        if (insets == null) return false;
        int[] place = new int[2];
        mList.getLocationInWindow(place);
        return isAtEdge(place[0] + event.getX(), mList.getRootView().getWidth(),
            insets.getInsets(WindowInsetsCompat.Type.systemGestures()));
    }

    /** Whether a finger there may be meant for the gesture "back" of Android. */
    static boolean isAtEdge(float x, int width, @NonNull Insets gestures) {
        return x < gestures.left || x >= width - gestures.right;
    }

    /** Finds out what the gesture is about. The first direction counts. */
    private void watch(MotionEvent event) {
        if (mState != State.OPEN) return;
        track(event);
        float x = event.getX() - mDownX;
        float y = event.getY() - mDownY;
        // Meanwhile a long press may have selected the row, or the list may have begun to scroll.
        if (Math.abs(y) > mSlop || x * mDirection < -mSlop || !holdsTheSame()
            || !mAdapter.canDelete() || mList.getScrollState() != RecyclerView.SCROLL_STATE_IDLE) {
            stop();
            return;
        }
        if (x * mDirection <= mSlop || Math.abs(x) < SIDEWAYS * Math.abs(y)) return;
        mState = State.SWIPING;
        mStart = mRow.itemView.getTranslationX() - mDirection * mSlop;
        mPassed = false;
        stopMoving(mRow.itemView);
        mAway.put(mRow.itemView, null);
        // The whole header would scroll as soon as the finger goes a little up or down.
        mList.getParent().requestDisallowInterceptTouchEvent(true);
        follow(event);
    }

    @Override
    public void onTouchEvent(@NonNull RecyclerView list, @NonNull MotionEvent event) {
        if (mState != State.SWIPING) return;
        if (!holdsTheSame()) { // deleted elsewhere, or the whole list is another one
            stop();
            return;
        }
        track(event);
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_MOVE:
                follow(event);
                break;
            case MotionEvent.ACTION_UP:
                follow(event);
                letGo();
                break;
            case MotionEvent.ACTION_POINTER_DOWN:
                break;
            default: // taken away by Android, or not clear any more which finger holds the row
                stop();
        }
    }

    @Override
    public void onRequestDisallowInterceptTouchEvent(boolean disallow) {
        if (disallow && mState == State.OPEN) stop();
    }

    private boolean holdsTheSame() {
        return mRow != null && mRow.expenseId != null && mRow.expenseId.equals(mExpense)
            && mRow.getBindingAdapterPosition() != RecyclerView.NO_POSITION;
    }

    private void track(MotionEvent event) {
        if (mSpeed != null) mSpeed.addMovement(event);
    }

    private void follow(MotionEvent event) {
        View row = mRow.itemView;
        float x = mStart + event.getX() - mDownX;
        row.setTranslationX(x * mDirection > 0 ? x : 0);
        mList.invalidate();
        boolean passed = Math.abs(row.getTranslationX()) >= threshold(row);
        if (passed == mPassed) return;
        mPassed = passed;
        Haptics.threshold(row, passed);
    }

    private float threshold(View row) {
        return Math.min(PART * row.getWidth(), FAR * mDensity);
    }

    /** The only place where a gesture deletes. */
    private void letGo() {
        mSpeed.computeCurrentVelocity(1_000);
        float away = mSpeed.getXVelocity() * mDirection / mDensity;
        boolean isSideways = Math.abs(mSpeed.getXVelocity())
            > SIDEWAYS * Math.abs(mSpeed.getYVelocity());
        View row = mRow.itemView;
        boolean isFast = away >= FAST && isSideways
            && Math.abs(row.getTranslationX()) >= NEAR * mDensity;
        boolean goesBack = away <= -BACK;
        if (!mAdapter.canDelete() || !(mPassed && !goesBack || isFast)) {
            stop();
            return;
        }
        UUID expense = mExpense;
        mRow = null; // it goes on without the finger
        stop();
        mLeaving.put(row, expense);
        move(row, mDirection * (mDirection < 0 ? row.getRight() : mList.getWidth() - row.getLeft()),
            LEAVE, Motion.GLIDE);
        delete(expense, row);
    }

    /** Ends the gesture. A row that it holds goes back to its place. */
    private void stop() {
        if (mState == State.SWIPING && mRow != null) putBack(mRow.itemView);
        mState = State.OFF;
        mRow = null;
        mExpense = null;
        if (mSpeed != null) mSpeed.recycle();
        mSpeed = null;
    }

    // Deleting

    /** @param row on its way out, or null */
    private void delete(UUID expense, @Nullable View row) {
        if (!mAdapter.canDelete()) return;
        Undo undo = Undo.of(mScreen); // the screen may be gone when the result arrives
        ExpenseRepository.getInstance().deleteExpenses(Collections.singleton(expense),
            new ExpenseRepository.Callback<>() {
                @Override
                public void onResult(UndoToken deleted) {
                    undo.offer(deleted);
                    if (row != null) row.postDelayed(() -> bringBack(row, expense), CAME_BACK);
                }

                @Override
                public void onError(@NonNull Exception error) {
                    if (row != null) bringBack(row, expense);
                }
            });
    }

    /** Unless it has left the list, as it should. */
    private void bringBack(View row, UUID expense) {
        if (!expense.equals(mLeaving.get(row))) return;
        for (ExpenseItem item : mAdapter.getCurrentList()) {
            if (!item.expense.id.equals(expense)) continue;
            mLeaving.remove(row);
            putBack(row);
            return;
        }
    }

    // The rows

    private void putBack(View row) {
        move(row, 0, Motion.CHANGE, Motion.SPRING);
    }

    private void move(View row, float x, int millis, TimeInterpolator how) {
        stopMoving(row);
        if (!Motion.isOn(row.getContext())) {
            row.setTranslationX(x);
            if (x == 0) mAway.remove(row);
            else mAway.put(row, null);
            mList.invalidate();
            return;
        }
        // Not with animate(), which moves the row up and down when others come and go.
        ObjectAnimator animator = ObjectAnimator.ofFloat(row, View.TRANSLATION_X, x);
        animator.setDuration(millis).setInterpolator(how);
        animator.addUpdateListener(a -> mList.invalidate());
        animator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(@NonNull Animator animation) {
                if (row.getTranslationX() == 0 && mAway.get(row) == animation) mAway.remove(row);
            }
        });
        mAway.put(row, animator);
        animator.start();
    }

    private void stopMoving(View row) {
        ObjectAnimator animator = mAway.get(row);
        if (animator != null) animator.cancel();
    }

    @Override
    public void onChildViewAttachedToWindow(@NonNull View row) {}

    /** It will be used for another expense, which has to be in its place. */
    @Override
    public void onChildViewDetachedFromWindow(@NonNull View row) {
        if (mRow != null && mRow.itemView == row) {
            mRow = null;
            stop();
        }
        stopMoving(row);
        if (mAway.containsKey(row)) row.setTranslationX(0);
        mAway.remove(row);
        mLeaving.remove(row);
    }

    // What is behind them

    @Override
    public void onDraw(@NonNull Canvas canvas, @NonNull RecyclerView list,
                       @NonNull RecyclerView.State state) {
        for (View row : mAway.keySet()) drawBehind(canvas, row);
        // A row that has been deleted fades, and with it what is behind it.
        if (!mLeaving.isEmpty()) mList.postInvalidateOnAnimation();
    }

    private void drawBehind(Canvas canvas, View row) {
        float x = row.getTranslationX();
        if (x * mDirection <= 0) return;
        float radius = ((MaterialCardView) row).getRadius();
        float top = row.getTop() + row.getTranslationY();
        float bottom = row.getBottom() + row.getTranslationY();
        boolean passed = mLeaving.containsKey(row) || Math.abs(x) >= threshold(row);
        int alpha = Math.round(255 * row.getAlpha());
        canvas.save();
        // Up to below the round corners of the row, but not where it may let something through.
        if (x < 0) canvas.clipRect(row.getRight() + x - radius, top, row.getRight(), bottom);
        else canvas.clipRect(row.getLeft(), top, row.getLeft() + x + radius, bottom);
        mGround.setColor(passed ? mPassedGround : mCalmGround);
        mGround.setAlpha(alpha);
        canvas.drawRoundRect(row.getLeft(), top, row.getRight(), bottom, radius, radius, mGround);

        int text = passed ? mPassedText : mCalmText;
        int size = Math.round(24 * mDensity);
        int gap = Math.round(16 * mDensity);
        int left = x < 0 ? row.getRight() - gap - size : row.getLeft() + gap;
        int middle = Math.round((top + bottom) / 2);
        mBin.setTint(text);
        mBin.setAlpha(alpha);
        mBin.setBounds(left, middle - size / 2, left + size, middle - size / 2 + size);
        mBin.draw(canvas);
        mText.setColor(text);
        mText.setAlpha(alpha);
        float width = mText.measureText(mLabel);
        canvas.drawText(mLabel, x < 0 ? left - gap / 2f - width : left + size + gap / 2f,
            middle - (mText.ascent() + mText.descent()) / 2, mText);
        canvas.restore();
    }
}
