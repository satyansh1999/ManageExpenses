package androidsamples.java.ManageExpenses.ui.trash;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.MenuProvider;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.ViewModelProvider;

import java.util.List;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.model.TrashItem;
import androidsamples.java.ManageExpenses.data.repository.RestoreResult;
import androidsamples.java.ManageExpenses.databinding.FragmentTrashBinding;
import androidsamples.java.ManageExpenses.ui.common.ConfirmDialog;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.motion.RowAnimator;

/** Deleted groups and expenses: restores them or deletes them for good. */
public class TrashFragment extends Fragment implements MenuProvider {
    private static final String CONFIRM_DELETE = "delete_for_good";
    private static final String CONFIRM_EMPTY = "empty_trash";

    private TrashViewModel mViewModel;
    private FragmentTrashBinding mBinding;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        mViewModel = new ViewModelProvider(this).get(TrashViewModel.class);
    }

    @NonNull
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        mBinding = FragmentTrashBinding.inflate(inflater, container, false);
        return mBinding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        TrashAdapter adapter = new TrashAdapter(mViewModel::restore, this::confirmDelete);
        mBinding.list.setAdapter(adapter);
        RowAnimator.moveRowsOf(mBinding.list);
        mViewModel.trash.observe(getViewLifecycleOwner(), items -> {
            mBinding.empty.setVisibility(items.isEmpty() ? View.VISIBLE : View.GONE);
            Ui.showList(mBinding.list, adapter, items);
            requireActivity().invalidateMenu();
        });
        mViewModel.restored.observe(getViewLifecycleOwner(), restored -> {
            if (restored == null) return;
            mViewModel.restored.setValue(null);
            Ui.showMessage(requireActivity(), describe(restored.item, restored.result));
        });
        ConfirmDialog.onConfirmed(this, CONFIRM_DELETE, mViewModel::deleteForGood);
        ConfirmDialog.onConfirmed(this, CONFIRM_EMPTY, mViewModel::empty);
        requireActivity().addMenuProvider(this, getViewLifecycleOwner(), Lifecycle.State.RESUMED);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        mBinding = null;
    }

    private String describe(TrashItem item, RestoreResult result) {
        String name = TrashAdapter.nameOf(requireContext(), item);
        String text = result.groupBroughtBack == null ? getString(R.string.trash_restored, name)
            : getString(R.string.trash_restored_with_group, name, item.groupName);
        return result.newGroupName == null ? text
            : text + " " + getString(R.string.trash_group_renamed, result.newGroupName);
    }

    private void confirmDelete(TrashItem item) {
        // The second tap of a double tap may be on another item than the open question.
        if (getChildFragmentManager().findFragmentByTag(CONFIRM_DELETE) != null) return;
        mViewModel.setToDelete(item);
        String name = TrashAdapter.nameOf(requireContext(), item);
        int count = item.allExpenseCount;
        ConfirmDialog.askToDelete(this, CONFIRM_DELETE, getString(R.string.trash_delete_title),
            item.isGroup && count > 0 ? getResources().getQuantityString(
                R.plurals.trash_delete_group_message, count, name, count)
                : getString(R.string.trash_delete_message, name),
            getString(R.string.delete));
    }

    @Override
    public void onCreateMenu(@NonNull Menu menu, @NonNull MenuInflater inflater) {
        inflater.inflate(R.menu.trash, menu);
    }

    @Override
    public void onPrepareMenu(@NonNull Menu menu) {
        List<TrashItem> items = mViewModel.trash.getValue();
        menu.findItem(R.id.empty_trash).setVisible(items != null && !items.isEmpty());
    }

    @Override
    public boolean onMenuItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() != R.id.empty_trash) return false;
        List<TrashItem> items = mViewModel.trash.getValue();
        if (items != null && !items.isEmpty()) {
            ConfirmDialog.askToDelete(this, CONFIRM_EMPTY, getString(R.string.trash_empty_title),
                getResources().getQuantityString(
                    R.plurals.trash_empty_message, items.size(), items.size()),
                getString(R.string.trash_empty_action));
        }
        return true;
    }
}
