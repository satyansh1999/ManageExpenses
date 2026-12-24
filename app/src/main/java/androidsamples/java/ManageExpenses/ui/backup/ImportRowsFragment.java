package androidsamples.java.ManageExpenses.ui.backup;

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
import androidsamples.java.ManageExpenses.data.model.ImportRow;
import androidsamples.java.ManageExpenses.databinding.FragmentImportRowsBinding;
import androidsamples.java.ManageExpenses.ui.common.ConfirmDialog;
import androidsamples.java.ManageExpenses.ui.common.Ui;

/** The rows of imported files that could not be read, to be corrected or dismissed. */
public class ImportRowsFragment extends Fragment implements MenuProvider {
    private static final String CONFIRM_DISMISS = "dismiss_row";
    private static final String CONFIRM_DISMISS_ALL = "dismiss_all_rows";

    private ImportRowsViewModel mViewModel;
    private FragmentImportRowsBinding mBinding;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        mViewModel = new ViewModelProvider(this).get(ImportRowsViewModel.class);
        // The message that leads here would only be in the way.
        if (savedInstanceState == null) Ui.dismissMessage(requireActivity());
    }

    @NonNull
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        mBinding = FragmentImportRowsBinding.inflate(inflater, container, false);
        return mBinding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        ImportRowAdapter adapter = new ImportRowAdapter(row -> Ui.navigate(this,
            ImportRowsFragmentDirections.correctImportRow(row.id)), this::confirmDismiss);
        mBinding.list.setAdapter(adapter);
        mViewModel.rows.observe(getViewLifecycleOwner(), rows -> {
            mBinding.empty.setVisibility(rows.isEmpty() ? View.VISIBLE : View.GONE);
            Ui.showList(mBinding.list, adapter, rows);
            requireActivity().invalidateMenu();
        });
        ConfirmDialog.onConfirmed(this, CONFIRM_DISMISS, mViewModel::dismiss);
        ConfirmDialog.onConfirmed(this, CONFIRM_DISMISS_ALL, mViewModel::dismissAll);
        requireActivity().addMenuProvider(this, getViewLifecycleOwner(), Lifecycle.State.RESUMED);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        mBinding = null;
    }

    private void confirmDismiss(ImportRow row) {
        // The second tap of a double tap may be on another row than the open question.
        if (getChildFragmentManager().findFragmentByTag(CONFIRM_DISMISS) != null) return;
        mViewModel.setToDismiss(row);
        ConfirmDialog.askToDelete(this, CONFIRM_DISMISS,
            getString(R.string.import_row_dismiss_title, row.lineNumber),
            getString(R.string.import_row_dismiss_message), getString(R.string.import_row_dismiss));
    }

    @Override
    public void onCreateMenu(@NonNull Menu menu, @NonNull MenuInflater inflater) {
        inflater.inflate(R.menu.import_rows, menu);
    }

    @Override
    public void onPrepareMenu(@NonNull Menu menu) {
        List<ImportRow> rows = mViewModel.rows.getValue();
        menu.findItem(R.id.dismiss_all).setVisible(rows != null && !rows.isEmpty());
    }

    @Override
    public boolean onMenuItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() != R.id.dismiss_all) return false;
        List<ImportRow> rows = mViewModel.rows.getValue();
        if (rows != null && !rows.isEmpty()) {
            ConfirmDialog.askToDelete(this, CONFIRM_DISMISS_ALL,
                getString(R.string.import_rows_dismiss_all_title),
                getResources().getQuantityString(
                    R.plurals.import_rows_dismiss_all_message, rows.size(), rows.size()),
                getString(R.string.import_rows_dismiss_all));
        }
        return true;
    }
}
