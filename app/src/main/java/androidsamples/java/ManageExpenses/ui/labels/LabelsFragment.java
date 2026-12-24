package androidsamples.java.ManageExpenses.ui.labels;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.databinding.FragmentLabelsBinding;
import androidsamples.java.ManageExpenses.ui.common.Ui;

/** The list of the categories or of the types, depending on its argument. */
public class LabelsFragment extends Fragment {
    private FragmentLabelsBinding mBinding;

    @NonNull
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        mBinding = FragmentLabelsBinding.inflate(inflater, container, false);
        return mBinding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        boolean categories = LabelsFragmentArgs.fromBundle(requireArguments()).getCategories();
        LabelAdapter adapter = new LabelAdapter(label -> Ui.navigate(this,
            LabelsFragmentDirections.editLabel(categories).setLabelId(label.id)));
        mBinding.list.setAdapter(adapter);
        mBinding.add.setContentDescription(getString(
            categories ? R.string.labels_new_category : R.string.labels_new_type));
        mBinding.add.setOnClickListener(v -> Ui.navigate(this,
            LabelsFragmentDirections.editLabel(categories)));
        if (categories) {
            mBinding.empty.show(R.drawable.ic_category,
                R.string.labels_no_categories, R.string.labels_no_categories_hint);
        } else {
            mBinding.empty.show(R.drawable.ic_label,
                R.string.labels_no_types, R.string.labels_no_types_hint);
        }
        new ViewModelProvider(this).get(LabelsViewModel.class).labels.observe(
            getViewLifecycleOwner(), labels -> {
                mBinding.empty.setVisibility(labels.isEmpty() ? View.VISIBLE : View.GONE);
                Ui.showList(mBinding.list, adapter, labels);
            });
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        mBinding = null;
    }
}
