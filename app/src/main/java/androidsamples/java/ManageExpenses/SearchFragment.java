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

import java.util.Collections;

import androidsamples.java.ManageExpenses.databinding.FragmentSearchBinding;

/** Finds expenses in all groups. */
public class SearchFragment extends Fragment {
    private SearchViewModel mViewModel;
    private FragmentSearchBinding mBinding;
    private ExpenseAdapter mAdapter;
    private FilterBar mFilterBar;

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
        mFilterBar = new FilterBar(this, mBinding.filters, true, mViewModel::getFilter, filter -> {
            mViewModel.setFilter(filter);
            mBinding.list.scrollToPosition(0);
        });

        mViewModel.filter().observe(getViewLifecycleOwner(), filter -> {
            mFilterBar.show();
            showState();
        });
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

    private void showState() {
        SearchResult result = mViewModel.result.getValue();
        boolean asked = !mViewModel.getFilter().isEmpty();
        // The old result stays until the new one is there, but not that of an empty filter: it has
        // all expenses.
        boolean found = asked && result != null && !result.filter.isEmpty();
        boolean empty = found && result.items.isEmpty();
        mBinding.resultLine.setVisibility(found && !empty ? View.VISIBLE : View.GONE);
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
            mBinding.resultCount.setText(Ui.describeCount(requireContext(),
                R.plurals.expense_count, result.items.size(), result.converted));
            mBinding.resultTotal.setText(Ui.formatAmount(requireContext(), result.totalMinor));
            mAdapter.setSearchedText(result.filter.text());
            Ui.showList(mBinding.list, mAdapter, result.items);
        }
    }
}
