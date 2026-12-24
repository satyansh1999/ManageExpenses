package androidsamples.java.ManageExpenses.data.repository;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.net.Uri;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;

import androidsamples.java.ManageExpenses.data.database.BuiltInLabels;
import androidsamples.java.ManageExpenses.data.database.ExpenseDao;
import androidsamples.java.ManageExpenses.data.database.ExpenseDatabase;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.ExpenseGroup;
import androidsamples.java.ManageExpenses.data.model.RecurringItem;
import androidsamples.java.ManageExpenses.data.model.RecurringOccurrence;
import androidsamples.java.ManageExpenses.data.model.RecurringRule;
import androidsamples.java.ManageExpenses.data.model.RecurringRule.Unit;
import androidsamples.java.ManageExpenses.data.repository.RecurringResult.Status;
import androidsamples.java.ManageExpenses.testing.Await;

/** Recurring expenses: each exactly once, whatever happens. */
@RunWith(AndroidJUnit4.class)
public class RecurringTest {
    private static final UUID RENT = BuiltInLabels.CATEGORIES.get(3).id;

    private final Context mContext = ApplicationProvider.getApplicationContext();
    private LocalDateTime mNow = LocalDateTime.of(2026, 3, 15, 12, 0);
    private ExpenseDatabase mDatabase;
    private ExpenseDao mDao;
    private ExpenseRepository mRepository;

    @Before
    public void open() {
        // A file, because only then do two threads really use the database at the same time.
        mDatabase = ExpenseDatabase.builder(mContext, "recurring-test").allowMainThreadQueries()
            .build();
        mDao = mDatabase.expenseDao();
        mRepository = new ExpenseRepository(mContext, mDatabase, () -> mNow);
    }

    @After
    public void close() {
        mDatabase.close();
        mContext.deleteDatabase("recurring-test");
    }

    private static RecurringRule monthly(String start) {
        return RecurringRule.create(" Rent ", 120_000, RENT, BuiltInLabels.NEED, "flat", null,
            Unit.MONTH, 1, LocalDate.parse(start), null);
    }

    private RecurringResult add(RecurringRule rule) {
        return Await.result(c -> mRepository.addRule(rule, c));
    }

    private RecurringResult update(RecurringRule rule) {
        return Await.result(c -> mRepository.updateRule(rule, c));
    }

    private RecurringRule stored(RecurringRule rule) {
        return mDatabase.recurringDao().findRule(rule.id);
    }

    private int due() {
        return Await.<Integer>result(mRepository::addDueExpenses);
    }

    private int dueOn(String day) {
        mNow = LocalDate.parse(day).atTime(9, 0);
        return due();
    }

    private List<String> days() {
        List<String> days = new ArrayList<>();
        for (Expense expense : mDao.allExpenses()) days.add(expense.date.toLocalDate().toString());
        return days;
    }

    private static List<String> list(String... days) {
        return Arrays.asList(days);
    }

    @Test
    public void addsWhatIsDue_intoTheMonthGroups() {
        ExpenseGroup march = Await.<GroupResult>result(
            c -> mRepository.addMonthGroup(YearMonth.of(2026, 3), c)).group;
        assertEquals(2, add(monthly("2026-01-31")).added); // January 31 and February 28
        assertEquals(list("2026-01-31", "2026-02-28"), days());
        assertEquals(0, due());
        assertEquals(1, dueOn("2026-03-31"));
        assertEquals(2, dueOn("2026-05-31")); // after two months without opening the app
        assertEquals(list("2026-01-31", "2026-02-28", "2026-03-31", "2026-04-30", "2026-05-31"), days());

        List<String> groups = new ArrayList<>();
        for (Expense expense : mDao.allExpenses()) {
            ExpenseGroup group = mDao.findGroup(expense.groupId);
            groups.add(group.name);
            assertEquals(YearMonth.from(expense.date), group.month);
            assertEquals("Rent", expense.title);
            assertEquals(120_000, expense.amountMinor);
            assertEquals(RENT, expense.categoryId);
            assertEquals(BuiltInLabels.NEED, expense.typeId);
            assertEquals("flat", expense.note);
            assertTrue(Await.value(mRepository.getExpenseItems(group.id)).get(0).isRecurring);
        }
        assertEquals(list("Jan 2026", "Feb 2026", "Mar 2026", "Apr 2026", "May 2026"), groups);
        assertEquals("the existing group was used", march, mDao.findGroupByName("Mar 2026"));
        assertEquals(5, mDao.allGroups().size());
    }

    @Test
    public void endDate_andFutureStart() {
        RecurringRule rule = RecurringRule.create("Gym", 1, null, null, "  ", null, Unit.WEEK, 1,
            LocalDate.of(2026, 3, 20), LocalDate.of(2026, 4, 3));
        assertEquals(0, add(rule).added);
        assertEquals(3, dueOn("2027-01-01"));
        assertEquals(list("2026-03-20", "2026-03-27", "2026-04-03"), days());
        assertNull(mDao.allExpenses().get(0).note);
    }

    @Test
    public void deletedOccurrences_stayDeleted() {
        add(monthly("2026-01-10"));
        List<UUID> ids = new ArrayList<>();
        for (Expense expense : mDao.allExpenses()) ids.add(expense.id);
        assertEquals(3, ids.size());
        Await.<UndoToken>result(c -> mRepository.deleteExpenses(ids.subList(0, 2), c));
        assertEquals(0, due());
        assertEquals(1, mDao.allExpenses().size());
        Await.<Boolean>result(mRepository::emptyTrash);
        assertEquals("deleted for good", 0, due());
        Await.<UndoToken>result(mRepository::deleteAll);
        Await.<Boolean>result(mRepository::emptyTrash);
        assertEquals(0, due());
        assertTrue(mDao.allExpensesAndTrash().isEmpty());
    }

    @Test
    public void movedAndEditedOccurrences_areNotAddedAgain() {
        add(monthly("2026-03-10"));
        ExpenseGroup other = Await.<GroupResult>result(
            c -> mRepository.addCustomGroup("Other", null, null, c)).group;
        Expense rent = mDao.allExpenses().get(0);
        assertTrue(Await.<Boolean>result(c -> mRepository.updateExpense(
            new Expense(rent.id, other.id, "Rent and power", rent.date.minusDays(9), 7), c)));
        assertEquals(0, due());
        assertEquals(1, mDao.allExpenses().size());
    }

    @Test
    public void clockChanges_addNothingTwice() {
        add(monthly("2026-01-10"));
        assertEquals(0, dueOn("2020-01-01"));
        assertEquals(0, dueOn("2026-03-15"));
        assertEquals(2, dueOn("2026-05-10")); // too far ahead
        assertEquals(0, dueOn("2026-03-16"));
        assertEquals(0, dueOn("2026-05-11"));
        assertEquals(1, dueOn("2026-06-10"));
        assertEquals(6, mDao.allExpenses().size());
    }

    @Test
    public void twoThreadsAtOnce_addEachOnce() throws Exception {
        add(monthly("2026-03-31"));
        RecurringRule daily = RecurringRule.create("Tea", 1, null, null, null, null, Unit.DAY, 1,
            LocalDate.of(2026, 3, 16), null);
        add(daily);
        mNow = LocalDateTime.of(2026, 6, 30, 0, 5);
        // A second repository, as if even the app and the worker did not share one.
        ExpenseRepository other = new ExpenseRepository(mContext, mDatabase, () -> mNow);
        CountDownLatch start = new CountDownLatch(1);
        List<Throwable> errors = Collections.synchronizedList(new ArrayList<>());
        List<Thread> threads = new ArrayList<>();
        for (ExpenseRepository repository : new ExpenseRepository[] {mRepository, other, other}) {
            Thread thread = new Thread(() -> {
                try {
                    start.await();
                    for (int i = 0; i < 5; i++) repository.addDueExpensesNow();
                } catch (Throwable e) {
                    errors.add(e);
                }
            });
            thread.start();
            threads.add(thread);
        }
        start.countDown();
        for (Thread thread : threads) thread.join();
        assertEquals(Collections.emptyList(), errors);
        assertEquals(4 + 107, mDao.allExpensesAndTrash().size());
        assertEquals("one group for each month", 4, mDao.allGroups().size());
    }

    @Test
    public void edit_affectsOnlyLaterOccurrences() {
        RecurringRule rule = monthly("2026-01-10");
        add(rule);
        mNow = LocalDateTime.of(2026, 4, 12, 9, 0); // April 10 is due, but has not been added
        RecurringRule changed = stored(rule).edited("New flat", 150_000, null, null, null, null,
            Unit.MONTH, 1, LocalDate.of(2026, 1, 5), null);
        assertEquals(1, update(changed).added);
        List<Expense> before = mDao.allExpenses();
        assertEquals(list("2026-01-10", "2026-02-10", "2026-03-10", "2026-04-10"), days());
        for (Expense expense : before) assertEquals(120_000, expense.amountMinor);

        assertEquals(1, dueOn("2026-05-05"));
        assertEquals(before, mDao.allExpenses().subList(0, 4));
        Expense may = mDao.allExpenses().get(4);
        assertEquals("New flat", may.title);
        assertEquals(150_000, may.amountMinor);
        assertEquals("2026-05-05", days().get(4));
    }

    @Test
    public void edit_withAWrongClock_doesNotFillThePast() {
        RecurringRule rule = monthly("2026-01-10");
        add(rule);
        mNow = LocalDateTime.of(2019, 1, 1, 0, 0);
        update(stored(rule).edited("Rent", 1, null, null, null, null, Unit.DAY, 1,
            LocalDate.of(2019, 1, 1), null));
        assertEquals(4, dueOn("2026-03-14"));
        assertEquals(list("2026-01-10", "2026-02-10", "2026-03-10", "2026-03-11", "2026-03-12",
            "2026-03-13", "2026-03-14"), days());
    }

    @Test
    public void edit_onTheSameDay_doesNotAddTodayTwice() {
        RecurringRule rule = monthly("2026-03-15");
        assertEquals(1, add(rule).added);
        assertEquals(0, update(stored(rule).edited("Rent", 5, null, null, null, null, Unit.WEEK, 1,
            LocalDate.of(2026, 3, 15), null)).added);
        assertEquals(1, dueOn("2026-03-22"));
    }

    @Test
    public void pause_skipsWhatPasses() {
        RecurringRule rule = monthly("2026-01-10");
        add(rule);
        mNow = LocalDateTime.of(2026, 4, 10, 9, 0);
        RecurringResult paused = Await.result(c -> mRepository.setRulePaused(rule.id, true, c));
        assertEquals("due before the pause", 1, paused.added);
        assertTrue(stored(rule).paused);
        assertEquals(0, dueOn("2026-07-01"));
        RecurringResult resumed = Await.result(c -> mRepository.setRulePaused(rule.id, false, c));
        assertEquals(0, resumed.added);
        assertEquals(1, dueOn("2026-07-10"));
        assertEquals(list("2026-01-10", "2026-02-10", "2026-03-10", "2026-04-10", "2026-07-10"), days());
        assertEquals(Status.GONE, Await.<RecurringResult>result(
            c -> mRepository.setRulePaused(UUID.randomUUID(), true, c)).status);
    }

    @Test
    public void madeFromAnExpense_doesNotAddItAgain() {
        ExpenseGroup group = Await.<GroupResult>result(
            c -> mRepository.addCustomGroup("Home", null, null, c)).group;
        Expense first = new Expense(UUID.randomUUID(), group.id, "Rent",
            LocalDateTime.of(2026, 2, 28, 18, 30), 5);
        Await.<Boolean>result(c -> mRepository.addExpense(first, c));
        RecurringRule rule = monthly("2026-02-28");
        assertEquals(0, Await.<RecurringResult>result(
            c -> mRepository.addRuleFrom(first.id, rule, c)).added);
        assertEquals(1, dueOn("2026-03-28"));
        assertEquals(2, mDao.allExpenses().size());
        assertTrue(Await.value(mRepository.getExpenseItems(group.id)).get(0).isRecurring);
        // If the user chose another first day, the expense is not one of the rule.
        assertEquals(1, Await.<RecurringResult>result(
            c -> mRepository.addRuleFrom(first.id, monthly("2026-03-01"), c)).added);
    }

    @Test
    public void fixedGroup_andWhenItIsDeleted() {
        ExpenseGroup home = Await.<GroupResult>result(
            c -> mRepository.addCustomGroup("Home", null, null, c)).group;
        RecurringRule rule = RecurringRule.create("Rent", 5, null, null, null, home.id, Unit.MONTH, 1,
            LocalDate.of(2026, 3, 1), null);
        add(rule);
        assertEquals(home.id, mDao.allExpenses().get(0).groupId);
        RecurringItem item = Await.value(mRepository.getRules()).get(0);
        assertEquals("Home", item.groupName);
        assertFalse(item.groupInTrash);

        UndoToken undo = Await.result(c -> mRepository.deleteGroup(home.id, c));
        assertTrue(Await.value(mRepository.getRules()).get(0).groupInTrash);
        dueOn("2026-04-01");
        assertEquals("visible, not in the trash", "Apr 2026",
            mDao.findGroup(mDao.allExpenses().get(0).groupId).name);
        // The rule can be edited without choosing another group.
        assertTrue(update(stored(rule)).isSaved());

        Await.<Boolean>result(c -> mRepository.undo(undo, c));
        dueOn("2026-05-01");
        assertEquals(home.id, mDao.allExpenses().get(2).groupId);

        Await.<UndoToken>result(c -> mRepository.deleteGroup(home.id, c));
        Await.<Boolean>result(mRepository::emptyTrash);
        assertNull(stored(rule).groupId);
        assertEquals(1, dueOn("2026-06-01"));
        assertEquals(0, due());
    }

    @Test
    public void monthGroup_whenTheNameIsTaken_orInTheTrash() {
        Await.<GroupResult>result(c -> mRepository.addCustomGroup("Mar 2026", null, null, c));
        add(monthly("2026-03-10"));
        ExpenseGroup group = mDao.findGroup(mDao.allExpenses().get(0).groupId);
        assertEquals("Mar 2026 (2)", group.name);
        assertEquals(YearMonth.of(2026, 3), group.month);

        Await.<UndoToken>result(c -> mRepository.deleteGroup(group.id, c));
        add(monthly("2026-03-11"));
        ExpenseGroup next = mDao.findGroup(mDao.allExpenses().get(0).groupId);
        assertNotEquals(group.id, next.id);
        assertEquals("Mar 2026 (2)", next.name);
    }

    @Test
    public void refusesWhatMakesNoSense() {
        LocalDate day = LocalDate.of(2026, 3, 1);
        assertEquals(Status.TITLE_MISSING, add(RecurringRule.create(" ", 1, null, null, null, null,
            Unit.DAY, 1, day, null)).status);
        assertEquals(Status.EVERY_OUT_OF_RANGE, add(RecurringRule.create("a", 1, null, null, null,
            null, Unit.DAY, 0, day, null)).status);
        assertEquals(Status.EVERY_OUT_OF_RANGE, add(RecurringRule.create("a", 1, null, null, null,
            null, Unit.DAY, 1000, day, null)).status);
        assertEquals(Status.END_BEFORE_START, add(RecurringRule.create("a", 1, null, null, null, null,
            Unit.DAY, 1, day, day.minusDays(1))).status);
        assertEquals(Status.START_OUT_OF_RANGE, add(RecurringRule.create("a", 1, null, null, null,
            null, Unit.DAY, 1, LocalDate.of(202, 1, 1), null)).status);
        assertEquals(Status.GONE, add(RecurringRule.create("a", 1, null, null, null,
            UUID.randomUUID(), Unit.DAY, 1, day, null)).status);
        assertEquals(Status.GONE, update(monthly("2026-01-01")).status);
        assertTrue(mDao.allGroups().isEmpty());
        assertTrue(mDatabase.recurringDao().allRules().isEmpty());
    }

    @Test
    public void doubleTap_addsOneRule_andDeletedLabelsAreDropped() {
        RecurringRule rule = RecurringRule.create("a", 1, UUID.randomUUID(), UUID.randomUUID(), null,
            null, Unit.DAY, 1, LocalDate.of(2026, 3, 15), null);
        assertEquals(1, add(rule).added);
        assertEquals(0, add(rule).added);
        assertEquals(1, Await.value(mRepository.getRules()).size());
        assertNull(stored(rule).categoryId);
    }

    /** Saved, but Android closed the app before the editor was gone; the user changes it and saves. */
    @Test
    public void savingANewRuleAgainWithOtherContent_changesIt() {
        RecurringRule rule = monthly("2026-03-10");
        assertEquals(1, add(rule).added);
        RecurringResult again = add(rule.edited("New rent", 130_000, null, null, null, null,
            Unit.MONTH, 1, rule.startDate, null));
        assertEquals(Status.SAVED, again.status);
        assertEquals(0, again.added);
        assertEquals("New rent", stored(rule).title);
        assertEquals(1, dueOn("2026-04-10"));
        assertEquals(130_000, mDao.allExpenses().get(1).amountMinor);
    }

    @Test
    public void deletedRule_leavesItsExpenses() {
        RecurringRule rule = monthly("2026-01-10");
        add(rule);
        assertTrue(Await.<Boolean>result(c -> mRepository.deleteRule(rule.id, c)));
        assertFalse(Await.<Boolean>result(c -> mRepository.deleteRule(rule.id, c)));
        assertEquals(0, dueOn("2027-01-01"));
        assertEquals(3, mDao.allExpenses().size());
        // If a backup brings the rule back, it does not repeat what it has added.
        mDatabase.recurringDao().insertRule(rule);
        assertEquals(9, due());
    }

    /** The expenses may come from a CSV file, which has neither rules nor occurrences. */
    @Test
    public void expensesFromACsvFile_areRecognised() {
        RecurringRule rule = monthly("2026-01-10");
        add(rule);
        Uri file = Uri.fromFile(new File(mContext.getCacheDir(), "recurring.csv"));
        assertNull(Await.<ExpenseRepository.TransferResult>result(
            c -> mRepository.exportCsv(file, c)).error);
        mDatabase.clearAllTables();
        assertEquals(3, Await.<ExpenseRepository.TransferResult>result(
            c -> mRepository.importCsv(file, c)).expenses);
        assertEquals(0, add(RecurringTest.withoutLabels(rule)).added);
        assertEquals(3, mDao.allExpenses().size());
    }

    private static RecurringRule withoutLabels(RecurringRule rule) {
        return rule.edited(rule.title, rule.amountMinor, null, null, null, null, rule.unit, rule.every,
            rule.startDate, rule.endDate);
    }

    // "Delete all"

    @Test
    public void deleteAll_pausesTheRules_andUndoResumesExactlyThose() {
        RecurringRule running = monthly("2026-03-01");
        RecurringRule paused = monthly("2026-03-01");
        RecurringRule ended = RecurringRule.create("Course", 100, null, null, null, null, Unit.DAY,
            1, LocalDate.parse("2026-03-10"), LocalDate.parse("2026-03-11"));
        add(running);
        add(paused);
        add(ended);
        Await.<RecurringResult>result(c -> mRepository.setRulePaused(paused.id, true, c));
        UndoToken undo = Await.result(mRepository::deleteAll);
        assertEquals(1, undo.pausedRuleCount());
        assertTrue(stored(running).paused);
        assertFalse("has ended anyway", stored(ended).paused);
        assertTrue(days().isEmpty());
        assertEquals(0, dueOn("2026-05-02"));
        // Undone late: what would have been added in the meantime is added now.
        Await.<Boolean>result(c -> mRepository.undo(undo, c));
        assertFalse(stored(running).paused);
        assertTrue(stored(paused).paused);
        assertEquals(Arrays.asList("2026-03-01", "2026-04-01", "2026-05-01"), daysOf(running));
        assertEquals(Collections.singletonList("2026-03-01"), daysOf(paused));
        assertEquals(6, days().size());
        assertEquals(0, due());
    }

    @Test
    public void deleteAll_withNothingButRules_canBeUndone() {
        RecurringRule rule = monthly("2026-04-01");
        add(rule);
        UndoToken undo = Await.result(mRepository::deleteAll);
        assertFalse(undo.isEmpty());
        Await.<Boolean>result(c -> mRepository.undo(undo, c));
        assertFalse(stored(rule).paused);
    }

    @Test
    public void undoingDeleteAll_leavesADeletedRuleAlone() {
        RecurringRule rule = monthly("2026-04-01");
        add(rule);
        UndoToken undo = Await.result(mRepository::deleteAll);
        Await.<Boolean>result(c -> mRepository.deleteRule(rule.id, c));
        Await.<Boolean>result(c -> mRepository.undo(undo, c));
        assertNull(stored(rule));
    }

    private List<String> daysOf(RecurringRule rule) {
        List<String> days = new ArrayList<>();
        for (RecurringOccurrence o : mDatabase.recurringDao().allOccurrences()) {
            if (o.ruleId.equals(rule.id)) days.add(o.day.toString());
        }
        return days;
    }

    // From an expense

    private RecurringRule ruleOf(UUID expense) {
        return Await.result(c -> mRepository.loadRuleOf(expense, c));
    }

    private RecurringRule newRuleFrom(UUID expense) {
        return Await.result(c -> mRepository.loadNewRuleFrom(expense, c));
    }

    @Test
    public void theRuleOfAnExpense_isFoundAsLongAsItExists() {
        RecurringRule rule = monthly("2026-03-01");
        add(rule);
        UUID added = mDao.allExpenses().get(0).id;
        assertEquals(rule.id, ruleOf(added).id);
        assertNull(ruleOf(UUID.randomUUID()));
        Await.<Boolean>result(c -> mRepository.deleteRule(rule.id, c));
        assertNull(ruleOf(added));
    }

    @Test
    public void aNewRuleFromAnExpense_followsItsKindOfGroup() {
        ExpenseGroup trip = Await.<GroupResult>result(
            c -> mRepository.addCustomGroup("Trip", null, null, c)).group;
        Expense beer = new Expense(UUID.randomUUID(), trip.id, "Beer", mNow, 300, RENT,
            BuiltInLabels.WANT, null, "cold");
        Await.<Boolean>result(c -> mRepository.addExpense(beer, c));
        RecurringRule rule = newRuleFrom(beer.id);
        assertEquals(trip.id, rule.groupId);
        assertEquals("Beer", rule.title);
        assertEquals("cold", rule.note);
        assertEquals(LocalDate.parse("2026-03-15"), rule.startDate);
        assertEquals(Unit.MONTH, rule.unit);
        assertNull("not saved", stored(rule));
        Expense rent = new Expense(UUID.randomUUID(), trip.id, "Rent", mNow, 300);
        Await.<ExpenseGroup>result(
            c -> mRepository.addExpenseToMonth(rent, Collections.emptyList(), c));
        assertNull(newRuleFrom(rent.id).groupId);
        assertNull(newRuleFrom(UUID.randomUUID()));
    }
}
