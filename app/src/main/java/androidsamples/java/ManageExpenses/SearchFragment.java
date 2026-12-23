package androidsamples.java.ManageExpenses;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.chip.Chip;

import java.util.Collections;
import java.util.List;

import androidsamples.java.ManageExpenses.databinding.FragmentSearchBinding;

/** Finds expenses in all groups. */
public class SearchFragment extends Fragment {
    private SearchViewModel mViewModel;
    private FragmentSearchBinding mBinding;
    private ExpenseAdapter mAdapter;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        mViewModel = new ViewModelProvider(this).get(SearchViewModel.class);
    }

    @NonNull
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        mBinding = FragmentSearchBinding.inflate(inflater, container, false);
        return mBinding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        mAdapter = new ExpenseAdapter(true, item -> Ui.navigate(this, NavGraphDirections
            .editExpense(item.expense.groupId).setExpenseId(item.expense.id)));
        mBinding.list.setAdapter(mAdapter);
        ExpenseSelection.attach(this, mAdapter);

        mBinding.text.setText(mViewModel.getFilter().text());
        mBinding.text.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable s) {
                mViewModel.setFilter(mViewModel.getFilter().withText(s.toString()));
            }
        });
        mBinding.text.setOnEditorActionListener((v, action, event) -> {
            hideKeyboard();
            return true;
        });
        mBinding.filter.setOnClickListener(v -> FilterSheet.show(this, mViewModel.getFilter()));
        FilterSheet.onChosen(this, filter -> {
            mViewModel.setFilter(filter.withText(mViewModel.getFilter().text()));
            showFromTheTop();
        });

        mViewModel.filter().observe(getViewLifecycleOwner(), filter -> {
            showFilters();
            showState();
        });
        mViewModel.groups.observe(getViewLifecycleOwner(), groups -> showFilters());
        mViewModel.categories.observe(getViewLifecycleOwner(), categories -> showFilters());
        mViewModel.types.observe(getViewLifecycleOwner(), types -> showFilters());
        mViewModel.result.observe(getViewLifecycleOwner(), result -> showState());
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        mBinding = null;
    }

    private void hideKeyboard() {
        new WindowInsetsControllerCompat(requireActivity().getWindow(), mBinding.text)
            .hide(WindowInsetsCompat.Type.ime());
        mBinding.text.clearFocus();
    }

    /** The filters that are set, each with a cross. The text has its own cross in its field. */
    private void showFilters() {
        List<ExpenseGroup> groups = mViewModel.groups.getValue();
        List<Category> categories = mViewModel.categories.getValue();
        List<SpendType> types = mViewModel.types.getValue();
        // Without the names the chips would say for a moment that everything has been deleted.
        if (groups == null || categories == null || types == null) return;
        SearchFilter filter = mViewModel.getFilter();
        mBinding.filters.removeAllViews();
        List<ActiveFilters.Active> all =
            ActiveFilters.of(requireContext(), filter, groups, categories, types);
        for (ActiveFilters.Active active : all) addChip(active.text, active.without);
        if (all.size() > 1) {
            addChip(getString(R.string.filter_remove_all), SearchFilter.ALL.withText(filter.text()))
                .setContentDescription(getString(R.string.filter_remove_all));
        }
    }

    private Chip addChip(String text, SearchFilter without) {
        Chip chip = (Chip) getLayoutInflater().inflate(
            R.layout.item_filter_chip, mBinding.filters, false);
        chip.setText(text);
        chip.setContentDescription(getString(R.string.filter_remove, text));
        View.OnClickListener remove = v -> {
            mViewModel.setFilter(without.withText(mViewModel.getFilter().text()));
            showFromTheTop();
        };
        chip.setOnClickListener(remove);
        chip.setOnCloseIconClickListener(remove);
        mBinding.filters.addView(chip);
        return chip;
    }

    private void showState() {
        SearchResult result = mViewModel.result.getValue();
        boolean asked = !mViewModel.getFilter().isEmpty();
        // The old result stays until the new one is there, but not that of an empty filter: it has
        // all expenses.
        boolean found = asked && result != null && !result.filter.isEmpty();
        boolean empty = found && result.items.isEmpty();
        mBinding.totalHeader.setVisibility(found && !empty ? View.VISIBLE : View.GONE);
        mBinding.list.setVisibility(found ? View.VISIBLE : View.GONE);
        mBinding.empty.setVisibility(!asked || empty ? View.VISIBLE : View.GONE);
        if (!asked) {
            // Also ends a selection: its rows can no longer be seen.
            mAdapter.submitList(Collections.emptyList());
            mBinding.empty.show(
                R.drawable.ic_search, R.string.search_empty, R.string.search_empty_hint);
        } else if (found) {
            mBinding.empty.show(
                R.drawable.ic_search, R.string.search_nothing, R.string.search_nothing_hint);
            int count = result.items.size();
            mBinding.totalHeader.setAmount(result.totalMinor);
            mBinding.totalHeader.setDetail(
                getResources().getQuantityString(R.plurals.search_count, count, count));
            mAdapter.setSearchedText(result.filter.text());
            Ui.showList(mBinding.list, mAdapter, result.items);
        }
    }

    /** After a change of the filters: what the user has scrolled to may no longer be there. */
    private void showFromTheTop() {
        mBinding.header.setExpanded(true, false);
        mBinding.list.scrollToPosition(0);
    }
}
