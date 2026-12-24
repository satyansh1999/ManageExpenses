package androidsamples.java.ManageExpenses.logic.insights;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.Arrays;
import java.util.Collections;

import androidsamples.java.ManageExpenses.logic.insights.InsightsChoice.Days;
import androidsamples.java.ManageExpenses.logic.insights.InsightsChoice.Span;
import androidsamples.java.ManageExpenses.logic.insights.InsightsChoice.WeekSpan;
import androidsamples.java.ManageExpenses.logic.search.SearchFilter;

/** The time that the sections of the tab Insights share, and the days of their expenses. */
public class InsightsTimeTest {
    private static final LocalDate TODAY = LocalDate.of(2026, 4, 10);

    private static LocalDate day(String date) {
        return LocalDate.parse(date);
    }

    private static InsightsTime dates(String from, String until) {
        return InsightsTime.of(new InsightsChoice().with(choice -> {
            choice.span = Span.DATES;
            choice.dates = new Days(day(from), day(until));
        }), TODAY);
    }

    @Test
    public void wholeMonths_untilTheEndOfTheCurrentOne() {
        InsightsTime time = InsightsTime.of(new InsightsChoice(), TODAY);
        assertEquals(new Days(day("2025-11-01"), day("2026-04-30")), time.days);
        assertEquals(6, time.months.size());
        assertTrue(time.isWholeMonths());
        assertEquals(YearMonth.of(2025, 11), time.months.get(0));
        assertEquals(5, time.currentMonth());
        assertFalse(time.isShortened);
        assertEquals(TODAY, time.today);
        InsightsTime year = InsightsTime.of(
            new InsightsChoice().with(choice -> choice.span = Span.THIS_YEAR), TODAY);
        assertEquals(new Days(day("2026-01-01"), day("2026-04-30")), year.days);
    }

    @Test
    public void chosenDates_canBeginAndEndInsideAMonth() {
        InsightsTime time = dates("2025-11-15", "2026-02-10");
        assertEquals(day("2025-11-15"), time.firstDay(0));
        assertEquals(day("2025-11-30"), time.lastDay(0));
        assertEquals(day("2026-02-01"), time.firstDay(3));
        assertEquals(day("2026-02-10"), time.lastDay(3));
        assertEquals("not in it", -1, time.currentMonth());
        assertTrue(time.contains(day("2025-11-15")) && time.contains(day("2026-02-10")));
        assertFalse(time.contains(day("2025-11-14")) || time.contains(day("2026-02-11")));
        assertFalse(time.isWholeMonths() || dates("2025-11-01", "2026-02-27").isWholeMonths()
            || dates("2025-11-02", "2026-02-28").isWholeMonths());
        assertTrue(dates("2025-11-01", "2026-02-28").isWholeMonths());
    }

    @Test
    public void isWhole_onlyWithAllDaysOfAMonth_orUntilToday() {
        InsightsTime cut = dates("2025-11-15", "2026-02-10");
        assertFalse(cut.isWhole(0) || cut.isWhole(3));
        assertTrue(cut.isWhole(1) && cut.isWhole(2));
        assertTrue(InsightsTime.of(new InsightsChoice(), TODAY).isWhole(5));
        assertTrue(dates("2026-03-01", "2026-04-10").isWhole(1));
        assertFalse("ends before today", dates("2026-03-01", "2026-04-09").isWhole(1));
        assertFalse(dates("2026-04-02", "2026-04-10").isWhole(0));
    }

    @Test
    public void moreThan36Months_areCutToTheLatest() {
        InsightsTime time = dates("2020-05-05", "2026-02-10");
        assertTrue(time.isShortened);
        assertEquals(Insights.MAX_MONTHS, time.months.size());
        assertEquals(new Days(day("2023-03-01"), day("2026-02-10")), time.days);
        assertFalse("a part of a month counts as one", dates("2023-03-31", "2026-02-01").isShortened);
        assertTrue(dates("2023-02-28", "2026-02-01").isShortened);
    }

    @Test
    public void momentsForTheDatabase() {
        InsightsTime time = dates("2025-11-15", "2025-12-31");
        assertEquals(LocalDateTime.of(2025, 11, 15, 0, 0), time.from());
        assertEquals("after the last second", LocalDateTime.of(2026, 1, 1, 0, 0), time.before());
    }

    @Test
    public void filters_ofAMonthAndOfAll() {
        InsightsTime time = dates("2025-11-15", "2026-02-10");
        SearchFilter notSet =
            SearchFilter.ALL.withCategories(Collections.singleton(SearchFilter.NOT_SET));
        assertEquals(notSet.withDates(day("2025-11-15"), day("2026-02-10")), time.during(-1, notSet));
        assertEquals(notSet.withDates(day("2025-11-15"), day("2025-11-30")), time.during(0, notSet));
        assertEquals(notSet.withDates(day("2025-12-01"), day("2025-12-31")), time.during(1, notSet));
    }

    @Test
    public void equal_ifTheDaysAre() {
        InsightsTime time = InsightsTime.of(new InsightsChoice(), TODAY);
        InsightsTime same = InsightsTime.of(new InsightsChoice().with(choice -> {
            choice.combined = true;
            choice.weekSpan = WeekSpan.ALL;
        }), TODAY);
        assertEquals(time, same);
        assertEquals(time.hashCode(), same.hashCode());
        assertNotEquals("another today", time, InsightsTime.of(new InsightsChoice(), TODAY.plusDays(1)));
        assertNotEquals(time, dates("2025-11-01", "2026-04-29"));
        assertNotEquals("one of them was cut",
            dates("2023-03-01", "2026-02-10"), dates("2020-05-05", "2026-02-10"));
    }

    @Test
    public void daysByWeekday() {
        assertEquals(new Days(day("2026-03-14"), TODAY),
            InsightsChoice.daysOf(WeekSpan.FOUR_WEEKS, null, TODAY));
        assertEquals(new Days(day("2026-01-11"), TODAY),
            InsightsChoice.daysOf(WeekSpan.THREE_MONTHS, null, TODAY));
        Days dates = new Days(day("2025-01-01"), day("2027-01-01"));
        assertEquals("as they were chosen", dates,
            InsightsChoice.daysOf(WeekSpan.DATES, dates, TODAY));
        assertEquals("other times ignore them", new Days(day("2026-01-01"), TODAY),
            InsightsChoice.daysOf(WeekSpan.THIS_YEAR, dates, TODAY));
        assertEquals("without dates", InsightsChoice.daysOf(WeekSpan.THREE_MONTHS, null, TODAY),
            InsightsChoice.daysOf(WeekSpan.DATES, null, TODAY));
    }

    @Test
    public void history_knowsItsFirstAndLastDay() {
        SpendingHistory none = new SpendingHistory(Collections.emptyList());
        assertNull(none.first);
        assertNull(none.last);
        SpendingHistory history = new SpendingHistory(Arrays.asList(
            new Spending(LocalDateTime.of(2026, 2, 1, 8, 0), 1, null, null, false),
            new Spending(LocalDateTime.of(2026, 5, 1, 0, 0), 1, null, null, false),
            new Spending(LocalDateTime.of(2025, 1, 5, 23, 59), 1, null, null, false)));
        assertEquals(day("2025-01-05"), history.first);
        assertEquals("also after today", day("2026-05-01"), history.last);
    }
}
