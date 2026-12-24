package androidsamples.java.ManageExpenses;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import androidsamples.java.ManageExpenses.databinding.FragmentGroupsBinding;

/** The first screen: a total that the user can choose, and all groups with theirs. */
public class GroupsFragment extends Fragment {
    private static final String CONFIRM_DELETE = "delete_group";
    private static final String CHOOSE_COMPARED = "compare_with";

    private GroupsViewModel mViewModel;
    private FragmentGroupsBinding mBinding;
    private GroupAdapter mAdapter;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        mViewModel = new ViewModelProvider(this).get(GroupsViewModel.class);
    }

    @NonNull
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        mBinding = FragmentGroupsBinding.inflate(inflater, container, false);
        return mBinding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        mAdapter = new GroupAdapter(
            group -> Ui.navigate(this, GroupsFragmentDirections.openGroup(group.id, group.name)),
            group -> GroupMenuSheet.show(this, group),
            header -> OpenSections.setOpen(requireContext(), header.year, !header.isOpen));
        mBinding.list.setAdapter(mAdapter);
        mBinding.add.setOnClickListener(
            v -> Ui.navigate(this, GroupsFragmentDirections.editGroup()));
        setUpMenu();

        HomeTotalChooser chooser = new HomeTotalChooser(this, this::showTotal);
        mBinding.totalHeader.setOnChange(getString(R.string.home_total_change), chooser::show);
        mBinding.totalHeader.setOnOpen(getString(R.string.show_expenses), () -> Ui.navigate(this,
            GroupsFragmentDirections.openFound(
                HomeTotal.get(requireContext()).filter(LocalDate.now()))));
        mViewModel.total.observe(getViewLifecycleOwner(), total -> {
            mBinding.totalHeader.setAmount(total.totalMinor);
            mBinding.totalHeader.setDetail(describe(total));
        });

        mViewModel.groups.observe(getViewLifecycleOwner(), groups -> {
            showGroups();
            showTotal();
        });
        OpenSections.changes().observe(getViewLifecycleOwner(), changed -> showGroups());
    }

    /** Another day may have begun, and with it another month. */
    @Override
    public void onStart() {
        super.onStart();
        showTotal();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        mBinding = null;
    }

    private void showTotal() {
        HomeTotal total = HomeTotal.get(requireContext());
        List<GroupSummary> groups = mViewModel.groups.getValue();
        boolean show = total.kind != HomeTotal.Kind.OFF && groups != null && !groups.isEmpty();
        mBinding.totalHeader.setVisibility(show ? View.VISIBLE : View.GONE);
        if (!show) return;
        mBinding.totalHeader.setLabel(total.title(requireContext()));
        LocalDate today = LocalDate.now();
        mViewModel.setDays(total.from(today), total.until(today));
    }

    /** Also tells why it can differ from the total of the month group below it. */
    private String describe(PeriodTotal total) {
        String count = getResources().getQuantityString(
            R.plurals.expense_count, total.expenseCount, total.expenseCount);
        return total.elsewhereMinor == 0 ? count : getString(R.string.home_total_elsewhere, count,
            Ui.formatAmount(requireContext(), total.elsewhereMinor));
    }

    private void showGroups() {
        List<GroupSummary> groups = mViewModel.groups.getValue();
        if (groups == null) return;
        mBinding.empty.setVisibility(groups.isEmpty() ? View.VISIBLE : View.GONE);
        // The months come first, latest first.
        Integer latest = groups.isEmpty() ? null : OpenSections.yearOf(groups.get(0).group);
        Ui.showList(mBinding.list, mAdapter, GroupAdapter.withHeaders(
            groups, year -> OpenSections.isOpen(requireContext(), year, latest)));
    }

    // The menu of a group

    private void setUpMenu() {
        GroupMenuSheet.onChosen(this, (action, id) -> {
            switch (action) {
                case EDIT:
                    Ui.navigate(this, GroupsFragmentDirections.editGroup().setGroupId(id));
                    break;
                case COMPARE:
                    PickerSheet.groups(CHOOSE_COMPARED).title(getString(R.string.compare_choose_groups))
                        .several(Comparison.MIN_GROUPS, Comparison.MAX_GROUPS).selected(id).show(this);
                    break;
                case DELETE:
                    confirmDelete(id);
                    break;
            }
        });
        PickerSheet.onPicked(this, CHOOSE_COMPARED, picked -> {
            CompareChoice.setGroups(requireContext(), picked.ids);
            Ui.openTab(this, R.id.nav_compare, Bundle.EMPTY);
        });
        ConfirmDialog.onConfirmed(this, CONFIRM_DELETE, () -> {
            GroupSummary summary = mViewModel.groupToDelete();
            if (summary != null) mViewModel.delete(summary.group, Undo.of(this));
        });
    }

    private void confirmDelete(UUID id) {
        GroupSummary summary = mViewModel.find(id);
        if (summary == null) return; // deleted elsewhere in the meantime
        mViewModel.setGroupToDelete(id);
        askToDelete(this, CONFIRM_DELETE, summary.group.name, summary.expenseCount);
    }

    /** @param key see {@link ConfirmDialog#onConfirmed} */
    static void askToDelete(@NonNull Fragment screen, @NonNull String key, @NonNull String name,
                            int expenses) {
        String message = expenses == 0
            ? screen.getString(R.string.delete_empty_group_message, name)
            : screen.getResources().getQuantityString(
                R.plurals.delete_group_message, expenses, name, expenses);
        ConfirmDialog.askToDelete(screen, key, screen.getString(R.string.delete_group_title),
            message, screen.getString(R.string.delete));
    }
}
