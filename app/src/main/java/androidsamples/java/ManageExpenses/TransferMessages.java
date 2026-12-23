package androidsamples.java.ManageExpenses;

import android.app.Activity;
import android.util.Log;

import androidx.activity.ComponentActivity;
import androidx.annotation.NonNull;
import androidx.navigation.NavController;
import androidx.navigation.NavDestination;
import androidx.navigation.NavGraph;

import androidsamples.java.ManageExpenses.ExpenseRepository.TransferResult;

/**
 * Tells the user what an export, an import or deleting everything did, on whatever screen the app is
 * by then.
 */
final class TransferMessages {
    private static final String TAG = "TransferMessages";

    private TransferMessages() {}

    /** @param navController leads to the rows that an import could not read */
    static void observe(@NonNull ComponentActivity activity, @NonNull TransferViewModel transfers,
                        @NonNull NavController navController) {
        transfers.exported.observe(activity, result -> {
            if (result == null) return;
            transfers.exported.setValue(null);
            show(activity, describeExport(activity, result), result.error != null);
        });
        transfers.imported.observe(activity, result -> {
            if (result == null) return;
            transfers.imported.setValue(null);
            String text = describeImport(activity, result);
            if (result.unreadable > 0) {
                Ui.showLastingMessage(activity, text, R.string.import_rows_show,
                    () -> openUnreadableRows(navController));
            } else {
                show(activity, text, result.error != null);
            }
        });
        transfers.deletedAll.observe(activity, token -> {
            if (token == null) return;
            transfers.deletedAll.setValue(null);
            if (token.isEmpty()) return;
            Ui.showMessage(activity,
                count(activity, R.plurals.delete_all_done, token.groupCount()),
                R.string.delete_all_undo, () -> transfers.undoDeleteAll(token));
        });
        transfers.undone.observe(activity, complete -> {
            if (complete == null) return;
            transfers.undone.setValue(null);
            show(activity, activity.getString(complete
                ? R.string.delete_all_undone : R.string.delete_all_undone_partly), !complete);
        });
    }

    /** @param mustBeSeen keeps the message until the user closes it; for anything that went wrong */
    private static void show(Activity activity, String text, boolean mustBeSeen) {
        if (mustBeSeen) {
            Ui.showLastingMessage(activity, text);
        } else {
            Ui.showMessage(activity, text);
        }
    }

    /** Opens them on top of the settings, unless one of the screens there is open already. */
    private static void openUnreadableRows(NavController navController) {
        NavDestination current = navController.getCurrentDestination();
        if (current == null || current.getId() == R.id.import_rows) return;
        NavGraph graph = current.getParent();
        if (graph == null || graph.getId() != R.id.nav_settings) {
            navController.navigate(NavGraphDirections.openSettings());
        }
        navController.navigate(NavSettingsDirections.openImportRows());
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

    private static String count(Activity activity, int plural, int number) {
        return activity.getResources().getQuantityString(plural, number, number);
    }

    /** Leaves out the message of the exception, which may quote the user's file. */
    private static void logFailure(String what, Exception error) {
        Log.w(TAG, what + " failed: " + error.getClass().getName());
    }
}
