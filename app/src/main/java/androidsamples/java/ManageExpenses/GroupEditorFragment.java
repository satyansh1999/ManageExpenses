package androidsamples.java.ManageExpenses;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;

import java.util.Objects;

import androidsamples.java.ManageExpenses.databinding.FragmentGroupEditorBinding;

/** Creates a group or renames one, in a sheet over the list. */
public class GroupEditorFragment extends EditorSheet {
    private GroupEditorFragmentArgs mArgs;
    private GroupEditorViewModel mViewModel;
    private FragmentGroupEditorBinding mBinding;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        mArgs = GroupEditorFragmentArgs.fromBundle(requireArguments());
        mViewModel = new ViewModelProvider(this).get(GroupEditorViewModel.class);
    }

    @Override
    boolean opensKeyboard() {
        return true;
    }

    @NonNull
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        mBinding = FragmentGroupEditorBinding.inflate(inflater, container, false);
        return mBinding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        mBinding.heading.setText(
            mArgs.getGroupId() == null ? R.string.new_group : R.string.rename_group);
        if (savedInstanceState == null) { // else the field restores what was typed
            mBinding.name.setText(mArgs.getCurrentName());
            mBinding.name.setSelection(mBinding.name.length());
            mBinding.name.requestFocus();
        }
        prepareForErrors(mBinding.nameLayout);
        mBinding.buttons.cancel.setOnClickListener(v -> dismiss());
        mBinding.buttons.save.setOnClickListener(v -> save());

        mViewModel.saved.observe(getViewLifecycleOwner(), saved -> {
            if (saved == null) return;
            mViewModel.saved.setValue(null);
            if (saved) {
                dismiss();
            } else {
                showError(mBinding.nameLayout, getString(R.string.group_name_taken));
            }
        });
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        mBinding = null;
    }

    private void save() {
        String name = Objects.requireNonNull(mBinding.name.getText()).toString().trim();
        if (name.isEmpty()) {
            showError(mBinding.nameLayout, getString(R.string.group_name_missing));
        } else {
            mViewModel.save(mArgs.getGroupId(), name);
        }
    }
}
