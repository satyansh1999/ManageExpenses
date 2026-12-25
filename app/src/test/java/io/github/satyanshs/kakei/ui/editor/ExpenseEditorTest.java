package io.github.satyanshs.kakei.ui.editor;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.database.Cursor;
import android.graphics.Rect;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.TextView;

import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.Fragment;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.work.testing.WorkManagerTestInitHelper;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputLayout;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.GraphicsMode;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import io.github.satyanshs.kakei.MainActivity;
import io.github.satyanshs.kakei.NavGraphDirections;
import io.github.satyanshs.kakei.R;
import io.github.satyanshs.kakei.data.database.BuiltInLabels;
import io.github.satyanshs.kakei.data.database.ExpenseDatabase;
import io.github.satyanshs.kakei.data.model.Category;
import io.github.satyanshs.kakei.data.model.Expense;
import io.github.satyanshs.kakei.data.model.RecurringRule;
import io.github.satyanshs.kakei.data.repository.ExpenseRepository;
import io.github.satyanshs.kakei.data.repository.GroupResult;
import io.github.satyanshs.kakei.data.repository.RecurringResult;
import io.github.satyanshs.kakei.data.repository.UndoToken;
import io.github.satyanshs.kakei.logic.time.Months;
import io.github.satyanshs.kakei.testing.Await;
import io.github.satyanshs.kakei.testing.Screens;
import io.github.satyanshs.kakei.testing.Taps;
import io.github.satyanshs.kakei.ui.common.AddTick;
import io.github.satyanshs.kakei.ui.common.Ui;

/** Adding, editing, duplicating, moving and deleting one expense. */
@RunWith(AndroidJUnit4.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ExpenseEditorTest {
    @Rule public final Screens screens = new Screens();

    private static final LocalDateTime DATE = LocalDateTime.of(2026, 2, 14, 12, 30, 15);
    private static final Category FOOD = BuiltInLabels.CATEGORIES.get(0);
    private static final Category TRAVEL = BuiltInLabels.CATEGORIES.get(2);

    private ExpenseRepository mRepository;
    private MainActivity mActivity;
    private UUID mTrip;

    @Before
    public void openApp() {
        mRepository = ExpenseRepository.getInstance();
        mTrip = Screens.addGroup("Goa trip");
        mActivity = Screens.open();
    }

    // Amount

    @Test
    public void sums_areWorkedOutWhileTyping_andSavedRounded() {
        openNew(mTrip);
        assertTrue(view(R.id.amount).hasFocus());
        assertEquals(View.VISIBLE, view(R.id.keys).getVisibility());
        view(R.id.title).requestFocus();
        type(R.id.title, "Dinner");
        assertEquals(View.GONE, view(R.id.keys).getVisibility());
        view(R.id.amount).requestFocus();
        append("100");
        assertNull(helper());
        view(R.id.key_plus).performClick();
        assertEquals("100+", text(R.id.amount));
        assertEquals(" ", helper());
        view(R.id.key_open).performClick();
        append("10");
        view(R.id.key_minus).performClick();
        append("5");
        view(R.id.key_close).performClick();
        view(R.id.key_multiply).performClick();
        append("2");
        view(R.id.key_divide).performClick();
        append("3");
        assertEquals("100+(10\u22125)\u00D72\u00F73", text(R.id.amount));
        assertEquals("= ₹103.33", helper());
        Screens.picture(mActivity, "sum");
        mActivity = Screens.recreate();
        assertEquals("100+(10\u22125)\u00D72\u00F73", text(R.id.amount));
        assertEquals("= ₹103.33", helper());
        assertEquals(View.VISIBLE, view(R.id.keys).getVisibility());
        Taps.twice(view(R.id.save));
        assertClosed();
        assertEquals(10_333, only().amountMinor);
    }

    @Test
    public void aKey_replacesWhatIsSelected() {
        openNew(mTrip);
        type(R.id.amount, "12345");
        ((EditText) view(R.id.amount)).setSelection(4, 2);
        view(R.id.key_plus).performClick();
        assertEquals("12+5", text(R.id.amount));
        assertEquals("= ₹17.00", helper());
    }

    @Test
    public void wrongAmounts_haveClearErrors() {
        openNew(mTrip);
        type(R.id.title, "Dinner");
        assertAmountError("", "Enter an amount");
        assertAmountError("12+", "The sum is not finished");
        Screens.picture(mActivity, "sum_unfinished");
        assertAmountError("12/0", "A sum cannot divide by zero");
        assertAmountError("0", "Enter an amount other than zero");
        assertAmountError("8-8", "Enter an amount other than zero");
        assertAmountError("1,20,000", "Enter a number or a sum, such as 120+35");
        assertAmountError("999999999*9", "Enter an amount up to ₹999,999,999.99");
        type(R.id.title, "");
        save();
        assertEquals("Enter a title", error(R.id.title_layout));
        assertEquals(0, expenses(mTrip).size());
    }

    /** From versions without checks. It must be possible to give them a category. */
    @Test
    public void anOldExpense_withoutTitle_andWithANegativeAmount_canGetACategory() {
        UUID id = add(mTrip, "", -500, null, null);
        openExisting(id);
        assertEquals("-5.00", text(R.id.amount));
        choose(R.id.category, "Food");
        save();
        assertClosed();
        assertEquals(-500, only().amountMinor);
        assertEquals(FOOD.id, only().categoryId);
        openExisting(id);
        assertAmountError("0", "Enter an amount other than zero");
    }

    /** For example a refund. It lowers the totals. */
    @Test
    public void negativeAmounts_canBeTypedAndChanged() {
        add(mTrip, "Hotel", 10_000, null, null);
        openNew(mTrip);
        type(R.id.title, "Refund");
        view(R.id.amount).requestFocus();
        view(R.id.key_minus).performClick();
        append("25.5");
        assertNull(helper()); // a plain number, not a sum
        save();
        assertClosed();
        Expense refund = expenses(mTrip).stream()
            .filter(expense -> expense.title.equals("Refund")).findFirst().get();
        assertEquals(-2_550, refund.amountMinor);
        assertEquals(7_450L, (long) Await.value(mRepository.getOverallTotal()));
        openExisting(refund.id);
        assertEquals("-25.50", text(R.id.amount));
        type(R.id.amount, "5-8");
        assertEquals("= -₹3.00", helper());
        save();
        assertClosed();
        assertEquals(9_700L, (long) Await.value(mRepository.getOverallTotal()));
    }

    // The chips

    /** They show only the values; what they are is for TalkBack. */
    @Test
    public void chips_showValues_andSayWhatTheyAre() {
        openNew(mTrip);
        assertFalse(view(R.id.heading).isShown());
        assertTrue(view(R.id.add_note).isShown());
        assertChip(R.id.category, "Category", "Category: Not set");
        assertChip(R.id.type, "Type", "Type: Not set");
        assertChip(R.id.group, "Goa trip", "Group: Goa trip");
        choose(R.id.category, "Food");
        assertChip(R.id.category, "Food", "Category: Food");
        assertChip(R.id.type, "Need", "Type: Need");
        LocalDateTime now = LocalDateTime.now();
        assertChip(R.id.date, "Today", "Date: " + Ui.formatDate(mActivity, now));
        Taps.pickDate(screen(), view(R.id.date), now.toLocalDate().minusDays(1));
        String yesterday = Ui.formatDate(mActivity, now.minusDays(1));
        assertChip(R.id.date, yesterday, "Date: " + yesterday);
    }

    private void assertChip(int id, String text, String description) {
        TextView chip = (TextView) view(id);
        assertEquals(text, chip.getText().toString());
        assertEquals(description, chip.getContentDescription().toString());
    }

    // Category and type

    @Test
    public void category_bringsItsType_unlessChosenByHand_andSurvivesRotation() {
        openNew(mTrip);
        assertEquals("Category: Not set", text(R.id.category));
        choose(R.id.category, "Food");
        assertEquals("Type: Need", text(R.id.type));
        choose(R.id.type, "Want");
        choose(R.id.category, "Groceries");
        assertEquals("Type: Want", text(R.id.type));
        type(R.id.title, "Dinner");
        type(R.id.amount, "12.5");
        mActivity = Screens.recreate();
        Screens.waitUntil(() -> text(R.id.category).equals("Category: Groceries"));
        assertEquals("Type: Want", text(R.id.type));
        choose(R.id.category, "Not set");
        choose(R.id.type, "Savings/Investment");
        save();
        assertClosed();
        assertNull(only().categoryId);
        assertEquals(BuiltInLabels.SAVINGS, only().typeId);
    }

    @Test
    public void editing_showsCategoryAndType_andKeepsWhatIsNotChanged() {
        UUID id = add(mTrip, "Lunch", 1_250, FOOD.id, BuiltInLabels.WANT);
        openExisting(id);
        Screens.waitUntil(() -> text(R.id.category).equals("Category: Food"));
        assertEquals("Type: Want", text(R.id.type));
        Screens.picture(mActivity, "edit_expense");
        type(R.id.title, "Dinner");
        save();
        assertClosed();
        assertEquals(new Expense(id, mTrip, "Dinner", DATE, 1_250, FOOD.id, BuiltInLabels.WANT),
            only());
    }

    // Suggestions

    @Test
    public void suggestions_fillInWhatIsMissing() {
        add(mTrip, "Lunch", 1_250, FOOD.id, BuiltInLabels.NEED);
        add(mTrip, "Launderette", 700, null, null);
        openNew(mTrip);
        view(R.id.title).requestFocus();
        type(R.id.title, "l");
        Screens.waitUntil(() -> suggestions().getChildCount() == 2);
        assertEquals(View.VISIBLE, view(R.id.suggestions_card).getVisibility());
        Screens.picture(mActivity, "suggestions");
        View lunch = (View) Taps.find(suggestions(), "Lunch").getParent().getParent();
        lunch.performClick();
        lunch.performClick();
        Screens.settle();
        assertEquals("Lunch", text(R.id.title));
        assertEquals("12.50", text(R.id.amount));
        assertEquals("Category: Food", text(R.id.category));
        assertEquals("Type: Need", text(R.id.type));
        assertTrue(view(R.id.amount).hasFocus());
        assertEquals(View.GONE, view(R.id.suggestions_card).getVisibility());
        mActivity = Screens.recreate();
        view(R.id.title).requestFocus();
        Screens.settle();
        assertEquals(View.GONE, view(R.id.suggestions_card).getVisibility());
    }

    @Test
    public void suggestions_keepAnAmount_andGoWithTheText() {
        add(mTrip, "Lunch", 1_250, null, null);
        openNew(mTrip);
        type(R.id.amount, "3");
        choose(R.id.category, "Travel");
        view(R.id.title).requestFocus();
        type(R.id.title, "LUN");
        Screens.waitUntil(() -> suggestions().getChildCount() == 1);
        type(R.id.title, "LUNA");
        Screens.waitUntil(() -> view(R.id.suggestions_card).getVisibility() == View.GONE);
        type(R.id.title, "Lunc");
        Screens.waitUntil(() -> suggestions().getChildCount() == 1);
        type(R.id.amount, "12+3");
        suggestions().getChildAt(0).performClick();
        assertEquals("Lunch", text(R.id.title));
        assertEquals("12+3", text(R.id.amount));
        assertTrue("the amount is done", view(R.id.title).hasFocus());
        assertEquals(View.GONE, view(R.id.suggestions_card).getVisibility());
        assertEquals("the suggestion has none", "Category: Travel", text(R.id.category));
        save();
        assertClosed();
        assertEquals(1_500, expenses(mTrip).get(0).amountMinor);
    }

    /** By the key of the keyboard; the Tab key passes the categories. */
    @Test
    public void next_goesFromTheAmountToTheTitle() {
        openNew(mTrip);
        press(R.id.amount);
        assertTrue(view(R.id.title).hasFocus());
        assertEquals(EditorInfo.IME_ACTION_DONE, actionOf(R.id.title));
        save();
        assertEquals("Enter an amount", error(R.id.amount_layout));
        assertEquals("Enter a title", error(R.id.title_layout));
        assertTrue("the first one", view(R.id.amount).hasFocus());
    }

    private void press(int id) {
        ((TextView) view(id)).onEditorAction(actionOf(id));
        Screens.settle();
    }

    private int actionOf(int id) {
        return ((TextView) view(id)).getImeOptions() & EditorInfo.IME_MASK_ACTION;
    }

    // The usual categories

    @Test
    public void usualCategories_areOneTapAway_andBringTheirType() {
        add(mTrip, "Taxi", 100, TRAVEL.id, null);
        add(mTrip, "Lunch", 100, FOOD.id, null);
        add(mTrip, "Dinner", 100, FOOD.id, null);
        openNew(mTrip);
        Screens.waitUntil(() -> chips().getChildCount() == 2);
        assertUsual("Food", "Travel");
        assertChip(R.id.category, "All…", "Category: Not set");
        Taps.twice(chips().getChildAt(1)); // chosen, and taken back
        assertChip(R.id.category, "All…", "Category: Not set");
        chips().getChildAt(0).performClick();
        chips().getChildAt(1).performClick();
        chips().getChildAt(0).performClick();
        assertChip(R.id.category, "All…", "Category: Food");
        assertEquals("Type: Need", text(R.id.type));
        assertUsual("[Food]", "Travel");

        choose(R.id.category, "Groceries"); // from the list of all
        assertUsual("[Groceries]", "Food", "Travel");
        mActivity = Screens.recreate();
        Screens.waitUntil(() -> chips().getChildCount() == 3);
        assertUsual("[Groceries]", "Food", "Travel");
        chips().getChildAt(2).performClick();
        assertUsual("Groceries", "Food", "[Travel]");
        type(R.id.title, "Bus");
        type(R.id.amount, "3");
        save();
        assertClosed();
        assertEquals(TRAVEL.id, expenses(mTrip).get(0).categoryId);
    }

    private ViewGroup chips() {
        return (ViewGroup) view(R.id.usual_category_chips);
    }

    /** @param names the chosen one in brackets */
    private void assertUsual(String... names) {
        List<String> shown = new ArrayList<>();
        for (int i = 0; i < chips().getChildCount(); i++) {
            MaterialButton chip = (MaterialButton) chips().getChildAt(i);
            shown.add(chip.isChecked() ? "[" + chip.getText() + "]" : chip.getText().toString());
        }
        assertEquals(List.of(names), shown);
    }

    // Flexible spending

    @Test
    public void flexible_followsTheLabels_untilItIsChosen() {
        openNew(mTrip);
        type(R.id.title, "Checkup");
        type(R.id.amount, "3");
        assertFlexible(true, "On until a type or category says otherwise");
        choose(R.id.category, "Health");
        assertFlexible(false, "Chosen by its category: Health");
        choose(R.id.type, "Want");
        assertFlexible(true, "Chosen by its type: Want");
        view(R.id.flexible).performClick();
        assertFlexible(false, "Set by you");
        mActivity = Screens.restart();
        Screens.waitUntil(() -> view(R.id.save).isEnabled());
        assertFlexible(false, "Set by you");
        save();
        assertClosed();
        assertEquals(false, only().flexible);

        openExisting(only().id);
        assertFlexible(false, "Set by you");
        view(R.id.flexible).performClick(); // as the app has it
        assertFlexible(true, "Chosen by its type: Want");
        save();
        assertClosed();
        assertNull(only().flexible);
    }

    @Test
    public void flexible_isOffForARecurringExpense() {
        WorkManagerTestInitHelper.initializeTestWorkManager(ApplicationProvider.getApplicationContext());
        UUID id = add(mTrip, "Gym", 500, null, null);
        RecurringRule rule = Await.result(c -> repository().loadNewRuleFrom(id, c));
        Await.<RecurringResult>result(c -> repository().addRuleFrom(id, rule, c));
        openExisting(id);
        assertFlexible(false, "Off because it is a recurring expense");
    }

    private static ExpenseRepository repository() {
        return ExpenseRepository.getInstance();
    }

    private void assertFlexible(boolean isOn, String reason) {
        Screens.waitUntil(() -> reason.equals(text(R.id.flexible_reason)));
        assertEquals(isOn, ((CompoundButton) view(R.id.flexible)).isChecked());
    }

    // For the list below

    @Test
    public void onlyNewExpenses_areToldToTheListBelow() {
        openNew(mTrip);
        type(R.id.title, "Bus");
        type(R.id.amount, "3");
        save();
        assertClosed();
        UUID bus = only().id;
        assertTrue(isTickShown());
        Screens.pass(1_100);
        assertFalse(isTickShown());
        openExisting(bus);
        type(R.id.amount, "4");
        save();
        assertClosed();
        assertFalse(isTickShown());
        openExisting(bus);
        view(R.id.duplicate).performClick();
        save();
        assertClosed();
        assertEquals(2, expenses(mTrip).size());
        assertTrue(isTickShown());
    }

    /** With which the screen below says that it was told. */
    private boolean isTickShown() {
        return AddTick.isShownOn(mActivity.findViewById(R.id.add));
    }

    @Test
    public void openingAnExpense_suggestsNothing() {
        openExisting(add(mTrip, "Lunch", 1_250, null, null));
        view(R.id.title).requestFocus();
        Screens.settle();
        assertEquals(View.GONE, view(R.id.suggestions_card).getVisibility());
    }

    // Date and group

    @Test
    public void newExpense_getsADateInsideTheMonth() {
        YearMonth now = YearMonth.now();
        UUID past = month(now.minusMonths(2));
        UUID future = month(now.plusMonths(2));
        assertEquals(now.minusMonths(2).atEndOfMonth(), dateOfNew(past));
        assertEquals(now.plusMonths(2).atDay(1), dateOfNew(future));
        assertEquals(LocalDate.now(), dateOfNew(month(now)));
        assertEquals(LocalDate.now(), dateOfNew(mTrip));
    }

    private LocalDate dateOfNew(UUID group) {
        openNew(group);
        type(R.id.title, "Dinner");
        type(R.id.amount, "1");
        save();
        assertClosed();
        return expenses(group).get(0).date.toLocalDate();
    }

    @Test
    public void anotherGroup_forANewExpense_changesItsDate_butNotOneChosenByHand() {
        YearMonth past = YearMonth.now().minusMonths(2);
        UUID group = month(past);
        openNew(mTrip);
        String today = text(R.id.date);
        choose(R.id.group, Months.format(past));
        Screens.waitUntil(() -> !text(R.id.date).equals(today));
        assertEquals("Group: " + Months.format(past), text(R.id.group));
        String lastDay = text(R.id.date);
        Taps.twice(view(R.id.date));
        Taps.confirmDate(screen());
        choose(R.id.group, "Goa trip");
        Screens.waitUntil(() -> text(R.id.group).equals("Group: Goa trip"));
        assertEquals(lastDay, text(R.id.date));
        assertEquals(0, expenses(group).size());
    }

    @Test
    public void move_keepsTheDate() {
        UUID other = month(YearMonth.of(2025, 5));
        UUID id = add(mTrip, "Lunch", 1_250, FOOD.id, BuiltInLabels.NEED);
        openExisting(id);
        choose(R.id.group, "May 2025");
        mActivity = Screens.recreate();
        Screens.waitUntil(() -> text(R.id.group).equals("Group: May 2025"));
        save();
        assertClosed();
        assertEquals(0, expenses(mTrip).size());
        assertEquals(new Expense(id, other, "Lunch", DATE, 1_250, FOOD.id, BuiltInLabels.NEED),
            expenses(other).get(0));
    }

    // Duplicate and delete

    @Test
    public void duplicate_isANewExpense_datedToday_savedOnlyWhenTold() {
        UUID id = add(mTrip, "Lunch", 1_250, FOOD.id, BuiltInLabels.WANT);
        openExisting(id);
        Taps.twice(view(R.id.duplicate));
        assertEquals("Duplicate expense", text(R.id.heading));
        assertEquals(View.GONE, view(R.id.delete).getVisibility());
        assertEquals(View.GONE, view(R.id.duplicate).getVisibility());
        Screens.waitUntil(() -> text(R.id.category).equals("Category: Food"));
        Screens.picture(mActivity, "duplicate");
        assertEquals(1, expenses(mTrip).size());
        mActivity = Screens.recreate();
        assertEquals("Duplicate expense", text(R.id.heading));
        type(R.id.amount, "13");
        Taps.twice(view(R.id.save));
        assertClosed();
        List<Expense> both = expenses(mTrip);
        assertEquals(2, both.size());
        assertEquals(LocalDate.now(), both.get(0).date.toLocalDate());
        assertEquals("Lunch", both.get(0).title);
        assertEquals(1_300, both.get(0).amountMinor);
        assertEquals(FOOD.id, both.get(0).categoryId);
        assertEquals(BuiltInLabels.WANT, both.get(0).typeId);
        assertNotEquals(id, both.get(0).id);
        assertEquals("the original", 1_250, both.get(1).amountMinor);
    }

    @Test
    public void duplicateFromASelection_keepsCategoryAndType() {
        UUID id = add(mTrip, "Taxi", 1_250, TRAVEL.id, BuiltInLabels.NEED);
        Ui.navigate(screen(), NavGraphDirections.editExpense(mTrip).setCopyOf(id));
        Screens.waitUntil(() -> view(R.id.save).isEnabled());
        assertEquals("Taxi", text(R.id.title));
        save();
        assertClosed();
        assertEquals(2, expenses(mTrip).size());
        assertEquals(TRAVEL.id, expenses(mTrip).get(0).categoryId);
        assertEquals(BuiltInLabels.NEED, expenses(mTrip).get(0).typeId);
    }

    @Test
    public void delete_canBeUndone() {
        UUID id = add(mTrip, "Lunch", 1_250, FOOD.id, BuiltInLabels.WANT);
        Expense before = only();
        openExisting(id);
        Taps.twice(view(R.id.delete));
        assertEquals("1 expense deleted", Taps.message(mActivity));
        assertClosed();
        assertEquals(0, expenses(mTrip).size());
        Taps.twice(Taps.messageButton(mActivity));
        Await.value(mRepository.getExpenses(mTrip), list -> list.equals(List.of(before)));
    }

    /** "Undo" brings back what is stored, not what was typed. */
    @Test
    public void delete_asksOnlyIfChangesWouldBeLost() {
        openExisting(add(mTrip, "Lunch", 1_250, FOOD.id, BuiltInLabels.WANT));
        type(R.id.title, "Dinner");
        Taps.twice(view(R.id.delete));
        assertTrue(Taps.hasDialog(screen()));
        assertEquals(1, expenses(mTrip).size());
        Taps.dialogOf(screen()).dismiss();
        Screens.settle();
        type(R.id.title, "Lunch");
        view(R.id.delete).performClick();
        assertClosed();
        assertEquals(0, expenses(mTrip).size());
    }

    // Failures

    @Test
    public void afterAFailure_theEditorStaysOpen_andSavingWorksAgain() {
        Screens.close();
        Context context = ApplicationProvider.getApplicationContext();
        ExpenseDatabase database = ExpenseDatabase.builder(context, null)
            .allowMainThreadQueries().build();
        ExpenseRepository.setInstance(
            new ExpenseRepository(context, database, LocalDateTime::now));
        mRepository = ExpenseRepository.getInstance();
        UUID trip = Screens.addGroup("Goa trip");
        // Not much, so that the few pages that are free do not suffice.
        try (Cursor c = database.query("PRAGMA page_count", null)) {
            c.moveToFirst();
            try (Cursor max = database.query("PRAGMA max_page_count = " + c.getLong(0), null)) {
                max.moveToFirst();
            }
        }
        for (int i = 0; i < 400; i++) Screens.addExpense(trip, "Filler " + i, DATE, 100);
        Screens.waitUntil(() -> mRepository.getFailure().getValue() != null);
        mRepository.failureShown();
        int before = expenses(trip).size();

        mActivity = Screens.open();
        openNew(trip);
        String title = new String(new char[200]).replace('\0', 'x');
        type(R.id.title, title);
        type(R.id.amount, "5");
        boolean failed = false;
        for (int i = 0; i < 40 && !failed; i++) { // until the last free space is used up
            save();
            Screens.waitUntil(() -> !(screen() instanceof ExpenseEditorFragment)
                || view(R.id.save).isEnabled());
            failed = screen() instanceof ExpenseEditorFragment;
            if (!failed) {
                openNew(trip);
                type(R.id.title, title);
                type(R.id.amount, "5");
                before++;
            }
        }
        assertTrue(failed);
        assertEquals(title, text(R.id.title));
        assertEquals(before, expenses(trip).size());
        try (Cursor max = database.query("PRAGMA max_page_count = 100000", null)) {
            max.moveToFirst();
        }
        save();
        assertClosed();
        assertEquals(before + 1, expenses(trip).size());
    }

    // Tight layouts

    @Test
    public void largeFont_andLandscape_withKeyboard() {
        add(mTrip, "Lunch", 1_250, FOOD.id, BuiltInLabels.NEED);
        for (String size : new String[] {Screens.PHONE, Screens.LANDSCAPE}) {
            for (float font : new float[] {1, 2}) {
                Screens.close();
                RuntimeEnvironment.setQualifiers(size);
                RuntimeEnvironment.setFontScale(font);
                mActivity = Screens.open();
                openNew(mTrip);
                String name = (font == 2 ? "large_font_" : "")
                    + (size.equals(Screens.LANDSCAPE) ? "landscape_" : "");
                view(R.id.amount).requestFocus();
                type(R.id.amount, "12+3.5");
                Screens.picture(mActivity, name + "expense_amount");
                assertTrue(view(R.id.key_plus).getHeight() >= dp(48));
                assertTrue(view(R.id.key_plus).getWidth() >= dp(48));
                view(R.id.title).requestFocus();
                type(R.id.title, "Lun");
                Screens.waitUntil(() -> suggestions().getChildCount() == 1);
                Screens.picture(mActivity, name + "expense_title");
            }
        }
    }

    /** The part that is left above the keyboard must show the amount, the keys and Save. */
    @Test
    public void withTheKeyboard_amountKeysAndSave_areVisible() {
        for (String size : new String[] {Screens.PHONE, Screens.LANDSCAPE}) {
            boolean landscape = size.equals(Screens.LANDSCAPE);
            Screens.close();
            RuntimeEnvironment.setQualifiers(size);
            mActivity = Screens.open();
            openNew(mTrip);
            view(R.id.amount).requestFocus();
            type(R.id.amount, "12+3.5");
            View window = ((DialogFragment) screen()).requireDialog().getWindow().getDecorView();
            int keyboard = dp(landscape ? 200 : 300);
            // With "adjust resize", Android reports the keyboard to the sheet like a system bar.
            ViewCompat.dispatchApplyWindowInsets(window, new WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, dp(24), 0, 0))
                .setInsets(WindowInsetsCompat.Type.navigationBars(),
                    Insets.of(0, 0, 0, keyboard)).build());
            Screens.settle();
            Screens.picture(mActivity, (landscape ? "landscape_" : "") + "expense_keyboard");
            for (int id : new int[] {R.id.amount, R.id.key_plus, R.id.save}) {
                Rect visible = new Rect();
                assertTrue(view(id).getGlobalVisibleRect(visible));
                // More for the text field: it counts its label and the result.
                assertTrue(size, visible.height() >= view(id).getHeight());
                assertTrue(size, visible.bottom <= window.getHeight() - keyboard);
            }
        }
    }

    @Test
    public void onASmallPhone_noButtonIsBroken() {
        for (int width : new int[] {320, 360}) {
            Screens.close();
            RuntimeEnvironment.setQualifiers("w" + width + "dp-h640dp-port-xhdpi");
            mActivity = Screens.open();
            openNew(mTrip);
            for (int id : new int[] {R.id.cancel, R.id.save}) {
                assertEquals(width + " dp", 1, ((TextView) view(id)).getLineCount());
            }
            View save = view(R.id.save);
            int[] place = new int[2];
            save.getLocationOnScreen(place);
            assertEquals("not moved", dp(width - 24), place[0] + save.getWidth());
            Screens.picture(mActivity, "expense_buttons_" + width);
        }
    }

    @Test
    public void whenItsGroupIsDeleted_theEditorCloses() {
        openNew(mTrip);
        type(R.id.title, "Dinner");
        Await.<UndoToken>result(done -> mRepository.deleteGroup(mTrip, done));
        assertClosed();
    }

    private int dp(int value) {
        return Math.round(value * mActivity.getResources().getDisplayMetrics().density);
    }

    // Helpers

    private UUID month(YearMonth month) {
        return Await.<GroupResult>result(done -> mRepository.addMonthGroup(month, done)).group.id;
    }

    private UUID add(UUID group, String title, long amount, UUID category, UUID type) {
        UUID id = UUID.randomUUID();
        Await.<Boolean>result(done -> mRepository.addExpense(
            new Expense(id, group, title, DATE, amount, category, type), done));
        return id;
    }

    private List<Expense> expenses(UUID group) {
        return Await.value(mRepository.getExpenses(group));
    }

    private Expense only() {
        List<Expense> expenses = expenses(mTrip);
        assertEquals(1, expenses.size());
        return expenses.get(0);
    }

    private Fragment screen() {
        return Screens.screen(mActivity);
    }

    private void openNew(UUID group) {
        Ui.navigate(screen(), NavGraphDirections.editExpense(group));
        Screens.waitUntil(() -> view(R.id.save).isEnabled());
    }

    private void openExisting(UUID id) {
        Ui.navigate(screen(), NavGraphDirections.editExpense(mTrip).setExpenseId(id));
        Screens.waitUntil(() -> view(R.id.save).isEnabled());
    }

    private void choose(int field, String name) {
        Screens.settle();
        view(field).performClick();
        Taps.pick(screen(), name);
        assertFalse(Taps.hasDialog(screen()));
    }

    private void save() {
        view(R.id.save).performClick();
        Screens.settle();
    }

    private void assertClosed() {
        Screens.waitUntil(() -> !(screen() instanceof ExpenseEditorFragment));
    }

    private View view(int id) {
        return screen().requireView().findViewById(id);
    }

    private String text(int id) {
        return Screens.textOf(view(id));
    }

    private void type(int field, String text) {
        ((TextView) view(field)).setText(text);
        Screens.settle();
    }

    /** As the keyboard does it, through the filter of the field. */
    private void append(String text) {
        ((EditText) view(R.id.amount)).append(text);
        Screens.settle();
    }

    private ViewGroup suggestions() {
        return (ViewGroup) view(R.id.suggestions);
    }

    private String helper() {
        CharSequence text = ((TextInputLayout) view(R.id.amount_layout)).getHelperText();
        return text == null ? null : text.toString();
    }

    private String error(int layout) {
        CharSequence text = ((TextInputLayout) view(layout)).getError();
        return text == null ? null : text.toString();
    }

    private void assertAmountError(String amount, String error) {
        type(R.id.amount, amount);
        assertNull(error(R.id.amount_layout));
        save();
        assertEquals(error, error(R.id.amount_layout));
    }
}
