package androidsamples.java.ManageExpenses.ui.search;

import android.app.Dialog;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat;
import androidx.fragment.app.FragmentManager;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;

import java.util.List;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.model.SavedSearch;
import androidsamples.java.ManageExpenses.databinding.ItemSavedSearchBinding;
import androidsamples.java.ManageExpenses.databinding.SheetSavedSearchesBinding;

/**
 * The saved searches, from the top bar of the tab Search. A tap opens one, and "Edit" leads to the
 * {@link SavedSearchesFragment}. Belongs to a {@link SearchFragment}.
 */
public class SavedSearchesSheet extends BottomSheetDialogFragment {
    private static final String TAG = "saved_searches";

    private SheetSavedSearchesBinding mBinding;
    private SearchViewModel mViewModel;
    private LiveData<FilterTexts> mTexts;

    static void show(@NonNull SearchFragment screen) {
        FragmentManager fragments = screen.getChildFragmentManager();
        if (fragments.findFragmentByTag(TAG) == null) {
            new SavedSearchesSheet().showNow(fragments, TAG);
        }
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        BottomSheetDialog dialog = (BottomSheetDialog) super.onCreateDialog(savedInstanceState);
        dialog.getBehavior().setSkipCollapsed(true);
        dialog.getBehavior().setState(BottomSheetBehavior.STATE_EXPANDED);
        return dialog;
    }

    @NonNull
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        mBinding = SheetSavedSearchesBinding.inflate(inflater, container, false);
        return mBinding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        mViewModel = new ViewModelProvider(requireParentFragment()).get(SearchViewModel.class);
        Rows rows = new Rows();
        mBinding.searches.setAdapter(rows);
        mTexts = FilterTexts.observe(requireContext());
        mViewModel.saved().observe(getViewLifecycleOwner(), saved -> show(rows));
        mTexts.observe(getViewLifecycleOwner(), texts -> show(rows));
        mBinding.edit.setOnClickListener(v -> {
            dismiss();
            screen().openSavedSearches();
        });
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        mBinding = null;
    }

    private SearchFragment screen() {
        return (SearchFragment) requireParentFragment();
    }

    private void show(Rows rows) {
        List<SavedSearch> saved = mViewModel.saved().getValue();
        FilterTexts texts = mTexts.getValue();
        if (saved == null || texts == null) return;
        mBinding.edit.setVisibility(saved.isEmpty() ? View.GONE : View.VISIBLE);
        mBinding.none.setVisibility(saved.isEmpty() ? View.VISIBLE : View.GONE);
        rows.submitList(SavedSearchText.of(saved, texts));
    }

    private final class Rows extends ListAdapter<SavedSearchText, Holder> {
        Rows() {
            super(new DiffUtil.ItemCallback<>() {
                @Override
                public boolean areItemsTheSame(@NonNull SavedSearchText old,
                                               @NonNull SavedSearchText now) {
                    return old.search.id.equals(now.search.id);
                }

                @Override
                public boolean areContentsTheSame(@NonNull SavedSearchText old,
                                                  @NonNull SavedSearchText now) {
                    return old.search.equals(now.search) && old.looksLike(now);
                }
            });
        }

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            return new Holder(ItemSavedSearchBinding.inflate(getLayoutInflater(), parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull Holder holder, int position) {
            holder.show(getItem(position));
        }
    }

    private final class Holder extends RecyclerView.ViewHolder {
        private final ItemSavedSearchBinding mRow;

        Holder(ItemSavedSearchBinding row) {
            super(row.getRoot());
            mRow = row;
            ViewCompat.replaceAccessibilityAction(itemView, AccessibilityActionCompat.ACTION_CLICK,
                getString(R.string.saved_search_open), null);
        }

        void show(SavedSearchText text) {
            SavedSearch open = mViewModel.getOpen();
            boolean isOpen = open != null && open.id.equals(text.search.id);
            mRow.icon.showPlain(isOpen ? R.drawable.ic_bookmark_filled : R.drawable.ic_bookmark);
            itemView.setSelected(isOpen); // which a screen reader says
            text.show(mRow.search);
            itemView.setContentDescription(getString(
                R.string.saved_search_row, text.search.name, text.spoken(requireContext())));
            itemView.setOnClickListener(v -> {
                dismiss();
                screen().open(text.search);
            });
        }
    }
}
