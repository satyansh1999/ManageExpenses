package androidsamples.java.ManageExpenses;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.MenuProvider;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.snackbar.Snackbar;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

import androidsamples.java.ManageExpenses.ExpenseRepository.TransferResult;
import androidsamples.java.ManageExpenses.databinding.FragmentGroupsBinding;

/** The first screen: all groups, and export, import and delete all in the menu. */
public class GroupsFragment extends Fragment implements MenuProvider {
    private static final String TAG = "GroupsFragment";
    private static final String CONFIRM_IMPORT = "import";
    private static final String CONFIRM_DELETE_ALL = "delete_all";
    private static final DateTimeFormatter FILE_NAME_DATE =
        DateTimeFormatter.ofPattern("uuuuMMdd_HHmmss", Locale.US);

    private GroupsViewModel mViewModel;
    private FragmentGroupsBinding mBinding;
    private GroupAdapter mAdapter;

    private final ActivityResultLauncher<String> mPickExportFile = registerForActivityResult(
        new ActivityResultContracts.CreateDocument("text/csv"),
        file -> {
            if (file != null) mViewModel.exportCsv(file);
        });

    private final ActivityResultLauncher<String[]> mPickImportFile = registerForActivityResult(
        new ActivityResultContracts.OpenDocument() {
            @NonNull
            @Override
            public Intent createIntent(@NonNull Context context, @NonNull String[] types) {
                // Leaves out online documents that cannot be read as a file.
                return super.createIntent(context, types).addCategory(Intent.CATEGORY_OPENABLE);
            }
        },
        file -> {
            if (file != null) mViewModel.importCsv(file);
        });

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
            group -> Ui.navigate(this, GroupsFragmentDirections.editGroup()
                .setGroupId(group.id).setCurrentName(group.name)));
        mBinding.list.setAdapter(mAdapter);
        mBinding.add.setOnClickListener(
            v -> Ui.navigate(this, GroupsFragmentDirections.editGroup()));

        mViewModel.groups.observe(getViewLifecycleOwner(), this::showGroups);
        mViewModel.busy.observe(getViewLifecycleOwner(), busy -> {
            mBinding.progress.setVisibility(busy ? View.VISIBLE : View.GONE);
            requireActivity().invalidateMenu();
        });
        mViewModel.exported.observe(getViewLifecycleOwner(), result -> {
            if (result == null) return;
            mViewModel.exported.setValue(null);
            showMessage(describeExport(result), result.error != null);
        });
        mViewModel.imported.observe(getViewLifecycleOwner(), result -> {
            if (result == null) return;
            mViewModel.imported.setValue(null);
            showMessage(describeImport(result), result.error != null || result.unreadable > 0);
        });

        // Files are not filtered by type: many phones do not recognise CSV files as such.
        ConfirmDialog.onConfirmed(this, CONFIRM_IMPORT,
            () -> mPickImportFile.launch(new String[] {"*/*"}));
        ConfirmDialog.onConfirmed(this, CONFIRM_DELETE_ALL, mViewModel::deleteAll);
        requireActivity().addMenuProvider(this, getViewLifecycleOwner(), Lifecycle.State.RESUMED);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        mBinding = null;
    }

    private void showGroups(List<ExpenseGroup> groups) {
        Ui.showList(mBinding.list, mAdapter, groups);
        mBinding.empty.setVisibility(groups.isEmpty() ? View.VISIBLE : View.GONE);
        requireActivity().invalidateMenu();
    }

    @Override
    public void onCreateMenu(@NonNull Menu menu, @NonNull MenuInflater inflater) {
        inflater.inflate(R.menu.groups, menu);
    }

    @Override
    public void onPrepareMenu(@NonNull Menu menu) {
        boolean busy = Boolean.TRUE.equals(mViewModel.busy.getValue());
        List<ExpenseGroup> groups = mViewModel.groups.getValue();
        boolean hasGroups = groups != null && !groups.isEmpty();
        menu.findItem(R.id.export_csv).setEnabled(hasGroups && !busy);
        menu.findItem(R.id.import_csv).setEnabled(!busy);
        menu.findItem(R.id.delete_all).setEnabled(hasGroups && !busy);
    }

    @Override
    public boolean onMenuItemSelected(@NonNull MenuItem item) {
        int id = item.getItemId();
        if (id == R.id.export_csv) {
            mPickExportFile.launch(
                "expenses_" + FILE_NAME_DATE.format(LocalDateTime.now()) + ".csv");
            return true;
        } else if (id == R.id.import_csv) {
            ConfirmDialog.ask(this, CONFIRM_IMPORT, getString(R.string.import_csv),
                getString(R.string.import_message), getString(R.string.choose_file));
            return true;
        } else if (id == R.id.delete_all) {
            int count = mAdapter.getItemCount();
            ConfirmDialog.ask(this, CONFIRM_DELETE_ALL, getString(R.string.delete_all_title),
                getResources().getQuantityString(R.plurals.delete_all_message, count, count),
                getString(R.string.delete_all));
            return true;
        }
        return false;
    }

    private String describeExport(TransferResult result) {
        if (result.error != null) {
            logFailure("Export", result.error);
            return getString(R.string.export_failed);
        }
        return count(R.plurals.exported, result.expenses);
    }

    private String describeImport(TransferResult result) {
        if (result.error != null) {
            logFailure("Import", result.error);
            return getString(R.string.import_failed);
        }
        String text = count(R.plurals.imported, result.expenses);
        if (result.alreadyPresent > 0) {
            text += " " + count(R.plurals.import_already_present, result.alreadyPresent);
        }
        if (result.unreadable > 0) {
            text += " " + count(R.plurals.import_unreadable, result.unreadable);
        }
        return text;
    }

    private String count(int plural, int number) {
        return getResources().getQuantityString(plural, number, number);
    }

    /** Leaves out the message of the exception, which may quote the user's file. */
    private static void logFailure(String what, Exception error) {
        Log.w(TAG, what + " failed: " + error.getClass().getName());
    }

    /** @param mustBeSeen keeps the message until the user closes it; for anything that went wrong */
    private void showMessage(String text, boolean mustBeSeen) {
        Snackbar message = Snackbar.make(mBinding.getRoot(), text,
            mustBeSeen ? Snackbar.LENGTH_INDEFINITE : Snackbar.LENGTH_LONG);
        // The default of two lines cuts off an import result in a large font.
        message.setTextMaxLines(6);
        if (mustBeSeen) message.setAction(android.R.string.ok, v -> message.dismiss());
        message.show();
    }
}
