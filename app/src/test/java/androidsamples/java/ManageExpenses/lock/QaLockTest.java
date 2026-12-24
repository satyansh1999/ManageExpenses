package androidsamples.java.ManageExpenses.lock;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.os.Bundle;
import android.view.View;
import android.widget.EditText;

import androidx.fragment.app.Fragment;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.GraphicsMode;

import java.time.LocalDateTime;
import java.util.UUID;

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
import androidsamples.java.ManageExpenses.ui.editor.ExpenseEditorFragment;
import androidsamples.java.ManageExpenses.ui.expenses.ExpensesFragment;
import androidsamples.java.ManageExpenses.ui.rows.ExpenseRowsFragment;

/** With the app lock on, nothing typed is lost when the user leaves the app and comes back. */
@RunWith(AndroidJUnit4.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class QaLockTest {
    private static final int LONG_AGO = 600_000;

    @Rule public final Screens screens = new Screens();

    private final FakeSecurityClock mClock = new FakeSecurityClock();
    private UUID mHome;
    private MainActivity mActivity;

    @Before
    public void openWithTheLock() {
        RowsScreen.prepareCamera();
        mHome = Screens.addGroup("Home");
        LockTests.startProcess(mClock);
        LockTests.turnOn();
        AppLock.unlock();
        mActivity = Screens.open();
    }

    private void leaveAndUnlock() {
        Screens.leaveAndReturn(() -> mClock.advance(LONG_AGO));
        assertTrue(AppLock.isLocked());
        AppLock.unlock();
        Screens.settle();
    }

    private void closeInBackground() {
        Bundle state = Screens.leaveAndSaveState();
        mClock.advance(LONG_AGO);
        mActivity = Screens.restartFrom(state);
        if (AppLock.isLocked()) AppLock.unlock();
        Screens.settle();
    }

    private RowsScreen typeTwo() {
        RowsScreen rows = RowsScreen.open(mActivity, mHome, "Home");
        rows.type("Milk", "1");
        rows.add("Bus", "2");
        return rows;
    }

    private void assertTwo() {
        Fragment front = Screens.screen(mActivity);
        assertTrue(front.getClass().getSimpleName(), front instanceof ExpenseRowsFragment);
        RowsScreen rows = new RowsScreen();
        rows.activity = mActivity;
        assertEquals("Bus", rows.text(R.id.title));
        assertEquals("Milk", rows.closedText(1, R.id.closed_title));
    }

    @Test
    public void rows_afterLeavingAndARotation() {
        typeTwo();
        leaveAndUnlock();
        assertTwo();
        mActivity = Screens.recreate();
        assertTwo();
    }

    @Test
    public void rows_afterTheEndOfTheProcess() {
        typeTwo();
        closeInBackground();
        assertTwo();
    }

    private void openEditor() {
        Expense dinner = new Expense(UUID.randomUUID(), mHome, "Dinner",
            LocalDateTime.of(2026, 5, 4, 12, 0), 500_00);
        Await.<Boolean>result(done -> ExpenseRepository.getInstance().addExpense(dinner, done));
        Ui.navigate(Screens.screen(mActivity),
            NavGraphDirections.editExpense(mHome).setExpenseId(dinner.id));
        Screens.waitUntil(() -> inEditor(R.id.split).isShown() && inEditor(R.id.split).isEnabled());
    }

    private View inEditor(int id) {
        return Screens.screen(mActivity).requireView().findViewById(id);
    }

    @Test
    public void split_afterLeaving() {
        openEditor();
        leaveAndUnlock();
        RowsScreen split = SplitScreen.fromEditor(mActivity);
        assertEquals("₹500.00", split.text(R.id.bill_total));
    }

    @Test
    public void editor_afterTheEndOfTheProcess() {
        openEditor();
        ((EditText) inEditor(R.id.title)).setText("Supper");
        closeInBackground();
        assertTrue(Screens.screen(mActivity) instanceof ExpenseEditorFragment);
        assertEquals("Supper", ((EditText) inEditor(R.id.title)).getText().toString());
    }

    @Test
    public void editor_afterLeavingAndARotation() {
        openEditor();
        ((EditText) inEditor(R.id.title)).setText("Supper");
        leaveAndUnlock();
        mActivity = Screens.recreate();
        assertTrue(Screens.screen(mActivity) instanceof ExpenseEditorFragment);
    }

    @Test
    public void anotherPart_opensAfterLeaving() {
        UUID split = UUID.randomUUID();
        Expense food = addPart("Food", split);
        addPart("Soap", split);
        Ui.navigate(Screens.screen(mActivity),
            NavGraphDirections.editExpense(mHome).setExpenseId(food.id));
        Screens.waitUntil(() -> inEditor(R.id.parts).isShown());
        Fragment below = Screens.screen(mActivity);
        inEditor(R.id.parts).performClick();
        Screens.settle();
        leaveAndUnlock();
        View sheet = Taps.dialogOf(below).requireDialog().getWindow().getDecorView();
        Screens.waitUntil(() -> Taps.rowIn(sheet, R.id.parts, "Soap") != null);
        Taps.rowIn(sheet, R.id.parts, "Soap").performClick();
        Screens.settle();
        assertTrue(Screens.screen(mActivity) != below);
    }

    private Expense addPart(String title, UUID split) {
        Expense part = new Expense(UUID.randomUUID(), mHome, title,
            LocalDateTime.of(2026, 5, 4, 12, 0), 500_00).withSplit(split);
        Await.<Boolean>result(done -> ExpenseRepository.getInstance().addExpense(part, done));
        return part;
    }

    @Test
    public void rows_canBeSavedAfterLeaving() {
        typeTwo();
        leaveAndUnlock();
        RowsScreen rows = new RowsScreen();
        rows.activity = mActivity;
        rows.tap(R.id.save);
        rows.waitUntilClosed();
        RowsScreen.assertStored(mHome, "Bus", "Milk");
        assertTrue(Screens.screen(mActivity) instanceof ExpensesFragment);
    }
}
