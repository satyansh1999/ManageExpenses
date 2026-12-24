package androidsamples.java.ManageExpenses.testing;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.view.View;
import android.widget.TextView;

import androidx.annotation.IdRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import java.util.UUID;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.NavGraphDirections;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.editor.ExpenseEditorFragment;

/** For tests: opens the screen that splits an expense in the ways a user can. */
public final class SplitScreen {
    private SplitScreen() {}

    /** From the editor of an expense that is saved. */
    @NonNull
    public static RowsScreen open(@NonNull MainActivity activity, @NonNull UUID group, @NonNull UUID id) {
        Ui.navigate(Screens.screen(activity),
            NavGraphDirections.editExpense(group).setExpenseId(id));
        return fromEditor(activity);
    }

    /** From the editor that is open. */
    @NonNull
    public static RowsScreen fromEditor(@NonNull MainActivity activity) {
        waitForEditor(activity);
        inEditor(activity, R.id.split).performClick();
        return waitFor(activity);
    }

    /** From the editor of a new one. */
    @NonNull
    public static RowsScreen openNew(@NonNull MainActivity activity, @NonNull UUID group,
                                     @NonNull String title, @NonNull String amount) {
        Ui.navigate(Screens.screen(activity), NavGraphDirections.editExpense(group));
        waitForEditor(activity);
        ((TextView) inEditor(activity, R.id.title)).setText(title);
        ((TextView) inEditor(activity, R.id.amount)).setText(amount);
        inEditor(activity, R.id.split).performClick();
        return waitFor(activity);
    }

    private static RowsScreen waitFor(MainActivity activity) {
        RowsScreen screen = new RowsScreen();
        screen.activity = activity;
        Screens.waitUntil(() -> !screen.isClosed() && screen.draft().bill() != null
            && screen.draft().rates() != null && screen.view(R.id.date).isEnabled());
        Screens.settle();
        return screen;
    }

    private static void waitForEditor(MainActivity activity) {
        Screens.waitUntil(() -> {
            Fragment editor = Screens.screen(activity);
            if (!(editor instanceof ExpenseEditorFragment) || editor.getView() == null) return false;
            View split = editor.getView().findViewById(R.id.split);
            return split.isShown() && split.isEnabled();
        });
    }

    private static View inEditor(MainActivity activity, @IdRes int id) {
        Fragment editor = Screens.screen(activity);
        assertTrue(editor instanceof ExpenseEditorFragment);
        return editor.requireView().findViewById(id);
    }

    /** What the band says is left; null while it has no place. */
    @Nullable
    public static String left(@NonNull RowsScreen screen) {
        return screen.isShown(R.id.left) ? screen.text(R.id.left) : null;
    }

    /** Fills the sheet that asks for the total, and saves it. */
    public static void typeTotal(@NonNull RowsScreen screen, @NonNull String amount) {
        View sheet = Taps.dialogOf(screen.fragment()).requireView();
        ((TextView) sheet.findViewById(R.id.amount)).setText(amount);
        sheet.findViewById(R.id.save).performClick();
        Screens.settle();
    }

    public static void assertLeft(@NonNull RowsScreen screen, @NonNull String text) {
        assertEquals(text, left(screen));
    }
}
