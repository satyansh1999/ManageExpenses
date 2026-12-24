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

import androidsamples.java.ManageExpenses.databinding.FragmentLabelsBinding;

/** The list of recurring expenses. A tap edits one; the button in its row pauses it. */
public class RecurringFragment extends Fragment {
    private FragmentLabelsBinding mBinding;
    private RecurringAdapter mAdapter;

    @NonNull
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        mBinding = FragmentLabelsBinding.inflate(inflater, container, false);
        return mBinding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        RecurringViewModel viewModel = new ViewModelProvider(this).get(RecurringViewModel.class);
        mAdapter = new RecurringAdapter(
            rule -> Ui.navigate(this, RecurringFragmentDirections.editRule().setRuleId(rule.id)),
            viewModel::switchPaused);
        mBinding.list.setAdapter(mAdapter);
        mBinding.add.setContentDescription(getString(R.string.new_recurring));
        mBinding.add.setOnClickListener(v -> Ui.navigate(this, RecurringFragmentDirections.editRule()));
        mBinding.empty.show(R.drawable.ic_repeat,
            R.string.recurring_empty, R.string.recurring_empty_hint);
        viewModel.rules.observe(getViewLifecycleOwner(), rules -> {
            mBinding.empty.setVisibility(rules.isEmpty() ? View.VISIBLE : View.GONE);
            Ui.showList(mBinding.list, mAdapter, rules);
        });
        viewModel.added.observe(getViewLifecycleOwner(), count -> {
            if (count == null) return;
            viewModel.added.setValue(null);
            Ui.showMessage(requireActivity(), getResources().getQuantityString(
                R.plurals.rule_expenses_added, count, count));
        });
    }

    @Override
    public void onStart() {
        super.onStart();
        mAdapter.setToday(LocalDate.now()); // may have changed while the app was away
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        mBinding = null;
    }
}
