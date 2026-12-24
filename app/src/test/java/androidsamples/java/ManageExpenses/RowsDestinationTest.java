package androidsamples.java.ManageExpenses;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.os.Bundle;

import androidx.fragment.app.Fragment;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.UUID;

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

    @Test
    public void argumentsSurviveTheEndOfTheProcess() {
        UUID original = UUID.randomUUID();
        Bundle start = new Bundle();
        start.putString("title", "Lunch");
        Ui.navigate(Screens.screen(mActivity),
            NavGraphDirections.openRows(mTrip).setSplit(original).setStart(start));
        assertTrue(Screens.screen(mActivity) instanceof ExpenseRowsFragment);
        mActivity = Screens.restart();
        Fragment screen = Screens.screen(mActivity);
        assertTrue(screen instanceof ExpenseRowsFragment);
        ExpenseRowsFragmentArgs args = ExpenseRowsFragmentArgs.fromBundle(screen.requireArguments());
        assertEquals(mTrip, args.getGroupId());
        assertEquals(original, args.getSplit());
        assertEquals("Lunch", args.getStart().getString("title"));
    }
}
