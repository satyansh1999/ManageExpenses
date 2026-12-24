package androidsamples.java.ManageExpenses.ui.backup;

import android.app.Activity;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.lifecycle.MutableLiveData;
import androidx.navigation.NavController;
import androidx.navigation.NavDestination;
import androidx.navigation.NavDirections;
import androidx.navigation.NavGraph;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.NavGraphDirections;
import androidsamples.java.ManageExpenses.NavSettingsDirections;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.backup.BackupResult;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository.TransferResult;
import androidsamples.java.ManageExpenses.logic.money.Currencies;
import androidsamples.java.ManageExpenses.logic.money.Rates;
import androidsamples.java.ManageExpenses.ui.common.Ui;

/**
 * Tells the user what an export, import, backup or restore did, on whatever screen the app is by
 * then.
 */
public final class TransferMessages {
    private static final String TAG = "TransferMessages";

    private TransferMessages() {}

    /** @param navController leads to the rows that an import could not read */
    public static void observe(@NonNull MainActivity activity, @NonNull TransferViewModel transfers,
                               @NonNull NavController navController) {
        transfers.exported.observe(activity, result -> {
            if (result == null) return;
            show(activity, describeExport(activity, result), result.error != null,
                () -> forget(transfers.exported, result));
        });
        transfers.imported.observe(activity, result -> {
            if (result == null) return;
            String text = describeImport(activity, result);
            if (result.unreadable > 0) {
                Ui.showLastingMessage(activity, text, R.string.import_rows_show,
                    () -> openUnreadableRows(navController),
                    () -> forget(transfers.imported, result));
            } else {
                show(activity, text, result.error != null,
                    () -> forget(transfers.imported, result));
            }
        });
        transfers.saved.observe(activity, result -> {
            if (result == null) return;
            String text = describeBackup(activity, result);
            if (isIncomplete(result)) {
                Ui.showLastingMessage(activity, text, () -> forget(transfers.saved, result));
            } else {
                forget(transfers.saved, result);
                Ui.showDone(activity, text);
            }
        });
        transfers.restored.observe(activity, result -> {
            if (result == null) return;
            // The new activity shows the message, because this one would take it along.
            if (result.settingsTakenOver && activity.showNewLook()) return;
            show(activity, describeRestore(activity, result), isIncomplete(result),
                () -> forget(transfers.restored, result));
        });
    }

    private static boolean isIncomplete(BackupResult result) {
        return result.error != null || result.photosMissing > 0 || result.photosTooMany > 0;
    }

    /** @param mustBeSeen keeps the message until the user closes it; for anything that went wrong */
    private static void show(Activity activity, String text, boolean mustBeSeen, Runnable forget) {
        if (mustBeSeen) {
            Ui.showLastingMessage(activity, text, forget);
        } else {
            forget.run();
            Ui.showMessage(activity, text);
        }
    }

    /** Until this is called, the message comes back after a rotation. */
    private static <T> void forget(MutableLiveData<T> results, T result) {
        if (results.getValue() == result) results.setValue(null); // else there is a newer one
    }

    private static void openUnreadableRows(NavController navController) {
        NavDestination current = navController.getCurrentDestination();
        if (current == null || current.getId() == R.id.import_rows) return;
        openFromSettings(navController, NavSettingsDirections.openImportRows());
    }

    /** Opens a screen on top of the settings, unless one of the screens there is open already. */
    static void openFromSettings(@NonNull NavController navController,
                                 @NonNull NavDirections screen) {
        NavDestination current = navController.getCurrentDestination();
        NavGraph graph = current == null ? null : current.getParent();
        if (graph == null || graph.getId() != R.id.nav_settings) {
            navController.navigate(NavGraphDirections.openSettings());
        }
        navController.navigate(screen);
    }

    private static String describeExport(Activity activity, TransferResult result) {
        if (result.error != null) {
            logFailure("Export", result.error);
            return activity.getString(R.string.export_failed);
        }
        return count(activity, R.plurals.exported, result.expenses);
    }

    private static String describeImport(Activity activity, TransferResult result) {
        if (result.error != null) {
            logFailure("Import", result.error);
            if (ExpenseRepository.isStorageFull(result.error)) {
                return activity.getString(R.string.save_failed_storage_full);
            }
            if (result.error instanceof Rates.MissingException) {
                String currency = ((Rates.MissingException) result.error).currency;
                return activity.getString(
                    R.string.import_rate_missing, Currencies.name(activity, currency));
            }
            return activity.getString(R.string.import_failed);
        }
        String text = count(activity, R.plurals.imported, result.expenses);
        if (result.alreadyPresent > 0) {
            text += " " + count(activity, R.plurals.import_already_present, result.alreadyPresent);
        }
        if (result.unreadable > 0) {
            text += " " + count(activity, R.plurals.import_unreadable, result.unreadable);
        }
        return text;
    }

    private static String describeBackup(Activity activity, BackupResult result) {
        if (result.error != null) {
            logFailure("Backup", result.error);
            return activity.getString(BackupResult.describeWriteFailure(result.error));
        }
        String text = activity.getString(R.string.backup_saved, content(activity, result));
        if (result.photosMissing > 0) {
            text += " " + count(activity, R.plurals.backup_photos_missing, result.photosMissing);
        }
        return text;
    }

    private static String describeRestore(Activity activity, BackupResult result) {
        if (result.error != null) {
            logFailure("Restore", result.error);
            return activity.getString(BackupResult.describeRestoreFailure(result.error));
        }
        String text = activity.getString(R.string.backup_restored, content(activity, result));
        if (result.alreadyPresent > 0) {
            text += " " + count(activity, R.plurals.import_already_present, result.alreadyPresent);
        }
        if (result.photosMissing > 0) {
            text += " " + count(activity, R.plurals.restore_photos_missing, result.photosMissing);
        }
        if (result.photosTooMany > 0) {
            text += " " + count(activity, R.plurals.restore_photos_too_many, result.photosTooMany);
        }
        if (result.settingsTakenOver) text += " " + activity.getString(R.string.restore_settings);
        return text;
    }

    /** For example "120 expenses, 14 photos". Leaves out what there is none of, except expenses. */
    private static String content(Activity activity, BackupResult result) {
        String text = count(activity, R.plurals.expense_count, result.expenses);
        if (result.photos > 0) text += ", " + count(activity, R.plurals.count_photos, result.photos);
        if (result.rules > 0) text += ", " + count(activity, R.plurals.count_rules, result.rules);
        return text;
    }

    private static String count(Activity activity, int plural, int number) {
        return activity.getResources().getQuantityString(plural, number, number);
    }

    /** Leaves out the message of the exception, which may quote the user's file. */
    private static void logFailure(String what, Exception error) {
        Log.w(TAG, what + " failed: " + error.getClass().getName());
    }
}
