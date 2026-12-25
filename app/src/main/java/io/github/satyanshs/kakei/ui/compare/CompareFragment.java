package io.github.satyanshs.kakei.ui.compare;

import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.DefaultItemAnimator;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import io.github.satyanshs.kakei.R;
import io.github.satyanshs.kakei.data.backup.SettingsBackup;
import io.github.satyanshs.kakei.data.model.ExpenseGroup;
import io.github.satyanshs.kakei.databinding.FragmentCompareBinding;
import io.github.satyanshs.kakei.databinding.ViewFilterBarBinding;
import io.github.satyanshs.kakei.logic.insights.CompareChoice;
import io.github.satyanshs.kakei.logic.insights.Comparison;
import io.github.satyanshs.kakei.logic.search.SearchFilter;
import io.github.satyanshs.kakei.ui.common.PickerSheet;
import io.github.satyanshs.kakei.ui.common.Ui;
import io.github.satyanshs.kakei.ui.search.FilterBar;
import io.github.satyanshs.kakei.ui.motion.Entrance;
import io.github.satyanshs.kakei.ui.motion.Motion;

/** Compares groups with each other: totals, categories, types, and spending by day. */
public class CompareFragment extends Fragment implements CompareAdapter.Listener {
    private static final String CHOOSE_GROUPS = "choose_groups";
    /** With more groups than this, the box that opens the picker says how many they are. */
    private static final int MAX_NAMES = 3;

    private CompareViewModel mViewModel;
    private FragmentCompareBinding mBinding;
    private CompareAdapter mAdapter;
    private FilterBar mFilterBar;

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
        ViewFilterBarBinding filters = ViewFilterBarBinding.inflate(
            getLayoutInflater(), mBinding.list, false);
        mAdapter = new CompareAdapter(this, filters.getRoot());
        mBinding.list.setAdapter(mAdapter);
        DefaultItemAnimator movement = new DefaultItemAnimator();
        movement.setSupportsChangeAnimations(false); // cards that change would fade out and in
        movement.setMoveDuration(Motion.CHANGE);
        mBinding.list.setItemAnimator(movement);
        for (CompareChoice.View each : CompareChoice.View.values()) {
            // The state of the chips comes from the view model, not from a view before a rotation.
            mBinding.getRoot().findViewById(each.chip).setSaveEnabled(false);
            mBinding.getRoot().findViewById(each.chip).setOnClickListener(v -> openView(each));
        }
        mFilterBar = new FilterBar(this, filters, false, mViewModel::getFilter, filter -> {
            mViewModel.setFilter(filter);
            mFilterBar.show();
        });
        mFilterBar.showOnlyLabels();
        mFilterBar.lookQuiet();
        mBinding.groups.setOnClickListener(v -> chooseGroups());
        mBinding.empty.addButton(
            R.string.empty_open_groups, () -> Ui.openTab(this, R.id.nav_groups, null));
        PickerSheet.onPicked(this, CHOOSE_GROUPS, picked -> {
            CompareChoice.Rule rule = CompareChoice.Rule.of(picked.shortcut);
            if (rule != null) mViewModel.setRule(rule);
            else mViewModel.setGroups(picked.ids);
        });
        mViewModel.comparison.observe(getViewLifecycleOwner(), this::show);
        SettingsBackup.restored().observe(getViewLifecycleOwner(), count -> {
            mViewModel.refresh();
            // Another view of the same groups is no new comparison. Other groups follow by themselves.
            Comparison comparison = mViewModel.comparison.getValue();
            if (comparison != null) show(comparison);
        });
    }

    @Override
    public void onStart() {
        super.onStart();
        mViewModel.refresh();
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
        String all = TextUtils.join(getString(R.string.list_separator), names);
        mBinding.groups.setText(describe(comparison, all));
        mBinding.groups.setContentDescription(getString(R.string.compare_groups_button, all));

        CompareChoice.View shown = CompareViewModel.possible(mViewModel.getView(), comparison);
        mBinding.viewDays.setVisibility(comparison.isAllMonths() ? View.VISIBLE : View.GONE);
        mBinding.views.check(shown.chip);
        Integer day = mViewModel.getDay();
        mAdapter.show(comparison, shown, day == null ? 0 : day);
        RecyclerView list = mBinding.list;
        Entrance.onFirstSight(list, "compare_" + shown.name(), () -> mAdapter.grow(list));
    }

    /** Says what is compared in the little room of the box, which cuts off a long text. */
    private String describe(Comparison comparison, String names) {
        List<ExpenseGroup> groups = comparison.groups;
        int count = groups.size();
        if (comparison.isMonthsInARow()) {
            return getString(R.string.compare_months_in_a_row,
                Ui.formatMonthRange(requireContext(), Objects.requireNonNull(groups.get(0).month),
                    Objects.requireNonNull(groups.get(count - 1).month)),
                getResources().getQuantityString(R.plurals.compare_months, count, count));
        }
        return count <= MAX_NAMES ? names
            : getResources().getQuantityString(R.plurals.compare_many_groups, count, count, names);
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
        PickerSheet.Request request = PickerSheet.groups(CHOOSE_GROUPS)
            .title(getString(R.string.compare_choose_groups))
            .several(Comparison.MIN_GROUPS, Comparison.MAX_GROUPS).selected(compared);
        CompareChoice.Rule now = CompareChoice.rule(requireContext());
        for (CompareChoice.Rule rule : CompareChoice.Rule.values()) {
            if (!mViewModel.isPossible(rule)) continue;
            request.withShortcut(rule.key, getString(rule.label), rule == now);
        }
        request.show(this);
    }

    @Override
    public void onOpen(@Nullable UUID category, @NonNull List<UUID> groups) {
        SearchFilter filter = SearchFilter.ALL.withGroups(groups);
        if (category != null) filter = filter.withCategories(Collections.singleton(category));
        Ui.navigate(this, CompareFragmentDirections.openFound(filter));
    }

    @Nullable
    @Override
    public UUID getChosenGroup(@Nullable UUID category) {
        return mViewModel.getChosenGroup(category);
    }

    @Override
    public void onGroupChosen(@Nullable UUID category, @Nullable UUID group) {
        mViewModel.setChosenGroup(category, group);
    }

    @Override
    public void onDayChosen(int day) {
        mViewModel.setDay(day == 0 ? null : day);
    }
}
