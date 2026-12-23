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
import androidx.core.view.MenuProvider;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.fragment.NavHostFragment;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import androidsamples.java.ManageExpenses.databinding.FragmentExpensesBinding;

/** The expenses of one group and their total. */
public class ExpensesFragment extends Fragment implements MenuProvider {
    private static final String CONFIRM_DELETE = "delete_group";

    private ExpensesFragmentArgs mArgs;
    private ExpensesViewModel mViewModel;
    private FragmentExpensesBinding mBinding;
    private ExpenseAdapter mAdapter;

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
        ExpenseSelection.attach(this, mAdapter).setOnModeChanged(active ->
            mBinding.add.setVisibility(active ? View.GONE : View.VISIBLE));
        mBinding.add.setOnClickListener(v -> Ui.navigate(this,
            NavGraphDirections.editExpense(mArgs.getGroupId())));

        mViewModel.expenses.observe(getViewLifecycleOwner(), this::showExpenses);
        mViewModel.group.observe(getViewLifecycleOwner(), group -> {
            // Deleted, here or elsewhere: leave this screen and an open editor on top of it.
            if (group == null) {
                NavHostFragment.findNavController(this).popBackStack(R.id.expenses, true);
            }
        });

        ConfirmDialog.onConfirmed(this, CONFIRM_DELETE,
            () -> mViewModel.deleteGroup(mArgs.getGroupName(), Undo.of(this)));
        requireActivity().addMenuProvider(this, getViewLifecycleOwner(), Lifecycle.State.RESUMED);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        mBinding = null;
    }

    private void showExpenses(List<ExpenseItem> newestFirst) {
        long total = 0;
        for (ExpenseItem item : newestFirst) total += item.expense.amountMinor;
        mBinding.totalHeader.setAmount(total);
        mBinding.empty.setVisibility(newestFirst.isEmpty() ? View.VISIBLE : View.GONE);
        Ui.showList(mBinding.list, mAdapter, inChosenOrder(newestFirst));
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
                mAdapter.submitList(inChosenOrder(expenses), () -> {
                    if (mBinding != null) mBinding.list.scrollToPosition(0);
                });
            }
            Toast.makeText(requireContext(), mViewModel.isNewestFirst()
                ? R.string.newest_first : R.string.oldest_first, Toast.LENGTH_SHORT).show();
            return true;
        } else if (item.getItemId() == R.id.delete_group) {
            if (expenses != null) confirmDelete(expenses.size());
            return true;
        }
        return false;
    }

    private void confirmDelete(int count) {
        String name = mArgs.getGroupName();
        String message = count == 0
            ? getString(R.string.delete_empty_group_message, name)
            : getResources().getQuantityString(R.plurals.delete_group_message, count, name, count);
        ConfirmDialog.askToDelete(this, CONFIRM_DELETE, getString(R.string.delete_group_title),
            message, getString(R.string.delete));
    }
}
