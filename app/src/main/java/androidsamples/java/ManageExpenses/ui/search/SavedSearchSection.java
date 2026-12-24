package androidsamples.java.ManageExpenses.ui.search;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.model.SavedSearch;
import androidsamples.java.ManageExpenses.databinding.ItemSavedSearchBinding;

/**
 * The first saved searches, above the latest expenses on the start of the tab Search. Empty as long as
 * there are none, and while something is searched.
 */
final class SavedSearchSection extends RecyclerView.Adapter<SavedSearchSection.Holder> {
    /** How many there are at most; a button leads to the others. */
    static final int MAX_ROWS = 4;
    /** Of a row that nothing can be done with now. */
    private static final float DISABLED_ALPHA = 0.5f;

    /** What a row is. The numbers are the view types. */
    private static final int HEADING = 0;
    private static final int SEARCH = 1;
    private static final int BUTTON = 2;

    private static final class Row {
        final int type;
        /** Empty for a search. */
        @NonNull final String text;
        /** Null for anything else. */
        @Nullable final SavedSearchText search;

        Row(int type, @NonNull String text) {
            this.type = type;
            this.text = text;
            this.search = null;
        }

        Row(@NonNull SavedSearchText search) {
            this.type = SEARCH;
            this.text = "";
            this.search = search;
        }

        /** There is only one button, and no heading twice. */
        boolean isSameAs(@NonNull Row other) {
            if (search != null && other.search != null) {
                return search.search.id.equals(other.search.search.id);
            }
            return type == other.type && (type == BUTTON || text.equals(other.text));
        }

        boolean looksLike(@NonNull Row other) {
            return text.equals(other.text) && (search == null || other.search == null
                ? search == other.search : search.looksLike(other.search));
        }
    }

    private final Context mContext;
    private final Consumer<SavedSearch> mOnOpen;
    private final Runnable mOnShowAll;
    private List<Row> mRows = new ArrayList<>();
    private boolean mIsEnabled = true;

    /** @param onShowAll opens the list of all */
    SavedSearchSection(@NonNull Context context, @NonNull Consumer<SavedSearch> onOpen,
                       @NonNull Runnable onShowAll) {
        mContext = context;
        mOnOpen = onOpen;
        mOnShowAll = onShowAll;
    }

    void hide() {
        show(new ArrayList<>());
    }

    /**
     * @param all at least one
     * @param hasLatest whether expenses follow, which get their heading here
     */
    void show(@NonNull List<SavedSearchText> all, boolean hasLatest) {
        List<Row> rows = new ArrayList<>();
        rows.add(new Row(HEADING, mContext.getString(R.string.saved_searches)));
        for (SavedSearchText search : all.subList(0, Math.min(all.size(), MAX_ROWS))) {
            rows.add(new Row(search));
        }
        rows.add(new Row(BUTTON, all.size() > MAX_ROWS
            ? mContext.getString(R.string.saved_searches_all, all.size())
            : mContext.getString(R.string.saved_searches_edit)));
        if (hasLatest) rows.add(new Row(HEADING, mContext.getString(R.string.search_latest)));
        show(rows);
    }

    private void show(List<Row> rows) {
        List<Row> before = mRows;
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
                return before.get(oldPosition).isSameAs(rows.get(newPosition));
            }

            @Override
            public boolean areContentsTheSame(int oldPosition, int newPosition) {
                return before.get(oldPosition).looksLike(rows.get(newPosition));
            }

            @Override
            public Object getChangePayload(int oldPosition, int newPosition) {
                return SavedSearchSection.this; // changes in place
            }
        }).dispatchUpdatesTo(this);
    }

    /** While expenses are selected, a tap must not lead away from them. */
    void setEnabled(boolean enabled) {
        if (enabled == mIsEnabled) return;
        mIsEnabled = enabled;
        notifyItemRangeChanged(0, getItemCount(), this);
    }

    @Override
    public int getItemCount() {
        return mRows.size();
    }

    @Override
    public int getItemViewType(int position) {
        return mRows.get(position).type;
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        LayoutInflater inflater = LayoutInflater.from(parent.getContext());
        switch (viewType) {
            case SEARCH:
                return new SearchHolder(ItemSavedSearchBinding.inflate(inflater, parent, false));
            case BUTTON:
                return new TextHolder(
                    inflater.inflate(R.layout.item_saved_searches_button, parent, false));
            default:
                return new TextHolder(
                    inflater.inflate(R.layout.item_insights_heading, parent, false));
        }
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        holder.show(mRows.get(position));
    }

    abstract static class Holder extends RecyclerView.ViewHolder {
        Holder(@NonNull View view) {
            super(view);
        }

        abstract void show(Row row);
    }

    private final class TextHolder extends Holder {
        TextHolder(View view) {
            super(view);
        }

        @Override
        void show(Row row) {
            ((TextView) itemView).setText(row.text);
            if (row.type != BUTTON) return;
            itemView.setOnClickListener(v -> mOnShowAll.run());
            itemView.setEnabled(mIsEnabled);
        }
    }

    private final class SearchHolder extends Holder {
        private final ItemSavedSearchBinding mRow;

        SearchHolder(ItemSavedSearchBinding row) {
            super(row.getRoot());
            mRow = row;
            row.icon.showPlain(R.drawable.ic_bookmark);
            ViewCompat.replaceAccessibilityAction(itemView, AccessibilityActionCompat.ACTION_CLICK,
                mContext.getString(R.string.saved_search_open), null);
        }

        @Override
        void show(Row row) {
            SavedSearchText text = row.search;
            if (text == null) return;
            text.show(mRow.search);
            itemView.setContentDescription(mContext.getString(
                R.string.saved_search_row, text.search.name, text.spoken(mContext)));
            itemView.setOnClickListener(v -> mOnOpen.accept(text.search));
            itemView.setEnabled(mIsEnabled);
            itemView.setAlpha(mIsEnabled ? 1 : DISABLED_ALPHA);
        }
    }
}
