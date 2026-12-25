package kakei.expenses.ui.common;

import static org.junit.Assert.assertEquals;

import android.view.View;
import android.widget.EditText;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.GraphicsMode;

import java.time.LocalDateTime;
import java.util.UUID;

import kakei.expenses.MainActivity;
import kakei.expenses.NavGraphDirections;
import kakei.expenses.R;
import kakei.expenses.data.database.BuiltInLabels;
import kakei.expenses.data.model.Expense;
import kakei.expenses.data.repository.ExpenseRepository;
import kakei.expenses.testing.Await;
import kakei.expenses.testing.Screens;
import kakei.expenses.ui.editor.ExpenseEditorFragment;

/** Editing an expense must change only what the user changes. */
@RunWith(AndroidJUnit4.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class EditorSafetyTest {
    @Rule public final Screens screens = new Screens();

    private static final LocalDateTime DATE = LocalDateTime.of(2026, 2, 14, 0, 0, 15);

    @Test
    public void changingTheAmount_keepsAnOddTitleAndTheTime() {
        for (String title : new String[] {"line\nbreak", "tab\there", "\uD83C\uDF55 =1+1", "_",
            new String(new char[300]).replace('\0', 'y')}) {
            ExpenseRepository repository = ExpenseRepository.getInstance();
            UUID group = Screens.addGroup("G" + title.hashCode());
            Expense before = new Expense(UUID.randomUUID(), group, title, DATE, 1234567,
                BuiltInLabels.CATEGORIES.get(0).id, BuiltInLabels.WANT);
            Await.<Boolean>result(c -> repository.addExpense(before, c));
            MainActivity activity = Screens.open();
            Ui.navigate(Screens.screen(activity),
                NavGraphDirections.editExpense(group).setExpenseId(before.id));
            Screens.waitUntil(() -> Screens.screen(activity) instanceof ExpenseEditorFragment
                && !((EditText) Screens.screen(activity).requireView().findViewById(R.id.amount))
                .getText().toString().isEmpty());
            View editor = Screens.screen(activity).requireView();
            ((EditText) editor.findViewById(R.id.amount)).setText("1234568/100");
            editor.findViewById(R.id.save).performClick();
            Screens.waitUntil(() -> !(Screens.screen(activity) instanceof ExpenseEditorFragment));
            Expense after = Await.result(c -> repository.loadExpense(before.id, c));
            assertEquals(new Expense(before.id, group, title, DATE, 1234568, before.categoryId,
                before.typeId), after);
            Screens.close();
        }
    }
}
