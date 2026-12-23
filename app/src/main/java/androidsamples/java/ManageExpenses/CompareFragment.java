package androidsamples.java.ManageExpenses;

import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import androidsamples.java.ManageExpenses.databinding.FragmentCompareBinding;

/** Compares groups with each other: totals, categories, types, and spending by day. */
public class CompareFragment extends Fragment implements CompareAdapter.Listener {
    private static final String CHOOSE_GROUPS = "choose_groups";

    private CompareViewModel mViewModel;
    private FragmentCompareBinding mBinding;
    private CompareAdapter mAdapter;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        mViewModel = new ViewModelProvider(this).get(CompareViewModel.class);
    }

    @NonNull
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        mBinding = FragmentCompareBinding.inflate(inflater, container, false);
        return mBinding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        mAdapter = new CompareAdapter(this);
        mBinding.list.setAdapter(mAdapter);
        mBinding.list.setItemAnimator(null); // the bars would fade out and in on every change
        for (CompareChoice.View each : CompareChoice.View.values()) {
            // The state of the chips comes from the view model, not from a view before a rotation.
            mBinding.getRoot().findViewById(each.chip).setSaveEnabled(false);
            mBinding.getRoot().findViewById(each.chip).setOnClickListener(v -> openView(each));
        }
        mBinding.groups.setOnClickListener(v -> chooseGroups());
        PickerSheet.onPicked(this, CHOOSE_GROUPS,
            picked -> mViewModel.setGroups(picked.ids));
        mViewModel.comparison.observe(getViewLifecycleOwner(), this::show);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        mBinding = null;
    }

    private void show(Comparison comparison) {
        boolean enough = comparison.groups.size() >= Comparison.MIN_GROUPS;
        mBinding.content.setVisibility(enough ? View.VISIBLE : View.GONE);
        mBinding.empty.setVisibility(enough ? View.GONE : View.VISIBLE);
        if (!enough) return;

        List<String> names = new ArrayList<>();
        for (ExpenseGroup group : comparison.groups) names.add(group.name);
        String text = TextUtils.join(getString(R.string.list_separator), names);
        mBinding.groups.setText(text);
        mBinding.groups.setContentDescription(getString(R.string.compare_groups_button, text));

        CompareChoice.View shown = CompareViewModel.possible(mViewModel.getView(), comparison);
        mBinding.viewDays.setVisibility(comparison.isAllMonths() ? View.VISIBLE : View.GONE);
        mBinding.views.check(shown.chip);
        Integer day = mViewModel.getDay();
        mAdapter.show(comparison, shown, day == null ? 0 : day);
    }

    private void openView(CompareChoice.View view) {
        Comparison comparison = mViewModel.comparison.getValue();
        if (comparison == null) return;
        mViewModel.setView(view);
        show(comparison);
        mBinding.list.scrollToPosition(0);
    }

    private void chooseGroups() {
        Comparison comparison = mViewModel.comparison.getValue();
        if (comparison == null) return;
        List<UUID> compared = new ArrayList<>();
        for (ExpenseGroup group : comparison.groups) compared.add(group.id);
        PickerSheet.groups(CHOOSE_GROUPS).title(getString(R.string.compare_choose_groups))
            .several(Comparison.MIN_GROUPS, Comparison.MAX_GROUPS).selected(compared).show(this);
    }

    @Override
    public void onBarTapped(@Nullable UUID category, @NonNull List<UUID> groups) {
        SearchFilter filter = SearchFilter.ALL.withGroups(groups);
        if (category != null) filter = filter.withCategories(Collections.singleton(category));
        Ui.openTab(this, R.id.nav_search,
            new SearchFragmentArgs.Builder().setFilter(filter).build().toBundle());
    }

    @Override
    public void onDayChosen(int day) {
        mViewModel.setDay(day == 0 ? null : day);
    }
}
