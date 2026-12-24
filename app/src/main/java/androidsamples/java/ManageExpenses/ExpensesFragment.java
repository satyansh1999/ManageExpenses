package androidsamples.java.ManageExpenses;

import android.content.Context;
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
import androidx.core.view.AccessibilityDelegateCompat;
import androidx.core.view.MenuProvider;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.NavDirections;
import androidx.navigation.fragment.NavHostFragment;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import androidsamples.java.ManageExpenses.databinding.FragmentExpensesBinding;
import androidsamples.java.ManageExpenses.databinding.ViewGroupHeaderBinding;

/** The expenses of one group and their total. */
public class ExpensesFragment extends Fragment implements MenuProvider {
    private static final String CONFIRM_DELETE = "delete_group";
    /** How many categories the line below the bar names. */
    private static final int NAMED_SHARES = 3;

    private ExpensesFragmentArgs mArgs;
    private ExpensesViewModel mViewModel;
    private FragmentExpensesBinding mBinding;
    private ViewGroupHeaderBinding mHeader;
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
        mHeader = mBinding.header;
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
        mHeader.withoutCategory.setOnClickListener(v -> mSelection.select(withoutCategory()));
        mBinding.add.setOnClickListener(v -> Ui.navigate(this,
            NavGraphDirections.editExpense(mArgs.getGroupId())));

        mFilterBar = new FilterBar(
            this, mBinding.filters, false, mViewModel::getFilter, this::setFilter);
        setUpShares();
        SortOrder.onChosen(this, order -> {
            mViewModel.setOrder(order);
            showExpensesFromTheTop();
        });
        // The amount and the number change with the filter, far from where the user has tapped.
        ViewCompat.setAccessibilityLiveRegion(
            detailLine(), ViewCompat.ACCESSIBILITY_LIVE_REGION_POLITE);

        mViewModel.expenses.observe(getViewLifecycleOwner(), expenses -> showExpenses());
        mViewModel.group.observe(getViewLifecycleOwner(), group -> {
            // Deleted, here or elsewhere: leave this screen and an open editor on top of it.
            if (group == null) {
                NavHostFragment.findNavController(this).popBackStack(R.id.expenses, true);
                return;
            }
            showTitle();
            showMonthSteps();
        });
        mViewModel.groups.observe(getViewLifecycleOwner(), groups -> showMonthSteps());
        showTitle();
        setUpGroupMenu();

        ConfirmDialog.onConfirmed(this, CONFIRM_DELETE,
            () -> mViewModel.deleteGroup(groupName(), Undo.of(this)));
        requireActivity().addMenuProvider(this, getViewLifecycleOwner(), Lifecycle.State.RESUMED);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        mBinding = null;
        mHeader = null;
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
        showShares(shown);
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

    // Where the money went

    private void setUpShares() {
        View shares = mHeader.shares.getRoot();
        shares.setOnClickListener(v -> SharesSheet.show(this));
        ViewCompat.setAccessibilityDelegate(shares, new AccessibilityDelegateCompat() {
            @Override
            public void onInitializeAccessibilityNodeInfo(@NonNull View host,
                                                          @NonNull AccessibilityNodeInfoCompat info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName(Button.class.getName());
            }
        });
        ViewCompat.replaceAccessibilityAction(shares, AccessibilityActionCompat.ACTION_CLICK,
            getString(R.string.shares_open), null);
        SharesSheet.onChosen(this,
            id -> setFilter(mViewModel.getFilter().withCategories(Collections.singleton(id))),
            id -> setFilter(mViewModel.getFilter().withTypes(Collections.singleton(id))));
    }

    private void showShares(SearchResult shown) {
        GroupShares shares = GroupShares.of(shown.items);
        boolean show = shares.hasSeveralCategories();
        mHeader.shares.getRoot().setVisibility(show ? View.VISIBLE : View.GONE);
        if (!show) return;
        Context context = requireContext();
        long[] amounts = new long[shares.categories.size()];
        int[] colours = new int[amounts.length];
        for (int i = 0; i < amounts.length; i++) {
            Comparison.Part category = shares.categories.get(i);
            amounts[i] = category.total;
            colours[i] = CompareAdapter.colourOf(mHeader.getRoot(), category);
        }
        mHeader.shares.sharesBar.showPieces(amounts, colours);
        List<String> largest = new ArrayList<>();
        for (Comparison.Part category : shares.largest(NAMED_SHARES)) {
            largest.add(getString(R.string.share_short,
                CompareAdapter.nameOf(context, category), category.percents[0]));
        }
        mHeader.shares.sharesText.setText(TextUtils.join(" · ", largest));
        mHeader.shares.getRoot().setContentDescription(getString(
            R.string.shares_spoken, inOneSentence(largest.toArray(new String[0]))));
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
        if (item.getItemId() == R.id.sort) {
            SortOrder.ask(this, mViewModel.getOrder());
            return true;
        } else if (item.getItemId() == R.id.more) {
            GroupMenuSheet.show(this, mArgs.getGroupId(), groupName());
            return true;
        }
        return false;
    }
}
