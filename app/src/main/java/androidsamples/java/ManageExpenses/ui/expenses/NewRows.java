package androidsamples.java.ManageExpenses.ui.expenses;

import android.graphics.Rect;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.AppBarLayout;

import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import androidsamples.java.ManageExpenses.data.model.ExpenseItem;
import androidsamples.java.ManageExpenses.ui.common.JustSaved;

/**
 * Shows in a list where expenses that were just saved have gone: brings the first of them into view
 * if it is not, and makes their rows stand out for a moment. Does nothing if the list does not get
 * them, for example because they are in another group or a filter hides them. {@link JustSaved}
 * knows them.
 */
public final class NewRows {
    /** After this time in milliseconds, what comes into the list has another reason. */
    private static final int WAIT = 2_000;

    private final RecyclerView mList;
    private final ExpenseAdapter mAdapter;
    /** Not in the list yet. */
    private Set<UUID> mExpected = Collections.emptySet();
    private final Runnable mForget = () -> mExpected = Collections.emptySet();

    /** Create it in {@code onViewCreated}. */
    public NewRows(@NonNull RecyclerView list, @NonNull ExpenseAdapter adapter) {
        mList = list;
        mAdapter = adapter;
        adapter.setOnList(this::look);
    }

    /** They are in the database, and may already be in the list. */
    public void show(@NonNull Set<UUID> expenses) {
        mExpected = expenses;
        mList.removeCallbacks(mForget);
        mList.postDelayed(mForget, WAIT);
        look();
    }

    private void look() {
        if (mExpected.isEmpty()) return;
        Set<UUID> found = new HashSet<>();
        int first = -1;
        List<ExpenseItem> items = mAdapter.getCurrentList();
        for (int i = 0; i < items.size() && found.size() < mExpected.size(); i++) {
            if (!mExpected.contains(items.get(i).expense.id)) continue;
            found.add(items.get(i).expense.id);
            if (first < 0) first = i;
        }
        if (first < 0) return;
        mExpected = Collections.emptySet();
        // In the search, other rows can be above those of the adapter.
        int place = mList.getAdapter().getItemCount() - items.size() + first;
        afterLayout(() -> bringIntoView(place, found));
    }

    private void bringIntoView(int place, Set<UUID> expenses) {
        if (isInView(place)) {
            light(expenses);
            return;
        }
        Rect seen = new Rect();
        mList.getLocalVisibleRect(seen);
        ((LinearLayoutManager) mList.getLayoutManager())
            .scrollToPositionWithOffset(place, seen.height() / 3);
        afterLayout(() -> {
            // The end of the list is below the screen as long as the total is there above it.
            if (!isInView(place)) openHeader(false);
            else if (!mList.canScrollVertically(-1)) openHeader(true);
            light(expenses);
        });
    }

    /** Whether the whole row is, and not below the + button. */
    private boolean isInView(int place) {
        RecyclerView.ViewHolder row = mList.findViewHolderForAdapterPosition(place);
        Rect seen = new Rect();
        return row != null && mList.getLocalVisibleRect(seen) && row.itemView.getTop() >= seen.top
            && row.itemView.getBottom() <= seen.bottom - mList.getPaddingBottom();
    }

    private void openHeader(boolean open) {
        ViewGroup parent = (ViewGroup) mList.getParent();
        for (int i = 0; i < parent.getChildCount(); i++) {
            View child = parent.getChildAt(i);
            if (child instanceof AppBarLayout) ((AppBarLayout) child).setExpanded(open);
        }
    }

    private void light(Set<UUID> expenses) {
        for (int i = 0; i < mList.getChildCount(); i++) {
            RecyclerView.ViewHolder row = mList.getChildViewHolder(mList.getChildAt(i));
            if (row instanceof ExpenseAdapter.Holder
                && expenses.contains(((ExpenseAdapter.Holder) row).expenseId)) {
                ((ExpenseAdapter.Holder) row).light();
            }
        }
    }

    private void afterLayout(Runnable action) {
        mList.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override
            public void onLayoutChange(View v, int left, int top, int right, int bottom,
                                       int oldLeft, int oldTop, int oldRight, int oldBottom) {
                mList.removeOnLayoutChangeListener(this);
                mList.post(action); // the list cannot be scrolled during the layout
            }
        });
        mList.requestLayout();
    }
}
