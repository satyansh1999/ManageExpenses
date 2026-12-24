package androidsamples.java.ManageExpenses.ui.common;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.view.KeyEvent;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;

import androidx.activity.ComponentDialog;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.android.controller.ActivityController;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.NavGraphDirections;
import androidsamples.java.ManageExpenses.QuickAddActivity;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.RecurringRule;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.data.repository.RecurringResult;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.FakeSecurityClock;
import androidsamples.java.ManageExpenses.testing.LockTests;
import androidsamples.java.ManageExpenses.testing.NoWork;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.testing.Taps;
import androidsamples.java.ManageExpenses.ui.editor.ExpenseEditorFragment;
import androidsamples.java.ManageExpenses.ui.groups.GroupsFragmentDirections;
import androidsamples.java.ManageExpenses.ui.labels.LabelsFragment;
import androidsamples.java.ManageExpenses.ui.recurring.RecurringFragment;

/** Back in the editors asks before it throws changes away, and only then. */
@RunWith(AndroidJUnit4.class)
public class DiscardChangesTest {
    @Rule public final Screens screens = new Screens();

    private static final LocalDateTime DATE = LocalDateTime.of(2026, 2, 14, 12, 30, 15);

    private MainActivity mActivity;
    private UUID mTrip;

    @Before
    public void openApp() {
        NoWork.start(ApplicationProvider.getApplicationContext());
        mTrip = Screens.addGroup("Goa trip");
        mActivity = Screens.open();
    }

    // The expense

    @Test
    public void anUntouchedExpense_closesAtOnce() {
        openNew();
        back();
        assertClosed();
        openNewFromHome();
        back();
        assertClosed();
        openExisting(add("INR", null));
        back();
        assertClosed();
    }

    @Test
    public void aForeignCurrency_isNoChangeByItself() {
        Await.<Boolean>result(done -> repository().saveRate("USD", "90", done));
        UUID id = add("USD", "84.5");
        openExisting(id);
        Screens.waitUntil(() -> view(R.id.rate_layout).isShown());
        back();
        assertClosed();
        openExisting(id);
        type(R.id.rate, "85");
        assertAsks();
    }

    @Test
    public void everyFieldOfAnExpense_counts() {
        UUID id = add("INR", null);
        int[] fields = {R.id.title, R.id.amount};
        for (int field : fields) {
            openExisting(id);
            type(field, "5");
            assertAsks();
            discard();
        }
        openExisting(id);
        pick(R.id.category, "Food");
        assertAsks();
        discard();
        openExisting(id);
        pick(R.id.type, "Want");
        assertAsks();
        discard();
        openExisting(id);
        Taps.pickDate(screen(), view(R.id.date), DATE.toLocalDate().minusDays(1));
        assertAsks();
        discard();
        openExisting(id);
        view(R.id.add_note).performClick();
        Screens.settle();
        back();
        assertClosed(); // an empty note is none
        openExisting(id);
        view(R.id.add_note).performClick();
        type(R.id.note, "sea view");
        assertAsks();
        discard();
        Expense stored = only();
        assertEquals("Lunch", stored.title);
        assertEquals(DATE, stored.date);
        assertNull(stored.note);
    }

    @Test
    public void aChangeTakenBack_isNone() {
        openExisting(add("INR", null));
        type(R.id.title, "Dinner");
        type(R.id.title, "Lunch");
        back();
        assertClosed();
    }

    @Test
    public void keepEditing_keepsEverything_andSaves() {
        openExisting(add("INR", null));
        type(R.id.title, "Dinner");
        assertAsks();
        question().getButton(AlertDialog.BUTTON_NEGATIVE).performClick();
        Screens.settle();
        assertFalse(Taps.hasDialog(screen()));
        assertEquals("Dinner", Screens.textOf(view(R.id.title)));
        // Back in the question is the same.
        assertAsks();
        question().onBackPressed();
        Screens.settle();
        assertFalse(Taps.hasDialog(screen()));
        view(R.id.save).performClick();
        assertClosed();
        assertEquals("Dinner", only().title);
    }

    @Test
    public void cancel_doesNotAsk() {
        openExisting(add("INR", null));
        type(R.id.title, "Dinner");
        view(R.id.cancel).performClick();
        assertClosed();
        assertEquals("Lunch", only().title);
    }

    @Test
    public void theChanges_areKnownAfterRotationAndProcessDeath() {
        UUID id = add("INR", null);
        openExisting(id);
        mActivity = Screens.recreate();
        waitUntilReady();
        mActivity = Screens.closeInBackgroundAndReturn();
        waitUntilReady();
        back();
        assertClosed();
        openExisting(id);
        type(R.id.title, "Dinner");
        mActivity = Screens.recreate();
        waitUntilReady();
        assertAsks();
        mActivity = Screens.recreate();
        waitUntilReady();
        assertEquals(string(R.string.discard_changes), titleOf(question()));
        mActivity = Screens.closeInBackgroundAndReturn();
        waitUntilReady();
        discard();
        assertEquals("Lunch", only().title);
    }

    /** The group moves the date of a new expense, which is nothing that could be lost. */
    @Test
    public void aDuplicate_isNoChange_untilSomethingIsTyped() {
        openExisting(add("INR", null));
        view(R.id.duplicate).performClick();
        Screens.settle();
        back();
        assertClosed();
        openExisting(only().id);
        view(R.id.duplicate).performClick();
        type(R.id.title, "Dinner");
        assertAsks();
        discard();
        openExisting(only().id);
        type(R.id.title, "Dinner");
        view(R.id.duplicate).performClick();
        assertAsks();
    }

    /** "Dismiss" of TalkBack and the gesture of newer phones go through cancel. */
    @Test
    public void nothingElse_closesTheSheet() {
        openExisting(add("INR", null));
        type(R.id.title, "Dinner");
        assertFalse(sheet().isCancelable());
        View outside = sheet().requireDialog().findViewById(
            com.google.android.material.R.id.touch_outside);
        outside.performClick();
        Screens.settle();
        assertTrue(screen() instanceof ExpenseEditorFragment);
        sheet().requireDialog().dispatchKeyEvent(
            new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ESCAPE));
        sheet().requireDialog().dispatchKeyEvent(
            new KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ESCAPE));
        Screens.settle();
        assertTrue(screen() instanceof ExpenseEditorFragment);
    }

    // The other editors

    @Test
    public void group() {
        mActivity.findViewById(R.id.new_group).performClick();
        waitUntilReady();
        back();
        assertClosed();
        mActivity.findViewById(R.id.new_group).performClick();
        waitUntilReady();
        view(R.id.kind_custom).performClick();
        back();
        assertClosed();
        mActivity.findViewById(R.id.new_group).performClick();
        waitUntilReady();
        view(R.id.kind_custom).performClick();
        type(R.id.name, "Trip");
        assertAsks();
        mActivity = Screens.recreate();
        waitUntilReady();
        discard();
        mActivity.findViewById(R.id.new_group).performClick();
        waitUntilReady();
        view(R.id.previous_year).performClick(); // only looks at it
        back();
        assertClosed();
        mActivity.findViewById(R.id.new_group).performClick();
        waitUntilReady();
        view(R.id.previous_year).performClick();
        Taps.find(view(R.id.month), "Mar").performClick();
        assertAsks();
        discard();

        Ui.navigate(screen(), GroupsFragmentDirections.editGroup().setGroupId(mTrip));
        waitUntilReady();
        back();
        assertClosed();
        Ui.navigate(screen(), GroupsFragmentDirections.editGroup().setGroupId(mTrip));
        waitUntilReady();
        type(R.id.name, "Goa again");
        assertAsks();
        discard();
        assertEquals("Goa trip", Await.value(repository().getGroup(mTrip)).name);
    }

    @Test
    public void categoryAndType() {
        Ui.navigate(screen(), NavGraphDirections.openSettings());
        Screens.settle();
        for (int row : new int[] {R.id.categories, R.id.types}) {
            mActivity.findViewById(row).performClick();
            Screens.waitUntil(() -> {
                RecyclerView list = mActivity.findViewById(R.id.list);
                return screen() instanceof LabelsFragment && list.getChildCount() > 1;
            });
            RecyclerView list = mActivity.findViewById(R.id.list);
            list.getChildAt(0).performClick();
            waitUntilReady();
            back();
            assertFalse(screen() instanceof DialogFragment);
            list.getChildAt(0).performClick();
            waitUntilReady();
            String name = Screens.textOf(view(R.id.name));
            type(R.id.name, name + " again");
            assertAsks();
            mActivity = Screens.restart();
            waitUntilReady();
            discard();
            mActivity.findViewById(R.id.add).performClick();
            waitUntilReady();
            back();
            assertFalse(screen() instanceof DialogFragment);
            mActivity.findViewById(R.id.add).performClick();
            waitUntilReady();
            type(R.id.name, "Pets");
            assertAsks();
            discard();
            Screens.navigation(mActivity).popBackStack();
            Screens.settle();
        }
    }

    @Test
    public void recurring() {
        UUID id = add("INR", null);
        Ui.navigate(screen(), NavGraphDirections.openSettings());
        Screens.settle();
        mActivity.findViewById(R.id.recurring).performClick();
        Screens.waitUntil(() -> screen() instanceof RecurringFragment);
        mActivity.findViewById(R.id.add).performClick();
        waitUntilReady();
        back();
        Screens.waitUntil(() -> screen() instanceof RecurringFragment);
        mActivity.findViewById(R.id.add).performClick();
        waitUntilReady();
        type(R.id.title, "Rent");
        assertAsks();
        mActivity = Screens.recreate();
        waitUntilReady();
        discard();

        LocalDate start = LocalDate.now().plusDays(3);
        RecurringRule rule = RecurringRule.create("Rent", 1_250_00, null, null, null, mTrip,
            RecurringRule.Unit.MONTH, 1, start, null);
        Await.<RecurringResult>result(done -> repository().addRule(rule, done));
        Screens.waitUntil(() -> ((RecyclerView) mActivity.findViewById(R.id.list))
            .getChildCount() == 1);
        ((RecyclerView) mActivity.findViewById(R.id.list)).getChildAt(0).performClick();
        waitUntilReady();
        back();
        Screens.waitUntil(() -> screen() instanceof RecurringFragment);
        ((RecyclerView) mActivity.findViewById(R.id.list)).getChildAt(0).performClick();
        waitUntilReady();
        type(R.id.every, "2");
        assertAsks();
        discard();

        // The sheet over the sheet of an expense.
        Ui.navigate(screen(), NavGraphDirections.editExpense(mTrip).setExpenseId(id));
        waitUntilReady();
        view(R.id.repeat).performClick();
        DialogFragment repeat = Taps.dialogOf(screen());
        Screens.waitUntil(() -> repeat.requireView().findViewById(R.id.save).isEnabled());
        ((ComponentDialog) repeat.requireDialog()).getOnBackPressedDispatcher().onBackPressed();
        assertFalse("nothing was changed", Taps.hasDialog(screen()));
        assertTrue(screen() instanceof ExpenseEditorFragment);
    }

    // Quick add

    @Test
    public void quickAdd_asksToo_alsoOverTheLock_withoutShowingAnything() {
        Screens.close();
        for (boolean locked : new boolean[] {false, true}) {
            if (locked) {
                LockTests.startProcess(new FakeSecurityClock());
                LockTests.turnOn();
            }
            ActivityController<QuickAddActivity> quick =
                Robolectric.buildActivity(QuickAddActivity.class).setup();
            Screens.settle();
            DialogFragment sheet = (DialogFragment)
                quick.get().getSupportFragmentManager().getFragments().get(0);
            ((TextView) sheet.requireView().findViewById(R.id.title)).setText("Secret");
            Screens.settle();
            pressBack(sheet);
            assertFalse(quick.get().isFinishing());
            AlertDialog question = (AlertDialog) Taps.dialogOf(sheet).requireDialog();
            assertEquals(quick.get().getString(R.string.discard_changes), titleOf(question));
            assertNull(Taps.find(question.getWindow().getDecorView(), "Secret"));
            assertEquals(locked, LockTests.isSecure(question.getWindow()));
            question.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
            Screens.waitUntil(() -> quick.get().isFinishing());
            quick.close();
        }
    }

    // The amount of an existing expense

    @Test
    public void theFirstFocus_selectsTheOldAmount() {
        openExisting(add("INR", null));
        EditText amount = view(R.id.amount);
        amount.requestFocus();
        Screens.settle();
        assertEquals(0, amount.getSelectionStart());
        assertEquals("12.50", amount.getText().toString());
        assertEquals(5, amount.getSelectionEnd());
        // A digit replaces it.
        amount.getText().replace(amount.getSelectionStart(), amount.getSelectionEnd(), "7");
        amount.setSelection(1); // as a keyboard does
        assertEquals("7", amount.getText().toString());
        view(R.id.title).requestFocus();
        amount.requestFocus();
        Screens.settle();
        assertEquals("only the first time", amount.getSelectionStart(), amount.getSelectionEnd());
    }

    @Test
    public void anOperator_goesOnWithTheOldAmount() {
        openExisting(add("INR", null));
        EditText amount = view(R.id.amount);
        amount.requestFocus();
        Screens.settle();
        assertEquals(5, amount.getSelectionEnd());
        view(R.id.key_plus).performClick();
        amount.getText().replace(amount.getSelectionStart(), amount.getSelectionEnd(), "5");
        assertEquals("12.50+5", amount.getText().toString());
        view(R.id.save).performClick();
        assertClosed();
        assertEquals(17_50, only().amountMinor);
    }

    /** After a rotation the next digit must not replace what was typed before it. */
    @Test
    public void aRotation_doesNotSelectAgain() {
        openExisting(add("INR", null));
        EditText amount = view(R.id.amount);
        amount.requestFocus();
        Screens.settle();
        amount.setText("7");
        amount.setSelection(1);
        mActivity = Screens.recreate();
        waitUntilReady();
        amount = view(R.id.amount);
        assertTrue(amount.isFocused());
        assertEquals(amount.getSelectionStart(), amount.getSelectionEnd());
        mActivity = Screens.closeInBackgroundAndReturn();
        waitUntilReady();
        amount = view(R.id.amount);
        assertEquals("7", amount.getText().toString());
        assertEquals(amount.getSelectionStart(), amount.getSelectionEnd());
    }

    @Test
    public void aNewAmount_isNotSelected() {
        openNew();
        EditText amount = view(R.id.amount);
        type(R.id.amount, "5");
        amount.requestFocus();
        Screens.settle();
        assertEquals(amount.getSelectionStart(), amount.getSelectionEnd());
    }

    // Helpers

    /** Another one after the app was closed in the background. */
    private static ExpenseRepository repository() {
        return ExpenseRepository.getInstance();
    }

    private Fragment screen() {
        return Screens.screen(mActivity);
    }

    private DialogFragment sheet() {
        return (DialogFragment) screen();
    }

    private <T extends View> T view(int id) {
        return screen().requireView().findViewById(id);
    }

    private String string(int id) {
        return mActivity.getString(id);
    }

    private void type(int field, String text) {
        ((TextView) view(field)).setText(text);
        Screens.settle();
    }

    private void pick(int field, String name) {
        Screens.settle();
        view(field).performClick();
        Taps.pick(screen(), name);
    }

    private void waitUntilReady() {
        Screens.waitUntil(() -> screen() instanceof DialogFragment
            && view(R.id.save) != null && view(R.id.save).isEnabled());
    }

    private void openNew() {
        Ui.navigate(screen(), NavGraphDirections.editExpense(mTrip));
        waitUntilReady();
    }

    private void openNewFromHome() {
        mActivity.findViewById(R.id.add).performClick();
        waitUntilReady();
    }

    private void openExisting(UUID id) {
        Ui.navigate(screen(), NavGraphDirections.editExpense(mTrip).setExpenseId(id));
        waitUntilReady();
    }

    private UUID add(String currency, String rate) {
        Expense expense = new Expense(UUID.randomUUID(), mTrip, "Lunch", DATE, 12_50)
            .withCurrency(currency, rate, rate == null ? null : "INR");
        assertTrue(Await.<Boolean>result(done -> repository().addExpense(expense, done)));
        return expense.id;
    }

    private Expense only() {
        List<Expense> expenses = Await.value(repository().getExpenses(mTrip));
        assertEquals(1, expenses.size());
        return expenses.get(0);
    }

    private static void pressBack(DialogFragment sheet) {
        ((ComponentDialog) sheet.requireDialog()).getOnBackPressedDispatcher().onBackPressed();
        Screens.settle();
    }

    private void back() {
        pressBack(sheet());
    }

    private void assertAsks() {
        back();
        assertEquals(string(R.string.discard_changes), titleOf(question()));
        assertTrue(screen() instanceof EditorSheet);
    }

    private AlertDialog question() {
        return (AlertDialog) Taps.dialogOf(screen()).requireDialog();
    }

    private static String titleOf(AlertDialog question) {
        return ((TextView) question.findViewById(androidx.appcompat.R.id.alertTitle))
            .getText().toString();
    }

    private void discard() {
        EditorSheet before = (EditorSheet) screen();
        Taps.confirm(screen());
        Screens.waitUntil(() -> screen() != before);
    }

    private void assertClosed() {
        Screens.waitUntil(() -> !(screen() instanceof DialogFragment));
    }
}
