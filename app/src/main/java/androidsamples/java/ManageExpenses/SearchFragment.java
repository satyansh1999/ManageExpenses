package androidsamples.java.ManageExpenses;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.MenuProvider;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.LifecycleOwner;
import androidx.lifecycle.ViewModelProvider;

import java.time.LocalDate;
import java.util.List;
import java.util.function.Consumer;

import androidsamples.java.ManageExpenses.databinding.FragmentSearchBinding;

/**
 * Finds expenses in all groups. Shows the latest ones as long as nothing is searched. Its subclass
 * {@link FoundExpensesFragment} shows what another tab has found.
 */
public class SearchFragment extends Fragment implements MenuProvider, SharesSheet.Source {
    /** How many expenses to show as long as nothing is searched. */
    private static final int LATEST = 20;

    private SearchViewModel mViewModel;
    private FragmentSearchBinding mBinding;
    private ExpenseAdapter mAdapter;
    private FilterBar mFilterBar;
    private SharesBar mSharesBar;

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
        mAdapter.observeTags(getViewLifecycleOwner());
        mBinding.list.setAdapter(mAdapter);
        ExpenseSelection.attach(this, mAdapter);

        if (isSearch()) setUpText();
        else mBinding.textLayout.setVisibility(View.GONE);
        mFilterBar = new FilterBar(
            this, mBinding.filters, true, mViewModel::getFilter, this::setFilter);
        if (isSearch()) mFilterBar.tellPeriodsApart();
        mSharesBar = new SharesBar(
            this, mBinding.results.shares, mViewModel::getFilter, this::setFilter);

        SortOrder.onChosen(this, order -> {
            mViewModel.setOrder(order);
            SearchResult result = mViewModel.result.getValue();
            if (result == null || showsOnlyLatest(result)) return;
            mAdapter.submitList(order.sort(result.items), () -> {
                if (mBinding != null) mBinding.list.scrollToPosition(0);
            });
        });
        requireActivity().addMenuProvider(this, getViewLifecycleOwner(), Lifecycle.State.RESUMED);

        mViewModel.filter().observe(getViewLifecycleOwner(), filter -> mFilterBar.show());
        mViewModel.result.observe(getViewLifecycleOwner(), result -> showState());
    }

    /** False if the screen is only about its filter: then there is no text, and no filter finds all. */
    boolean isSearch() {
        return true;
    }

    private void setFilter(SearchFilter filter) {
        mViewModel.setFilter(filter);
        mBinding.list.scrollToPosition(0);
    }

    @Override
    public void observeShown(@NonNull LifecycleOwner owner,
                             @NonNull Consumer<List<ExpenseItem>> onShown) {
        mViewModel.result.observe(owner, result -> onShown.accept(result.items));
    }

    private void setUpText() {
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
    }

    /** Puts the cursor into the search field and opens the keyboard. */
    void startTyping() {
        mBinding.text.requestFocus();
        mBinding.text.setSelection(mBinding.text.length());
        keyboard().show(WindowInsetsCompat.Type.ime());
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        mBinding = null;
    }

    private void hideKeyboard() {
        keyboard().hide(WindowInsetsCompat.Type.ime());
        mBinding.text.clearFocus();
    }

    private WindowInsetsControllerCompat keyboard() {
        return new WindowInsetsControllerCompat(requireActivity().getWindow(), mBinding.text);
    }

    /** The old result stays until the new one is there. */
    private void showState() {
        SearchResult result = mViewModel.result.getValue();
        if (result == null) return;
        boolean onlyLatest = showsOnlyLatest(result);
        List<ExpenseItem> items = onlyLatest
            ? result.latest(LocalDate.now(), LATEST) : mViewModel.getOrder().sort(result.items);
        boolean empty = items.isEmpty();
        mBinding.latest.setVisibility(onlyLatest && !empty ? View.VISIBLE : View.GONE);
        mBinding.results.resultLine.setVisibility(onlyLatest || empty ? View.GONE : View.VISIBLE);
        mBinding.list.setVisibility(empty ? View.GONE : View.VISIBLE);
        mBinding.empty.setVisibility(empty ? View.VISIBLE : View.GONE);
        if (onlyLatest) {
            mSharesBar.hide();
            mBinding.empty.show(
                R.drawable.ic_search, R.string.search_empty, R.string.search_empty_hint);
        } else {
            mBinding.empty.show(R.drawable.ic_search, R.string.search_nothing,
                result.missingRate != null
                    ? getString(R.string.filter_no_rate_hint, result.missingRate)
                    : getString(isSearch() ? R.string.search_nothing_hint
                        : R.string.filter_nothing_hint));
            mBinding.results.resultCount.setText(Ui.describeCount(requireContext(),
                R.plurals.expense_count, items.size(), result.converted));
            mBinding.results.resultTotal.setText(Ui.formatAmount(requireContext(), result.totalMinor));
            mSharesBar.show(items);
        }
        mAdapter.setSearchedText(result.filter.text());
        Ui.showList(mBinding.list, mAdapter, items);
        requireActivity().invalidateMenu();
    }

    private boolean showsOnlyLatest(SearchResult result) {
        return isSearch() && result.filter.isEmpty();
    }

    @Override
    public void onCreateMenu(@NonNull Menu menu, @NonNull MenuInflater inflater) {
        inflater.inflate(R.menu.search, menu);
    }

    /** The latest expenses have an order of their own, and nothing found has none. */
    @Override
    public void onPrepareMenu(@NonNull Menu menu) {
        SearchResult result = mViewModel.result.getValue();
        menu.findItem(R.id.sort).setVisible(
            result != null && !showsOnlyLatest(result) && !result.items.isEmpty());
    }

    @Override
    public boolean onMenuItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() != R.id.sort) return false;
        SortOrder.ask(this, mViewModel.getOrder());
        return true;
    }
}
