package androidsamples.java.ManageExpenses.ui.backup;

import android.content.Context;
import android.content.Intent;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.ui.common.ConfirmDialog;
import androidsamples.java.ManageExpenses.ui.common.ExternalPicker;

/**
 * Lets a screen import a file: explains it, opens the picker for files and asks for the password of
 * an encrypted backup. {@link TransferMessages} tells the result. Create it together with the
 * fragment, and call {@link #onViewCreated} in the method of that name.
 */
public final class FileImport {
    private static final String CONFIRM = "import";

    private final Fragment mScreen;
    private final ExternalPicker mPicker;
    private final ActivityResultLauncher<String[]> mPickFile;

    public FileImport(@NonNull Fragment screen, @NonNull ExternalPicker picker) {
        mScreen = screen;
        mPicker = picker;
        mPickFile = screen.registerForActivityResult(
            new ActivityResultContracts.OpenDocument() {
                @NonNull
                @Override
                public Intent createIntent(@NonNull Context context, @NonNull String[] types) {
                    // Leaves out online documents that cannot be read as a file.
                    return super.createIntent(context, types).addCategory(Intent.CATEGORY_OPENABLE);
                }
            },
            file -> {
                if (file != null) transfers().importFile(file);
            });
    }

    private TransferViewModel transfers() {
        return new ViewModelProvider(mScreen.requireActivity()).get(TransferViewModel.class);
    }

    public void onViewCreated() {
        // Files are not filtered by type: many phones do not recognise CSV files as such.
        ConfirmDialog.onConfirmed(mScreen, CONFIRM,
            () -> mPicker.open(() -> mPickFile.launch(new String[] {"*/*"})));
        TransferViewModel transfers = transfers();
        transfers.encryptedFile.observe(mScreen.getViewLifecycleOwner(), file -> {
            if (file == null) return;
            transfers.encryptedFile.setValue(null);
            BackupPasswordSheet.show(mScreen, BackupPasswordSheet.Purpose.RESTORE, file);
        });
    }

    /** Says what will happen, and then lets the user choose the file. */
    public void start() {
        ConfirmDialog.ask(mScreen, CONFIRM, mScreen.getString(R.string.import_file),
            mScreen.getString(R.string.import_file_message), mScreen.getString(R.string.choose_file));
    }
}
