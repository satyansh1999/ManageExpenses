package androidsamples.java.ManageExpenses.ui.backup;

import android.net.Uri;

import androidx.annotation.NonNull;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import androidsamples.java.ManageExpenses.data.backup.BackupResult;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;

/**
 * A running export, import, encrypted backup or restore. Belongs to the activity: the result then
 * arrives after a rotation, and also when the user has left the settings in the meantime.
 * {@link TransferMessages} shows it.
 */
public class TransferViewModel extends ViewModel {
    /** For {@link BackupPasswordSheet}. */
    enum Restoring {
        /** For the password. */
        WAITING,
        RUNNING,
        /** Set back to WAITING once it has been shown. */
        WRONG_PASSWORD,
        DONE
    }

    private final ExpenseRepository mRepository = ExpenseRepository.getInstance();

    /** True while any of them runs. */
    public final MutableLiveData<Boolean> busy = new MutableLiveData<>(false);
    /** Set back to null once the result has been shown. */
    final MutableLiveData<ExpenseRepository.TransferResult> exported = new MutableLiveData<>();
    final MutableLiveData<ExpenseRepository.TransferResult> imported = new MutableLiveData<>();
    final MutableLiveData<BackupResult> saved = new MutableLiveData<>();
    final MutableLiveData<BackupResult> restored = new MutableLiveData<>();
    /** A chosen file that needs a password. Set back to null once the user is being asked. */
    final MutableLiveData<Uri> encryptedFile = new MutableLiveData<>();
    final MutableLiveData<Restoring> restoring = new MutableLiveData<>(Restoring.WAITING);

    public void exportCsv(@NonNull Uri file) {
        busy.setValue(true);
        mRepository.exportCsv(file, result -> {
            busy.setValue(false);
            exported.setValue(result);
        });
    }

    /** Imports a CSV file at once, and an encrypted backup after asking for its password. */
    void importFile(@NonNull Uri file) {
        busy.setValue(true);
        mRepository.isEncryptedBackup(file, new ExpenseRepository.Callback<Boolean>() {
            @Override
            public void onResult(Boolean encrypted) {
                if (encrypted) {
                    busy.setValue(false);
                    restoring.setValue(Restoring.WAITING);
                    encryptedFile.setValue(file);
                } else {
                    importCsv(file);
                }
            }

            @Override
            public void onError(@NonNull Exception error) {
                busy.setValue(false);
                imported.setValue(new ExpenseRepository.TransferResult(0, 0, 0, error));
            }
        });
    }

    public void importCsv(@NonNull Uri file) {
        busy.setValue(true);
        mRepository.importCsv(file, result -> {
            busy.setValue(false);
            imported.setValue(result);
        });
    }

    /** @param password is copied, so the caller can wipe it at once */
    void createBackup(@NonNull Uri file, @NonNull char[] password) {
        busy.setValue(true);
        mRepository.createBackup(file, password, result -> {
            busy.setValue(false);
            saved.setValue(result);
            // If the file could not even be opened, the empty one from the picker is still there.
            if (result.error != null) discardFile(file);
        });
    }

    /** The user has chosen a file for a backup, but no password. */
    void discardFile(@NonNull Uri file) {
        mRepository.deleteIfEmpty(file);
    }

    /** @param password is copied, so the caller can wipe it at once */
    void restoreBackup(@NonNull Uri file, @NonNull char[] password) {
        busy.setValue(true);
        restoring.setValue(Restoring.RUNNING);
        mRepository.restoreBackup(file, password, result -> {
            busy.setValue(false);
            if (result.isWrongPassword()) {
                restoring.setValue(Restoring.WRONG_PASSWORD);
            } else {
                restoring.setValue(Restoring.DONE);
                restored.setValue(result);
            }
        });
    }
}
