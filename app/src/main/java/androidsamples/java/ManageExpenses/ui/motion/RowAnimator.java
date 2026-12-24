package androidsamples.java.ManageExpenses.ui.motion;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewPropertyAnimator;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.RecyclerView;
import androidx.recyclerview.widget.SimpleItemAnimator;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Moves the rows of a list when some come, go or change places: all at the same time, so that a gap
 * closes while the row that was there fades. Rows that only change do so in place. What interrupts
 * a movement goes on from where the row is.
 *
 * <p>The list that a screen shows first is simply there, and so is what changes in the moment
 * after: coming back to a screen, it has its old list first and a newer one right behind.
 */
public final class RowAnimator extends SimpleItemAnimator {
    private static final int LEAVE = 150;
    /** How small a new row is at first. */
    private static final float SMALL = 0.9f;
    /** A row that moves by more than so many times its height would go too far with a spring. */
    private static final int SPRINGS = 2;

    private enum Kind {ADD, REMOVE, MOVE}

    /** The movement of one row. */
    private static final class Run {
        final Kind kind;
        final boolean springs;

        Run(Kind kind, boolean springs) {
            this.kind = kind;
            this.springs = springs;
        }
    }

    private final Map<RecyclerView.ViewHolder, Run> mPending = new LinkedHashMap<>();
    private final Map<RecyclerView.ViewHolder, Run> mRunning = new LinkedHashMap<>();
    /** When the first list came; -1 before that. */
    private long mFirstList = -1;

    private RowAnimator() {
        setSupportsChangeAnimations(false);
    }

    /** Call in {@code onViewCreated}. */
    public static void moveRowsOf(@NonNull RecyclerView list) {
        list.setItemAnimator(new RowAnimator());
    }

    /** Call before each new version of the list, also if it is empty. */
    public static void onList(@NonNull RecyclerView list) {
        if (!(list.getItemAnimator() instanceof RowAnimator)) return;
        RowAnimator animator = (RowAnimator) list.getItemAnimator();
        if (animator.mFirstList < 0) animator.mFirstList = SystemClock.uptimeMillis();
    }

    private boolean moves(RecyclerView.ViewHolder row) {
        return mFirstList >= 0 && SystemClock.uptimeMillis() - mFirstList >= Motion.SCREEN
            && Motion.isOn(row.itemView.getContext());
    }

    @Override
    public boolean animateRemove(@NonNull RecyclerView.ViewHolder row) {
        release(row);
        if (!moves(row)) {
            reset(row.itemView);
            dispatchRemoveFinished(row);
            return false;
        }
        mPending.put(row, new Run(Kind.REMOVE, false));
        return true;
    }

    @Override
    public boolean animateAdd(@NonNull RecyclerView.ViewHolder row) {
        release(row);
        reset(row.itemView);
        if (!moves(row)) {
            dispatchAddFinished(row);
            return false;
        }
        row.itemView.setAlpha(0);
        row.itemView.setScaleX(SMALL);
        row.itemView.setScaleY(SMALL);
        mPending.put(row, new Run(Kind.ADD, true));
        return true;
    }

    /** Only up and down: rows are as wide as the list. */
    @Override
    public boolean animateMove(@NonNull RecyclerView.ViewHolder row, int fromX, int fromY, int toX,
                               int toY) {
        View view = row.itemView;
        release(row); // stays where it is
        float away = fromY + view.getTranslationY() - toY;
        if (!moves(row) || (away == 0 && view.getAlpha() == 1 && view.getScaleX() == 1)) {
            reset(view);
            dispatchMoveFinished(row);
            return false;
        }
        view.setTranslationY(away);
        mPending.put(row,
            new Run(Kind.MOVE, Math.abs(away) <= SPRINGS * Math.max(1, view.getHeight())));
        return true;
    }

    @Override
    public boolean animateChange(@NonNull RecyclerView.ViewHolder before,
                                 @Nullable RecyclerView.ViewHolder after, int fromX, int fromY,
                                 int toX, int toY) {
        if (before == after) return animateMove(before, fromX, fromY, toX, toY);
        endAnimation(before);
        dispatchChangeFinished(before, true);
        if (after != null) {
            endAnimation(after);
            dispatchChangeFinished(after, false);
        }
        return false;
    }

    @Override
    public void runPendingAnimations() {
        Map<RecyclerView.ViewHolder, Run> pending = new LinkedHashMap<>(mPending);
        mPending.clear();
        mRunning.putAll(pending);
        pending.forEach(this::start);
    }

    private void start(RecyclerView.ViewHolder row, Run run) {
        ViewPropertyAnimator animator = row.itemView.animate().setStartDelay(0)
            .setDuration(run.kind == Kind.REMOVE ? LEAVE : Motion.CHANGE)
            .setInterpolator(run.springs ? Motion.SPRING : Motion.GLIDE)
            .setListener(new AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(@NonNull Animator animation) {
                    if (mRunning.get(row) == run) endAnimation(row);
                }
            });
        if (run.kind == Kind.REMOVE) animator.alpha(0);
        else animator.translationY(0).alpha(1).scaleX(1).scaleY(1);
        animator.start();
    }

    /** Ends the movement of this row, if it has one, but leaves it as it looks at the moment. */
    private void release(RecyclerView.ViewHolder row) {
        Run run = mPending.remove(row);
        if (run == null) run = mRunning.remove(row);
        if (run == null) return;
        row.itemView.animate().setListener(null).cancel();
        if (run.kind == Kind.ADD) dispatchAddFinished(row);
        else if (run.kind == Kind.REMOVE) dispatchRemoveFinished(row);
        else dispatchMoveFinished(row);
    }

    /** Not sideways: there a finger may hold the row. */
    private static void reset(View row) {
        row.setAlpha(1);
        row.setScaleX(1);
        row.setScaleY(1);
        row.setTranslationY(0);
    }

    @Override
    public void endAnimation(@NonNull RecyclerView.ViewHolder row) {
        // Before the list hears of it, which may use the row for something else at once.
        row.itemView.animate().setListener(null).cancel();
        reset(row.itemView);
        release(row);
        if (!isRunning()) dispatchAnimationsFinished();
    }

    @Override
    public void endAnimations() {
        List<RecyclerView.ViewHolder> rows = new ArrayList<>(mPending.keySet());
        rows.addAll(mRunning.keySet());
        for (RecyclerView.ViewHolder row : rows) endAnimation(row);
        if (rows.isEmpty()) dispatchAnimationsFinished();
    }

    @Override
    public boolean isRunning() {
        return !mPending.isEmpty() || !mRunning.isEmpty();
    }
}
