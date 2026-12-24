package androidsamples.java.ManageExpenses.logic.insights;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

import androidsamples.java.ManageExpenses.data.database.BuiltInLabels;
import androidsamples.java.ManageExpenses.logic.money.Money;
import androidsamples.java.ManageExpenses.logic.search.SearchFilter;

/** The rules of the charts over time. Today is a Wednesday in June. */
public class InsightsTest {
    private static final LocalDate TODAY = LocalDate.of(2026, 6, 10);
    private static final Set<DayOfWeek> WEEKEND =
        EnumSet.of(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY);
    private static final UUID FOOD = BuiltInLabels.CATEGORIES.get(0).id;
    private static final UUID TRAVEL = BuiltInLabels.CATEGORIES.get(2).id;

    private final List<Spending> mSpending = new ArrayList<>();
    private LocalDate mToday = TODAY;
    private YearMonth mCalendarMonth;

    private void add(LocalDateTime date, long amount, UUID category, UUID type) {
        mSpending.add(new Spending(date, amount, category, type, false));
    }

    private void add(int year, int month, int day, long amount) {
        add(LocalDate.of(year, month, day).atTime(12, 0), amount, FOOD, BuiltInLabels.NEED);
    }

    private Insights insights(Consumer<InsightsChoice> change) {
        return Insights.create(new SpendingHistory(mSpending), BuiltInLabels.CATEGORIES,
            BuiltInLabels.TYPES, new InsightsChoice().with(change), mCalendarMonth, WEEKEND, mToday,
            InsightsLayout.DEFAULT.shown());
    }

    private Insights insights() {
        return insights(choice -> {});
    }

    private static Consumer<InsightsChoice> dates(LocalDate from, LocalDate until) {
        return choice -> {
            choice.span = InsightsChoice.Span.DATES;
            choice.dates = new InsightsChoice.Days(from, until);
        };
    }

    private static Consumer<InsightsChoice> weekDates(LocalDate from, LocalDate until) {
        return choice -> {
            choice.weekSpan = InsightsChoice.WeekSpan.DATES;
            choice.weekDates = new InsightsChoice.Days(from, until);
        };
    }

    private static Consumer<InsightsChoice> categories(UUID... ids) {
        return choice -> choice.categories = Arrays.asList(ids);
    }

    // By month

    @Test
    public void months_ofEachSpan() {
        assertEquals(6, insights().months.size());
        assertEquals(YearMonth.of(2026, 1), insights().months.get(0));
        assertEquals(5, insights().currentMonth());
        assertEquals(YearMonth.of(2025, 7), insights(
            choice -> choice.span = InsightsChoice.Span.TWELVE_MONTHS).months.get(0));
        mToday = LocalDate.of(2026, 1, 1);
        Insights year = insights(choice -> choice.span = InsightsChoice.Span.THIS_YEAR);
        assertEquals(Collections.singletonList(YearMonth.of(2026, 1)), year.months);
    }

    @Test
    public void anExpenseCountsInTheMonthOfItsDate_toTheSecond() {
        add(LocalDateTime.of(2026, 3, 31, 23, 59, 59), 1, FOOD, null);
        add(LocalDateTime.of(2026, 4, 1, 0, 0), 2, FOOD, null);
        add(LocalDateTime.of(2025, 12, 31, 23, 59, 59), 100, FOOD, null);
        add(LocalDateTime.of(2026, 7, 1, 0, 0), 100, FOOD, null);
        Insights result = insights();
        assertArrayEquals(new long[] {0, 0, 1, 2, 0, 0}, result.all.amounts);
        assertEquals(3, result.all.total);
    }

    @Test
    public void average_withoutTheCurrentMonth_andWithEmptyMonthsAfterTheFirstExpense() {
        add(2026, 2, 28, 900);
        add(2026, 4, 1, 300);
        add(2026, 6, 1, 1_000_000);
        Insights result = insights();
        assertEquals("February to May", 4, result.averagedMonths);
        assertEquals(Long.valueOf(300), result.all.average);
    }

    @Test
    public void average_startsBeforeTheChosenTime_ifThereWereExpenses() {
        add(2025, 3, 1, 1);
        add(2026, 5, 1, 500);
        assertEquals(5, insights().averagedMonths);
        assertEquals(Long.valueOf(100), insights().all.average);
    }

    @Test
    public void average_needsTwoWholeMonths() {
        add(2026, 5, 1, 500);
        assertEquals(1, insights().averagedMonths);
        assertNull(insights().all.average);
        assertNull(insights().chosenCategories.average);
        add(2026, 4, 30, 100);
        assertEquals(Long.valueOf(300), insights().all.average);
    }

    @Test
    public void average_leavesOutMonthsThatAreOnlyPartlyChosen() {
        for (int month = 1; month <= 5; month++) add(2026, month, 10, month * 100);
        Insights result = insights(dates(LocalDate.of(2026, 1, 2), LocalDate.of(2026, 4, 29)));
        assertArrayEquals(new long[] {100, 200, 300, 400}, result.all.amounts);
        assertEquals("February and March", Long.valueOf(250), result.all.average);
        assertEquals(LocalDate.of(2026, 1, 2), result.firstDay(0));
        assertEquals(LocalDate.of(2026, 1, 31), result.lastDay(0));
        assertEquals(LocalDate.of(2026, 4, 29), result.lastDay(3));
        assertEquals(-1, result.currentMonth());
    }

    @Test
    public void average_leavesOutTheFuture() {
        add(2026, 4, 1, 100);
        add(2026, 5, 1, 300);
        add(2026, 7, 1, 1_000_000);
        Insights result = insights(dates(LocalDate.of(2026, 4, 1), LocalDate.of(2026, 7, 31)));
        assertEquals(1_000_000, result.all.amounts[3]);
        assertEquals(Long.valueOf(200), result.all.average);
    }

    @Test
    public void average_canBeBelowZero_andIsRounded() {
        add(2026, 4, 1, -1_000);
        add(2026, 5, 1, 399);
        assertEquals(Long.valueOf(-301), insights().all.average);
        assertArrayEquals(new long[] {0, 0, 0, -1_000, 399, 0}, insights().all.amounts);
    }

    @Test
    public void onlyTheLatestMonthsAreShown() {
        add(2020, 1, 1, 5);
        add(2026, 5, 1, 7);
        Insights result = insights(dates(LocalDate.of(2020, 1, 1), LocalDate.of(2026, 5, 31)));
        assertTrue(result.isShortened);
        assertEquals(Insights.MAX_MONTHS, result.months.size());
        assertEquals(YearMonth.of(2026, 5), result.months.get(35));
        assertEquals("what is not shown is not counted", 7, result.all.total);
        assertEquals(LocalDate.of(2023, 6, 1), result.firstDay(0));
        assertFalse(insights(dates(LocalDate.of(2023, 6, 30), LocalDate.of(2026, 5, 1))).isShortened);
    }

    @Test
    public void withoutExpenses() {
        Insights nothing = insights();
        assertFalse(nothing.hasExpenses);
        assertFalse(nothing.hasExpensesInMonths);
        assertNull(nothing.all.average);
        assertTrue(nothing.categories.isEmpty());
        assertNull(nothing.weekdays);
        assertEquals(0, nothing.calendar.highest);
        add(2020, 1, 1, 5);
        assertTrue(insights().hasExpenses);
        assertFalse(insights().hasExpensesInMonths);
    }

    // Categories

    @Test
    public void withoutAChoice_theLargestCategoryIsShown() {
        add(2026, 5, 1, 100);
        add(LocalDateTime.of(2026, 5, 1, 0, 0), 300, TRAVEL, null);
        add(LocalDateTime.of(2026, 5, 1, 0, 0), 9_000, null, null);
        assertEquals(1, insights().categories.size());
        assertEquals("Not set is no category", TRAVEL, insights().categories.get(0).id);
    }

    @Test
    public void severalCategories_andTheirSum() {
        add(2026, 5, 1, 100);
        add(2026, 4, 1, 60);
        add(LocalDateTime.of(2026, 5, 1, 0, 0), 300, TRAVEL, null);
        add(LocalDateTime.of(2026, 5, 1, 0, 0), 9_000, null, null);
        Insights result = insights(categories(SearchFilter.NOT_SET, FOOD, TRAVEL));
        assertEquals(TRAVEL, result.categories.get(0).id);
        assertEquals(FOOD, result.categories.get(1).id);
        assertNull(result.categories.get(2).id);
        assertArrayEquals(new long[] {0, 0, 0, 60, 9_400, 0}, result.chosenCategories.amounts);
        assertEquals(Long.valueOf(4_730), result.chosenCategories.average);
        assertEquals("all others count here", 9_460, result.all.total);
    }

    @Test
    public void aChosenCategoryWithoutExpenses_isThere() {
        add(LocalDateTime.of(2026, 5, 1, 0, 0), 9_000, null, null);
        Insights result = insights(categories(TRAVEL, SearchFilter.NOT_SET));
        assertEquals(TRAVEL, result.categories.get(0).id);
        assertEquals(0, result.categories.get(0).total);
        assertNull("Not set stays last", result.categories.get(1).id);
    }

    @Test
    public void deletedCategories_areLeftOut() {
        add(2026, 5, 1, 100);
        UUID deleted = UUID.randomUUID();
        add(LocalDateTime.of(2026, 5, 1, 0, 0), 300, TRAVEL, null);
        assertEquals("instead of nothing", TRAVEL,
            insights(categories(deleted)).categories.get(0).id);
        Insights result = insights(categories(deleted, FOOD));
        assertEquals(1, result.categories.size());
        assertEquals(FOOD, result.categories.get(0).id);
    }

    @Test
    public void notMoreThanFiveCategories() {
        UUID[] ids = new UUID[8];
        for (int i = 0; i < ids.length; i++) {
            ids[i] = BuiltInLabels.CATEGORIES.get(i).id;
            add(LocalDateTime.of(2026, 5, 1, 0, 0), 100 + i, ids[i], null);
        }
        Insights result = insights(categories(ids));
        assertEquals(Insights.MAX_CATEGORIES, result.categories.size());
        assertEquals("the largest", ids[7], result.categories.get(0).id);
        assertEquals(107 + 106 + 105 + 104 + 103, result.chosenCategories.total);
    }

    // Types

    @Test
    public void types_inTheUsersOrder_withSharesThatAddUp() {
        add(LocalDateTime.of(2026, 5, 1, 0, 0), 100, null, null);
        add(LocalDateTime.of(2026, 5, 2, 0, 0), 100, null, BuiltInLabels.WANT);
        add(LocalDateTime.of(2026, 5, 3, 0, 0), 100, null, BuiltInLabels.NEED);
        Insights result = insights();
        assertEquals(BuiltInLabels.NEED, result.types.get(0).id);
        assertEquals(BuiltInLabels.WANT, result.types.get(1).id);
        assertNull(result.types.get(2).id);
        assertEquals(100, Arrays.stream(result.typePercents).sum());
        int may = 0;
        for (Comparison.Part part : result.types) may += part.percents[4];
        assertEquals(100, may);
        assertEquals("a month without spending", 0, result.types.get(0).percents[0]);
    }

    @Test
    public void aTypeBelowZero_hasNoShare() {
        add(LocalDateTime.of(2026, 5, 1, 0, 0), -500, null, BuiltInLabels.WANT);
        add(LocalDateTime.of(2026, 5, 3, 0, 0), 100, null, BuiltInLabels.NEED);
        Insights result = insights();
        assertArrayEquals(new int[] {100, 0}, result.typePercents);
        assertEquals(-400, result.all.amounts[4]);
    }

    // Calendar

    @Test
    public void calendar_levelsAreByRank() {
        add(2026, 6, 1, 5_000_000); // the rent
        for (int day = 2; day <= 10; day++) add(2026, 6, day, day * 10);
        Insights.CalendarMonth june = insights().calendar;
        assertEquals(YearMonth.of(2026, 6), june.month);
        assertEquals(30, june.amounts.length);
        assertEquals(5, june.levels[0]);
        assertArrayEquals(new int[] {5, 1, 1, 2, 2, 3, 3, 4, 4, 5, 0},
            Arrays.copyOf(june.levels, 11));
        assertEquals(1, june.highest);
    }

    @Test
    public void calendar_sameAmountsLookTheSame_andBelowZeroIsNothing() {
        for (int day = 1; day <= 5; day++) add(2026, 6, day, 100);
        add(2026, 6, 6, -100);
        add(2026, 6, 7, 40);
        add(2026, 6, 7, -40);
        assertArrayEquals(new int[] {5, 5, 5, 5, 5, 0, 0},
            Arrays.copyOf(insights().calendar.levels, 7));
        assertEquals(400, insights().calendar.total);
        assertEquals("the first of them", 1, insights().calendar.highest);
        mSpending.clear();
        add(2026, 6, 6, -100);
        assertEquals(0, insights().calendar.highest);
    }

    @Test
    public void calendar_ofALeapYear_andHowFarItGoes() {
        add(LocalDateTime.of(2024, 2, 29, 23, 59, 59), 100, FOOD, null);
        add(2026, 8, 1, 100);
        mCalendarMonth = YearMonth.of(2024, 2);
        Insights.CalendarMonth february = insights().calendar;
        assertEquals(29, february.amounts.length);
        assertEquals(100, february.amounts[28]);
        assertFalse(february.hasPrevious);
        assertTrue(february.hasNext);
        mCalendarMonth = null;
        assertTrue("there is one in August", insights().calendar.hasNext);
        mCalendarMonth = YearMonth.of(2026, 8);
        assertFalse(insights().calendar.hasNext);
        assertTrue(insights().calendar.hasPrevious);
    }

    @Test
    public void calendar_hasTheMonthsBesideIt_asTheyWillBeShown() {
        add(2026, 5, 31, 100);
        add(2025, 6, 3, 7); // the same month of another year
        add(2026, 7, 2, 300);
        Insights june = insights();
        assertEquals(YearMonth.of(2026, 6), june.calendar.month);
        mCalendarMonth = YearMonth.of(2026, 5);
        assertSame(insights().calendar, june.calendarBefore);
        mCalendarMonth = YearMonth.of(2026, 7);
        assertSame(insights().calendar, june.calendarAfter);
        assertNull("nothing later", insights().calendarAfter);
        mCalendarMonth = YearMonth.of(2025, 6);
        assertNull("nothing earlier", insights().calendarBefore);
        assertEquals(7, insights().calendar.total);
    }

    private static void assertSame(Insights.CalendarMonth expected, Insights.CalendarMonth month) {
        assertEquals(expected.month, month.month);
        assertArrayEquals(expected.amounts, month.amounts);
        assertArrayEquals(expected.levels, month.levels);
        assertEquals(expected.hasPrevious, month.hasPrevious);
        assertEquals(expected.hasNext, month.hasNext);
    }

    // Days of the week

    @Test
    public void weekdays_divideByAllSuchDays_alsoInAnUnevenTime() {
        add(2026, 1, 1, 0); // long before
        // Monday 1 to Wednesday 10 June: two Mondays, Tuesdays and Wednesdays, one of the others.
        add(2026, 6, 1, 300);
        add(2026, 6, 6, 500);
        add(2026, 6, 10, 90);
        Insights.Weekdays result =
            insights(weekDates(LocalDate.of(2026, 6, 1), LocalDate.of(2026, 6, 10))).weekdays;
        assertArrayEquals(new long[] {150, 0, 45, 0, 0, 500, 0}, result.averages);
        assertEquals("390 in 8 days, rounded", 49, result.weekday);
        assertEquals(250, result.weekend);
    }

    @Test
    public void weekdays_startAtTheFirstExpense_andEndToday() {
        add(2026, 6, 3, 700);
        add(2026, 6, 20, 1_000_000);
        for (InsightsChoice.WeekSpan span : InsightsChoice.WeekSpan.values()) {
            Insights.Weekdays result = insights(choice -> {
                choice.weekSpan = span;
                choice.weekDates = new InsightsChoice.Days(
                    LocalDate.of(2020, 1, 1), LocalDate.of(2030, 1, 1));
            }).weekdays;
            assertNotNull(span.name(), result);
            assertEquals(LocalDate.of(2026, 6, 3), result.from);
            assertEquals(TODAY, result.until);
            assertEquals("two Wednesdays", 350, result.averages[2]);
            assertEquals("not the future", 0, result.averages[5]);
        }
    }

    @Test
    public void weekdays_needAWeek() {
        add(2026, 6, 5, 700);
        assertNull(insights().weekdays);
        add(2026, 6, 4, 700);
        assertNotNull(insights().weekdays);
        assertNull(insights(weekDates(LocalDate.of(2020, 1, 1), LocalDate.of(2020, 5, 1))).weekdays);
        assertNull(insights(weekDates(LocalDate.of(2027, 1, 1), LocalDate.of(2027, 5, 1))).weekdays);
    }

    @Test
    public void weekdays_canLeaveOutRecurringExpenses() {
        add(2026, 6, 1, 100);
        mSpending.add(new Spending(
            LocalDateTime.of(2026, 6, 8, 0, 0), 5_000, null, null, true));
        assertEquals(2_550, insights().weekdays.averages[0]);
        assertEquals(50, insights(choice -> choice.withoutRecurring = true).weekdays.averages[0]);
        assertEquals("only there", 5_100, insights(
            choice -> choice.withoutRecurring = true).all.total);
    }

    @Test
    public void weekdays_theSameAsCountingEachDay() {
        Random random = new Random(3);
        for (int round = 0; round < 200; round++) {
            mSpending.clear();
            LocalDate from = TODAY.minusDays(7 + random.nextInt(400));
            LocalDate until = from.plusDays(6 + random.nextInt((int)
                ChronoUnit.DAYS.between(from, TODAY) - 5));
            add(from.atStartOfDay(), 0, null, null);
            long[] sums = new long[7];
            long[] counts = new long[7];
            for (LocalDate day = from; !day.isAfter(until); day = day.plusDays(1)) {
                counts[day.getDayOfWeek().ordinal()]++;
                long amount = random.nextInt(1_000) - 200;
                sums[day.getDayOfWeek().ordinal()] += amount;
                add(day.atTime(23, 59, 59), amount, null, null);
            }
            Insights.Weekdays result = insights(weekDates(from, until)).weekdays;
            for (int i = 0; i < 7; i++) {
                assertEquals(sums[i] / (double) counts[i], result.averages[i], 0.5);
            }
        }
    }

    // Everything

    @Test(timeout = 5_000)
    public void manyExpenses() {
        Random random = new Random(1);
        long total = 0;
        for (int i = 0; i < 50_000; i++) {
            long amount = random.nextInt(100_000);
            LocalDate day = TODAY.minusDays(random.nextInt(150));
            total += amount;
            add(day.atTime(1, 0), amount, BuiltInLabels.CATEGORIES.get(random.nextInt(10)).id,
                BuiltInLabels.TYPES.get(random.nextInt(3)).id);
        }
        Insights result = insights();
        assertEquals(total, result.all.total);
        assertEquals(total, result.types.stream().mapToLong(part -> part.total).sum());
        assertEquals(new HashSet<>(result.months).size(), result.months.size());
    }

    @Test
    public void theLargestAmounts_doNotOverflow() {
        for (int i = 0; i < 1_000; i++) add(2026, 5, 1, Money.MAX_STORED_MINOR);
        Insights result = insights();
        assertEquals(1_000 * Money.MAX_STORED_MINOR, result.all.amounts[4]);
        assertEquals(100, result.typePercents[0]);
    }
}
