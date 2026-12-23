package androidsamples.java.ManageExpenses;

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

/** What the review before 6.0 looked for and the other tests did not cover. */
@RunWith(AndroidJUnit4.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ReviewTest {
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
    public void aGroupDeletedWhileAnotherTabIsOpen_isLeft() {
        openTrip();
        tapTab(R.id.nav_search);
        Await.<UndoToken>result(done ->
            ExpenseRepository.getInstance().deleteGroup(mTrip, done));
        tapTab(R.id.nav_groups);
        Screens.waitUntil(() -> screen() instanceof GroupsFragment);
        assertEquals("ManageExpenses", toolbar().getTitle().toString());
        assertNull(toolbar().getNavigationIcon());
    }

    @Test
    public void aGroupDeletedWhileItsEditorIsOpen_closesTheEditor() {
        openTrip();
        toolbar().getMenu().performIdentifierAction(R.id.edit_group, 0);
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

    /** With a full storage, Save did nothing that could be seen: the message is under the sheet. */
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
        Screens.picture(mActivity, "review_failed_save");
        View sheet = ((DialogFragment) screen()).requireDialog().getWindow().getDecorView();
        assertNotNull("“" + message + "” is only in the window behind the sheet",
            Taps.find(sheet, message));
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
    }

    /** A comma is a decimal point in the editor. The other amount fields refuse it. */
    @Test
    public void aDecimalComma_worksInTheFilterToo() {
        tapTab(R.id.nav_search);
        mActivity.findViewById(R.id.filter).performClick();
        View sheet = Taps.dialogOf(screen()).requireView();
        ((TextView) sheet.findViewById(R.id.min)).setText("12,5");
        sheet.findViewById(R.id.save).performClick();
        Screens.settle();
        assertEquals("the editor", 1_250, Calculator.evaluate("12,5").amountMinor);
        assertFalse(Taps.hasDialog(screen()));
    }

    /** Both dates are still there and still the wrong way round, but the reason is gone. */
    @Test
    public void theErrorOfTheGroupDates_isStillShownAfterARotation() {
        openTrip();
        toolbar().getMenu().performIdentifierAction(R.id.edit_group, 0);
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

    /** Swiped away, the message comes back when the phone is turned within its 8 seconds. */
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
        toolbar().getMenu().performIdentifierAction(R.id.edit_group, 0);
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
