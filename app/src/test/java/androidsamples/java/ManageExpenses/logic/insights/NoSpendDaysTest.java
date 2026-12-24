package androidsamples.java.ManageExpenses.logic.insights;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import androidsamples.java.ManageExpenses.logic.insights.NoSpendDays.State;

/** The days without spending, with the example of the specification. */
public class NoSpendDaysTest {
    private static final LocalDate TODAY = LocalDate.of(2026, 4, 10);

    private final List<Spending> mSpending = new ArrayList<>();
    private final InsightsChoice mChoice = new InsightsChoice();
    private LocalDate mToday = TODAY;

    private void add(LocalDate date, long amount, boolean isRecurring) {
        mSpending.add(new Spending(date.atTime(23, 59), amount, null, null, isRecurring));
    }

    private void add(LocalDate date, long amount) {
        add(date, amount, false);
    }

    private void choose(LocalDate from, LocalDate until) {
        mChoice.span = InsightsChoice.Span.DATES;
        mChoice.dates = days(from, until);
    }

    private static InsightsChoice.Days days(LocalDate from, LocalDate until) {
        return new InsightsChoice.Days(from, until);
    }

    private static LocalDate march(int day) {
        return LocalDate.of(2026, 3, day);
    }

    private NoSpendDays numbers(boolean withoutRecurring) {
        return NoSpendDays.of(new SpendingHistory(mSpending), InsightsTime.of(mChoice, mToday),
            withoutRecurring);
    }

    private NoSpendDays numbers() {
        return numbers(true);
    }

    @Test
    public void exampleOfTheSpecification() {
        choose(march(1), march(31));
        add(LocalDate.of(2026, 1, 1), 100);
        for (int day : new int[] {2, 5, 6, 14, 15, 20, 31}) add(march(day), 100);
        add(march(1), 2_000_000, true);
        add(march(25), -500);
        NoSpendDays numbers = numbers();
        assertEquals(State.NUMBERS, numbers.state);
        assertEquals(days(march(1), march(31)), numbers.days);
        assertEquals(24, numbers.free);
        assertEquals(31, numbers.count);
        assertEquals(77, numbers.percent);
        assertEquals(10, numbers.longestLength());
        assertEquals(days(march(21), march(30)), numbers.longest);
        assertFalse(numbers.isGoingOn);

        numbers = numbers(false);
        assertEquals(23, numbers.free);
        assertEquals(74, numbers.percent);
        assertEquals(days(march(21), march(30)), numbers.longest);
    }

    /** INS-33. */
    @Test
    public void today_neverCounts() {
        choose(march(30), LocalDate.of(2026, 4, 30));
        add(march(30), 100);
        NoSpendDays without = numbers();
        assertEquals(days(march(30), LocalDate.of(2026, 4, 9)), without.days);
        assertEquals(11, without.count);
        assertEquals(10, without.free);
        add(TODAY, 100);
        assertEquals("neither way", 10, numbers().free);
        assertEquals(11, numbers().count);
        assertTrue(numbers().isGoingOn);
        assertEquals(days(march(31), LocalDate.of(2026, 4, 9)), numbers().longest);
    }

    /** INS-33. */
    @Test
    public void refund_isNoSpending_andUndoesNone() {
        choose(march(1), march(10));
        add(march(1), 100);
        add(march(4), 100);
        add(march(4), -100);
        add(march(6), -100);
        assertEquals(8, numbers().free);
        assertEquals(days(march(5), march(10)), numbers().longest);
    }

    @Test
    public void ofEquallyLongRuns_theLatest_cutAtTheEdges() {
        choose(LocalDate.of(2026, 2, 25), march(6));
        add(LocalDate.of(2026, 1, 1), 100);
        add(march(2), 100); // five days before it, and four after it
        assertEquals("across months", days(LocalDate.of(2026, 2, 25), march(1)), numbers().longest);
        choose(LocalDate.of(2026, 2, 26), march(6));
        assertEquals(days(march(3), march(6)), numbers().longest);
        assertFalse("it goes on, but not in this time", numbers().isGoingOn);
    }

    @Test
    public void everyDay() {
        choose(march(1), march(7));
        for (int day = 1; day <= 7; day++) add(march(day), 1);
        NoSpendDays numbers = numbers();
        assertEquals(State.NUMBERS, numbers.state);
        assertEquals(0, numbers.free);
        assertEquals(0, numbers.percent);
        assertNull(numbers.longest);
        assertEquals(0, numbers.longestLength());
        assertFalse(numbers.isGoingOn);
    }

    @Test
    public void onlyRecurring_isAllFree() {
        choose(march(1), march(7));
        add(march(1), 500, true);
        assertEquals(100, numbers().percent);
        assertEquals(6, numbers(false).free);
    }

    @Test
    public void withoutNumbers_saysWhy() {
        assertEquals(State.NO_EXPENSES, numbers().state);
        add(TODAY.minusDays(6), 100);
        assertEquals("six days until yesterday", State.HISTORY_TOO_SHORT, numbers().state);
        add(TODAY.minusDays(7), 100);
        assertEquals(State.NUMBERS, numbers().state);
        choose(TODAY.minusDays(6), TODAY);
        assertEquals(State.TIME_TOO_SHORT, numbers().state);
        choose(TODAY.plusDays(1), TODAY.plusDays(90));
        assertEquals("in the future", State.TIME_TOO_SHORT, numbers().state);
        choose(LocalDate.of(2020, 1, 1), LocalDate.of(2020, 4, 4));
        assertEquals("before the first", State.NO_EXPENSES, numbers().state);

        mToday = LocalDate.of(2027, 1, 4);
        mChoice.span = InsightsChoice.Span.THIS_YEAR;
        assertEquals("the year is too young", State.TIME_TOO_SHORT, numbers().state);
    }

    @Test
    public void onlyExpensesFromTodayOn_areTooFew() {
        add(TODAY, 100);
        assertEquals(State.HISTORY_TOO_SHORT, numbers().state);
        mSpending.clear();
        add(TODAY.plusDays(3), 100);
        assertEquals(State.HISTORY_TOO_SHORT, numbers().state);
    }
}
