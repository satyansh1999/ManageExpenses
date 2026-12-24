package androidsamples.java.ManageExpenses.ui.common;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.content.Context;
import android.net.Uri;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;

import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.google.android.material.navigation.NavigationBarView;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.GraphicsMode;

import java.io.File;
import java.time.LocalDateTime;
import java.util.UUID;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.NavGraphDirections;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.database.ExpenseDatabase;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.data.repository.UndoToken;
import androidsamples.java.ManageExpenses.logic.money.Calculator;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.NoWork;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.testing.Taps;
import androidsamples.java.ManageExpenses.ui.backup.TransferViewModel;
import androidsamples.java.ManageExpenses.ui.expenses.ExpensesFragment;
import androidsamples.java.ManageExpenses.ui.groups.GroupEditorViewModel;
import androidsamples.java.ManageExpenses.ui.groups.GroupsFragment;

/** Titles, tabs, messages and double taps, across several screens. */
@RunWith(AndroidJUnit4.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class MessagesAndTabsTest {
    private static final int SNACKBAR = com.google.android.material.R.id.snackbar_text;

    @Rule public final Screens screens = new Screens();

    private MainActivity mActivity;
    private UUID mTrip;

    @Before
    public void openApp() {
        mTrip = Screens.addGroup("Trip");
        mActivity = Screens.open();
    }

    // Title

    @Test
    public void afterRenamingAGroup_theTitleStaysRight_whenAnEditorCloses() {
        openTrip();
        rename("Goa trip");
        Screens.waitUntil(() -> "Goa trip".contentEquals(toolbar().getTitle()));
        mActivity.findViewById(R.id.add).performClick();
        waitUntilReady();
        view(R.id.cancel).performClick();
        Screens.waitUntil(() -> screen() instanceof ExpensesFragment);
        Screens.settle();
        assertEquals("Goa trip", toolbar().getTitle().toString());
    }

    @Test
    public void afterRenamingAGroup_theTitleStaysRight_whenAnotherTabWasOpen() {
        openTrip();
        rename("Goa trip");
        Screens.waitUntil(() -> "Goa trip".contentEquals(toolbar().getTitle()));
        tapTab(R.id.nav_compare);
        tapTab(R.id.nav_groups);
        Screens.waitUntil(() -> screen() instanceof ExpensesFragment);
        Screens.settle();
        assertEquals("Goa trip", toolbar().getTitle().toString());
    }

    // Tabs and back

    @Test
    public void backFromAnotherTab_thenThatTabAndGroups_doesNotReopenAnOldGroup() {
        openTrip();
        tapTab(R.id.nav_search);
        mActivity.getOnBackPressedDispatcher().onBackPressed();
        Screens.settle();
        Fragment afterBack = screen();
        tapTab(R.id.nav_compare);
        tapTab(R.id.nav_groups);
        assertEquals("Groups shows the same screen before and after a look at Compare",
            afterBack.getClass(), screen().getClass());
    }

    @Test
    public void backFromAnotherTab_leadsToTheGroupThatWasOpen_andThenOut() {
        openTrip();
        tapTab(R.id.nav_search);
        mActivity.getOnBackPressedDispatcher().onBackPressed();
        Screens.settle();
        assertTrue(screen() instanceof ExpensesFragment);
        assertEquals("Trip", toolbar().getTitle().toString());
        mActivity.getOnBackPressedDispatcher().onBackPressed();
        Screens.settle();
        assertTrue(screen() instanceof GroupsFragment);
        tapTab(R.id.nav_compare);
        mActivity.getOnBackPressedDispatcher().onBackPressed();
        Screens.settle();
        assertTrue(screen() instanceof GroupsFragment);
        mActivity.getOnBackPressedDispatcher().onBackPressed();
        assertTrue(mActivity.isFinishing());
    }

    @Test
    public void aGroupDeletedWhileAnotherTabIsOpen_isLeft() {
        openTrip();
        tapTab(R.id.nav_search);
        Await.<UndoToken>result(done ->
            ExpenseRepository.getInstance().deleteGroup(mTrip, done));
        tapTab(R.id.nav_groups);
        Screens.waitUntil(() -> screen() instanceof GroupsFragment);
        assertEquals(mActivity.getString(R.string.tab_groups), toolbar().getTitle().toString());
        assertNull(toolbar().getNavigationIcon());
    }

    @Test
    public void aGroupDeletedWhileItsEditorIsOpen_closesTheEditor() {
        openTrip();
        Taps.inGroupMenu(mActivity, R.id.edit_group);
        waitUntilReady();
        Await.<UndoToken>result(done ->
            ExpenseRepository.getInstance().deleteGroup(mTrip, done));
        Screens.waitUntil(() -> screen() instanceof GroupsFragment);
    }

    // Messages

    @Test
    public void aFailedImport_isStillToldAfterARotation() {
        failToImport();
        mActivity = Screens.recreate();
        Screens.settle();
        assertNotNull("FEATURES.md: the message stays until you close it",
            Taps.snackbar(mActivity));
    }

    @Test
    public void rowsThatCouldNotBeRead_areStillToldAfterARotation() throws Exception {
        File file = new File(app().getCacheDir(), "in.csv");
        java.nio.file.Files.write(file.toPath(),
            "Group,Date,Amount,Description\nFood,someday,12.50,Tea\n".getBytes());
        new ViewModelProvider(mActivity).get(TransferViewModel.class).importCsv(Uri.fromFile(file));
        Taps.message(mActivity);
        mActivity = Screens.recreate();
        Screens.settle();
        assertNotNull(Taps.snackbar(mActivity));
    }

    @Test
    public void theOfferToUndo_replacesALastingMessage() {
        failToImport();
        Screens.addExpense(mTrip, "Lunch", LocalDateTime.of(2026, 3, 1, 12, 0), 1_250);
        Screens.waitUntil(() ->
            Await.value(ExpenseRepository.getInstance().getExpenses(mTrip)).size() == 1);
        UUID id = Await.value(ExpenseRepository.getInstance().getExpenses(mTrip)).get(0).id;
        ExpenseRepository.getInstance().deleteExpenses(
            java.util.Collections.singletonList(id), Undo.of(screen())::offer);
        Screens.waitUntil(() -> "1 expense deleted".contentEquals(
            Taps.snackbar(mActivity).getText()));
    }

    /** "Repeat" opens an editor over the editor. */
    @Test
    public void aFailedSave_isToldInTheUpperOfTwoSheets() {
        Screens.close();
        Context context = app();
        NoWork.start(context);
        ExpenseDatabase database = ExpenseDatabase.builder(context, null)
            .allowMainThreadQueries().build();
        ExpenseRepository.setInstance(
            new ExpenseRepository(context, database, LocalDateTime::now));
        UUID trip = Screens.addGroup("Trip");
        Expense lunch = new Expense(UUID.randomUUID(), trip, "Lunch", LocalDateTime.now(), 500);
        Await.<Boolean>result(done -> ExpenseRepository.getInstance().addExpense(lunch, done));
        database.getOpenHelper().getWritableDatabase().execSQL("CREATE TRIGGER fail BEFORE INSERT "
            + "ON recurring_rules BEGIN SELECT RAISE(ABORT, 'test'); END");
        mActivity = Screens.open();
        Ui.navigate(screen(), NavGraphDirections.editExpense(trip).setExpenseId(lunch.id));
        waitUntilReady();
        view(R.id.repeat).performClick();
        View upper = Taps.dialogOf(screen()).requireView();
        Screens.waitUntil(() -> upper.findViewById(R.id.save).isEnabled());
        upper.findViewById(R.id.save).performClick();
        Screens.waitUntil(() -> upper.getRootView().findViewById(SNACKBAR) != null);
        assertNull("in the lower sheet", screen().requireView().findViewById(SNACKBAR));
        Screens.waitUntil(() -> upper.findViewById(R.id.save).isEnabled());
    }

    /** Not behind the sheet, where it cannot be seen. */
    @Test
    public void aFailedSave_isToldWhereTheUserLooks() {
        Screens.close();
        Context context = app();
        ExpenseDatabase database = ExpenseDatabase.builder(context, null)
            .allowMainThreadQueries().build();
        ExpenseRepository.setInstance(
            new ExpenseRepository(context, database, LocalDateTime::now));
        UUID trip = Screens.addGroup("Trip");
        database.getOpenHelper().getWritableDatabase().execSQL("CREATE TRIGGER fail BEFORE INSERT "
            + "ON expenses BEGIN SELECT RAISE(ABORT, 'test'); END");
        mActivity = Screens.open();
        Ui.navigate(screen(), NavGraphDirections.editExpense(trip));
        waitUntilReady();
        ((TextView) view(R.id.title)).setText("Dinner");
        ((TextView) view(R.id.amount)).setText("5");
        view(R.id.save).performClick();
        waitUntilReady();
        String message = Taps.message(mActivity);
        Screens.picture(mActivity, "failed_save");
        View sheet = ((DialogFragment) screen()).requireDialog().getWindow().getDecorView();
        assertNotNull("“" + message + "” is only in the window behind the sheet",
            Taps.find(sheet, message));
        assertTrue("Save is covered", below(sheet, message) <= topOf(view(R.id.save)));

        mActivity = Screens.recreate();
        assertEquals(message, Taps.message(mActivity));
        assertNull("behind the sheet", mActivity.findViewById(SNACKBAR));
        Taps.messageButton(mActivity).performClick();
        Screens.waitUntil(() -> Taps.snackbar(mActivity) == null);
        mActivity = Screens.recreate();
        assertNull("closed by the user", Taps.snackbar(mActivity));

        waitUntilReady();
        view(R.id.save).performClick();
        assertEquals("told again", message, Taps.message(mActivity));
        waitUntilReady();
        view(R.id.cancel).performClick();
        Screens.waitUntil(() -> !(screen() instanceof DialogFragment));
        mActivity = Screens.recreate();
        assertNull("gone with the sheet", Taps.snackbar(mActivity));
    }

    private static int topOf(View view) {
        int[] place = new int[2];
        view.getLocationInWindow(place);
        return place[1];
    }

    private static int below(View window, String text) {
        TextView view = Taps.find(window, text);
        return topOf(view) + view.getHeight();
    }

    // Editor

    @Test
    public void afterASuggestion_aKeyAddsToItsAmount() {
        Screens.addExpense(mTrip, "Lunch", LocalDateTime.of(2026, 3, 1, 12, 0), 1_250);
        Ui.navigate(screen(), NavGraphDirections.editExpense(mTrip));
        waitUntilReady();
        view(R.id.title).requestFocus();
        ((TextView) view(R.id.title)).setText("lun");
        android.view.ViewGroup suggestions = (android.view.ViewGroup) view(R.id.suggestions);
        Screens.waitUntil(() -> suggestions.getChildCount() == 1);
        suggestions.getChildAt(0).performClick();
        Screens.settle();
        assertEquals("12.50", ((EditText) view(R.id.amount)).getText().toString());
        view(R.id.key_plus).performClick();
        assertEquals("12.50+", ((EditText) view(R.id.amount)).getText().toString());
        view(R.id.key_open).performClick();
        assertEquals("12.50+(", ((EditText) view(R.id.amount)).getText().toString());
        EditText amount = (EditText) view(R.id.amount);
        amount.setText("12.50");
        amount.selectAll();
        android.view.inputmethod.InputConnection keyboard = amount.onCreateInputConnection(
            new android.view.inputmethod.EditorInfo());
        keyboard.commitText("-", 1);
        keyboard.commitText("2", 1);
        assertEquals("the minus of the keyboard", "12.50-2", amount.getText().toString());
        amount.selectAll();
        keyboard.commitText("7", 1);
        assertEquals("a digit replaces", "7", amount.getText().toString());
    }

    /** As in the editor of an expense. */
    @Test
    public void aDecimalComma_worksInTheFilterToo() {
        tapTab(R.id.nav_search);
        Taps.filter(mActivity, R.id.filter_amount);
        View sheet = Taps.dialogOf(screen()).requireView();
        ((TextView) sheet.findViewById(R.id.min)).setText("12,5");
        sheet.findViewById(R.id.save).performClick();
        Screens.settle();
        assertEquals("the editor", 1_250, Calculator.evaluate("12,5").amountMinor);
        assertFalse(Taps.hasDialog(screen()));
    }

    @Test
    public void theErrorOfTheGroupDates_isStillShownAfterARotation() {
        openTrip();
        Taps.inGroupMenu(mActivity, R.id.edit_group);
        waitUntilReady();
        GroupEditorViewModel editor = new ViewModelProvider(screen()).get(GroupEditorViewModel.class);
        editor.setStart(java.time.LocalDate.of(2026, 2, 10));
        editor.setEnd(java.time.LocalDate.of(2026, 2, 1));
        view(R.id.save).performClick();
        Screens.waitUntil(() -> view(R.id.dates_error).isShown());
        mActivity = Screens.recreate();
        waitUntilReady();
        assertTrue(view(R.id.dates_error).isShown());
    }

    /** Even within its 8 seconds. */
    @Test
    public void undoSwipedAway_doesNotComeBackAfterARotation() {
        Await.<Boolean>result(done -> ExpenseRepository.getInstance().addExpense(
            new Expense(UUID.randomUUID(), mTrip, "Lunch", LocalDateTime.of(2026, 3, 1, 12, 0), 5),
            done));
        UUID id = Await.value(ExpenseRepository.getInstance().getExpenses(mTrip)).get(0).id;
        ExpenseRepository.getInstance().deleteExpenses(
            java.util.Collections.singletonList(id), Undo.of(screen())::offer);
        Taps.message(mActivity);
        Ui.dismissMessage(mActivity);
        Screens.waitUntil(() -> Taps.snackbar(mActivity) == null);
        mActivity = Screens.recreate();
        Screens.settle();
        assertNull(Taps.snackbar(mActivity));
    }

    // Double taps

    @Test
    public void exportTappedTwice_asksForOneFile() {
        openSettings();
        View export = mActivity.findViewById(R.id.export_csv);
        Screens.waitUntil(export::isEnabled);
        Taps.twice(export);
        assertNotNull(shadowOf(mActivity).getNextStartedActivityForResult());
        assertNull("a second file picker", shadowOf(mActivity).getNextStartedActivityForResult());
    }

    @Test
    public void importConfirmedTwice_asksForOneFile() {
        openSettings();
        mActivity.findViewById(R.id.import_csv).performClick();
        Taps.twice(((androidx.appcompat.app.AlertDialog) Taps.dialogOf(screen()).requireDialog())
            .getButton(android.content.DialogInterface.BUTTON_POSITIVE));
        assertNotNull(shadowOf(mActivity).getNextStartedActivityForResult());
        assertNull("a second file picker", shadowOf(mActivity).getNextStartedActivityForResult());
    }

    // Helpers

    private static Context app() {
        return ApplicationProvider.getApplicationContext();
    }

    private void failToImport() {
        new ViewModelProvider(mActivity).get(TransferViewModel.class)
            .importCsv(Uri.fromFile(new File(app().getCacheDir(), "missing.csv")));
        Taps.message(mActivity);
    }

    private void rename(String name) {
        Taps.inGroupMenu(mActivity, R.id.edit_group);
        waitUntilReady();
        ((TextView) view(R.id.name)).setText(name);
        view(R.id.save).performClick();
        Screens.waitUntil(() -> screen() instanceof ExpensesFragment);
    }

    private void openTrip() {
        Taps.rowIn(mActivity.getWindow().getDecorView(), R.id.list, "Trip").performClick();
        Screens.settle();
    }

    private void openSettings() {
        Ui.navigate(screen(), NavGraphDirections.openSettings());
        Screens.settle();
    }

    private void tapTab(int tab) {
        ((NavigationBarView) mActivity.findViewById(R.id.tabs)).findViewById(tab).performClick();
        Screens.settle();
    }

    private Fragment screen() {
        return Screens.screen(mActivity);
    }

    private androidx.appcompat.widget.Toolbar toolbar() {
        return mActivity.findViewById(R.id.toolbar);
    }

    private void waitUntilReady() {
        Screens.waitUntil(() -> screen() instanceof DialogFragment && view(R.id.save).isEnabled());
    }

    private View view(int id) {
        return screen().requireView().findViewById(id);
    }
}
