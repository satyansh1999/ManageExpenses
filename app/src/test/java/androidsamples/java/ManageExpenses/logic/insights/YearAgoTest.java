package androidsamples.java.ManageExpenses.logic.insights;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import androidsamples.java.ManageExpenses.logic.insights.InsightsChoice.Days;
import androidsamples.java.ManageExpenses.logic.insights.InsightsChoice.Span;

/** Each month beside the same one a year before. Today is Friday, April 10, 2026. */
public class YearAgoTest {
    private final List<Spending> mSpending = new ArrayList<>();
    private LocalDate mToday = day("2026-04-10");

    private static LocalDate day(String date) {
        return LocalDate.parse(date);
    }

    private static Days days(String from, String until) {
        return new Days(day(from), day(until));
    }

    private void add(String date, long amount) {
        mSpending.add(new Spending(day(date).atTime(12, 0), amount, null, null, false));
    }

    private YearAgo yearAgo(Consumer<InsightsChoice> change) {
        return YearAgo.of(new SpendingHistory(mSpending),
            InsightsTime.of(new InsightsChoice().with(change), mToday));
    }

    private YearAgo yearAgo() {
        return yearAgo(choice -> {});
    }

    private YearAgo during(String from, String until) {
        return yearAgo(choice -> {
            choice.span = Span.DATES;
            choice.dates = days(from, until);
        });
    }

    @Test
    public void example() {
        add("2025-01-05", 2_500_000);
        add("2025-02-10", 2_800_000);
        add("2025-03-31", 4_000_000);
        add("2025-04-10", 700_000);
        add("2025-04-11", 2_400_000);
        add("2025-12-25", 900_000);
        add("2026-01-31", 3_000_000);
        add("2026-02-28", 2_800_000);
        add("2026-03-01", 3_500_000);
        add("2026-04-01", 1_200_000);
        YearAgo result = yearAgo();
        assertEquals(6, result.months.size());
        assertEquals(YearMonth.of(2025, 11), result.months.get(0));
        assertEquals(2, result.firstCompared);
        assertFalse(result.isCompared(1));
        assertTrue(result.isCompared(2));
        assertArrayEquals(new long[] {0, 900_000, 3_000_000, 2_800_000, 3_500_000, 1_200_000},
            result.own);
        assertArrayEquals(new long[] {0, 0, 2_500_000, 2_800_000, 4_000_000, 700_000},
            result.before);
        assertEquals(10_500_000, result.ownTotal);
        assertEquals(10_000_000, result.beforeTotal);
        assertEquals(5, (long) ChartMath.change(result.beforeTotal, result.ownTotal));
        assertEquals(days("2026-01-01", "2026-04-10"), result.ownDays(-1));
        assertEquals(days("2025-01-01", "2025-04-10"), result.beforeDays(-1));
        assertEquals(days("2026-03-01", "2026-03-31"), result.ownDays(4));
        assertEquals(days("2025-03-01", "2025-03-31"), result.beforeDays(4));
        assertEquals(5, result.currentMonth);
        assertEquals(days("2026-04-01", "2026-04-10"), result.unfinished());
        assertFalse(result.isShortened);
    }

    // INS-23

    @Test
    public void laterDaysOfTheCurrentMonth_countOnNeitherSide() {
        add("2025-01-05", 100);
        add("2025-04-10", 1);
        add("2025-04-20", 5_000);
        add("2026-04-10", 2);
        add("2026-04-20", 7_000);
        YearAgo result = yearAgo();
        assertEquals(2, result.own[5]);
        assertEquals(1, result.before[5]);
    }

    // INS-24

    @Test
    public void atMostTheLatestTwelveMonths() {
        add("2020-01-05", 100);
        YearAgo result = during("2023-05-01", "2026-04-30");
        assertEquals(12, result.months.size());
        assertEquals(YearMonth.of(2025, 5), result.months.get(0));
        assertTrue(result.isShortened);
        assertEquals("all of them", 0, result.firstCompared);
        assertFalse(yearAgo(choice -> choice.span = Span.TWELVE_MONTHS).isShortened);
        assertFalse("later months are not cut, but not there yet",
            during("2025-05-01", "2026-12-31").isShortened);
        assertEquals(12, during("2025-05-01", "2026-12-31").months.size());
    }

    @Test
    public void february_isComparedToItsLastDay() {
        assertEquals(days("2024-02-01", "2024-02-29"),
            YearAgo.yearBefore(days("2025-02-01", "2025-02-28")));
        assertEquals(days("2023-02-01", "2023-02-28"),
            YearAgo.yearBefore(days("2024-02-01", "2024-02-29")));
        assertEquals("not the last day", days("2023-02-01", "2023-02-28"),
            YearAgo.yearBefore(days("2024-02-01", "2024-02-28")));
        assertEquals(days("2024-02-01", "2024-02-27"),
            YearAgo.yearBefore(days("2025-02-01", "2025-02-27")));
        assertEquals(days("2023-02-28", "2023-02-28"),
            YearAgo.yearBefore(days("2024-02-29", "2024-02-29")));
        assertEquals(days("2023-02-28", "2023-03-05"),
            YearAgo.yearBefore(days("2024-02-29", "2024-03-05")));

        add("2023-01-01", 100);
        add("2024-02-29", 7);
        add("2025-02-28", 9);
        mToday = day("2025-02-28");
        YearAgo result = yearAgo();
        assertEquals(9, result.own[5]);
        assertEquals("today is the last day of the month", 7, result.before[5]);
        assertNull("it counts as a whole", result.unfinished());
        mToday = day("2025-02-27");
        assertEquals(0, yearAgo().before[5]);
    }

    @Test
    public void chosenDates_haveTheSameDaysAYearBefore() {
        add("2024-01-01", 100);
        add("2024-11-14", 1);
        add("2024-11-15", 2);
        add("2025-02-10", 4);
        add("2025-02-11", 8);
        add("2025-11-14", 10);
        add("2025-11-15", 20);
        add("2026-02-10", 40);
        add("2026-02-11", 80);
        YearAgo result = during("2025-11-15", "2026-02-10");
        assertArrayEquals(new long[] {20, 0, 0, 40}, result.own);
        assertArrayEquals(new long[] {2, 0, 0, 4}, result.before);
        assertEquals(days("2025-11-15", "2026-02-10"), result.ownDays(-1));
        assertEquals(days("2024-11-15", "2025-02-10"), result.beforeDays(-1));
        assertEquals(-1, result.currentMonth);
        assertNull(result.unfinished());
    }

    @Test
    public void chosenDates_insideTheCurrentMonth() {
        add("2024-01-01", 100);
        add("2025-04-05", 1);
        add("2025-04-06", 2);
        add("2025-04-10", 4);
        assertEquals(1, during("2026-04-02", "2026-04-05").before[0]);
        assertEquals("until today", 6, during("2026-04-06", "2026-04-20").before[0]);
        assertEquals(days("2026-04-06", "2026-04-10"),
            during("2026-04-06", "2026-04-20").unfinished());
    }

    // INS-25

    @Test
    public void beforeTheFirstExpense_isNoData_afterItIsZero() {
        add("2025-02-28", 100); // the whole month counts
        add("2026-02-10", 300);
        YearAgo result = yearAgo();
        assertEquals(3, result.firstCompared);
        assertEquals(YearMonth.of(2026, 2), result.months.get(3));
        assertEquals(100, result.before[3]);
        assertEquals("March 2025 had none", 0, result.before[4]);
        assertTrue(result.isCompared(4));
        assertEquals(300, result.ownTotal);
    }

    @Test
    public void monthsBeforeTheFirstExpense_areNotThere() {
        add("2026-02-10", 300);
        YearAgo result = yearAgo();
        assertEquals(3, result.months.size());
        assertEquals(YearMonth.of(2026, 2), result.months.get(0));
        assertFalse(result.hasComparison());
        assertTrue(result.hasExpenses);
    }

    @Test
    public void nothingToCompare() {
        assertFalse(yearAgo().hasComparison());
        assertFalse(yearAgo().hasExpenses);
        add("2020-01-01", 100);
        YearAgo empty = yearAgo();
        assertFalse(empty.hasExpenses);
        assertFalse(empty.isInFuture);
        add("2026-04-20", 300);
        assertTrue("entered for later", yearAgo().hasExpenses);
        YearAgo future = during("2026-04-11", "2026-05-31");
        assertTrue(future.isInFuture && future.hasExpenses);
        assertTrue(future.months.isEmpty());
        assertFalse(future.hasComparison());
        mSpending.clear();
        add("2027-01-01", 1);
        assertFalse("the first expense is after today", yearAgo().hasComparison());
    }
}
