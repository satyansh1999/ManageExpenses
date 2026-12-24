package androidsamples.java.ManageExpenses;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;

import java.util.concurrent.Callable;

/** What writing or restoring an encrypted backup did. */
public final class BackupResult {
    /** Null on success. Otherwise nothing was changed, and the numbers are 0. */
    @Nullable public final Exception error;
    /**
     * Expenses in the backup that was written, with those in the trash; or expenses that a restore
     * added or took out of the trash.
     */
    public final int expenses;
    /** Photos in the backup that was written, or whose files a restore added. */
    public final int photos;
    /** Rules for recurring expenses in the backup that was written, or added by a restore. */
    public final int rules;
    /** Restore only: expenses that were in the app already and were left alone. */
    public final int alreadyPresent;
    /**
     * Photos that could not be written because their file is missing in the app, or not be restored
     * because it is missing in the backup.
     */
    public final int photosMissing;
    /** Restore only: photos left out because their expense already has the most photos possible. */
    public final int photosTooMany;

    BackupResult(int expenses, int photos, int rules, int alreadyPresent, int photosMissing,
                 int photosTooMany) {
        this.error = null;
        this.expenses = expenses;
        this.photos = photos;
        this.rules = rules;
        this.alreadyPresent = alreadyPresent;
        this.photosMissing = photosMissing;
        this.photosTooMany = photosTooMany;
    }

    private BackupResult(@NonNull Exception error) {
        this.error = error;
        this.expenses = 0;
        this.photos = 0;
        this.rules = 0;
        this.alreadyPresent = 0;
        this.photosMissing = 0;
        this.photosTooMany = 0;
    }

    @NonNull
    static BackupResult of(@NonNull Callable<BackupResult> work) {
        try {
            return work.call();
        } catch (Exception e) {
            return new BackupResult(e);
        }
    }

    /** What to tell the user when {@link ExpenseRepository#createBackup} failed. */
    @StringRes
    public static int describeWriteFailure(@NonNull Exception error) {
        if (ExpenseRepository.isStorageFull(error)) return R.string.backup_storage_full;
        return error instanceof BackupException ? R.string.backup_check_failed : R.string.backup_failed;
    }

    /** What to tell the user when {@link ExpenseRepository#restoreBackup} failed. */
    @StringRes
    public static int describeRestoreFailure(@NonNull Exception error) {
        if (ExpenseRepository.isStorageFull(error)) return R.string.restore_storage_full;
        if (error instanceof Rates.MissingException) return R.string.rate_missing;
        if (!(error instanceof BackupException)) return R.string.restore_failed;
        switch (((BackupException) error).reason) {
            case NOT_A_BACKUP: return R.string.restore_not_a_backup;
            case WRONG_PASSWORD: return R.string.restore_wrong_password;
            case UNSUPPORTED_VERSION: return R.string.restore_newer_version;
            default: return R.string.restore_damaged;
        }
    }

    /** Whether the user should simply try another password. */
    public boolean isWrongPassword() {
        return error instanceof BackupException
            && ((BackupException) error).reason == BackupException.Reason.WRONG_PASSWORD;
    }
}
