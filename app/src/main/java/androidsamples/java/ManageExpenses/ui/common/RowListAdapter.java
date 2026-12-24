package androidsamples.java.ManageExpenses.ui.common;

import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

/**
 * The same as a {@link ListAdapter}, for lists that can have thousands of rows: what has changed is
 * worked out in the background, but only as long as few rows come, go or move. With many, that
 * would take seconds and nobody could follow the rows anyway, so the new list is simply there.
 */
public abstract class RowListAdapter<T, H extends RecyclerView.ViewHolder>
        extends RecyclerView.Adapter<H> {
    /** With more rows that come, go or move than this, none is seen moving. */
    static final int MAX_CHANGES = 200;

    private static final Executor sBackground = Executors.newSingleThreadExecutor(work -> {
        Thread thread = new Thread(work, "rows");
        thread.setDaemon(true);
        return thread;
    });

    private final Handler mMainThread = new Handler(Looper.getMainLooper());
    private List<T> mList = Collections.emptyList();
    /** The number of the list that was submitted last; an earlier one is not shown any more. */
    private int mLatest;

    /** What makes a row the same one after a change. */
    @NonNull
    protected abstract UUID idOf(@NonNull T row);

    /** As {@link ListAdapter#onCurrentListChanged}. */
    protected void onCurrentListChanged(@NonNull List<T> previous, @NonNull List<T> current) {}

    /** What is shown at the moment. */
    @NonNull
    public final List<T> getCurrentList() {
        return Collections.unmodifiableList(mList);
    }

    @NonNull
    protected final T getItem(int position) {
        return mList.get(position);
    }

    @Override
    public final int getItemCount() {
        return mList.size();
    }

    public final void submitList(@NonNull List<T> list) {
        submitList(list, () -> {});
    }

    /**
     * Shows another version of the list, at once or a moment later. Do not change it afterwards.
     *
     * @param onShown is called when it is there, unless a later one has replaced it before
     */
    public final void submitList(@NonNull List<T> list, @NonNull Runnable onShown) {
        int number = ++mLatest;
        List<T> before = mList;
        if (list == before) {
            onShown.run();
        } else if (before.isEmpty() || list.isEmpty()) {
            show(list, () -> {
                if (!before.isEmpty()) notifyItemRangeRemoved(0, before.size());
                if (!list.isEmpty()) notifyItemRangeInserted(0, list.size());
            }, onShown);
        } else {
            sBackground.execute(() -> {
                DiffUtil.DiffResult changes = compare(before, list);
                mMainThread.post(() -> {
                    if (number == mLatest) show(list, () -> tell(changes), onShown);
                });
            });
        }
    }

    @SuppressWarnings("NotifyDataSetChanged") // too many changes to name them
    private void tell(@Nullable DiffUtil.DiffResult changes) {
        if (changes == null) notifyDataSetChanged();
        else changes.dispatchUpdatesTo(this);
    }

    private void show(List<T> list, Runnable tell, Runnable onShown) {
        List<T> previous = mList;
        mList = list;
        tell.run();
        onCurrentListChanged(previous, list);
        onShown.run();
    }

    /** Null if there are too many changes. In the background. */
    @Nullable
    private DiffUtil.DiffResult compare(List<T> before, List<T> after) {
        if (countChanges(before, after) > MAX_CHANGES) return null;
        return DiffUtil.calculateDiff(new DiffUtil.Callback() {
            @Override
            public int getOldListSize() {
                return before.size();
            }

            @Override
            public int getNewListSize() {
                return after.size();
            }

            @Override
            public boolean areItemsTheSame(int old, int now) {
                return idOf(before.get(old)).equals(idOf(after.get(now)));
            }

            @Override
            public boolean areContentsTheSame(int old, int now) {
                return before.get(old).equals(after.get(now));
            }
        });
    }

    /** How many rows come, go or change their order. Quick for any number of them. */
    private int countChanges(List<T> before, List<T> after) {
        Map<UUID, Integer> places = new HashMap<>();
        for (T row : before) places.put(idOf(row), places.size());
        // The longest run of rows that keep their order: ends[n] is the lowest place that one of
        // n + 1 rows can end with.
        int[] ends = new int[Math.min(before.size(), after.size())];
        int kept = 0;
        for (T row : after) {
            Integer place = places.get(idOf(row));
            if (place == null) continue;
            int at = Arrays.binarySearch(ends, 0, kept, place);
            if (at >= 0) continue; // twice in the list
            ends[-at - 1] = place;
            if (-at - 1 == kept) kept++;
        }
        return before.size() + after.size() - 2 * kept;
    }
}
