package androidsamples.java.ManageExpenses.ui.recurring;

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

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.model.RecurringItem;
import androidsamples.java.ManageExpenses.databinding.FragmentLabelsBinding;
import androidsamples.java.ManageExpenses.logic.money.Rates;
import androidsamples.java.ManageExpenses.logic.money.RecurringCost;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.motion.RowAnimator;

/**
 * The list of recurring expenses, below what they cost in a month. A tap edits one; the button in its
 * row pauses it.
 */
public class RecurringFragment extends Fragment {
    private FragmentLabelsBinding mBinding;
    private RecurringAdapter mAdapter;
    private RecurringViewModel mViewModel;

    @NonNull
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        mBinding = FragmentLabelsBinding.inflate(inflater, container, false);
        return mBinding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        mViewModel = new ViewModelProvider(this).get(RecurringViewModel.class);
        mAdapter = new RecurringAdapter(
            rule -> Ui.navigate(this, RecurringFragmentDirections.editRule().setRuleId(rule.id)),
            mViewModel::switchPaused);
        mBinding.list.setAdapter(mAdapter);
        RowAnimator.moveRowsOf(mBinding.list);
        mBinding.add.setContentDescription(getString(R.string.new_recurring));
        mBinding.add.setOnClickListener(v -> Ui.navigate(this, RecurringFragmentDirections.editRule()));
        mBinding.empty.show(R.drawable.ic_repeat,
            R.string.recurring_empty, R.string.recurring_empty_hint);
        mViewModel.rules.observe(getViewLifecycleOwner(), rules -> {
            mBinding.empty.setVisibility(rules.isEmpty() ? View.VISIBLE : View.GONE);
            Ui.showList(mBinding.list, mAdapter, rules);
            showCost();
        });
        mViewModel.rates.observe(getViewLifecycleOwner(), rates -> showCost());
        mViewModel.added.observe(getViewLifecycleOwner(), count -> {
            if (count == null) return;
            mViewModel.added.setValue(null);
            Ui.showMessage(requireActivity(), getResources().getQuantityString(
                R.plurals.rule_expenses_added, count, count));
        });
    }

    @Override
    public void onStart() {
        super.onStart();
        mAdapter.setToday(LocalDate.now()); // may have changed while the app was away
        showCost();
    }

    /** Nothing if no recurring expense goes on. */
    private void showCost() {
        List<RecurringItem> rules = mViewModel.rules.getValue();
        Rates rates = mViewModel.rates.getValue();
        if (rules == null || rates == null) return;
        RecurringCost cost = RecurringCost.of(rules, rates, LocalDate.now());
        mBinding.cost.setText(getString(R.string.recurring_cost,
            Ui.formatAmount(requireContext(), cost.monthlyMinor)));
        mBinding.cost.setVisibility(cost.counted > 0 ? View.VISIBLE : View.GONE);
        mBinding.costLeftOut.setText(getResources().getQuantityString(
            R.plurals.recurring_cost_left_out, cost.leftOut, cost.leftOut));
        mBinding.costLeftOut.setVisibility(cost.leftOut > 0 ? View.VISIBLE : View.GONE);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        mBinding = null;
    }
}
