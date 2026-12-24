package androidsamples.java.ManageExpenses.ui.expenses;

import android.animation.Animator;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.appcompat.app.ActionBar;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.MenuProvider;
import androidx.core.view.ViewCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.LifecycleOwner;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.NavController;
import androidx.navigation.NavDestination;
import androidx.navigation.NavDirections;
import androidx.navigation.fragment.NavHostFragment;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import androidsamples.java.ManageExpenses.NavGraphDirections;
import androidsamples.java.ManageExpenses.NavGroupsDirections;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.model.ExpenseGroup;
import androidsamples.java.ManageExpenses.data.model.ExpenseItem;
import androidsamples.java.ManageExpenses.databinding.FragmentExpensesBinding;
import androidsamples.java.ManageExpenses.databinding.ViewGroupHeaderBinding;
import androidsamples.java.ManageExpenses.logic.money.AppCurrency;
import androidsamples.java.ManageExpenses.logic.search.SearchFilter;
import androidsamples.java.ManageExpenses.logic.search.SearchResult;
import androidsamples.java.ManageExpenses.logic.search.SortOrder;
import androidsamples.java.ManageExpenses.logic.time.Months;
import androidsamples.java.ManageExpenses.ui.common.AddTick;
import androidsamples.java.ManageExpenses.ui.common.ConfirmDialog;
import androidsamples.java.ManageExpenses.ui.common.JustSaved;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.common.Undo;
import androidsamples.java.ManageExpenses.ui.groups.GroupMenuSheet;
import androidsamples.java.ManageExpenses.ui.groups.GroupsFragment;
import androidsamples.java.ManageExpenses.ui.motion.CardToScreen;
import androidsamples.java.ManageExpenses.ui.motion.RowAnimator;
import androidsamples.java.ManageExpenses.ui.search.FilterBar;

/** The expenses of one group and their total. */
public class ExpensesFragment extends Fragment implements MenuProvider, SharesSheet.Source {
    private static final String CONFIRM_DELETE = "delete_group";

    private ExpensesFragmentArgs mArgs;
    private ExpensesViewModel mViewModel;
    private FragmentExpensesBinding mBinding;
    private ViewGroupHeaderBinding mHeader;
    private ExpenseAdapter mAdapter;
    private ExpenseSelection mSelection;
    private FilterBar mFilterBar;
    private SharesBar mSharesBar;
    private boolean mGroupGone;
    /** The rows for several expenses have been closed, or anything else has come or gone. */
    private final NavController.OnDestinationChangedListener mOnDestinationChanged =
        (controller, destination, args) -> requireView().post(this::leaveIfGone);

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
        mHeader = mBinding.header;
        return mBinding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        mAdapter = new ExpenseAdapter(false, item -> Ui.navigate(this,
            NavGraphDirections.editExpense(mArgs.getGroupId()).setExpenseId(item.expense.id)));
        mAdapter.observeTags(getViewLifecycleOwner());
        mBinding.list.setAdapter(mAdapter);
        RowAnimator.moveRowsOf(mBinding.list);
        mSelection = ExpenseSelection.attach(this, mAdapter);
        RowSwipe.attach(this, mBinding.list, mAdapter);
        mSelection.setOnModeChanged(active ->
            mBinding.add.setVisibility(active ? View.GONE : View.VISIBLE));
        mHeader.withoutCategory.setOnClickListener(v -> mSelection.select(withoutCategory()));
        mBinding.add.setOnClickListener(v -> Ui.navigate(this,
            NavGraphDirections.editExpense(mArgs.getGroupId())));
        NewRows newRows = new NewRows(mBinding.list, mAdapter);
        AddTick tick = new AddTick(mBinding.add);
        JustSaved.onSaved(this, expenses -> {
            newRows.show(expenses);
            tick.show(expenses.size());
        });

        mFilterBar = new FilterBar(
            this, mBinding.filters, false, mViewModel::getFilter, this::setFilter);
        mSharesBar = new SharesBar(
            this, mHeader.shares, mViewModel::getFilter, this::setFilter);
        SortOrder.onChosen(this, order -> {
            mViewModel.setOrder(order);
            showExpensesFromTheTop();
        });
        // The amount and the number change with the filter, far from where the user has tapped.
        ViewCompat.setAccessibilityLiveRegion(
            detailLine(), ViewCompat.ACCESSIBILITY_LIVE_REGION_POLITE);

        mViewModel.expenses.observe(getViewLifecycleOwner(), expenses -> showExpenses());
        mViewModel.group.observe(getViewLifecycleOwner(), group -> {
            mGroupGone = group == null;
            if (mGroupGone) {
                leaveIfGone();
                return;
            }
            showTitle();
            showMonthSteps();
        });
        mViewModel.groups.observe(getViewLifecycleOwner(), groups -> showMonthSteps());
        NavHostFragment.findNavController(this)
            .addOnDestinationChangedListener(mOnDestinationChanged);
        showTitle();
        setUpGroupMenu();

        ConfirmDialog.onConfirmed(this, CONFIRM_DELETE,
            () -> mViewModel.deleteGroup(groupName(), Undo.of(this)));
        requireActivity().addMenuProvider(this, getViewLifecycleOwner(), Lifecycle.State.RESUMED);
    }

    /** Opened from the card of the group, and back into it. */
    @Nullable
    @Override
    public Animator onCreateAnimator(int transit, boolean enter, int nextAnim) {
        return CardToScreen.create(
            requireView(), nextAnim, mGroupGone ? null : mArgs.getGroupId().toString());
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        NavHostFragment.findNavController(this)
            .removeOnDestinationChangedListener(mOnDestinationChanged);
        mBinding = null;
        mHeader = null;
    }

    /**
     * If the group was deleted, here or elsewhere: leaves this screen and an open editor on top of it.
     * Not the rows of several expenses, though: they can still go to another group, and this waits.
     */
    private void leaveIfGone() {
        if (mBinding == null || !mGroupGone) return;
        NavController navigation = NavHostFragment.findNavController(this);
        NavDestination inFront = navigation.getCurrentDestination();
        if (inFront != null && inFront.getId() == R.id.expense_rows) return;
        navigation.popBackStack(R.id.expenses, true);
    }

    @Override
    public void observeShown(@NonNull LifecycleOwner owner,
                             @NonNull Consumer<List<ExpenseItem>> onShown) {
        mViewModel.expenses.observe(owner, expenses -> {
            SearchResult shown = shown();
            if (shown != null) onShown.accept(shown.items);
        });
    }

    private void showTitle() {
        ActionBar bar = ((AppCompatActivity) requireActivity()).getSupportActionBar();
        if (bar != null) bar.setTitle(groupName());
    }

    private void setFilter(SearchFilter filter) {
        mViewModel.setFilter(filter);
        showExpenses();
        mBinding.list.scrollToPosition(0);
    }

    private void showExpenses() {
        List<ExpenseItem> all = mViewModel.expenses.getValue();
        SearchResult shown = shown();
        if (all == null || shown == null) return;
        int count = shown.items.size();
        mFilterBar.show();
        mBinding.filters.getRoot().setVisibility(all.isEmpty() ? View.GONE : View.VISIBLE);
        showTotal(shown, all.size());
        mSharesBar.show(shown.items);
        int withoutCategory = withoutCategory().size();
        mHeader.withoutCategory.setText(getResources().getQuantityString(
            R.plurals.without_category, withoutCategory, withoutCategory));
        mHeader.withoutCategory.setVisibility(withoutCategory > 0 ? View.VISIBLE : View.GONE);
        if (all.isEmpty()) {
            mBinding.empty.show(R.drawable.ic_expense, R.string.no_expenses, R.string.no_expenses_hint);
        } else {
            mBinding.empty.show(
                R.drawable.ic_search, R.string.search_nothing, R.string.filter_nothing_hint);
        }
        mBinding.empty.setVisibility(count == 0 ? View.VISIBLE : View.GONE);
        Ui.showList(mBinding.list, mAdapter, mViewModel.getOrder().sort(shown.items));
    }

    private void showExpensesFromTheTop() {
        SearchResult shown = shown();
        if (shown == null) return;
        mAdapter.submitList(mViewModel.getOrder().sort(shown.items), () -> {
            if (mBinding != null) mBinding.list.scrollToPosition(0);
        });
    }

    private void showTotal(SearchResult shown, int all) {
        String label = getString(isFiltered() ? R.string.total_of_filtered : R.string.total);
        String count = all == 0 ? null : describeCount(shown, all);
        mHeader.totalHeader.setLabel(label);
        mHeader.totalHeader.setAmount(shown.totalMinor);
        mHeader.totalHeader.setDetail(count);
        // The line announces the amount with the number, so the header must not read it again.
        String amount = Ui.formatAmount(requireContext(), shown.totalMinor);
        detailLine().setContentDescription(count == null ? null : inOneSentence(amount, count));
        mHeader.totalHeader.setContentDescription(
            count == null ? null : inOneSentence(label, amount, count));
    }

    private TextView detailLine() {
        return mHeader.totalHeader.findViewById(R.id.total_detail);
    }

    private String inOneSentence(String... parts) {
        return TextUtils.join(getString(R.string.list_separator), parts);
    }

    private boolean isFiltered() {
        return !mViewModel.getFilter().isEmpty();
    }

    /** What the filter lets through, newest first; null while the expenses are being loaded. */
    @Nullable
    private SearchResult shown() {
        return mViewModel.shown(AppCurrency.get(requireContext()));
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
        SearchResult shown = shown();
        if (shown == null) return ids;
        for (ExpenseItem item : shown.items) {
            if (item.expense.categoryId == null) ids.add(item.expense.id);
        }
        return ids;
    }

    /** It may have been changed since this screen was opened. */
    private String groupName() {
        ExpenseGroup group = mViewModel.group.getValue();
        return group == null ? mArgs.getGroupName() : group.name;
    }

    // Other months

    private void showMonthSteps() {
        ExpenseGroup group = mViewModel.group.getValue();
        List<ExpenseGroup> groups = mViewModel.groups.getValue();
        if (group == null || groups == null) return;
        mHeader.monthSteps.getRoot().setVisibility(group.isMonth() ? View.VISIBLE : View.GONE);
        ExpenseGroup before = Months.neighbour(groups, group.id, -1);
        ExpenseGroup after = Months.neighbour(groups, group.id, 1);
        showStep(mHeader.monthSteps.previousMonth, before, R.string.insights_previous_month,
            R.string.previous_month, before == null ? null
                : ExpensesFragmentDirections.openPreviousMonth(before.id, before.name));
        showStep(mHeader.monthSteps.nextMonth, after, R.string.insights_next_month,
            R.string.next_month, after == null ? null
                : ExpensesFragmentDirections.openNextMonth(after.id, after.name));
    }

    /**
     * @param none what the button is called if there is no such month
     * @param some the same with its name
     */
    private void showStep(Button button, @Nullable ExpenseGroup month, @StringRes int none,
                          @StringRes int some, @Nullable NavDirections open) {
        button.setEnabled(open != null);
        button.setContentDescription(
            month == null ? getString(none) : getString(some, month.name));
        button.setOnClickListener(open == null ? null : v -> Ui.navigate(this, open));
    }

    // The toolbar

    private void setUpGroupMenu() {
        GroupMenuSheet.onChosen(this, (action, id) -> {
            switch (action) {
                case EDIT:
                    Ui.navigate(this, NavGroupsDirections.editGroup().setGroupId(id));
                    break;
                case COMPARE:
                    GroupMenuSheet.askToCompare(this, id);
                    break;
                case DELETE:
                    List<ExpenseItem> expenses = mViewModel.expenses.getValue();
                    if (expenses == null) return;
                    GroupsFragment.askToDelete(this, CONFIRM_DELETE, groupName(), expenses.size());
                    break;
            }
        });
        GroupMenuSheet.openComparison(this);
    }

    @Override
    public void onCreateMenu(@NonNull Menu menu, @NonNull MenuInflater inflater) {
        inflater.inflate(R.menu.expenses, menu);
    }

    @Override
    public boolean onMenuItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == R.id.add_several) {
            Ui.navigate(this, NavGraphDirections.openRows(mArgs.getGroupId()));
            return true;
        } else if (item.getItemId() == R.id.sort) {
            SortOrder.ask(this, mViewModel.getOrder());
            return true;
        } else if (item.getItemId() == R.id.more) {
            GroupMenuSheet.show(this, mArgs.getGroupId(), groupName());
            return true;
        }
        return false;
    }
}
