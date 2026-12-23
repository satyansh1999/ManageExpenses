package androidsamples.java.ManageExpenses;

import android.app.Activity;
import android.util.Log;

import androidx.activity.ComponentActivity;
import androidx.annotation.NonNull;

import androidsamples.java.ManageExpenses.ExpenseRepository.TransferResult;

/** Tells the user what an export or import did, on whatever screen the app is by then. */
final class TransferMessages {
    private static final String TAG = "TransferMessages";

    private TransferMessages() {}

    static void observe(@NonNull ComponentActivity activity, @NonNull TransferViewModel transfers) {
        transfers.exported.observe(activity, result -> {
            if (result == null) return;
            transfers.exported.setValue(null);
            show(activity, describeExport(activity, result), result.error != null);
        });
        transfers.imported.observe(activity, result -> {
            if (result == null) return;
            transfers.imported.setValue(null);
            show(activity, describeImport(activity, result),
                result.error != null || result.unreadable > 0);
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
