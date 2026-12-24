package androidsamples.java.ManageExpenses.ui.search;

import android.annotation.SuppressLint;
import android.content.Context;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.AccessibilityDelegateCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.model.SavedSearch;
import androidsamples.java.ManageExpenses.databinding.ItemSavedSearchToEditBinding;
import androidsamples.java.ManageExpenses.ui.common.SectionDrag;

/** The list of all saved searches. It only shows them; what a tap does is up to the {@link Listener}. */
final class SavedSearchAdapter extends RecyclerView.Adapter<SavedSearchAdapter.Holder>
    implements SectionDrag.Rows {
    interface Listener {
        /** A tap on the row. */
        void onOpen(@NonNull SavedSearch search);

        /** A tap on its three dots. */
        void onMore(@NonNull SavedSearch search);

        /** @param by 1 for a step down, -1 for a step up */
        void onMove(@NonNull SavedSearch search, int by);

        void onRename(@NonNull SavedSearch search);

        void onDelete(@NonNull SavedSearch search);

        /** A finger is on the handle of this row. */
        void onHandleTouched(@NonNull RecyclerView.ViewHolder holder);
    }

    private static final class Row {
        @NonNull final SavedSearchText text;
        /** Counted from 1. */
        final int place;
        final int count;
        /** Whether the line with the buttons is there. */
        final boolean isUnfolded;

        Row(@NonNull SavedSearchText text, int place, int count, boolean isUnfolded) {
            this.text = text;
            this.place = place;
            this.count = count;
            this.isUnfolded = isUnfolded;
        }

        /** Also whether a tap would do the same with it. */
        boolean isLike(@NonNull Row other) {
            return text.search.equals(other.text.search) && text.looksLike(other.text)
                && place == other.place && count == other.count && isUnfolded == other.isUnfolded;
        }
    }

    private final Context mContext;
    private final Listener mListener;
    private List<Row> mRows = new ArrayList<>();

    SavedSearchAdapter(@NonNull Context context, @NonNull Listener listener) {
        mContext = context;
        mListener = listener;
        // Keeps the scroll position after a rotation: the list arrives after the first layout.
        setStateRestorationPolicy(StateRestorationPolicy.PREVENT_WHEN_EMPTY);
    }

    /** @param unfolded the one that has its line with buttons; null for none */
    void show(@NonNull List<SavedSearchText> all, @Nullable UUID unfolded) {
        List<Row> before = mRows;
        List<Row> rows = new ArrayList<>();
        for (SavedSearchText text : all) {
            rows.add(new Row(
                text, rows.size() + 1, all.size(), text.search.id.equals(unfolded)));
        }
        mRows = rows;
        DiffUtil.calculateDiff(new DiffUtil.Callback() {
            @Override
            public int getOldListSize() {
                return before.size();
            }

            @Override
            public int getNewListSize() {
                return rows.size();
            }

            @Override
            public boolean areItemsTheSame(int oldPosition, int newPosition) {
                return before.get(oldPosition).text.search.id
                    .equals(rows.get(newPosition).text.search.id);
            }

            @Override
            public boolean areContentsTheSame(int oldPosition, int newPosition) {
                return before.get(oldPosition).isLike(rows.get(newPosition));
            }

            /** With a payload a row changes in place, so that the focus and TalkBack stay on it. */
            @Override
            public Object getChangePayload(int oldPosition, int newPosition) {
                return SavedSearchAdapter.this;
            }
        }).dispatchUpdatesTo(this);
    }

    // Dragging

    @Override
    public int firstToDrag() {
        return 0;
    }

    @Override
    public int lastToDrag() {
        return mRows.size() - 1;
    }

    /** What the rows say about their places is right again after the next {@link #show}. */
    @Override
    public void drag(int from, int to) {
        mRows.add(to, mRows.remove(from));
        notifyItemMoved(from, to);
    }

    /** What is on the screen, also in the middle of a drag. */
    @NonNull
    List<SavedSearch> getSearches() {
        List<SavedSearch> searches = new ArrayList<>();
        for (Row row : mRows) searches.add(row.text.search);
        return searches;
    }

    // Views

    @Override
    public int getItemCount() {
        return mRows.size();
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new Holder(ItemSavedSearchToEditBinding.inflate(
            LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        holder.show(mRows.get(position));
    }

    final class Holder extends RecyclerView.ViewHolder {
        private final ItemSavedSearchToEditBinding mRow;
        private SavedSearch mSearch;
        private boolean mCanMoveUp;
        private boolean mCanMoveDown;

        // The handle has nothing to click: without a movement the row gets the tap.
        @SuppressLint("ClickableViewAccessibility")
        Holder(ItemSavedSearchToEditBinding row) {
            super(row.getRoot());
            mRow = row;
            itemView.setOnClickListener(v -> mListener.onOpen(mSearch));
            row.more.setOnClickListener(v -> mListener.onMore(mSearch));
            row.moveUp.setOnClickListener(v -> mListener.onMove(mSearch, -1));
            row.moveDown.setOnClickListener(v -> mListener.onMove(mSearch, 1));
            row.rename.setOnClickListener(v -> mListener.onRename(mSearch));
            row.delete.setOnClickListener(v -> mListener.onDelete(mSearch));
            row.handle.setOnTouchListener((v, event) -> {
                if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                    mListener.onHandleTouched(this);
                }
                return false;
            });
            ViewCompat.setAccessibilityDelegate(itemView, new Actions());
        }

        void show(Row row) {
            mSearch = row.text.search;
            mCanMoveUp = row.place > 1;
            mCanMoveDown = row.place < row.count;
            row.text.show(mRow.search);
            itemView.setContentDescription(mContext.getString(R.string.saved_search_place,
                mSearch.name, row.place, row.count, row.text.spoken(mContext)));
            mRow.actions.setVisibility(row.isUnfolded ? View.VISIBLE : View.GONE);
            setEnabled(mRow.moveUp, mCanMoveUp);
            setEnabled(mRow.moveDown, mCanMoveDown);
        }

        /**
         * A button that is turned off loses the focus of the keyboard. The row gets it then, not the
         * other button, which would undo the last step.
         */
        private void setEnabled(Button button, boolean enabled) {
            if (!enabled && button.isFocused()) itemView.requestFocus();
            button.setEnabled(enabled);
        }

        /** What a screen reader offers for the row, so that it does not have to be unfolded. */
        private final class Actions extends AccessibilityDelegateCompat {
            @Override
            public void onInitializeAccessibilityNodeInfo(@NonNull View host,
                                                          @NonNull AccessibilityNodeInfoCompat info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                add(info, AccessibilityNodeInfoCompat.ACTION_CLICK, R.string.saved_search_open);
                if (mCanMoveUp) add(info, R.id.move_up, R.string.photo_move_up);
                if (mCanMoveDown) add(info, R.id.move_down, R.string.photo_move_down);
                add(info, R.id.rename, R.string.saved_search_rename);
                add(info, R.id.delete, R.string.saved_search_delete);
            }

            private void add(AccessibilityNodeInfoCompat info, int id, int label) {
                info.addAction(new AccessibilityActionCompat(id, mContext.getString(label)));
            }

            @Override
            public boolean performAccessibilityAction(@NonNull View host, int action,
                                                      @Nullable Bundle args) {
                if (action == R.id.move_up && mCanMoveUp) mListener.onMove(mSearch, -1);
                else if (action == R.id.move_down && mCanMoveDown) mListener.onMove(mSearch, 1);
                else if (action == R.id.rename) mListener.onRename(mSearch);
                else if (action == R.id.delete) mListener.onDelete(mSearch);
                else return super.performAccessibilityAction(host, action, args);
                return true;
            }
        }
    }
}
