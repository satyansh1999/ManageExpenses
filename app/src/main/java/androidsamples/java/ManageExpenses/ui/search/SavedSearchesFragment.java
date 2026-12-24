package androidsamples.java.ManageExpenses.ui.search;

import android.graphics.Rect;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.LiveData;
import androidx.navigation.fragment.NavHostFragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.model.SavedSearch;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.databinding.FragmentSavedSearchesBinding;
import androidsamples.java.ManageExpenses.logic.search.SearchContent;
import androidsamples.java.ManageExpenses.ui.common.ConfirmDialog;
import androidsamples.java.ManageExpenses.ui.common.SectionDrag;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.insights.CustomiseInsightsFragment;

/** All saved searches: opens them in the tab Search, and orders, renames and deletes them. */
public class SavedSearchesFragment extends Fragment implements SavedSearchAdapter.Listener {
    /** The result for the {@link SearchFragment} below. */
    private static final String OPEN = "open_saved_search";
    private static final String CONFIRM_DELETE = "delete_saved_search";
    private static final String UNFOLDED = "unfolded";
    private static final String TO_DELETE = "to_delete";

    /** Null without a view, as the next ones. */
    @Nullable private FragmentSavedSearchesBinding mBinding;
    private SavedSearchAdapter mAdapter;
    private SectionDrag mDrag;
    private LiveData<List<SavedSearch>> mStored;
    private LiveData<FilterTexts> mTexts;
    /** As they are shown. During a drag the list already has another order. */
    private List<SavedSearch> mShown = new ArrayList<>();
    /** How many new orders are on their way to the database, which has an older one until then. */
    private int mSaving;
    /** The one that has its line with buttons. */
    @Nullable private UUID mUnfolded;
    /** The one that a question is about. */
    @Nullable private UUID mToDelete;

    /** Call from {@code onViewCreated} of the screen that it was opened from. */
    static void onOpened(@NonNull Fragment screen, @NonNull Consumer<SavedSearch> action) {
        screen.getParentFragmentManager().setFragmentResultListener(OPEN,
            screen.getViewLifecycleOwner(),
            (key, result) -> action.accept(SaveSearchSheet.fromBundle(result)));
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState == null) return;
        mUnfolded = idIn(savedInstanceState, UNFOLDED);
        mToDelete = idIn(savedInstanceState, TO_DELETE);
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(UNFOLDED, mUnfolded == null ? null : mUnfolded.toString());
        outState.putString(TO_DELETE, mToDelete == null ? null : mToDelete.toString());
    }

    @Nullable
    private static UUID idIn(Bundle state, String key) {
        String id = state.getString(key);
        return id == null ? null : UUID.fromString(id);
    }

    @NonNull
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        mBinding = FragmentSavedSearchesBinding.inflate(inflater, container, false);
        return mBinding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        mAdapter = new SavedSearchAdapter(requireContext(), this);
        mBinding.list.setAdapter(mAdapter);
        mDrag = new SectionDrag(mBinding.list, mAdapter, this::onDragEnd);
        mStored = ExpenseRepository.getInstance().getSavedSearches();
        mTexts = FilterTexts.observe(requireContext());
        mStored.observe(getViewLifecycleOwner(), stored -> showStored());
        mTexts.observe(getViewLifecycleOwner(), texts -> {
            if (!mDrag.isDragging()) show(mShown);
            showStored();
        });
        ConfirmDialog.onConfirmed(this, CONFIRM_DELETE, () -> {
            if (mToDelete == null) return;
            ExpenseRepository.getInstance().deleteSavedSearch(mToDelete, isDeleted -> {});
        });
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        mBinding = null;
    }

    /** Whether the list is free for a change: not while a finger is dragging a row. */
    private boolean isReady() {
        return mBinding != null && !mDrag.isDragging();
    }

    /** Shows what the database has, unless it is about to change; then it says so again. */
    private void showStored() {
        List<SavedSearch> stored = mStored.getValue();
        if (stored == null || mTexts.getValue() == null || !isReady() || mSaving > 0) return;
        show(stored);
        mBinding.empty.setVisibility(stored.isEmpty() ? View.VISIBLE : View.GONE);
        mBinding.list.setVisibility(stored.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private void show(List<SavedSearch> searches) {
        FilterTexts texts = mTexts.getValue();
        if (texts == null) return;
        mShown = searches;
        mAdapter.show(SavedSearchText.of(searches, texts), mUnfolded);
    }

    @Override
    public void onOpen(@NonNull SavedSearch search) {
        if (!isReady() || !Ui.isInFront(this)) return;
        getParentFragmentManager().setFragmentResult(OPEN, SaveSearchSheet.toBundle(search));
        NavHostFragment.findNavController(this).navigateUp();
    }

    @Override
    public void onMore(@NonNull SavedSearch search) {
        if (!isReady()) return;
        mUnfolded = search.id.equals(mUnfolded) ? null : search.id;
        show(mShown);
        if (mUnfolded == null) return;
        RecyclerView list = mBinding.list;
        int position = placeOf(search);
        list.post(() -> { // when the row has its new height
            RecyclerView.ViewHolder row = list.findViewHolderForAdapterPosition(position);
            if (row == null) return;
            row.itemView.requestRectangleOnScreen(
                new Rect(0, 0, row.itemView.getWidth(), row.itemView.getHeight()));
        });
    }

    /** Counted from 0; -1 if it is not there. */
    private int placeOf(SavedSearch search) {
        for (int i = 0; i < mShown.size(); i++) if (mShown.get(i).id.equals(search.id)) return i;
        return -1;
    }

    // Order

    @Override
    public void onMove(@NonNull SavedSearch search, int by) {
        int from = placeOf(search);
        int to = from + by;
        if (!isReady() || from == -1 || to < 0 || to >= mShown.size()) return;
        keepInSight(to);
        List<SavedSearch> moved = new ArrayList<>(mShown);
        moved.add(to, moved.remove(from));
        saveOrder(moved);
        // Only once: the row says its place in its description, of which a change is not read.
        mBinding.list.announceForAccessibility(
            getString(R.string.saved_search_moved, search.name, to + 1, moved.size()));
    }

    /** As in {@link CustomiseInsightsFragment}: before a row takes the place of the one beside it. */
    private void keepInSight(int position) {
        RecyclerView list = mBinding.list;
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

    @Override
    public void onHandleTouched(@NonNull RecyclerView.ViewHolder holder) {
        if (isReady()) mDrag.start(holder);
    }

    private void onDragEnd(boolean lifted) {
        if (mBinding == null) return;
        List<SavedSearch> dragged = mAdapter.getSearches();
        if (lifted && !idsOf(dragged).equals(idsOf(mShown))) {
            saveOrder(dragged);
            return;
        }
        // Not at once: the list may be in the middle of a layout that has taken the row away.
        mBinding.list.post(() -> {
            if (!isReady()) return;
            show(mShown);
            showStored(); // which may have changed meanwhile
        });
    }

    private static List<UUID> idsOf(List<SavedSearch> searches) {
        List<UUID> ids = new ArrayList<>();
        for (SavedSearch search : searches) ids.add(search.id);
        return ids;
    }

    /** Shows the new order at once, and not the old one again that the database still has. */
    private void saveOrder(List<SavedSearch> ordered) {
        show(ordered);
        mSaving++;
        ExpenseRepository.getInstance().orderSavedSearches(idsOf(ordered),
            new ExpenseRepository.Callback<>() {
                @Override
                public void onResult(Boolean done) {
                    mSaving--;
                    if (mBinding == null) return;
                    // Else the new order comes from the database in a moment.
                    List<SavedSearch> stored = mStored.getValue();
                    if (stored != null && idsOf(stored).equals(idsOf(mShown))) showStored();
                }

                @Override
                public void onError(@NonNull Exception error) {
                    mSaving--;
                    if (mBinding != null) showStored();
                }
            });
    }

    // Name and deleting

    @Override
    public void onRename(@NonNull SavedSearch search) {
        FilterTexts texts = mTexts.getValue();
        if (!isReady() || texts == null) return;
        SaveSearchSheet.rename(this, search, texts.describe(SearchContent.read(search.content)));
    }

    @Override
    public void onDelete(@NonNull SavedSearch search) {
        if (!isReady()) return;
        mToDelete = search.id;
        ConfirmDialog.askToDelete(this, CONFIRM_DELETE,
            getString(R.string.labels_delete_title, search.name),
            getString(R.string.saved_search_delete_message),
            getString(R.string.saved_search_delete));
    }
}
