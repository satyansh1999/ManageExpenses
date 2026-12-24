package androidsamples.java.ManageExpenses.ui.backup;

import androidx.annotation.NonNull;
import androidx.fragment.app.FragmentActivity;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.NavController;
import androidx.navigation.NavDestination;

import androidsamples.java.ManageExpenses.NavSettingsDirections;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.backup.AutoBackup;
import androidsamples.java.ManageExpenses.lock.AppLock;
import androidsamples.java.ManageExpenses.ui.common.Ui;

/**
 * Tells what a change of the automatic backup did and, each time the app is opened, that backups
 * fail, until they work again. The settings show the problem as well.
 */
public final class AutoBackupMessages {
    private AutoBackupMessages() {}

    /** @param navController leads to the screen of the automatic backup */
    public static void observe(@NonNull FragmentActivity activity, @NonNull NavController navController) {
        AutoBackupViewModel model =
            new ViewModelProvider(activity).get(AutoBackupViewModel.class);
        model.message.observe(activity, message -> {
            if (message == null) return;
            String text = activity.getString(message.text);
            if (message.failure) {
                // Until it is gone, it comes back after a rotation.
                Ui.showLastingMessage(activity, text, () -> {
                    if (model.message.getValue() == message) model.message.setValue(null);
                });
            } else {
                model.message.setValue(null);
                if (message.text == R.string.auto_backup_made) Ui.showDone(activity, text);
                else Ui.showMessage(activity, text);
            }
        });
        if (model.openProblem != null) model.toldProblem = null; // after a rotation
        // Behind the lock screen the problem may be solved before anyone reads about it.
        model.state.observe(activity, state ->
            AppLock.whenUnlocked(() -> showProblem(activity, model, navController)));
    }

    private static void showProblem(FragmentActivity activity, AutoBackupViewModel model,
                                    NavController navController) {
        AutoBackup.State state = model.current();
        AutoBackup.Problem told = model.toldProblem;
        if (activity.isDestroyed() || state.running || state.problem == told) return;
        if (told != null) Ui.dismissMessage(activity, activity.getString(told.text));
        AutoBackup.Problem problem = state.problem;
        model.toldProblem = problem;
        model.openProblem = null;
        if (problem == null || isOnScreen(navController)) return;
        model.openProblem = problem;
        Ui.showLastingMessage(activity, activity.getString(problem.text),
            R.string.import_rows_show, () -> {
                if (!isOnScreen(navController)) {
                    TransferMessages.openFromSettings(
                        navController, NavSettingsDirections.openAutoBackup());
                }
            }, () -> {
                if (model.openProblem == problem) model.openProblem = null;
            });
    }

    private static boolean isOnScreen(NavController navController) {
        NavDestination current = navController.getCurrentDestination();
        return current != null && current.getId() == R.id.auto_backup_screen;
    }
}
