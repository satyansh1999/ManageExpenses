package androidsamples.java.ManageExpenses;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.ActionBar;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.MenuProvider;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.fragment.NavHostFragment;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import androidsamples.java.ManageExpenses.databinding.FragmentExpensesBinding;

/** The expenses of one group and their total. */
public class ExpensesFragment extends Fragment implements MenuProvider {
    private static final String CONFIRM_DELETE = "delete_group";

    private ExpensesFragmentArgs mArgs;
    private ExpensesViewModel mViewModel;
    private FragmentExpensesBinding mBinding;
    private ExpenseAdapter mAdapter;
    private ExpenseSelection mSelection;
    private FilterBar mFilterBar;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        mArgs = ExpensesFragmentArgs.fromBundle(requireArguments());
        mViewModel = new ViewModelProvider(this).get(ExpensesViewModel.class);
    }

    @NonNull
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        mBinding = FragmentExpensesBinding.inflate(inflater, container, false);
        return mBinding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        mAdapter = new ExpenseAdapter(false, item -> Ui.navigate(this,
            NavGraphDirections.editExpense(mArgs.getGroupId()).setExpenseId(item.expense.id)));
        mBinding.list.setAdapter(mAdapter);
        mSelection = ExpenseSelection.attach(this, mAdapter);
        mSelection.setOnModeChanged(active ->
            mBinding.add.setVisibility(active ? View.GONE : View.VISIBLE));
        mBinding.withoutCategory.setOnClickListener(v -> mSelection.select(withoutCategory()));
        mBinding.add.setOnClickListener(v -> Ui.navigate(this,
            NavGraphDirections.editExpense(mArgs.getGroupId())));

        mFilterBar = new FilterBar(this, mBinding.filters, false, mViewModel::getFilter, filter -> {
            mViewModel.setFilter(filter);
            showExpenses();
            mBinding.list.scrollToPosition(0);
        });

        mViewModel.expenses.observe(getViewLifecycleOwner(), expenses -> showExpenses());
        mViewModel.group.observe(getViewLifecycleOwner(), group -> {
            // Deleted, here or elsewhere: leave this screen and an open editor on top of it.
            if (group == null) {
                NavHostFragment.findNavController(this).popBackStack(R.id.expenses, true);
                return;
            }
            showTitle();
        });
        showTitle();

        ConfirmDialog.onConfirmed(this, CONFIRM_DELETE,
            () -> mViewModel.deleteGroup(groupName(), Undo.of(this)));
        requireActivity().addMenuProvider(this, getViewLifecycleOwner(), Lifecycle.State.RESUMED);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        mBinding = null;
    }

    private void showTitle() {
        ActionBar bar = ((AppCompatActivity) requireActivity()).getSupportActionBar();
        if (bar != null) bar.setTitle(groupName());
    }

    private void showExpenses() {
        List<ExpenseItem> all = mViewModel.expenses.getValue();
        if (all == null) return;
        SearchResult shown = shown(all);
        int count = shown.items.size();
        mFilterBar.show();
        mBinding.filters.getRoot().setVisibility(all.isEmpty() ? View.GONE : View.VISIBLE);
        mBinding.totalHeader.setLabel(getString(
            isFiltered() ? R.string.total_of_filtered : R.string.total));
        mBinding.totalHeader.setAmount(shown.totalMinor);
        mBinding.totalHeader.setDetail(all.isEmpty() ? null : describeCount(shown, all.size()));
        int withoutCategory = withoutCategory().size();
        mBinding.withoutCategory.setText(getResources().getQuantityString(
            R.plurals.without_category, withoutCategory, withoutCategory));
        mBinding.withoutCategory.setVisibility(withoutCategory > 0 ? View.VISIBLE : View.GONE);
        if (all.isEmpty()) {
            mBinding.empty.show(R.drawable.ic_expense, R.string.no_expenses, R.string.no_expenses_hint);
        } else {
            mBinding.empty.show(
                R.drawable.ic_search, R.string.search_nothing, R.string.filter_nothing_hint);
        }
        mBinding.empty.setVisibility(count == 0 ? View.VISIBLE : View.GONE);
        Ui.showList(mBinding.list, mAdapter, inChosenOrder(shown.items));
    }

    private boolean isFiltered() {
        return !mViewModel.getFilter().isEmpty();
    }

    /** What the filter lets through, newest first. */
    private SearchResult shown(List<ExpenseItem> all) {
        return SearchResult.of(mViewModel.getFilter(), all, AppCurrency.get(requireContext()));
    }

    private String describeCount(SearchResult shown, int all) {
        int count = shown.items.size();
        if (!isFiltered()) {
            return Ui.describeCount(
                requireContext(), R.plurals.expense_count, count, shown.converted);
        }
        // "1 of 23 expenses": the plural is about all of them.
        return getResources().getQuantityString(R.plurals.filter_count_of, all, count, all);
    }

    /** Only of those that are shown: what is selected must be seen. */
    private List<UUID> withoutCategory() {
        List<UUID> ids = new ArrayList<>();
        List<ExpenseItem> expenses = mViewModel.expenses.getValue();
        if (expenses == null) return ids;
        for (ExpenseItem item : shown(expenses).items) {
            if (item.expense.categoryId == null) ids.add(item.expense.id);
        }
        return ids;
    }

    /** It may have been changed since this screen was opened. */
    private String groupName() {
        ExpenseGroup group = mViewModel.group.getValue();
        return group == null ? mArgs.getGroupName() : group.name;
    }

    private List<ExpenseItem> inChosenOrder(List<ExpenseItem> newestFirst) {
        if (mViewModel.isNewestFirst()) return newestFirst;
        List<ExpenseItem> oldestFirst = new ArrayList<>(newestFirst);
        Collections.reverse(oldestFirst);
        return oldestFirst;
    }

    @Override
    public void onCreateMenu(@NonNull Menu menu, @NonNull MenuInflater inflater) {
        inflater.inflate(R.menu.expenses, menu);
    }

    @Override
    public void onPrepareMenu(@NonNull Menu menu) {
        menu.findItem(R.id.sort).setTitle(mViewModel.isNewestFirst()
            ? R.string.show_oldest_first : R.string.show_newest_first);
    }

    @Override
    public boolean onMenuItemSelected(@NonNull MenuItem item) {
        List<ExpenseItem> expenses = mViewModel.expenses.getValue();
        if (item.getItemId() == R.id.sort) {
            mViewModel.reverseOrder();
            requireActivity().invalidateMenu();
            if (expenses != null) {
                mAdapter.submitList(inChosenOrder(shown(expenses).items), () -> {
                    if (mBinding != null) mBinding.list.scrollToPosition(0);
                });
            }
            Toast.makeText(requireContext(), mViewModel.isNewestFirst()
                ? R.string.newest_first : R.string.oldest_first, Toast.LENGTH_SHORT).show();
            return true;
        } else if (item.getItemId() == R.id.edit_group) {
            Ui.navigate(this, NavGroupsDirections.editGroup().setGroupId(mArgs.getGroupId()));
            return true;
        } else if (item.getItemId() == R.id.delete_group) {
            if (expenses != null) {
                GroupsFragment.askToDelete(this, CONFIRM_DELETE, groupName(), expenses.size());
            }
            return true;
        }
        return false;
    }
}
