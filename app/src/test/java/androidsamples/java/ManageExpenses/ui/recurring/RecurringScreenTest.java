package androidsamples.java.ManageExpenses.ui.recurring;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.view.View;
import android.widget.EditText;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.work.testing.WorkManagerTestInitHelper;

import com.google.android.material.textfield.TextInputLayout;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowToast;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.NavGraphDirections;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.database.BuiltInLabels;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.ExpenseGroup;
import androidsamples.java.ManageExpenses.data.model.ExpenseItem;
import androidsamples.java.ManageExpenses.data.model.RecurringItem;
import androidsamples.java.ManageExpenses.data.model.RecurringRule;
import androidsamples.java.ManageExpenses.data.model.RecurringRule.Unit;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.data.repository.GroupResult;
import androidsamples.java.ManageExpenses.data.repository.RecurringResult;
import androidsamples.java.ManageExpenses.data.repository.UndoToken;
import androidsamples.java.ManageExpenses.logic.time.Months;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.testing.Taps;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.expenses.ExpensesFragment;
import androidsamples.java.ManageExpenses.ui.groups.GroupsFragmentDirections;
import androidsamples.java.ManageExpenses.ui.theme.ColourTheme;
import androidsamples.java.ManageExpenses.ui.theme.ThemePrefs;

/** The list and the editor of recurring expenses, "Repeat" and "Delete all". */
@RunWith(AndroidJUnit4.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class RecurringScreenTest {
    @Rule public final Screens screens = new Screens();

    private static final UUID RENT = BuiltInLabels.CATEGORIES.get(3).id;

    private final LocalDate mToday = LocalDate.now();
    private ExpenseRepository mRepository;
    private MainActivity mActivity;
    private UUID mTrip;

    @Before
    public void openSettings() {
        // A new rule starts the background work.
        WorkManagerTestInitHelper.initializeTestWorkManager(
            ApplicationProvider.getApplicationContext());
        mRepository = ExpenseRepository.getInstance();
        mTrip = Screens.addGroup("Goa trip");
        mActivity = Screens.open();
        Ui.navigate(screen(), NavGraphDirections.openSettings());
        Screens.settle();
    }

    // The list

    @Test
    public void anEmptyList_saysHowToStart() {
        openList(0);
        assertTrue(mActivity.findViewById(R.id.empty).isShown());
        Screens.picture(mActivity, "recurring_empty");
    }

    @Test
    public void rows_sayHowOftenAndWhenNext_andPause() {
        add(rule("Rent", Unit.MONTH, 1, mToday.plusDays(3), null, null));
        openList(1);
        assertEquals("Every month", rowText(0, R.id.interval));
        assertEquals("Next: " + format(mToday.plusDays(3)), rowText(0, R.id.state));
        assertEquals("₹1,200.00", rowText(0, R.id.amount));
        View pause = inRow(0, R.id.pause);
        assertEquals("Pause Rent", pause.getContentDescription());
        Taps.twice(pause);
        Screens.waitUntil(() -> rowText(0, R.id.state).equals("Paused"));
        assertTrue(rules().get(0).rule.paused);
        assertEquals("Resume Rent", inRow(0, R.id.pause).getContentDescription());
        Taps.twice(inRow(0, R.id.pause));
        Screens.waitUntil(() -> rowText(0, R.id.state).startsWith("Next"));
        assertFalse(rules().get(0).rule.paused);
    }

    @Test
    public void anEndedRule_saysSo_andCannotBePaused() {
        add(rule("Gym", Unit.WEEK, 2, mToday.minusDays(1), mToday, mTrip));
        openList(1);
        assertEquals("Every 2 weeks · Goa trip", rowText(0, R.id.interval));
        assertEquals("Ended", rowText(0, R.id.state));
        assertEquals(View.INVISIBLE, inRow(0, R.id.pause).getVisibility());
    }

    @Test
    public void aGroupInTheTrash_isNamedAsSuch() {
        add(rule("Beer", Unit.DAY, 1, mToday.plusDays(1), null, mTrip));
        Await.<UndoToken>result(done -> mRepository.deleteGroup(mTrip, done));
        openList(1);
        assertEquals("Every day · Goa trip (in the trash)", rowText(0, R.id.interval));
        openRow(0);
        assertEquals("Group: Trash", text(R.id.group));
        assertEquals(View.VISIBLE, view(R.id.group_error).getVisibility());
    }

    @Test
    public void theCostOfAMonth_isAboveTheList_forThoseThatGoOn() {
        add(rule("Rent", Unit.MONTH, 1, mToday.plusDays(3), null, null)); // 1,200.00 each
        RecurringRule insurance = rule("Insurance", Unit.YEAR, 1, mToday.plusDays(9), null, null);
        add(insurance);
        add(rule("Gym", Unit.WEEK, 1, mToday.minusDays(1), mToday, null)); // has ended
        openList(3);
        Screens.waitUntil(() -> view(R.id.cost).isShown());
        assertEquals("About ₹1,300.00 a month", text(R.id.cost));
        assertFalse(view(R.id.cost_left_out).isShown());

        Await.<RecurringResult>result(done -> mRepository.setRulePaused(insurance.id, true, done));
        Screens.waitUntil(() -> text(R.id.cost).equals("About ₹1,200.00 a month"));
        mActivity = Screens.recreate();
        Screens.waitUntil(() -> view(R.id.cost).isShown());
        assertEquals("About ₹1,200.00 a month", text(R.id.cost));
    }

    @Test
    public void theCostOfAMonth_leavesOutWhatHasNoRate_andSaysSo() {
        add(rule("Netflix", Unit.MONTH, 1, mToday.plusDays(3), null, null).withCurrency("EUR"));
        openList(1);
        Screens.waitUntil(() -> view(R.id.cost_left_out).isShown());
        assertFalse(view(R.id.cost).isShown());
        assertEquals(mActivity.getResources().getQuantityString(
            R.plurals.recurring_cost_left_out, 1, 1), text(R.id.cost_left_out));

        Await.<Boolean>result(done -> mRepository.saveRate("EUR", "100", done));
        Screens.waitUntil(() -> view(R.id.cost).isShown());
        assertEquals("About ₹120,000.00 a month", text(R.id.cost));
        assertFalse(view(R.id.cost_left_out).isShown());
    }

    @Test
    public void withoutARuleThatGoesOn_thereIsNoCost() {
        RecurringRule gym = rule("Gym", Unit.WEEK, 1, mToday.plusDays(1), null, null);
        add(gym);
        Await.<RecurringResult>result(done -> mRepository.setRulePaused(gym.id, true, done));
        openList(1);
        assertFalse(view(R.id.cost).isShown());
        assertFalse(view(R.id.cost_left_out).isShown());
    }

    // The editor

    @Test
    public void adding_onceDespiteDoubleTaps_withEverythingChosen() {
        openList(0);
        Taps.twice(mActivity.findViewById(R.id.add));
        assertEquals("New recurring expense", text(R.id.heading));
        assertEquals(View.GONE, view(R.id.delete).getVisibility());
        assertEquals("month", text(R.id.unit));
        type(R.id.title, " Netflix ");
        type(R.id.amount, "100+99");
        type(R.id.every, "2");
        assertEquals("months", text(R.id.unit));
        chooseUnit(Unit.WEEK);
        assertEquals("weeks", text(R.id.unit));
        pickDate(R.id.start, mToday.plusDays(2));
        pickDate(R.id.end, mToday.plusDays(90));
        view(R.id.category).performClick();
        Taps.pick(screen(), "Rent");
        Screens.settle();
        view(R.id.group).performClick();
        assertNull(Taps.find(Taps.dialogOf(screen()).requireView(), Months.format(YearMonth.now())));
        Taps.pick(screen(), "Goa trip");
        Screens.waitUntil(() -> text(R.id.group).equals("Group: Goa trip"));
        type(R.id.note, "Family plan");

        mActivity = Screens.recreate();
        assertEquals(" Netflix ", text(R.id.title));
        assertEquals("weeks", text(R.id.unit));
        assertEquals("First on: " + format(mToday.plusDays(2)), text(R.id.start));
        assertEquals("Until: " + format(mToday.plusDays(90)), text(R.id.end));
        Screens.waitUntil(() -> text(R.id.group).equals("Group: Goa trip"));

        Taps.twice(view(R.id.save));
        assertClosed();
        waitForRows(1);
        RecurringRule rule = rules().get(0).rule;
        assertEquals("Netflix", rule.title);
        assertEquals(19_900, rule.amountMinor);
        assertEquals(RENT, rule.categoryId);
        assertEquals(BuiltInLabels.NEED, rule.typeId);
        assertEquals("Family plan", rule.note);
        assertEquals(mTrip, rule.groupId);
        assertEquals(Unit.WEEK, rule.unit);
        assertEquals(2, rule.every);
        assertEquals(mToday.plusDays(2), rule.startDate);
        assertEquals(mToday.plusDays(90), rule.endDate);
        assertTrue(expenses().isEmpty());
    }

    @Test
    public void startingToday_addsTheFirstExpenseWithoutAQuestion() {
        openNew();
        type(R.id.title, "Coffee");
        type(R.id.amount, "3");
        tap(R.id.save);
        assertClosed();
        assertEquals("1 expense added", Taps.message(mActivity));
        assertEquals(1, expenses().size());
        assertTrue(expenses().get(0).isRecurring);
    }

    @Test
    public void aStartInThePast_asksBeforeAddingMany() {
        openNew();
        type(R.id.title, "Milk");
        type(R.id.amount, "2");
        chooseUnit(Unit.DAY);
        pickDate(R.id.start, mToday.minusDays(9));
        tap(R.id.save);
        assertEquals("The first day has passed. 10 expenses will be added now, one for each date "
            + "until today.", questionText());
        mActivity = Screens.recreate();
        ((AlertDialog) Taps.dialogOf(screen()).requireDialog())
            .getButton(AlertDialog.BUTTON_NEGATIVE).performClick();
        Screens.settle();
        assertTrue(rules().isEmpty());
        tap(R.id.save);
        Taps.confirm(screen());
        assertClosed();
        assertEquals("10 expenses added", Taps.message(mActivity));
        assertEquals(1, rules().size());
    }

    @Test
    public void whatIsWrong_isSaidAtItsPlace() {
        openNew();
        type(R.id.every, "0");
        pickDate(R.id.start, mToday.plusDays(9));
        pickDate(R.id.end, mToday.plusDays(8));
        assertEquals("The end date is before the start date", text(R.id.dates_error));
        tap(R.id.save);
        assertEquals("Enter a title", error(R.id.title_layout));
        assertEquals("Enter an amount", error(R.id.amount_layout));
        assertEquals("Enter 1 to 999", error(R.id.every_layout));
        view(R.id.clear_end).performClick();
        assertEquals(View.GONE, view(R.id.dates_error).getVisibility());
        type(R.id.every, "");
        assertNull(error(R.id.every_layout));
        type(R.id.title, "Rent");
        type(R.id.amount, "5");
        tap(R.id.save);
        assertEquals("Enter 1 to 999", error(R.id.every_layout));
        type(R.id.every, "1");
        pickDate(R.id.start, LocalDate.of(1969, 12, 31));
        tap(R.id.save);
        assertEquals("Choose a first day between 1970 and 2099", text(R.id.dates_error));
        assertTrue(rules().isEmpty());
    }

    @Test
    public void errors_stayThroughARotation() {
        openNew();
        type(R.id.every, "0");
        pickDate(R.id.start, mToday.plusDays(9));
        pickDate(R.id.end, mToday.plusDays(8));
        tap(R.id.save);
        mActivity = Screens.recreate();
        assertEquals("Enter a title", error(R.id.title_layout));
        assertEquals("Enter 1 to 999", error(R.id.every_layout));
        assertEquals("The end date is before the start date", text(R.id.dates_error));
        assertEquals(View.VISIBLE, view(R.id.dates_error).getVisibility());
        view(R.id.clear_end).performClick();
        mActivity = Screens.recreate();
        assertEquals(View.GONE, view(R.id.dates_error).getVisibility());
    }

    @Test
    public void largeText_breaksNoWord() {
        RuntimeEnvironment.setFontScale(2);
        mActivity = Screens.recreate();
        openNew();
        type(R.id.every, "12");
        for (Unit unit : Unit.values()) {
            chooseUnit(unit);
            assertEquals(text(R.id.unit), 1, ((TextView) view(R.id.unit)).getLineCount());
        }
        type(R.id.every, "0");
        tap(R.id.save);
        TextView error = view(R.id.every_layout)
            .findViewById(com.google.android.material.R.id.textinput_error);
        for (int line = 1; line < error.getLineCount(); line++) {
            int start = error.getLayout().getLineStart(line);
            assertEquals(error.getText().toString(), ' ', error.getText().charAt(start - 1));
        }
    }

    @Test
    public void editing_keepsThePause_andAddsNothingForThePast() {
        RecurringRule rule = rule("Rent", Unit.MONTH, 3, mToday.plusDays(3), null, null);
        add(rule);
        Await.<RecurringResult>result(done -> mRepository.setRulePaused(rule.id, true, done));
        openList(1);
        openRow(0);
        assertEquals("Edit recurring expense", text(R.id.heading));
        assertEquals("Rent", text(R.id.title));
        assertEquals("1200.00", text(R.id.amount));
        assertEquals("3", text(R.id.every));
        assertEquals("flat", text(R.id.note));
        assertEquals("Group: " + mActivity.getString(R.string.group_of_each_month), text(R.id.group));
        type(R.id.title, "Flat");
        mActivity = Screens.recreate();
        assertEquals("Flat", text(R.id.title));
        chooseUnit(Unit.DAY);
        pickDate(R.id.start, mToday.minusDays(30));
        tap(R.id.save); // no question: nothing is added for the past
        assertClosed();
        RecurringRule stored = rules().get(0).rule;
        assertEquals("Flat", stored.title);
        assertEquals(Unit.DAY, stored.unit);
        assertTrue(stored.paused);
        assertTrue(expenses().isEmpty());
    }

    @Test
    public void deleting_asksFirst_andKeepsTheExpenses() {
        add(rule("Rent", Unit.MONTH, 1, mToday, null, null));
        openList(1);
        openRow(0);
        Taps.twice(view(R.id.delete));
        assertEquals("“Rent” will not be added any more. The expenses that were already added stay. "
            + "This cannot be undone.", questionText());
        Taps.confirm(screen());
        assertClosed();
        waitForRows(0);
        assertEquals(1, expenses().size());
        assertTrue(expenses().get(0).isRecurring);
    }

    @Test
    public void aRuleThatIsGone_closesItsEditor() {
        RecurringRule rule = rule("Rent", Unit.MONTH, 1, mToday.plusDays(1), null, null);
        add(rule);
        openList(1);
        openRow(0);
        Await.<Boolean>result(done -> mRepository.deleteRule(rule.id, done));
        tap(R.id.save);
        assertClosed();
        assertEquals("This recurring expense no longer exists", Taps.message(mActivity));
    }

    @Test
    public void aGroupThatWasDeletedForGood_canBeChangedToAnother() {
        openNew();
        type(R.id.title, "Beer");
        type(R.id.amount, "5");
        view(R.id.group).performClick();
        Taps.pick(screen(), "Goa trip");
        Screens.waitUntil(() -> text(R.id.group).equals("Group: Goa trip"));
        Await.<UndoToken>result(done -> mRepository.deleteGroup(mTrip, done));
        Await.<Boolean>result(mRepository::emptyTrash);
        Screens.waitUntil(() -> view(R.id.group_error).getVisibility() == View.VISIBLE);
        tap(R.id.save);
        Screens.waitUntil(() -> text(R.id.group_error).startsWith("This group no longer exists"));
        view(R.id.group).performClick();
        Taps.pick(screen(), mActivity.getString(R.string.group_of_each_month));
        Screens.waitUntil(() -> view(R.id.group_error).getVisibility() == View.GONE);
        tap(R.id.save);
        assertClosed();
        assertNull(rules().get(0).rule.groupId);
    }

    // From an expense

    @Test
    public void repeat_countsTheExpenseAsTheFirst() {
        UUID id = addExpense(YearMonth.from(mToday), "Rent", mToday);
        openExpense(id);
        type(R.id.title, "Rent, changed but not saved");
        Taps.twice(view(R.id.repeat));
        Fragment editor = repeatEditor();
        assertEquals("Rent", textIn(editor, R.id.title));
        assertEquals("Group: " + mActivity.getString(R.string.group_of_each_month),
            textIn(editor, R.id.group));
        assertEquals("First on: " + format(mToday), textIn(editor, R.id.start));
        Screens.picture(mActivity, "recurring_repeat");
        mActivity = Screens.recreate();
        Taps.twice(repeatEditor().requireView().findViewById(R.id.save));
        Screens.waitUntil(() -> !Taps.hasDialog(screen()));
        assertTrue(ShadowToast.getTextOfLatestToast(),
            ShadowToast.getTextOfLatestToast().startsWith("Every month. Next: "));
        assertEquals("Rent, changed but not saved", text(R.id.title));
        assertEquals(1, rules().size());
        assertEquals(1, expenses().size());
        assertTrue(expenses().get(0).isRecurring);

        // Again: there is one already.
        view(R.id.repeat).performClick();
        assertEquals("Edit recurring expense", textIn(repeatEditor(), R.id.heading));
        repeatEditor().requireView().findViewById(R.id.cancel).performClick();
        Screens.waitUntil(() -> !Taps.hasDialog(screen()));
        assertEquals(1, rules().size());
    }

    @Test
    public void repeatingAnOldExpense_countsOnlyWhatIsMissing() {
        UUID id = Await.result(done -> {
            UUID expense = UUID.randomUUID();
            mRepository.addExpense(new Expense(expense, mTrip, "Milk",
                mToday.minusDays(4).atTime(9, 0), 200), saved -> done.onResult(expense));
        });
        openExpense(id);
        view(R.id.repeat).performClick();
        Fragment editor = repeatEditor();
        Screens.waitUntil(() -> textIn(editor, R.id.group).equals("Group: Goa trip"));
        Taps.choose(editor, editor.requireView().findViewById(R.id.unit),
            Unit.DAY.ordinal());
        editor.requireView().findViewById(R.id.save).performClick();
        TextView message = Taps.dialogOf(editor).requireDialog().findViewById(android.R.id.message);
        assertTrue(message.getText().toString().contains("4 expenses will be added now"));
        Taps.confirm(editor);
        Screens.waitUntil(() -> !Taps.hasDialog(screen()));
        assertEquals(5, expenses(mTrip).size());
    }

    @Test
    public void onlyAStoredExpense_canBeRepeated() {
        Ui.navigate(screen(), NavGraphDirections.editExpense(mTrip));
        Screens.waitUntil(() -> view(R.id.save).isEnabled());
        assertEquals(View.GONE, view(R.id.repeat).getVisibility());
    }

    // Rows of expenses

    @Test
    public void expensesOfARule_areMarkedInTheirRow() {
        add(rule("Beer", Unit.DAY, 1, mToday, null, mTrip));
        Screens.addExpense(mTrip, "Taxi", mToday.minusDays(1).atTime(8, 0), 500);
        Screens.close();
        mActivity = Screens.open();
        Ui.navigate(screen(), GroupsFragmentDirections.openGroup(mTrip, "Goa trip"));
        Screens.waitUntil(() -> screen() instanceof ExpensesFragment);
        View beer = Taps.rowIn(root(), R.id.list, "Beer");
        View taxi = Taps.rowIn(root(), R.id.list, "Taxi");
        View icon = beer.findViewById(R.id.recurring_icon);
        assertEquals(View.VISIBLE, icon.getVisibility());
        assertEquals("Recurring", icon.getContentDescription());
        assertEquals(View.GONE, taxi.findViewById(R.id.recurring_icon).getVisibility());
        Screens.picture(mActivity, "recurring_rows");
    }

    // Delete all

    @Test
    public void deleteAll_pausesTheRules_andUndoLetsExactlyThoseGoOn() {
        RecurringRule running = rule("Rent", Unit.MONTH, 1, mToday.plusDays(1), null, null);
        RecurringRule paused = rule("Gym", Unit.MONTH, 1, mToday.plusDays(1), null, null);
        add(running);
        add(paused);
        Await.<RecurringResult>result(done -> mRepository.setRulePaused(paused.id, true, done));
        Screens.close();
        mActivity = Screens.open();
        Ui.navigate(screen(), NavGraphDirections.openSettings());
        Screens.settle();
        View row = mActivity.findViewById(R.id.delete_all);
        Screens.waitUntil(row::isEnabled);
        Taps.twice(row);
        assertTrue(questionText(), questionText().contains("1 recurring expense will be paused"));
        Screens.picture(mActivity, "recurring_delete_all");
        Taps.confirm(screen());
        assertTrue(Taps.message(mActivity).contains("1 recurring expense paused"));
        for (RecurringItem item : rules()) assertTrue(item.rule.paused);
        Taps.messageButton(mActivity).performClick();
        Screens.waitUntil(() -> !stored(running).paused);
        assertTrue(stored(paused).paused);
    }

    // Pictures

    @Test
    public void pictures() {
        add(rule("Rent", Unit.MONTH, 1, mToday.plusDays(3), null, null));
        add(rule("A subscription with quite a long name", Unit.YEAR, 2, mToday.plusDays(9), null,
            mTrip));
        RecurringRule paused = rule("Gym", Unit.WEEK, 1, mToday.plusDays(1), null, null);
        add(paused);
        Await.<RecurringResult>result(done -> mRepository.setRulePaused(paused.id, true, done));
        add(rule("Course", Unit.DAY, 10, mToday.minusDays(20), mToday, mTrip));
        add(rule("Magazine", Unit.MONTH, 1, mToday.plusDays(20), null, null).withCurrency("EUR"));
        for (ThemePrefs.Mode mode : new ThemePrefs.Mode[] {
            ThemePrefs.Mode.LIGHT, ThemePrefs.Mode.DARK}) {
            Screens.close();
            Screens.use(ColourTheme.NAVY, mode);
            pictures("recurring_" + mode.key);
        }
        Screens.close();
        Screens.use(ColourTheme.NAVY, ThemePrefs.Mode.LIGHT);
        RuntimeEnvironment.setFontScale(2);
        pictures("recurring_font2");
        Screens.close();
        mActivity = Screens.open();
        openExpense(addExpense(YearMonth.from(mToday), "Rent", mToday)); // three buttons on top
        Screens.picture(mActivity, "recurring_font2_expense_editor");
        Screens.close();
        RuntimeEnvironment.setFontScale(1);
        RuntimeEnvironment.setQualifiers(Screens.LANDSCAPE);
        pictures("recurring_land");
    }

    private void pictures(String name) {
        mActivity = Screens.open();
        Ui.navigate(screen(), NavGraphDirections.openSettings());
        Screens.settle();
        openList(5);
        Screens.waitUntil(() -> view(R.id.cost).isShown());
        Screens.picture(mActivity, name + "_list");
        openRow(0);
        Screens.picture(mActivity, name + "_editor");
        View fields = view(R.id.fields);
        fields.scrollTo(0, 10_000);
        Screens.picture(mActivity, name + "_editor_end");
    }

    // Helpers

    private static RecurringRule rule(String title, Unit unit, int every, LocalDate start,
                                      LocalDate end, UUID group) {
        return RecurringRule.create(title, 120_000, RENT, BuiltInLabels.NEED, "flat", group, unit,
            every, start, end);
    }

    private void add(RecurringRule rule) {
        assertTrue(Await.<RecurringResult>result(done -> mRepository.addRule(rule, done)).isSaved());
    }

    private RecurringRule stored(RecurringRule rule) {
        return Await.result(done -> mRepository.loadRule(rule.id, done));
    }

    private List<RecurringItem> rules() {
        return Await.value(mRepository.getRules());
    }

    /** All expenses of this month group. */
    private List<ExpenseItem> expenses() {
        for (ExpenseGroup group : Await.value(mRepository.getGroups())) {
            if (YearMonth.from(mToday).equals(group.month)) return expenses(group.id);
        }
        return List.of();
    }

    private List<ExpenseItem> expenses(UUID group) {
        return Await.value(mRepository.getExpenseItems(group));
    }

    private UUID addExpense(YearMonth month, String title, LocalDate day) {
        UUID group = Await.<GroupResult>result(
            done -> mRepository.addMonthGroup(month, done)).group.id;
        UUID id = UUID.randomUUID();
        Await.<Boolean>result(done -> mRepository.addExpense(new Expense(id, group, title,
            LocalDateTime.of(day, LocalTime.NOON), 120_000), done));
        return id;
    }

    private Fragment screen() {
        return Screens.screen(mActivity);
    }

    private View root() {
        return mActivity.getWindow().getDecorView();
    }

    private void openList(int count) {
        mActivity.findViewById(R.id.recurring).performClick();
        Screens.waitUntil(() -> screen() instanceof RecurringFragment);
        waitForRows(count);
    }

    private void waitForRows(int count) {
        Screens.waitUntil(() -> {
            RecyclerView list = mActivity.findViewById(R.id.list);
            return list.getAdapter().getItemCount() == count
                && (count == 0 ? mActivity.findViewById(R.id.empty).isShown()
                : list.findViewHolderForAdapterPosition(0) != null);
        });
    }

    private View inRow(int position, int id) {
        RecyclerView list = mActivity.findViewById(R.id.list);
        Screens.waitUntil(() -> list.findViewHolderForAdapterPosition(position) != null);
        return list.findViewHolderForAdapterPosition(position).itemView.findViewById(id);
    }

    private String rowText(int position, int id) {
        return ((TextView) inRow(position, id)).getText().toString();
    }

    private void openNew() {
        openList(0);
        mActivity.findViewById(R.id.add).performClick();
        Screens.settle();
    }

    private void openRow(int position) {
        RecyclerView list = mActivity.findViewById(R.id.list);
        list.findViewHolderForAdapterPosition(position).itemView.performClick();
        Screens.waitUntil(() -> screen() instanceof RecurringEditorFragment
            && view(R.id.save).isEnabled());
    }

    private void openExpense(UUID id) {
        Ui.navigate(screen(), NavGraphDirections.editExpense(mTrip).setExpenseId(id));
        Screens.waitUntil(() -> view(R.id.save).isEnabled());
    }

    private Fragment repeatEditor() {
        DialogFragment editor = Taps.dialogOf(screen());
        Screens.waitUntil(() -> editor.requireView().findViewById(R.id.save).isEnabled());
        assertEquals(1, screen().getChildFragmentManager().getFragments().size());
        return editor;
    }

    private void assertClosed() {
        Screens.waitUntil(() -> screen() instanceof RecurringFragment);
    }

    private View view(int id) {
        return screen().requireView().findViewById(id);
    }

    private String text(int id) {
        return textIn(screen(), id);
    }

    private static String textIn(Fragment screen, int id) {
        return ((TextView) screen.requireView().findViewById(id)).getText().toString();
    }

    private void type(int field, String text) {
        ((EditText) view(field)).setText(text);
        Screens.settle();
    }

    private void tap(int id) {
        view(id).performClick();
        Screens.settle();
    }

    private void chooseUnit(Unit unit) {
        Taps.choose(screen(), view(R.id.unit), unit.ordinal());
    }

    private void pickDate(int field, LocalDate date) {
        Taps.pickDate(screen(), view(field), date);
    }

    private String questionText() {
        TextView message =
            Taps.dialogOf(screen()).requireDialog().findViewById(android.R.id.message);
        return message.getText().toString();
    }

    private String error(int layout) {
        CharSequence text = ((TextInputLayout) view(layout)).getError();
        return text == null ? null : text.toString();
    }

    private String format(LocalDate date) {
        return Ui.formatDate(mActivity, date.atStartOfDay());
    }
}
