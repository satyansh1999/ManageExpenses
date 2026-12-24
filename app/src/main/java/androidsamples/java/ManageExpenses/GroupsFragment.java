package androidsamples.java.ManageExpenses;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import java.util.List;

import androidsamples.java.ManageExpenses.databinding.FragmentGroupsBinding;

/** The first screen: all groups with their totals. */
public class GroupsFragment extends Fragment {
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
            group -> Ui.navigate(this, GroupsFragmentDirections.editGroup().setGroupId(group.id)));
        mBinding.list.setAdapter(mAdapter);
        mBinding.add.setOnClickListener(
            v -> Ui.navigate(this, GroupsFragmentDirections.editGroup()));

        mViewModel.groups.observe(getViewLifecycleOwner(), this::showGroups);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        mBinding = null;
    }

    private void showGroups(List<GroupSummary> groups) {
        long total = 0;
        int expenses = 0;
        for (GroupSummary group : groups) {
            total += group.totalMinor;
            expenses += group.expenseCount;
        }
        mBinding.totalHeader.setAmount(total);
        mBinding.totalHeader.setDetail(getString(R.string.count_in_groups,
            getResources().getQuantityString(R.plurals.expense_count, expenses, expenses),
            getResources().getQuantityString(R.plurals.group_count, groups.size(), groups.size())));
        mBinding.totalHeader.setVisibility(groups.isEmpty() ? View.GONE : View.VISIBLE);
        mBinding.empty.setVisibility(groups.isEmpty() ? View.VISIBLE : View.GONE);
        Ui.showList(mBinding.list, mAdapter, GroupAdapter.withHeaders(groups));
    }
}
