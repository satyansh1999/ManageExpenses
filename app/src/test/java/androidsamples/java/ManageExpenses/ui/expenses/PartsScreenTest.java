package androidsamples.java.ManageExpenses.ui.expenses;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowDialog;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.NavGraphDirections;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.database.BuiltInLabels;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.ExpenseItem;
import androidsamples.java.ManageExpenses.data.model.RecurringRule;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.data.repository.RecurringResult;
import androidsamples.java.ManageExpenses.data.repository.UndoToken;
import androidsamples.java.ManageExpenses.logic.insights.InsightsChoice;
import androidsamples.java.ManageExpenses.logic.insights.InsightsLayout;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.NoWork;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.testing.Taps;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.editor.ExpenseEditorFragment;
import androidsamples.java.ManageExpenses.ui.editor.PartsSheet;
import androidsamples.java.ManageExpenses.ui.groups.GroupsFragmentDirections;
import androidsamples.java.ManageExpenses.ui.theme.ColourTheme;
import androidsamples.java.ManageExpenses.ui.theme.ThemePrefs;

/**
 * The parts of a split in the lists, and the sheet with all of them. Draws both to
 * app/build/screens/parts_*.png; see ScreenPicturesTest.
 */
@RunWith(AndroidJUnit4.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class PartsScreenTest {
    private static final LocalDateTime DAY = LocalDateTime.of(2026, 2, 14, 12, 30);
    private static final UUID GROCERIES = BuiltInLabels.CATEGORIES.get(1).id;
    private static final UUID HEALTH = BuiltInLabels.CATEGORIES.get(6).id;

    @Rule public final Screens screens = new Screens();

    private final UUID mSplit = UUID.randomUUID();
    private ExpenseRepository mRepository;
    private MainActivity mActivity;
    private UUID mHome;
    private UUID mTrip;
    private Expense mFood;
    private Expense mSoap;
    private Expense mGift;

    /** Three parts, one of them in another group, and an expense that is none. */
    @Before
    public void addParts() {
        mRepository = ExpenseRepository.getInstance();
        mHome = Screens.addGroup("Home");
        mTrip = Screens.addGroup("Goa trip");
        mFood = add(new Expense(UUID.randomUUID(), mHome, "BigBasket", DAY, 800_00, GROCERIES,
            BuiltInLabels.NEED).withSplit(mSplit));
        mSoap = add(new Expense(UUID.randomUUID(), mHome, "Soap", DAY.plusSeconds(1), 250_00,
            HEALTH, null).withSplit(mSplit));
        mGift = add(new Expense(UUID.randomUUID(), mTrip, "Gift", DAY.plusSeconds(2), 150_00)
            .withSplit(mSplit));
        add(new Expense(UUID.randomUUID(), mHome, "Bus", DAY.minusDays(1), 30_00));
    }

    private Expense add(Expense expense) {
        assertTrue(Await.<Boolean>result(c -> mRepository.addExpense(expense, c)));
        return expense;
    }

    private UndoToken delete(Expense... expenses) {
        List<UUID> ids = new ArrayList<>();
        for (Expense expense : expenses) ids.add(expense.id);
        return Await.result(c -> mRepository.deleteExpenses(ids, c));
    }

    // The icon

    @Test
    public void icon_isOnPartsOnly_afterTheRecurringOne_andIsSpoken() {
        openHome();
        View icon = row("BigBasket").findViewById(R.id.split_icon);
        assertTrue(icon.isShown());
        assertEquals(string(R.string.part_of_split), icon.getContentDescription().toString());
        ViewGroup line = (ViewGroup) icon.getParent();
        assertEquals(line.indexOfChild(line.findViewById(R.id.recurring_icon)) + 1,
            line.indexOfChild(icon));
        assertTrue(line.indexOfChild(icon) < line.indexOfChild(line.findViewById(R.id.date)));
        assertTrue(hasIcon("Soap"));
        assertFalse(hasIcon("Bus"));
    }

    @Test
    public void icon_goesFromALonePart_andComesBackWithAnother() {
        openHome();
        assertTrue(hasIcon("BigBasket"));
        UndoToken deleted = delete(mSoap, mGift);
        Screens.waitUntil(() -> !hasIcon("BigBasket"));
        Await.<Boolean>result(c -> mRepository.undo(deleted, c));
        Screens.waitUntil(() -> hasIcon("BigBasket"));
        // A part in a deleted group is in the trash too.
        delete(mSoap);
        Await.<UndoToken>result(c -> mRepository.deleteGroup(mTrip, c));
        Screens.waitUntil(() -> !hasIcon("BigBasket"));
    }

    @Test
    public void icon_isInTheSearch() {
        mActivity = Screens.open();
        Ui.openTab(screen(), R.id.nav_search, null);
        assertTrue(hasIcon("Gift"));
        assertTrue(hasIcon("Soap"));
        assertFalse(hasIcon("Bus"));
    }

    @Test
    public void icon_isInTheBiggestExpenses() {
        InsightsLayout.parse("biggest").save(RuntimeEnvironment.getApplication());
        new InsightsChoice().with(choice -> {
            choice.span = InsightsChoice.Span.DATES;
            choice.dates = new InsightsChoice.Days(
                DAY.toLocalDate().minusDays(5), DAY.toLocalDate());
        }).save(RuntimeEnvironment.getApplication());
        mActivity = Screens.open();
        Ui.openTab(screen(), R.id.nav_insights, null);
        Screens.waitUntil(() -> {
            ViewGroup rows = mActivity.findViewById(R.id.expenses);
            return rows != null && rows.isShown() && rows.getChildCount() == 4;
        });
        ViewGroup rows = mActivity.findViewById(R.id.expenses);
        for (int i = 0; i < 4; i++) {
            View row = rows.getChildAt(i);
            assertEquals(Taps.find(row, "Bus") == null,
                row.findViewById(R.id.split_icon).getVisibility() == View.VISIBLE);
        }
        Screens.picture(mActivity, "parts_biggest");
    }

    // The sheet

    @Test
    public void sheet_showsAllParts_newestFirst_withTheirGroups_andTheSum() {
        openSheet(mFood);
        assertEquals(List.of("Gift", "Soap", "BigBasket"), titles());
        assertEquals("₹1,200.00", sum());
        assertTrue(textIn("Gift", R.id.date).startsWith("Goa trip"));
        assertTrue(textIn("Soap", R.id.date).startsWith("Home"));
        // Only the one the user comes from is marked, and that is said, too.
        String mark = string(R.string.part_this_expense);
        assertEquals(mark + "\nGroceries · ●\u00A0Need", textIn("BigBasket", R.id.labels));
        assertEquals(mark + ", Groceries, Need", part("BigBasket").findViewById(R.id.labels)
            .getContentDescription().toString());
        assertEquals("Health", textIn("Soap", R.id.labels));
        assertEquals(View.GONE, part("Gift").findViewById(R.id.labels).getVisibility());
    }

    @Test
    public void sheet_marksAnExpenseWithoutCategory() {
        openSheet(mGift);
        assertEquals(string(R.string.part_this_expense), textIn("Gift", R.id.labels));
    }

    @Test
    public void sheet_leavesOutTheTrash_andFollowsChanges() {
        openSheet(mFood);
        UndoToken deleted = delete(mGift);
        Screens.waitUntil(() -> titles().equals(List.of("Soap", "BigBasket")));
        assertEquals("₹1,050.00", sum());
        Await.<Boolean>result(c -> mRepository.undo(deleted, c));
        Screens.waitUntil(() -> titles().size() == 3);
        Await.<UndoToken>result(c -> mRepository.deleteGroup(mTrip, c));
        Screens.waitUntil(() -> titles().equals(List.of("Soap", "BigBasket")));
    }

    @Test
    public void sheet_closes_whenNoOtherPartIsLeft() {
        openSheet(mFood);
        delete(mGift, mSoap);
        Screens.waitUntil(() -> !Taps.hasDialog(screen()));
        assertTrue("the editor stays", screen() instanceof ExpenseEditorFragment);
    }

    @Test
    public void sum_isInTheCurrencyOfTheParts_ifTheyShareOne_elseInThatOfTheApp() {
        ExpenseItem dollars = item(100_00, "USD", 8_450_00);
        ExpenseItem moreDollars = item(-20_50, "USD", -1_732_25);
        ExpenseItem rupees = item(500_00, "INR", 500_00);
        mActivity = Screens.open();
        assertEquals("$79.50", PartsSheet.describeSum(mActivity, List.of(dollars, moreDollars)));
        assertEquals("₹8,950.00", PartsSheet.describeSum(mActivity, List.of(dollars, rupees)));
        assertEquals("₹8,950.00", PartsSheet.describeSum(mActivity, List.of(rupees, dollars)));
        assertEquals("₹1,000.00", PartsSheet.describeSum(mActivity, List.of(rupees, rupees)));
    }

    private ExpenseItem item(long amount, String currency, long worth) {
        return new ExpenseItem(new Expense(UUID.randomUUID(), mHome, "Part", DAY, amount, null, null,
            null, null, currency, null, null, worth, mSplit), "Home", null, null, null, null, null);
    }

    @Test
    public void tapOnThisExpense_leadsBackToIt() {
        openSheet(mFood);
        Fragment editor = screen();
        part("BigBasket").performClick();
        assertFalse(Taps.hasDialog(editor));
        assertSame(editor, screen());
    }

    @Test
    public void tapOnAnotherPart_opensItOnTop_andNothingTypedIsLost() {
        openSheet(mFood);
        Fragment below = screen();
        title(below).setText("Typed");
        Taps.twice(part("Gift"));
        Fragment above = screen();
        assertTrue(above instanceof ExpenseEditorFragment);
        assertEquals("the second tap opens nothing", List.of(below, above), editors());
        Screens.waitUntil(() -> title(above).getText().toString().equals("Gift"));
        assertSame(((DialogFragment) above).getDialog(), ShadowDialog.getLatestDialog());

        ((TextView) above.requireView().findViewById(R.id.amount)).setText("100");
        above.requireView().findViewById(R.id.save).performClick();
        Screens.waitUntil(() -> screen() == below);
        Screens.waitUntil(() -> "₹1,150.00".equals(sum()));
        assertEquals("Typed", title(below).getText().toString());
        // And again, now that the first one is closed.
        part("Soap").performClick();
        Screens.waitUntil(() -> title(screen()).getText().toString().equals("Soap"));
        assertEquals(2, editors().size());
    }

    @Test
    public void partOnTop_isStillThereAfterARotation_andAfterTheEndOfTheProcess() {
        openSheet(mFood);
        title(screen()).setText("Typed");
        part("Gift").performClick();
        Screens.waitUntil(() -> title(screen()).getText().toString().equals("Gift"));
        mActivity = Screens.recreate();
        assertOnTopOfTheSheet();
        mActivity = Screens.closeInBackgroundAndReturn();
        assertOnTopOfTheSheet();

        ((DialogFragment) screen()).dismiss();
        Screens.waitUntil(() -> editors().size() == 1);
        assertEquals("Typed", title(screen()).getText().toString());
        Screens.waitUntil(() -> titles().size() == 3);
        assertTrue(textIn("BigBasket", R.id.labels)
            .startsWith(string(R.string.part_this_expense)));
        part("Soap").performClick();
        assertEquals("the sheet still opens parts", 2, editors().size());
    }

    private void assertOnTopOfTheSheet() {
        assertEquals(2, editors().size());
        assertTrue(Taps.hasDialog(editors().get(0)));
        assertEquals("Typed", title(editors().get(0)).getText().toString());
        assertEquals("Gift", title(screen()).getText().toString());
        assertSame("in front", ((DialogFragment) screen()).getDialog(),
            ShadowDialog.getLatestDialog());
    }

    @Test
    public void show_twice_opensOneSheet() {
        openSheet(mFood);
        PartsSheet.show(screen(), mSplit, mFood.id);
        assertEquals(1, screen().getChildFragmentManager().getFragments().size());
    }

    // Undo, after a part was deleted in the editor on top

    @Test
    public void undo_isOfferedInTheSheet_andBringsThePartBack() {
        deleteOnTop(mFood, "Gift");
        assertOfferedIn(sheet());
        Screens.waitUntil(() -> titles().equals(List.of("Soap", "BigBasket")));
        Screens.picture(mActivity, "parts_undo");
        messageButton(sheet()).performClick();
        Screens.waitUntil(() -> titles().equals(List.of("Gift", "Soap", "BigBasket")));
        assertFalse(isOffered(sheet()));
    }

    @Test
    public void undo_isOfferedInTheEditor_ifNoOtherPartIsLeft() {
        delete(mSoap);
        deleteOnTop(mFood, "Gift");
        Screens.waitUntil(() -> !Taps.hasDialog(screen()));
        assertOfferedIn(screen().requireView());
        messageButton(screen().requireView()).performClick();
        Await.value(mRepository.getParts(mSplit), parts -> parts.size() == 2);
    }

    @Test
    public void undo_isStillOffered_whenTheSheetAndThenTheEditorClose() {
        deleteOnTop(mFood, "Gift");
        assertOfferedIn(sheet());
        Taps.dialogOf(screen()).dismiss();
        assertOfferedIn(screen().requireView());
        ((DialogFragment) screen()).dismiss();
        assertOfferedIn(mActivity.getWindow().getDecorView());
        assertTrue(screen() instanceof ExpensesFragment);
        messageButton(mActivity.getWindow().getDecorView()).performClick();
        Await.value(mRepository.getParts(mSplit), parts -> parts.size() == 3);
    }

    @Test
    public void undo_isOfferedForEightSecondsInAll() {
        deleteOnTop(mFood, "Gift");
        assertOfferedIn(sheet());
        pass(5);
        assertTrue(isOffered(sheet()));
        Taps.dialogOf(screen()).dismiss();
        assertOfferedIn(screen().requireView());
        pass(4);
        assertFalse(isOffered(screen().requireView()));
        ((DialogFragment) screen()).dismiss();
        Screens.settle();
        assertFalse(isOffered(mActivity.getWindow().getDecorView()));
    }

    @Test
    public void undo_doesNotComeAgain_onceTheUserHasClosedTheMessage() {
        deleteOnTop(mFood, "Gift");
        assertOfferedIn(sheet());
        sheet().getRootView().findViewById(R.id.message_close).performClick();
        Screens.waitUntil(() -> !isOffered(sheet()));
        Taps.dialogOf(screen()).dismiss();
        Screens.settle();
        assertFalse(isOffered(screen().requireView()));
        assertFalse(isOffered(mActivity.getWindow().getDecorView()));
    }

    @Test
    public void undo_isStillInTheSheetAfterARotation() {
        deleteOnTop(mFood, "Gift");
        assertOfferedIn(sheet());
        mActivity = Screens.recreate();
        assertOfferedIn(sheet());
        messageButton(sheet()).performClick();
        Screens.waitUntil(() -> titles().size() == 3);
    }

    @Test
    public void undo_waitsUntilTheAppIsBack() {
        deleteOnTop(mFood, "Gift");
        assertOfferedIn(sheet());
        Screens.leaveAndReturn(() -> {});
        assertTrue(isOffered(sheet()));
    }

    @Test
    public void whatAnUndoCouldNotDo_isSaidInTheSheet() {
        deleteOnTop(mFood, "Gift");
        assertOfferedIn(sheet());
        Await.<Boolean>result(mRepository::emptyTrash);
        messageButton(sheet()).performClick();
        String incomplete = string(R.string.undo_incomplete);
        Screens.waitUntil(() -> Taps.find(sheet().getRootView(), incomplete) != null);
    }

    /** As before: a sheet that the user opens later has nothing to do with the deletion. */
    @Test
    public void undoOfAnyOtherDeletion_staysOnTheScreen() {
        openHome();
        openEditor(mFood);
        deleteIn(screen());
        View window = mActivity.getWindow().getDecorView();
        assertOfferedIn(window);
        openEditor(mSoap);
        mActivity = Screens.recreate();
        assertOfferedIn(mActivity.getWindow().getDecorView());
        assertFalse(isOffered(screen().requireView()));
    }

    /** Opens the sheet of one part, there another one, and deletes that. */
    private void deleteOnTop(Expense from, String title) {
        openSheet(from);
        part(title).performClick();
        Screens.waitUntil(() -> title(screen()).getText().toString().equals(title));
        deleteIn(screen());
        assertEquals(1, editors().size());
    }

    private void deleteIn(Fragment editor) {
        View delete = editor.requireView().findViewById(R.id.delete);
        Screens.waitUntil(delete::isEnabled);
        delete.performClick();
        Taps.confirm(editor);
        Screens.waitUntil(() -> screen() != editor);
    }

    private static void pass(int seconds) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(seconds));
    }

    /** Waits for it in the window of this view, and nowhere else. */
    private void assertOfferedIn(View view) {
        View window = view.getRootView();
        Screens.waitUntil(() -> isOffered(window));
        View screen = mActivity.getWindow().getDecorView();
        if (window != screen) assertFalse("also behind it", isOffered(screen));
        assertTrue(messageButton(window).isShown());
    }

    private static boolean isOffered(View view) {
        return Taps.find(view.getRootView(), "1 expense deleted") != null;
    }

    private static View messageButton(View view) {
        return view.getRootView().findViewById(
            com.google.android.material.R.id.snackbar_action);
    }

    // Pictures

    @Test
    public void light() {
        pictures("light");
    }

    @Test
    public void dark() {
        Screens.use(ColourTheme.NAVY, ThemePrefs.Mode.DARK);
        pictures("dark");
    }

    @Test
    public void largestFont() {
        RuntimeEnvironment.setFontScale(2);
        pictures("large_font");
    }

    @Test
    public void landscape() {
        RuntimeEnvironment.setQualifiers(Screens.LANDSCAPE);
        pictures("landscape");
    }

    /** Also many parts, long texts, foreign amounts, and a part of a recurring expense. */
    private void pictures(String name) {
        NoWork.start(RuntimeEnvironment.getApplication()); // a new recurring expense schedules some
        add(new Expense(UUID.randomUUID(), mTrip, "Presents for everybody at the office, with paper",
            DAY.minusDays(3), 123_456_78, BuiltInLabels.CATEGORIES.get(5).id, BuiltInLabels.WANT,
            null, "Ask for the bill").withSplit(mSplit));
        add(new Expense(UUID.randomUUID(), mHome, "Taxi", DAY.minusDays(4), 10_00)
            .withCurrency("USD", "84.5", "INR").withSplit(mSplit));
        RecurringRule rule = RecurringRule.create(mFood.title, mFood.amountMinor, GROCERIES,
            BuiltInLabels.NEED, null, mHome, RecurringRule.Unit.YEAR, 1, DAY.toLocalDate(), null);
        Await.<RecurringResult>result(c -> mRepository.addRuleFrom(mFood.id, rule, c));
        openHome();
        Screens.waitUntil(() -> row("BigBasket").findViewById(R.id.recurring_icon).isShown());
        Screens.picture(mActivity, "parts_list_" + name);
        Screens.close();
        openSheet(mFood);
        Screens.picture(mActivity, "parts_sheet_" + name);
    }

    // Helpers

    private void openHome() {
        mActivity = Screens.open();
        Ui.navigate(screen(), GroupsFragmentDirections.openGroup(mHome, "Home"));
        row("BigBasket");
    }

    /** As the line in the editor of a part does. */
    private void openSheet(Expense from) {
        openHome();
        openEditor(from);
        PartsSheet.show(screen(), mSplit, from.id);
        Screens.waitUntil(() -> !titles().isEmpty());
    }

    private void openEditor(Expense expense) {
        Ui.navigate(screen(),
            NavGraphDirections.editExpense(expense.groupId).setExpenseId(expense.id));
        Screens.waitUntil(() -> title(screen()).getText().toString().equals(expense.title));
    }

    private Fragment screen() {
        return Screens.screen(mActivity);
    }

    /** All that are open, the one in front last. */
    private List<Fragment> editors() {
        List<Fragment> editors = new ArrayList<>();
        for (Fragment screen : screen().getParentFragmentManager().getFragments()) {
            if (screen instanceof ExpenseEditorFragment) editors.add(screen);
        }
        return editors;
    }

    private static TextView title(Fragment editor) {
        return editor.requireView().findViewById(R.id.title);
    }

    private View row(String title) {
        Screens.settle(); // else the list may be that of the screen before
        return Taps.rowIn(mActivity.getWindow().getDecorView(), R.id.list, title);
    }

    private boolean hasIcon(String title) {
        return row(title).findViewById(R.id.split_icon).getVisibility() == View.VISIBLE;
    }

    /** That of the editor below, if two are open. */
    @Nullable
    private View sheet() {
        Fragment editor = editors().get(0);
        return Taps.hasDialog(editor) ? Taps.dialogOf(editor).getView() : null;
    }

    private String sum() {
        return ((TextView) sheet().findViewById(R.id.sum)).getText().toString();
    }

    private List<String> titles() {
        View sheet = sheet();
        assertNotNull("no sheet", sheet);
        List<String> titles = new ArrayList<>();
        RecyclerView parts = sheet.findViewById(R.id.parts);
        for (int i = 0; i < parts.getChildCount(); i++) {
            titles.add(((TextView) parts.getChildAt(i).findViewById(R.id.title)).getText().toString());
        }
        return titles;
    }

    private View part(String title) {
        return Taps.rowIn(sheet(), R.id.parts, title);
    }

    private String textIn(String title, int id) {
        return ((TextView) part(title).findViewById(id)).getText().toString();
    }

    private String string(int id) {
        return mActivity.getString(id);
    }
}
