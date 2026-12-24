package androidsamples.java.ManageExpenses.ui.rows;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.PluralsRes;
import androidx.annotation.StringRes;
import androidx.appcompat.app.AlertDialog;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.google.android.material.textfield.TextInputLayout;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.database.BuiltInLabels;
import androidsamples.java.ManageExpenses.data.database.ExpenseDatabase;
import androidsamples.java.ManageExpenses.data.model.Category;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.data.repository.GroupResult;
import androidsamples.java.ManageExpenses.logic.money.Currencies;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.NoWork;
import androidsamples.java.ManageExpenses.testing.RowsScreen;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.testing.Taps;
import androidsamples.java.ManageExpenses.ui.common.ConfirmDialog;
import androidsamples.java.ManageExpenses.ui.common.JustSaved;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.expenses.ExpensesFragment;
import androidsamples.java.ManageExpenses.ui.groups.GroupsFragment;

/** Typing, checking, removing and saving several expenses at once, as the user does it. */
@RunWith(AndroidJUnit4.class)
public class RowsScreenTest {
    private static final int NEXT = EditorInfo.IME_ACTION_NEXT;
    private static final int DONE = EditorInfo.IME_ACTION_DONE;

    @Rule public final Screens screens = new Screens();

    private final Context mContext = ApplicationProvider.getApplicationContext();
    private ExpenseDatabase mDatabase;
    private UUID mTrip;
    private RowsScreen mScreen;

    @Before
    public void open() {
        NoWork.start(mContext);
        // A database that a test can look into and break.
        mDatabase = ExpenseDatabase.builder(mContext, null).allowMainThreadQueries().build();
        ExpenseRepository.setInstance(
            new ExpenseRepository(mContext, mDatabase, LocalDateTime::now));
        mTrip = Screens.addGroup("Trip");
        mScreen = RowsScreen.open(Screens.open(), mTrip, "Trip");
    }

    private String string(@StringRes int id, Object... args) {
        return mContext.getString(id, args);
    }

    private String plural(@PluralsRes int id, int count) {
        return mContext.getResources().getQuantityString(id, count, count);
    }

    private List<RowsDraft.Row> rows() {
        return mScreen.draft().rows();
    }

    private void saveAndWait() {
        mScreen.tap(R.id.save);
        mScreen.waitUntilClosed();
    }

    private String error(int layout) {
        CharSequence error = ((TextInputLayout) mScreen.view(layout)).getError();
        return error == null ? "" : error.toString();
    }

    private boolean isTyping() {
        return mScreen.fragment().requireView().findFocus() instanceof EditText;
    }

    // Opening

    @Test
    public void opensWithOneEmptyRow_andTheCursorInIt() {
        assertEquals(string(R.string.rows_heading, "Trip"), mScreen.text(R.id.heading));
        assertEquals(string(R.string.rows_number, 1), mScreen.text(R.id.number));
        assertTrue(mScreen.view(R.id.amount).hasFocus());
        assertEquals(string(R.string.save), mScreen.text(R.id.save));
        assertFalse(mScreen.view(R.id.save).isEnabled());
        assertTrue(mScreen.view(R.id.add_row).isEnabled());
        assertEquals(string(R.string.today),
            ((TextView) mScreen.view(R.id.date)).getText().toString());
        assertFalse("a row cannot choose a group", mScreen.isShown(R.id.group));
        assertFalse(mScreen.isShown(R.id.outside));
        assertFalse(mScreen.isShown(R.id.status));
        assertFalse(mScreen.isShown(R.id.receipt));
    }

    @Test
    public void twoTaps_openItOnce() {
        mScreen.tap(R.id.close);
        assertTrue(mScreen.isClosed());
        Taps.twice(((ViewGroup) mScreen.activity.findViewById(R.id.toolbar))
            .findViewById(R.id.add_several));
        mScreen.tap(R.id.close);
        assertTrue(mScreen.isClosed());
    }

    // Typing one after the other

    /** Example E1, without the hand leaving the keyboard. */
    @Test
    public void e1_typedFromTheKeyboard_saved_andTakenBack() {
        mScreen.type("Milk", "45.50+12");
        assertEquals(NEXT, mScreen.keyOf(R.id.amount));
        mScreen.pressKey(R.id.amount);
        assertEquals("not yet", 1, rows().size());
        assertTrue(mScreen.view(R.id.title).hasFocus());
        assertEquals(NEXT, mScreen.keyOf(R.id.title));
        mScreen.pressKey(R.id.title);
        assertEquals(2, rows().size());
        assertEquals(string(R.string.rows_number, 2), mScreen.text(R.id.number));
        assertEquals("", mScreen.text(R.id.title));
        assertEquals("", mScreen.text(R.id.amount));
        assertTrue(mScreen.view(R.id.amount).hasFocus());
        assertEquals("Milk", mScreen.closedText(1, R.id.closed_title));
        assertEquals("₹57.50", mScreen.closedText(1, R.id.closed_amount));
        mScreen.type("Bus", "30");
        mScreen.pressKey(R.id.title);
        assertEquals("an empty row at the end does no harm",
            string(R.string.rows_save, 2), ((TextView) mScreen.view(R.id.save)).getText());
        assertEquals(plural(R.plurals.rows_save_spoken, 2),
            mScreen.view(R.id.save).getContentDescription());
        LocalDateTime first = rows().get(0).date();
        List<Set<UUID>> told = new ArrayList<>();
        JustSaved.of(mScreen.fragment()).ids().observeForever(told::add);

        Taps.twice(mScreen.view(R.id.save));
        mScreen.waitUntilClosed();
        assertEquals(plural(R.plurals.rule_expenses_added, 2), Taps.message(mScreen.activity));
        RowsScreen.assertStored(mTrip, "Bus", "Milk");
        List<Expense> stored = RowsScreen.stored(mTrip);
        assertTrue(told.contains(Set.of(stored.get(0).id, stored.get(1).id)));
        assertEquals(5_750, stored.get(1).amountMinor);
        assertEquals(first, stored.get(1).date);
        assertEquals(first.plusSeconds(1), stored.get(0).date);

        Taps.messageButton(mScreen.activity).performClick();
        Screens.waitUntil(() -> RowsScreen.stored(mTrip).isEmpty());
        Screens.waitUntil(() -> plural(R.plurals.rows_undone, 2)
            .contentEquals(Taps.snackbar(mScreen.activity).getText()));
    }

    /** The cursor stays in the same views, or the keyboard would close and open again. */
    @Test
    public void nextRow_usesTheSameFields() {
        View amount = mScreen.view(R.id.amount);
        mScreen.type("Milk", "1");
        mScreen.view(R.id.title).requestFocus();
        boolean[] left = new boolean[1];
        View openRow = mScreen.view(R.id.rows).findViewById(R.id.open_row);
        openRow.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(@NonNull View v) {}

            @Override
            public void onViewDetachedFromWindow(@NonNull View v) {
                left[0] = true;
            }
        });
        mScreen.pressKey(R.id.title);
        assertTrue(amount == mScreen.view(R.id.amount) && amount.hasFocus());
        assertFalse(left[0]);
        assertEquals(EditorInfo.IME_ACTION_NEXT, mScreen.keyOf(R.id.title));
    }

    @Test
    public void inAnEarlierRow_theKeyIsDone_andAddsNothing() {
        mScreen.type("Milk", "1");
        mScreen.add("Bus", "2");
        mScreen.openRow(1);
        assertEquals(DONE, mScreen.keyOf(R.id.title));
        mScreen.pressKey(R.id.title);
        assertEquals(2, rows().size());
        mScreen.openRow(2);
        assertEquals(NEXT, mScreen.keyOf(R.id.title));
    }

    @Test
    public void ifTheLastRowIsEmpty_addOpensThatOne() {
        mScreen.pressKey(R.id.title);
        assertEquals(1, rows().size());
        assertTrue(mScreen.view(R.id.amount).hasFocus());
        mScreen.type("Milk", "1");
        mScreen.tap(R.id.add_row);
        mScreen.openRow(1);
        assertEquals(string(R.string.rows_empty), mScreen.closedText(2, R.id.closed_title));
        assertEquals(string(R.string.rows_not_saved), mScreen.closedText(2, R.id.closed_detail));
        assertEquals("", mScreen.closedText(2, R.id.missing));
        mScreen.tap(R.id.add_row);
        assertEquals(2, rows().size());
        assertEquals(string(R.string.rows_number, 2), mScreen.text(R.id.number));
    }

    @Test
    public void thirtyRowsAreTheMost() {
        for (int i = 1; i <= RowsDraft.MAX_ROWS; i++) {
            mScreen.type("Row " + i, "1");
            if (i < RowsDraft.MAX_ROWS) mScreen.pressKey(R.id.title);
        }
        assertFalse(mScreen.view(R.id.add_row).isEnabled());
        assertEquals(string(R.string.rows_full, RowsDraft.MAX_ROWS), mScreen.text(R.id.status));
        assertTrue(mScreen.isShown(R.id.status));
        assertEquals(DONE, mScreen.keyOf(R.id.title));
        saveAndWait();
        Screens.waitUntil(() -> RowsScreen.stored(mTrip).size() == RowsDraft.MAX_ROWS);
    }

    /** Example E3: every row has the rate that its field shows. */
    @Test
    public void e3_foreignAmounts_theKeyGoesToTheRateFirst() {
        Await.<Boolean>result(done ->
            ExpenseRepository.getInstance().saveRate("USD", "84.5", done));
        Screens.waitUntil(() -> "84.5".equals(mScreen.draft().rates().of("USD")));
        mScreen.type("Hotel", "10");
        chooseCurrency("USD");
        assertEquals("84.5", mScreen.text(R.id.rate));
        mScreen.pressKey(R.id.amount);
        assertEquals("not yet", 1, rows().size());
        assertTrue(mScreen.view(R.id.rate).hasFocus());
        EditText rate = mScreen.view(R.id.rate);
        assertEquals("typing replaces the rate", 0, rate.getSelectionStart());
        assertEquals(rate.length(), rate.getSelectionEnd());
        mScreen.type(R.id.rate, "85");
        mScreen.pressKey(R.id.rate);
        assertTrue(mScreen.view(R.id.title).hasFocus());
        mScreen.pressKey(R.id.title);
        assertEquals(2, rows().size());
        assertTrue(mScreen.view(R.id.amount).hasFocus());
        assertEquals("85", mScreen.text(R.id.rate));
        assertEquals("$10.00", mScreen.closedText(1, R.id.closed_amount).replace("US", ""));
        mScreen.type("Taxi", "10");
        mScreen.type(R.id.rate, "84.5");
        mScreen.openRow(1);
        assertEquals("85", mScreen.text(R.id.rate));
        saveAndWait();
        List<Expense> stored = RowsScreen.stored(mTrip);
        assertEquals(85_000, stored.get(1).mainMinor);
        assertEquals(84_500, stored.get(0).mainMinor);
        assertEquals("84.5", mDatabase.currencyDao().rates().of("USD"));
    }

    private void chooseCurrency(String code) {
        mScreen.view(R.id.amount_layout)
            .findViewById(com.google.android.material.R.id.text_input_start_icon).performClick();
        // The list is long, so it needs the search.
        String name = Currencies.name(mContext, code);
        ((TextView) Taps.dialogOf(mScreen.fragment()).requireView().findViewById(R.id.search))
            .setText(name);
        Taps.pick(mScreen.fragment(), name);
    }

    @Test
    public void suggestions_comeFromSavedExpenses_andFillTheRow() {
        Expense saved = new Expense(UUID.randomUUID(), mTrip, "Milk", LocalDateTime.now(), 4_500,
            BuiltInLabels.CATEGORIES.get(0).id, BuiltInLabels.NEED);
        Await.<Boolean>result(done -> ExpenseRepository.getInstance().addExpense(saved, done));
        mScreen.type("Milkshake", "1");
        mScreen.tap(R.id.add_row);
        mScreen.view(R.id.title).requestFocus();
        mScreen.type(R.id.title, "mil");
        ViewGroup suggestions = mScreen.view(R.id.suggestions);
        Screens.waitUntil(() -> suggestions.getChildCount() > 0);
        assertEquals("other rows are none", 1, suggestions.getChildCount());
        suggestions.getChildAt(0).performClick();
        Screens.settle();
        assertEquals("Milk", mScreen.text(R.id.title));
        assertEquals("45.00", mScreen.text(R.id.amount));
        assertTrue(mScreen.view(R.id.amount).hasFocus());
        assertEquals(BuiltInLabels.CATEGORIES.get(0).id, rows().get(1).labels.category());
        mScreen.pressKey(R.id.title);
        assertFalse(mScreen.isShown(R.id.suggestions_card));
        assertNull(rows().get(2).labels.category());
    }

    // Closed rows

    @Test
    public void closedRow_saysEverything_alsoToAScreenReader() {
        mScreen.tap(R.id.category);
        Taps.pick(mScreen.fragment(), "Travel");
        assertEquals("a category alone counts", string(R.string.rows_save, 1),
            ((TextView) mScreen.view(R.id.save)).getText());
        mScreen.tap(R.id.type);
        Taps.pick(mScreen.fragment(), "Need");
        mScreen.tap(R.id.add_note);
        assertTrue(mScreen.view(R.id.note).hasFocus());
        mScreen.type(R.id.note, "to the airport");
        mScreen.add("Tea", "20");
        LocalDateTime date = Objects.requireNonNull(rows().get(0).date());
        String day = Ui.formatDayAndMonth(mScreen.activity, date);
        assertEquals(day + " · Travel · ● Need",
            mScreen.closedText(1, R.id.closed_detail).replace('\u00A0', ' '));
        String missing = string(R.string.rows_title_missing) + " · "
            + string(R.string.rows_amount_missing);
        assertEquals(string(R.string.no_title), mScreen.closedText(1, R.id.closed_title));
        assertEquals(missing, mScreen.closedText(1, R.id.missing));
        assertEquals(View.VISIBLE,
            mScreen.closed(1).findViewById(R.id.closed_note).getVisibility());
        assertEquals(View.GONE,
            mScreen.closed(1).findViewById(R.id.closed_photos).getVisibility());
        assertEquals(String.join(string(R.string.list_separator),
            string(R.string.rows_number_of, 1, 2), string(R.string.no_title), day, "Travel", "Need",
            string(R.string.has_note), string(R.string.rows_title_missing),
            string(R.string.rows_amount_missing)), mScreen.closed(1).getContentDescription());
        AccessibilityNodeInfo node = mScreen.closed(1).createAccessibilityNodeInfo();
        assertTrue(node.getActionList().stream().anyMatch(action ->
            action.getId() == AccessibilityNodeInfo.ACTION_CLICK
                && string(R.string.rows_open_row).contentEquals(action.getLabel())));
        assertEquals(string(R.string.rows_number_open, 2, 2),
            mScreen.view(R.id.number).getContentDescription());
        assertEquals(string(R.string.rows_remove_number, 2),
            mScreen.view(R.id.remove).getContentDescription());
    }

    @Test
    public void tap_opensARow_withoutTheCursor_andTheHeadClosesIt() {
        mScreen.type("Milk", "1");
        mScreen.add("Bus", "2");
        mScreen.openRow(1);
        assertEquals("Milk", mScreen.text(R.id.title));
        assertFalse(isTyping());
        assertEquals("Bus", mScreen.closedText(2, R.id.closed_title));
        mScreen.tap(R.id.number);
        assertNull(mScreen.draft().open());
        assertFalse(mScreen.isShown(R.id.open_row));
        assertEquals("Milk", mScreen.closedText(1, R.id.closed_title));
        assertEquals("Milk", rows().get(0).title);
        mScreen.add("Tea", "3");
        assertEquals(3, rows().size());
        saveAndWait();
        RowsScreen.assertStored(mTrip, "Tea", "Bus", "Milk");
    }

    @Test
    public void picksInTheListsGoOnlyToTheOpenRow() {
        mScreen.type("Milk", "1");
        mScreen.tap(R.id.category);
        Taps.pick(mScreen.fragment(), "Groceries");
        mScreen.add("Bus", "2");
        mScreen.tap(R.id.category);
        Taps.pick(mScreen.fragment(), "Travel");
        LocalDate day = LocalDate.now().minusDays(3);
        Taps.pickDate(mScreen.fragment(), mScreen.view(R.id.date), day);
        assertEquals("Groceries", category(0));
        assertEquals("Travel", category(1));
        assertEquals(LocalDate.now(), date(0));
        assertEquals(day, date(1));
        mScreen.tap(R.id.add_row);
        assertEquals("copied", day, date(2));
        assertEquals("not copied", null, rows().get(2).labels.category());
    }

    private LocalDate date(int index) {
        return Objects.requireNonNull(rows().get(index).date()).toLocalDate();
    }

    private String category(int index) {
        UUID id = rows().get(index).labels.category();
        for (Category category : BuiltInLabels.CATEGORIES) {
            if (category.id.equals(id)) return category.name;
        }
        return null;
    }

    @Test
    public void deletedCategory_isNotSetAnyMore() {
        mScreen.type("Milk", "1");
        mScreen.tap(R.id.category);
        Taps.pick(mScreen.fragment(), "Groceries");
        mScreen.add("Bus", "2");
        assertTrue(mScreen.closedText(1, R.id.closed_detail).contains("Groceries"));
        ExpenseRepository.getInstance().deleteCategory(
            BuiltInLabels.CATEGORIES.get(1).id, done -> {});
        Screens.waitUntil(() -> !mScreen.closedText(1, R.id.closed_detail).contains("Groceries"));
        saveAndWait();
        for (Expense expense : RowsScreen.stored(mTrip)) assertNull(expense.categoryId);
        assertEquals(2, RowsScreen.stored(mTrip).size());
    }

    @Test
    public void datesOutsideTheMonth_areAllowed_andSaid() {
        mScreen.tap(R.id.close);
        YearMonth month = YearMonth.now();
        GroupResult added = Await.result(done ->
            ExpenseRepository.getInstance().addMonthGroup(month, done));
        Await.value(ExpenseRepository.getInstance().getGroup(added.group.id), Objects::nonNull);
        mScreen = RowsScreen.open(Screens.open(), added.group.id, added.group.name);
        String outside = string(R.string.rows_outside_month, added.group.name);
        mScreen.type("Milk", "1");
        assertFalse(mScreen.isShown(R.id.outside));
        Taps.pickDate(mScreen.fragment(), mScreen.view(R.id.date),
            month.minusMonths(1).atDay(5));
        assertTrue(mScreen.isShown(R.id.outside));
        assertEquals(outside, mScreen.text(R.id.outside));
        mScreen.tap(R.id.number);
        assertEquals(outside, mScreen.closedText(1, R.id.closed_outside));
        saveAndWait();
        assertEquals(1, RowsScreen.stored(added.group.id).size());
    }

    // Removing

    @Test
    public void removedRow_comesBack_closedAndAtItsPlace() {
        mScreen.type("Milk", "1");
        mScreen.add("Bus", "2");
        mScreen.add("Tea", "3");
        mScreen.openRow(2);
        mScreen.tap(R.id.remove);
        assertNull("no other opens", mScreen.draft().open());
        assertFalse(isTyping());
        assertEquals("Tea", mScreen.closedText(2, R.id.closed_title));
        assertEquals(string(R.string.rows_removed, 2), Taps.message(mScreen.activity));
        mScreen.openRow(2);
        assertEquals("the numbers move up", string(R.string.rows_number, 2),
            mScreen.text(R.id.number));
        Taps.messageButton(mScreen.activity).performClick();
        Screens.settle();
        assertEquals("Bus", mScreen.closedText(2, R.id.closed_title));
        assertEquals("the open one stays open", "Tea", mScreen.text(R.id.title));
        assertEquals(string(R.string.rows_number, 3), mScreen.text(R.id.number));
        Screens.waitUntil(() -> Taps.snackbar(mScreen.activity) == null
            || !Taps.snackbar(mScreen.activity).isShown());
        saveAndWait();
        RowsScreen.assertStored(mTrip, "Tea", "Bus", "Milk");
    }

    @Test
    public void removingTheOnlyRow_leavesAnEmptyOne_andAnEmptyOneGoesSilently() {
        mScreen.type("Milk", "1");
        mScreen.tap(R.id.remove);
        assertEquals(1, rows().size());
        assertEquals("", mScreen.text(R.id.title));
        assertEquals("", mScreen.text(R.id.amount));
        assertTrue(mScreen.isShown(R.id.open_row));
        assertFalse(mScreen.view(R.id.save).isEnabled());
        Taps.messageButton(mScreen.activity).performClick();
        Screens.settle();
        assertEquals(1, rows().size());
        assertEquals("Milk", mScreen.closedText(1, R.id.closed_title));
        mScreen.tap(R.id.add_row);
        mScreen.tap(R.id.remove);
        assertEquals(1, rows().size());
        assertNull(mScreen.viewModel().message.getValue());
    }

    /** The second tap of a double tap removes the empty row that has just come. */
    @Test
    public void removingTheOnlyRowTwice_undoLeavesOnlyThatOne() {
        mScreen.type("Milk", "1");
        Taps.twice(mScreen.view(R.id.remove));
        assertEquals(1, mScreen.draft().rows().size());
        Taps.messageButton(mScreen.activity).performClick();
        Screens.settle();
        assertEquals(1, mScreen.draft().rows().size());
        assertEquals("Milk", mScreen.draft().rows().get(0).title);
    }

    @Test
    public void messageAboutIncompleteRows_isAboutThoseThatWereMarked() {
        mScreen.type("", "1");
        mScreen.add("", "2");
        mScreen.tap(R.id.save);
        String message = "2 expenses need attention. Nothing was saved.";
        assertEquals(message, Taps.message(mScreen.activity));
        // One that is only being typed has nothing to do with it.
        mScreen.tap(R.id.add_row);
        mScreen.type(R.id.title, "Soap");
        assertEquals(message, Taps.message(mScreen.activity));
        mScreen.openRow(2);
        mScreen.type(R.id.title, "Bus");
        assertNull(Taps.snackbar(mScreen.activity));
        // The other one is still marked.
        assertTrue(mScreen.draft().rows().get(0).isMarked());
    }

    @Test
    public void screenReader_canRemoveAClosedRow() {
        mScreen.type("Milk", "1");
        mScreen.add("Bus", "2");
        View row = mScreen.closed(1);
        AccessibilityNodeInfo.AccessibilityAction remove = row.createAccessibilityNodeInfo()
            .getActionList().stream()
            .filter(action -> string(R.string.rows_remove).equals(String.valueOf(action.getLabel())))
            .findFirst().orElseThrow(AssertionError::new);
        assertTrue(row.performAccessibilityAction(remove.getId(), null));
        Screens.settle();
        assertEquals(1, rows().size());
        assertEquals("Bus", mScreen.text(R.id.title));
        assertEquals(string(R.string.rows_number, 1), mScreen.text(R.id.number));
        assertEquals(NEXT, mScreen.keyOf(R.id.title));
    }

    // Saving

    /** Example E2. */
    @Test
    public void e2_incompleteRow_opens_andNothingIsSaved() {
        mScreen.type("Milk", "45.50+12");
        mScreen.add("", "30");
        mScreen.add("Tea", "20");
        mScreen.tap(R.id.save);
        assertEquals(string(R.string.rows_number, 2), mScreen.text(R.id.number));
        assertEquals(string(R.string.title_missing), error(R.id.title_layout));
        assertTrue(mScreen.view(R.id.title).hasFocus());
        assertEquals(plural(R.plurals.rows_need_attention, 1), Taps.message(mScreen.activity));
        assertTrue(RowsScreen.stored(mTrip).isEmpty());
        mScreen.type(R.id.title, "Bus");
        assertEquals("", error(R.id.title_layout));
        saveAndWait();
        RowsScreen.assertStored(mTrip, "Tea", "Bus", "Milk");
    }

    @Test
    public void severalIncompleteRows_areMarked_theFirstOneOpens() {
        mScreen.type("Milk", "1");
        mScreen.add("Bus", "0");
        mScreen.add("Tea", "");
        mScreen.tap(R.id.save);
        assertEquals(plural(R.plurals.rows_need_attention, 2), Taps.message(mScreen.activity));
        assertEquals(string(R.string.amount_zero), error(R.id.amount_layout));
        assertTrue(mScreen.view(R.id.amount).hasFocus());
        int quiet = ((TextView) mScreen.closed(1).findViewById(R.id.missing)).getCurrentTextColor();
        int red = ((TextView) mScreen.closed(3).findViewById(R.id.missing)).getCurrentTextColor();
        assertTrue(quiet != red);
        mScreen.type(R.id.amount, "2");
        mScreen.openRow(3);
        assertEquals("not the error of the row before", "", error(R.id.amount_layout));
        assertEquals("", mScreen.closedText(2, R.id.missing));
        mScreen.type(R.id.amount, "3");
        saveAndWait();
        assertEquals(3, RowsScreen.stored(mTrip).size());
    }

    @Test
    public void ifSavingFails_everythingStays_andTheNextTryWorks() {
        mScreen.type("Milk", "1");
        mScreen.add("Bus", "2");
        mDatabase.getOpenHelper().getWritableDatabase().execSQL("CREATE TRIGGER fail BEFORE INSERT "
            + "ON expenses WHEN NEW.title = 'Bus' BEGIN SELECT RAISE(ABORT, 'test'); END");
        mScreen.tap(R.id.save);
        assertEquals(string(R.string.save_failed), Taps.message(mScreen.activity));
        Screens.waitUntil(() -> mScreen.view(R.id.save).isEnabled());
        assertTrue(RowsScreen.stored(mTrip).isEmpty());
        assertEquals("Bus", mScreen.text(R.id.title));
        assertTrue(mScreen.view(R.id.title).isEnabled());
        mDatabase.getOpenHelper().getWritableDatabase().execSQL("DROP TRIGGER fail");
        saveAndWait();
        RowsScreen.assertStored(mTrip, "Bus", "Milk");
    }

    @Test
    public void whileSaving_nothingCanBeChanged() {
        mScreen.type("Milk", "1");
        mScreen.add("Bus", "2");
        mScreen.view(R.id.save).performClick(); // the answer needs the main thread
        for (int id : new int[] {R.id.title, R.id.amount, R.id.date, R.id.category, R.id.remove,
            R.id.add_row, R.id.save, R.id.add_receipt, R.id.number}) {
            assertFalse(mContext.getResources().getResourceEntryName(id),
                mScreen.view(id).isEnabled());
        }
        assertFalse(mScreen.closed(1).isEnabled());
        mScreen.view(R.id.close).performClick();
        assertFalse("does not ask", mScreen.fragment().getChildFragmentManager()
            .getFragments().stream().anyMatch(f -> f instanceof ConfirmDialog));
        mScreen.waitUntilClosed();
        assertEquals(2, RowsScreen.stored(mTrip).size());
    }

    // Leaving

    @Test
    public void leaving_asks_onlyIfThereIsSomethingToLose() {
        mScreen.type("Milk", "1");
        mScreen.type("", "");
        mScreen.tap(R.id.add_row);
        mScreen.tap(R.id.close);
        assertTrue(mScreen.isClosed());

        mScreen.tapAddSeveral();
        mScreen.type("Milk", "1");
        mScreen.add("Bus", "");
        mScreen.fragment().requireDialog().onBackPressed();
        AlertDialog question = (AlertDialog) Taps.dialogOf(mScreen.fragment()).requireDialog();
        assertEquals(plural(R.plurals.rows_discard, 2), ((TextView) question.findViewById(
            androidx.appcompat.R.id.alertTitle)).getText().toString());
        assertEquals(string(R.string.rows_discard_message),
            ((TextView) question.findViewById(android.R.id.message)).getText().toString());
        question.getButton(AlertDialog.BUTTON_NEGATIVE).performClick();
        Screens.settle();
        assertEquals("Bus", mScreen.text(R.id.title));
        mScreen.tap(R.id.close);
        Taps.confirm(mScreen.fragment());
        assertTrue(mScreen.isClosed());
        assertTrue(RowsScreen.stored(mTrip).isEmpty());
        assertTrue(Screens.screen(mScreen.activity) instanceof ExpensesFragment);
    }

    // The group

    @Test
    public void ifTheGroupIsDeleted_theRowsStay_andGoToAnother() {
        UUID food = Screens.addGroup("Food");
        mScreen.type("Milk", "1");
        mScreen.add("Bus", "2");
        LocalDateTime date = rows().get(0).date();
        ExpenseRepository.getInstance().deleteGroup(mTrip, token -> {});
        Screens.waitUntil(() -> mScreen.isShown(R.id.group_gone));
        assertFalse(mScreen.view(R.id.save).isEnabled());
        assertTrue("typing goes on", mScreen.view(R.id.title).isEnabled());
        mScreen.recreate();
        assertTrue(mScreen.isShown(R.id.group_gone));
        assertEquals("Bus", mScreen.text(R.id.title));
        mScreen.tap(R.id.choose_group);
        Taps.pick(mScreen.fragment(), "Food");
        Screens.waitUntil(() -> mScreen.view(R.id.save).isEnabled());
        assertFalse(mScreen.isShown(R.id.group_gone));
        assertEquals(string(R.string.rows_heading, "Food"), mScreen.text(R.id.heading));
        assertEquals(date, rows().get(0).date());
        saveAndWait();
        RowsScreen.assertStored(food, "Bus", "Milk");
        Screens.waitUntil(
            () -> Screens.screen(mScreen.activity) instanceof GroupsFragment);
        assertEquals(plural(R.plurals.rule_expenses_added, 2), Taps.message(mScreen.activity));
    }

    @Test
    public void ifTheGroupIsDeleted_leavingTheRows_leavesTheGroupToo() {
        ExpenseRepository.getInstance().deleteGroup(mTrip, token -> {});
        Screens.waitUntil(() -> mScreen.isShown(R.id.group_gone));
        mScreen.tap(R.id.close);
        Screens.waitUntil(
            () -> Screens.screen(mScreen.activity) instanceof GroupsFragment);
    }
}
