package androidsamples.java.ManageExpenses.logic.insights;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

import androidsamples.java.ManageExpenses.data.database.ExpenseDatabase;
import androidsamples.java.ManageExpenses.data.model.CurrencySum;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.ExpenseItem;
import androidsamples.java.ManageExpenses.data.model.RecurringRule;
import androidsamples.java.ManageExpenses.data.model.RecurringRule.Unit;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.data.repository.GroupResult;
import androidsamples.java.ManageExpenses.data.repository.RecurringResult;
import androidsamples.java.ManageExpenses.data.repository.UndoToken;
import androidsamples.java.ManageExpenses.testing.Await;

/** What the sections of the tab Insights read, with the real database. */
@RunWith(AndroidJUnit4.class)
public class InsightsQueriesTest {
    private static final LocalDate TODAY = LocalDate.of(2026, 4, 10);
    private static final LocalDateTime MARCH = LocalDateTime.of(2026, 3, 1, 0, 0);
    private static final LocalDateTime APRIL = LocalDateTime.of(2026, 4, 1, 0, 0);

    private ExpenseDatabase mDatabase;
    private ExpenseRepository mRepository;
    private InsightsData mData;
    private final MutableLiveData<LocalDate> mToday = new MutableLiveData<>(TODAY);
    private UUID mHome;
    private UUID mTrip;

    @Before
    public void open() {
        mDatabase = ExpenseDatabase.builder(ApplicationProvider.getApplicationContext(), null)
            .allowMainThreadQueries().build();
        mRepository = new ExpenseRepository(ApplicationProvider.getApplicationContext(), mDatabase,
            () -> TODAY.atTime(12, 0));
        mData = mRepository.insightsData(new MutableLiveData<>(new InsightsChoice()),
            new MutableLiveData<>(null), mToday, new MutableLiveData<>(InsightsLayout.DEFAULT),
            EnumSet.of(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY));
        mHome = group("Home", null, null);
        // INS-4: the trip is in January, but only the dates of its expenses count.
        mTrip = group("Trip", LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31));
    }

    @After
    public void close() {
        mDatabase.close();
    }

    private UUID group(String name, LocalDate start, LocalDate end) {
        return Await.<GroupResult>result(
            c -> mRepository.addCustomGroup(name, start, end, c)).group.id;
    }

    private Expense add(UUID group, String title, String date, long amount) {
        return add(new Expense(UUID.randomUUID(), group, title, LocalDateTime.parse(date), amount));
    }

    private Expense add(Expense expense) {
        assertTrue(Await.<Boolean>result(c -> mRepository.addExpense(expense, c)));
        return expense;
    }

    /** Waits until the change before it has arrived. */
    private <T> void assertBecomes(String expected, LiveData<T> data,
                                   java.util.function.Function<T, String> text) {
        String[] last = new String[1];
        try {
            Await.value(data, value -> expected.equals(last[0] = text.apply(value)));
        } catch (AssertionError e) {
            assertEquals(expected, last[0]);
            throw e;
        }
    }

    private void assertBiggest(String expected, boolean withoutRecurring) {
        assertBecomes(expected, mData.biggest(MARCH, APRIL, withoutRecurring), items -> {
            List<String> titles = new ArrayList<>();
            for (ExpenseItem item : items) titles.add(item.expense.title);
            return String.join(",", titles);
        });
    }

    private void assertSums(String expected) {
        assertBecomes(expected, mData.currencySums(MARCH, APRIL), sums -> {
            List<String> texts = new ArrayList<>();
            for (CurrencySum sum : sums) {
                texts.add(sum.currency + " " + sum.sumMinor + " " + sum.worthMinor + " "
                    + sum.expenseCount);
            }
            return String.join(", ", texts);
        });
    }

    private void assertCount(int expected) {
        assertBecomes("" + expected, mData.countAboveZero(MARCH, APRIL), String::valueOf);
    }

    /** INS-3 */
    @Test
    public void trashOfBothKinds_isLeftOut_untilItIsBack() {
        Expense tea = add(mHome, "Tea", "2026-03-02T08:00", 100);
        add(mTrip, "Hotel", "2026-03-03T08:00", 500);
        assertBiggest("Hotel,Tea", true);
        assertCount(2);
        assertSums("INR 600 600 2");

        UndoToken group = Await.result(c -> mRepository.deleteGroup(mTrip, c));
        assertBiggest("Tea", true);
        assertCount(1);
        assertSums("INR 100 100 1");
        assertBecomes("1", mData.history, history -> "" + history.all.size());
        assertBecomes("true", mData.hasExpenses, String::valueOf);

        UndoToken expense = Await.result(
            c -> mRepository.deleteExpenses(Collections.singletonList(tea.id), c));
        assertBiggest("", true);
        assertCount(0);
        assertSums("");
        assertBecomes("0", mData.history, history -> "" + history.all.size());
        assertBecomes("false", mData.hasExpenses, String::valueOf);

        Await.<Boolean>result(c -> mRepository.undo(expense, c));
        Await.<Boolean>result(c -> mRepository.undo(group, c));
        assertBiggest("Hotel,Tea", true);
        assertCount(2);
        assertSums("INR 600 600 2");
        assertBecomes("true", mData.hasExpenses, String::valueOf);
    }

    @Test
    public void time_isCutToTheSecond() {
        add(mTrip, "before", "2026-02-28T23:59:59", 900);
        add(mTrip, "first", "2026-03-01T00:00", 100);
        add(mTrip, "last", "2026-03-31T23:59:59", 200);
        add(mTrip, "after", "2026-04-01T00:00", 900);
        assertBiggest("last,first", true);
        assertCount(2);
        assertSums("INR 300 300 2");
    }

    @Test
    public void biggest_equalOnesByDateThenById_onlyAboveZero_atMostTen() {
        LocalDateTime noon = LocalDateTime.of(2026, 3, 5, 12, 0);
        add(new Expense(new UUID(0, 2), mHome, "b", noon, 300));
        add(new Expense(new UUID(0, 1), mHome, "a", noon, 300));
        add(mHome, "later", "2026-03-05T12:01", 300);
        add(mHome, "refund", "2026-03-06T12:00", -5_000);
        add(mHome, "free", "2026-03-06T12:00", 0);
        assertBiggest("later,a,b", true);
        assertCount(3);
        for (int i = 1; i <= 9; i++) add(mTrip, "" + i, "2026-03-07T12:00", 1_000 - i);
        assertBiggest("1,2,3,4,5,6,7,8,9,later", true);
        assertCount(12);
    }

    @Test
    public void biggest_withAndWithoutRecurringExpenses() {
        add(mHome, "Tea", "2026-03-02T08:00", 100);
        RecurringRule rent = RecurringRule.create("Rent", 20_000, null, null, null, mHome, Unit.MONTH,
            1, LocalDate.of(2026, 3, 1), null);
        assertEquals("March and April", 2,
            Await.<RecurringResult>result(c -> mRepository.addRule(rent, c)).added);
        assertBiggest("Tea", true);
        assertBiggest("Rent,Tea", false);
        assertCount(2);
        // It stays recurring when the rule is gone.
        mDatabase.recurringDao().deleteRule(rent.id);
        assertBiggest("Tea", true);
        assertTrue(Await.value(mData.biggest(MARCH, APRIL, false)).get(0).isRecurring);
    }

    @Test
    public void currencies_eachExpenseAtItsOwnRate() {
        add(mHome, "Rice", "2026-03-02T08:00", 9_000_00);
        for (String[] each : new String[][] {{"USD", "300", "84.5"}, {"USD", "100", "83"},
            {"JPY", "5000", "0.56"}, {"EUR", "-50", "90"}, {"CHF", "28", "100"}}) {
            add(new Expense(UUID.randomUUID(), mTrip, "x", LocalDateTime.of(2026, 3, 9, 9, 0),
                Long.parseLong(each[1]) * 100).withCurrency(each[0], each[2], "INR"));
        }
        assertSums("USD 40000 3365000 2, INR 900000 900000 1, CHF 2800 280000 1, "
            + "JPY 500000 280000 1, EUR -5000 -450000 1");
        assertBecomes("INR", mData.rates, rates -> rates.main);
        assertEquals(Arrays.asList("INR", "CHF", "EUR", "JPY", "USD"),
            Await.value(mData.rates).codes());
    }

    @Test
    public void rulesAndTheirRecordsAfterToday() {
        Expense dentist = add(mHome, "Dentist", "2026-04-20T09:00", 1_500);
        RecurringRule rule = RecurringRule.create("Dentist", 1_500, null, null, null, null,
            Unit.MONTH, 1, LocalDate.of(2026, 4, 20), null);
        Await.<RecurringResult>result(c -> mRepository.addRuleFrom(dentist.id, rule, c));
        RecurringRule rent = RecurringRule.create("Rent", 20_000, null, null, null, null, Unit.MONTH,
            1, LocalDate.of(2026, 4, 1), null);
        Await.<RecurringResult>result(c -> mRepository.addRule(rent, c));
        assertBecomes("2", mData.rules, rules -> "" + rules.size());
        assertBecomes("2026-04-20", mData.occurrencesAfterToday,
            days -> days.size() == 1 && days.get(0).ruleId.equals(rule.id)
                ? days.get(0).day.toString() : "" + days.size());
        // Its record stays, so the day is not due again.
        Await.<UndoToken>result(
            c -> mRepository.deleteExpenses(Collections.singletonList(dentist.id), c));
        assertBecomes("1", mData.occurrencesAfterToday, days -> "" + days.size());
        mToday.setValue(LocalDate.of(2026, 4, 20));
        assertBecomes("0", mData.occurrencesAfterToday, days -> "" + days.size());
        assertFalse(Await.value(mData.rules).isEmpty());
    }
}
