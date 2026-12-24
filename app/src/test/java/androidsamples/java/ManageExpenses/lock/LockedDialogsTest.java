package androidsamples.java.ManageExpenses.lock;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import android.os.Bundle;
import android.view.View;
import android.widget.EditText;

import androidx.annotation.IdRes;
import androidx.fragment.app.DialogFragment;
import androidx.navigation.NavBackStackEntry;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.NavGraphDirections;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.FakeSecurityClock;
import androidsamples.java.ManageExpenses.testing.LockTests;
import androidsamples.java.ManageExpenses.testing.RowsScreen;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.testing.SplitScreen;
import androidsamples.java.ManageExpenses.testing.Taps;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.rows.ExpenseRowsFragment;

/**
 * Dialogs of every kind behind the lock screen: nothing in them can be seen, read or reached, and
 * after unlocking they are there as before. For the full-screen photo see NotePhotoEditorTest.
 */
@RunWith(AndroidJUnit4.class)
public class LockedDialogsTest {
    private static final int LONG_AGO = 600_000;

    @Rule public final Screens screens = new Screens();

    private final FakeSecurityClock mClock = new FakeSecurityClock();
    private UUID mHome;
    private MainActivity mActivity;

    @Before
    public void openWithTheLock() {
        mHome = Screens.addGroup("Home");
        LockTests.startProcess(mClock);
        LockTests.turnOn();
        AppLock.unlock();
        mActivity = Screens.open();
    }

    private void openStored() {
        Expense dinner = new Expense(UUID.randomUUID(), mHome, "Dinner",
            LocalDateTime.of(2026, 5, 4, 12, 0), 500_00);
        Await.<Boolean>result(done -> ExpenseRepository.getInstance().addExpense(dinner, done));
        Ui.navigate(Screens.screen(mActivity),
            NavGraphDirections.editExpense(mHome).setExpenseId(dinner.id));
        waitForSplit();
    }

    private void openNew(String title, String amount) {
        Ui.navigate(Screens.screen(mActivity), NavGraphDirections.editExpense(mHome));
        waitForSplit();
        field(R.id.title).setText(title);
        field(R.id.amount).setText(amount);
    }

    private void waitForSplit() {
        Screens.waitUntil(() -> inEditor(R.id.split).isShown() && inEditor(R.id.split).isEnabled());
    }

    private View inEditor(@IdRes int id) {
        return Screens.screen(mActivity).requireView().findViewById(id);
    }

    private EditText field(@IdRes int id) {
        return (EditText) inEditor(id);
    }

    private DialogFragment editor() {
        return (DialogFragment) Screens.screen(mActivity);
    }

    /** Locks in each way there is, and looks at the dialogs that must be open. */
    private void lockInEveryWay(Supplier<List<DialogFragment>> dialogs) {
        for (DialogFragment dialog : dialogs.get()) LockTests.assertUncovered(dialog.requireDialog());

        AppLock.lockNow(); // while the user looks at it
        assertCoveredUntilUnlocked(dialogs);

        Screens.leaveAndReturn(() -> {
            // Before the first frame after the return.
            for (DialogFragment dialog : dialogs.get()) {
                assertFalse(dialog.requireDialog().findViewById(android.R.id.content).isShown());
            }
            mClock.advance(LONG_AGO);
        });
        assertCoveredUntilUnlocked(dialogs);

        Bundle state = Screens.leaveAndSaveState();
        mClock.advance(LONG_AGO);
        mActivity = Screens.restartFrom(state); // Android has closed the app
        assertCoveredUntilUnlocked(dialogs);

        // Not locked, if the user comes back at once.
        Screens.leaveAndReturn(() -> {});
        assertFalse(AppLock.isLocked());
        for (DialogFragment dialog : dialogs.get()) LockTests.assertUncovered(dialog.requireDialog());
    }

    private void assertCoveredUntilUnlocked(Supplier<List<DialogFragment>> dialogs) {
        assertTrue(AppLock.isLocked());
        List<DialogFragment> covered = dialogs.get();
        for (DialogFragment dialog : covered) LockTests.assertCovered(dialog.requireDialog());
        NavBackStackEntry place = Screens.navigation(mActivity).getCurrentBackStackEntry();

        mActivity.getOnBackPressedDispatcher().onBackPressed();
        Screens.settle();
        assertSame(place, Screens.navigation(mActivity).getCurrentBackStackEntry());
        assertEquals(covered, dialogs.get());
        for (DialogFragment dialog : covered) LockTests.assertCovered(dialog.requireDialog());

        AppLock.unlock();
        Screens.settle();
        assertSame(place, Screens.navigation(mActivity).getCurrentBackStackEntry());
        assertEquals(covered, dialogs.get());
        for (DialogFragment dialog : covered) LockTests.assertUncovered(dialog.requireDialog());
    }

    @Test
    public void sheet() {
        openStored();
        lockInEveryWay(() -> List.of(editor()));
    }

    @Test
    public void rows() {
        RowsScreen.open(mActivity, mHome, "Home").type("Milk", "1");
        lockInEveryWay(() -> List.of((ExpenseRowsFragment) Screens.screen(mActivity)));
    }

    @Test
    public void question_onTopOfASheet() {
        openStored();
        field(R.id.title).setText("Changed"); // else it is deleted without a question
        inEditor(R.id.delete).performClick();
        lockInEveryWay(() -> List.of(editor(), Taps.dialogOf(editor())));
    }

    @Test
    public void calendar_onTopOfASheet() {
        openStored();
        inEditor(R.id.date).performClick();
        lockInEveryWay(() -> List.of(editor(), Taps.dialogOf(editor())));
    }

    @Test
    public void cursorAndSelection_areStillThere() {
        openStored();
        EditText title = field(R.id.title);
        title.requestFocus();
        title.setSelection(1, 3);
        AppLock.lockNow();
        AppLock.unlock();
        assertTrue(title.hasFocus());
        assertEquals("1-3", title.getSelectionStart() + "-" + title.getSelectionEnd());

        Screens.leaveAndReturn(() -> mClock.advance(LONG_AGO));
        AppLock.unlock();
        assertTrue(title.hasFocus());
        assertEquals("1-3", title.getSelectionStart() + "-" + title.getSelectionEnd());
    }

    @Test
    public void newExpense_canBeSplitAfterLeaving() {
        openNew("Dinner", "500");
        Screens.leaveAndReturn(() -> mClock.advance(LONG_AGO));
        assertTrue(AppLock.isLocked());
        AppLock.unlock();
        RowsScreen split = SplitScreen.fromEditor(mActivity);
        assertEquals("₹500.00", split.text(R.id.bill_total));
        assertEquals("Dinner", split.text(R.id.title));
        assertTrue(RowsScreen.stored(mHome).isEmpty());
    }

    /** For example because something else has just been opened: the editor must not stay blocked. */
    @Test
    public void splitThatCannotOpen_leavesTheEditorAsItWas() {
        openNew("Dinner", "500");
        DialogFragment editor = editor();
        inEditor(R.id.split).performClick();
        // Before the database has answered.
        Screens.navigation(mActivity).navigate(NavGraphDirections.openRows(mHome));
        Screens.waitUntil(() -> editor.requireView().findViewById(R.id.save).isEnabled());
        assertNotSame(editor, Screens.screen(mActivity));
        Screens.navigation(mActivity).popBackStack();
        assertSame(editor, editor());
        assertEquals("Dinner", field(R.id.title).getText().toString());
        RowsScreen split = SplitScreen.fromEditor(mActivity);
        assertEquals("₹500.00", split.text(R.id.bill_total));
        assertTrue(RowsScreen.stored(mHome).isEmpty());
    }
}
