package io.github.satyanshs.kakei.ui.common;

import android.annotation.SuppressLint;
import android.graphics.Canvas;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.card.MaterialCardView;

import java.util.List;
import java.util.function.Consumer;

import io.github.satyanshs.kakei.ui.insights.SectionAdapter;

/**
 * Lets the user drag some rows of a list, for example the shown sections of a {@link SectionAdapter},
 * at once by the handle or after a long press on the row. They cannot leave their part of the list.
 */
public final class SectionDrag extends ItemTouchHelper.Callback {
    /** The adapter of such a list. The rows that can be dragged are cards, one after the other. */
    public interface Rows {
        /** Position of the first row that can be dragged. */
        int firstToDrag();

        /** Position of the last one; before the first if there is none. */
        int lastToDrag();

        /** Moves a row while it is dragged. */
        void drag(int from, int to);

        /** A row was picked up, by its handle or with a long press. */
        default void pickedUp(@NonNull View row) {}
    }

    private final ItemTouchHelper mHelper = new ItemTouchHelper(this);
    private final RecyclerView mList;
    private final Rows mRows;
    private final Consumer<Boolean> mOnEnd;
    /** Whether the last gesture has ended because the finger was lifted, and not in another way. */
    private boolean mLifted;
    private boolean mDragging;

    /**
     * @param onEnd is called at the end of a drag: with true if the finger was lifted, and with false
     *     if the gesture was cancelled, for example by a call. The new order counts only if true
     */
    public SectionDrag(@NonNull RecyclerView list, @NonNull Rows rows, @NonNull Consumer<Boolean> onEnd) {
        mList = list;
        mRows = rows;
        mOnEnd = onEnd;
        watchFinger();
        mHelper.attachToRecyclerView(list);
    }

    /**
     * ItemTouchHelper treats a cancelled gesture as a drop. So this has to see each event before the
     * helper does: the first ones on their way to the row, and after that those that the list has
     * taken away from the row.
     */
    @SuppressLint("ClickableViewAccessibility") // only watches
    private void watchFinger() {
        mList.addOnItemTouchListener(new RecyclerView.SimpleOnItemTouchListener() {
            @Override
            public boolean onInterceptTouchEvent(@NonNull RecyclerView list,
                                                 @NonNull MotionEvent event) {
                mLifted = event.getActionMasked() == MotionEvent.ACTION_UP;
                return false;
            }
        });
        mList.setOnTouchListener((v, event) -> {
            mLifted = event.getActionMasked() == MotionEvent.ACTION_UP;
            return false;
        });
    }

    public void start(@NonNull RecyclerView.ViewHolder holder) {
        mHelper.startDrag(holder);
    }

    /**
     * Call before a row takes the place of the one beside it without being dragged, so that the row
     * stays in sight.
     *
     * @param position the new place
     */
    public static void keepInSight(@NonNull RecyclerView list, int position) {
        LinearLayoutManager rows = (LinearLayoutManager) list.getLayoutManager();
        int first = rows.findFirstVisibleItemPosition();
        View top = rows.findViewByPosition(first);
        View row = rows.findViewByPosition(position);
        if (top != null && row != null && row.getTop() >= list.getPaddingTop()
            && row.getBottom() <= list.getHeight() - list.getPaddingBottom()) {
            // Nothing else moves. By itself the list would follow the row that was at the top.
            rows.scrollToPositionWithOffset(first, rows.getDecoratedTop(top)
                - ((ViewGroup.MarginLayoutParams) top.getLayoutParams()).topMargin
                - list.getPaddingTop());
        } else {
            list.scrollToPosition(position); // the row stays, and the others move past it
        }
    }

    public boolean isDragging() {
        return mDragging;
    }

    private boolean canDrag(int position) {
        return position >= mRows.firstToDrag() && position <= mRows.lastToDrag();
    }

    @Override
    public int getMovementFlags(@NonNull RecyclerView list,
                                @NonNull RecyclerView.ViewHolder holder) {
        return makeMovementFlags(canDrag(holder.getBindingAdapterPosition())
            ? ItemTouchHelper.UP | ItemTouchHelper.DOWN : 0, 0);
    }

    @Override
    public boolean isItemViewSwipeEnabled() {
        return false;
    }

    /** A finger that is quickly beyond these rows means the first or the last place. */
    @Nullable
    @Override
    public RecyclerView.ViewHolder chooseDropTarget(
        @NonNull RecyclerView.ViewHolder dragged, @NonNull List<RecyclerView.ViewHolder> targets,
        int x, int y) {
        RecyclerView.ViewHolder target = super.chooseDropTarget(dragged, targets, x, y);
        if (target == null) return null;
        int position = target.getBindingAdapterPosition();
        if (position == RecyclerView.NO_POSITION || canDrag(position)) return target;
        RecyclerView.ViewHolder last = mList.findViewHolderForAdapterPosition(
            position < mRows.firstToDrag() ? mRows.firstToDrag() : mRows.lastToDrag());
        return last == dragged ? null : last;
    }

    @Override
    public boolean onMove(@NonNull RecyclerView list, @NonNull RecyclerView.ViewHolder dragged,
                          @NonNull RecyclerView.ViewHolder target) {
        int from = dragged.getBindingAdapterPosition();
        int to = target.getBindingAdapterPosition();
        if (!canDrag(from) || !canDrag(to)) return false;
        mRows.drag(from, to);
        return true;
    }

    /** The list only scrolls until the first or last of these rows is in sight. */
    @Override
    public int interpolateOutOfBoundsScroll(@NonNull RecyclerView list, int viewSize, int beyond,
                                            int totalSize, long since) {
        RecyclerView.ViewHolder end = list.findViewHolderForAdapterPosition(
            beyond < 0 ? mRows.firstToDrag() : mRows.lastToDrag());
        if (end != null && (beyond < 0 ? end.itemView.getTop() >= list.getPaddingTop()
            : end.itemView.getBottom() <= list.getHeight() - list.getPaddingBottom())) return 0;
        return super.interpolateOutOfBoundsScroll(list, viewSize, beyond, totalSize, since);
    }

    @Override
    public void onSelectedChanged(@Nullable RecyclerView.ViewHolder dragged, int state) {
        super.onSelectedChanged(dragged, state);
        if (dragged != null) {
            mDragging = true;
            ((MaterialCardView) dragged.itemView).setChecked(true);
            // Else lifting the finger without having moved it would count as a tap as well.
            dragged.itemView.setPressed(false);
            dragged.itemView.setOutlineProvider(null); // no shadow; the helper raises the row
            mRows.pickedUp(dragged.itemView);
        } else if (mDragging) {
            mDragging = false;
            mOnEnd.accept(mLifted);
        }
    }

    @Override
    public void clearView(@NonNull RecyclerView list, @NonNull RecyclerView.ViewHolder dragged) {
        super.clearView(list, dragged);
        ((MaterialCardView) dragged.itemView).setChecked(false);
        dragged.itemView.setOutlineProvider(ViewOutlineProvider.BACKGROUND);
    }

    /** After a cancelled drag the row does not glide to a place from which it goes back anyway. */
    @Override
    public long getAnimationDuration(@NonNull RecyclerView list, int type, float x, float y) {
        return mLifted ? super.getAnimationDuration(list, type, x, y) : 0;
    }

    /** Keeps the row between what is above and below these rows, wherever the finger is. */
    @Override
    public void onChildDraw(@NonNull Canvas canvas, @NonNull RecyclerView list,
                            @NonNull RecyclerView.ViewHolder dragged, float x, float y, int state,
                            boolean isActive) {
        View row = dragged.itemView;
        RecyclerView.ViewHolder above =
            list.findViewHolderForAdapterPosition(mRows.firstToDrag() - 1);
        RecyclerView.ViewHolder below =
            list.findViewHolderForAdapterPosition(mRows.lastToDrag() + 1);
        float inside = y;
        if (below != null) {
            inside = Math.min(inside, below.itemView.getTop() - row.getBottom());
        }
        if (above != null) {
            inside = Math.max(inside, above.itemView.getBottom() - row.getTop());
        }
        super.onChildDraw(canvas, list, dragged, x, inside, state, isActive);
    }

    @Override
    public void onSwiped(@NonNull RecyclerView.ViewHolder holder, int direction) {}
}
