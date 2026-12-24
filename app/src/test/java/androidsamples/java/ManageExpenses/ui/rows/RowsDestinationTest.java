package androidsamples.java.ManageExpenses.ui.rows;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import androidx.fragment.app.Fragment;
import androidx.navigation.NavDirections;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.UUID;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.NavGraphDirections;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.editor.CurrencyChoice;
import androidsamples.java.ManageExpenses.ui.editor.LabelChoice;
import androidsamples.java.ManageExpenses.ui.photos.EditedPhotos;

/** The way to the screen that adds several expenses, and what it is told. */
@RunWith(AndroidJUnit4.class)
public class RowsDestinationTest {
    @Rule public final Screens screens = new Screens();

    private MainActivity mActivity;
    private UUID mTrip;

    @Before
    public void openApp() {
        mTrip = Screens.addGroup("Trip");
        mActivity = Screens.open();
    }

    @Test
    public void opensForAGroup() {
        Ui.navigate(Screens.screen(mActivity), NavGraphDirections.openRows(mTrip));
        Fragment screen = Screens.screen(mActivity);
        assertTrue(screen instanceof ExpenseRowsFragment);
        ExpenseRowsFragmentArgs args = ExpenseRowsFragmentArgs.fromBundle(screen.requireArguments());
        assertEquals(mTrip, args.getGroupId());
        assertNull(args.getSplit());
        assertNull(args.getStart());
    }

    /** The expense that is split. */
    @Test
    public void theOriginal_survivesTheEndOfTheProcess() {
        Expense original = new Expense(
            UUID.randomUUID(), mTrip, "Lunch", LocalDateTime.of(2026, 5, 12, 12, 0), 100_00);
        Await.<Boolean>result(d -> ExpenseRepository.getInstance().addExpense(
            original, Collections.emptyList(), d));
        ExpenseRowsFragmentArgs args = argsAfterTheEndOfTheProcess(
            NavGraphDirections.openRows(mTrip).setSplit(original.id));
        assertEquals(original.id, args.getSplit());
        assertNull(args.getStart());
    }

    /** What was typed in the editor of a new expense. */
    @Test
    public void whatWasTyped_survivesTheEndOfTheProcess() {
        SplitStart start = new SplitStart(UUID.randomUUID(), "Lunch", "100", "", null,
            LocalDateTime.of(2026, 5, 12, 12, 0), LabelChoice.forOne(null, null),
            new CurrencyChoice(null),
            new EditedPhotos(ExpenseRepository.getInstance().photos()).handOver());
        ExpenseRowsFragmentArgs args = argsAfterTheEndOfTheProcess(
            NavGraphDirections.openRows(mTrip).setStart(start.toBundle()));
        assertNull(args.getSplit());
        assertEquals("Lunch", new SplitStart(args.getStart()).title);
    }

    private ExpenseRowsFragmentArgs argsAfterTheEndOfTheProcess(NavDirections open) {
        Ui.navigate(Screens.screen(mActivity), open);
        assertTrue(Screens.screen(mActivity) instanceof ExpenseRowsFragment);
        mActivity = Screens.restart();
        Fragment screen = Screens.screen(mActivity);
        assertTrue(screen instanceof ExpenseRowsFragment);
        ExpenseRowsFragmentArgs args = ExpenseRowsFragmentArgs.fromBundle(screen.requireArguments());
        assertEquals(mTrip, args.getGroupId());
        return args;
    }
}
