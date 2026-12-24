package androidsamples.java.ManageExpenses.logic.insights;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import java.util.function.Consumer;

import androidsamples.java.ManageExpenses.data.database.BuiltInLabels;
import androidsamples.java.ManageExpenses.logic.insights.CategoryWeekdays.Row;
import androidsamples.java.ManageExpenses.logic.insights.CategoryWeekdays.State;
import androidsamples.java.ManageExpenses.logic.search.SearchFilter;

/** The categories by weekday, with the example of the specification. Today is a Friday. */
public class CategoryWeekdaysTest {
    private static final LocalDate TODAY = LocalDate.of(2026, 4, 10);
    private static final UUID FOOD = BuiltInLabels.CATEGORIES.get(0).id;
    private static final UUID GROCERIES = BuiltInLabels.CATEGORIES.get(1).id;
    private static final UUID RENT = BuiltInLabels.CATEGORIES.get(3).id;

    private final List<Spending> mSpending = new ArrayList<>();
    private final InsightsChoice mChoice = new InsightsChoice();

    private void add(LocalDate date, long amount, UUID category, boolean isRecurring) {
        mSpending.add(new Spending(date.atTime(12, 0), amount, category, null, isRecurring));
    }

    private void add(LocalDate date, long amount, UUID category) {
        add(date, amount, category, false);
    }

    private void choose(LocalDate from, LocalDate until) {
        mChoice.gridSpan = InsightsChoice.WeekSpan.DATES;
        mChoice.gridDates = new InsightsChoice.Days(from, until);
    }

    private CategoryWeekdays numbers() {
        return CategoryWeekdays.of(
            new SpendingHistory(mSpending), BuiltInLabels.CATEGORIES, mChoice, TODAY);
    }

    /** Last 4 weeks: Sat Mar 14 to Fri Apr 10, so each weekday four times. */
    private void addExample() {
        mChoice.gridSpan = InsightsChoice.WeekSpan.FOUR_WEEKS;
        add(LocalDate.of(2026, 1, 5), 99_900, FOOD); // before
        for (int week = 0; week < 4; week++) {
            add(LocalDate.of(2026, 3, 14).plusWeeks(week), 200_000, GROCERIES);
            add(LocalDate.of(2026, 3, 18).plusWeeks(week), 20_000, GROCERIES);
            add(LocalDate.of(2026, 3, 20).plusWeeks(week), 60_000, FOOD);
        }
        add(LocalDate.of(2026, 3, 21), 120_000, FOOD);
    }

    @Test
    public void exampleOfTheSpecification() {
        addExample();
        add(LocalDate.of(2026, 4, 1), 2_000_000, RENT, true);
        CategoryWeekdays numbers = numbers();
        assertEquals(State.ROWS, numbers.state);
        assertEquals(
            new InsightsChoice.Days(LocalDate.of(2026, 3, 14), TODAY), numbers.days);
        assertEquals("the rent is left out", 2, numbers.rows.size());
        Row groceries = numbers.rows.get(0);
        assertEquals("Groceries", groceries.name);
        assertArrayEquals(new long[] {0, 0, 20_000, 0, 0, 200_000, 0}, groceries.averages);
        assertArrayEquals(new int[] {0, 0, 1, 0, 0, 5, 0}, groceries.levels);
        assertEquals(200_000, groceries.average(DayOfWeek.SATURDAY));
        assertEquals(5, groceries.level(DayOfWeek.SATURDAY));
        Row food = numbers.rows.get(1);
        assertEquals(Collections.singletonList(FOOD), food.categories);
        assertArrayEquals(new long[] {0, 0, 0, 0, 60_000, 30_000, 0}, food.averages);
        assertArrayEquals(new int[] {0, 0, 0, 0, 5, 3, 0}, food.levels);

        mChoice.gridWithoutRecurring = false;
        assertEquals("Rent", numbers().rows.get(0).name);
        assertEquals("only its own choice counts", 3, numbers().rows.size());
    }

    @Test
    public void ends_withToday_andStartsWithTheFirstExpense() {
        add(LocalDate.of(2026, 4, 1), 700, FOOD);
        add(TODAY, 1_400, FOOD);
        add(TODAY.plusDays(1), 99_900, FOOD);
        choose(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31));
        CategoryWeekdays numbers = numbers();
        assertEquals(new InsightsChoice.Days(LocalDate.of(2026, 4, 1), TODAY), numbers.days);
        // Wed Apr 1 to Fri Apr 10: two of Wednesday, Thursday and Friday, one of all others.
        assertArrayEquals(new long[] {0, 0, 350, 0, 700, 0, 0}, numbers.rows.get(0).averages);
    }

    private void addCategories(int count) {
        for (int i = 0; i < count; i++) {
            add(LocalDate.of(2026, 3, 9), 100_00L * (20 - i), BuiltInLabels.CATEGORIES.get(i).id);
        }
    }

    @Test
    public void eightCategories_haveARowEach_andNineAreMadeEight() {
        addCategories(8);
        assertEquals(8, numbers().rows.size());
        assertFalse(numbers().rows.get(7).isAllOthers());
        add(LocalDate.of(2026, 3, 10), 5_00, BuiltInLabels.CATEGORIES.get(8).id);
        List<Row> rows = numbers().rows;
        assertEquals(8, rows.size());
        assertFalse(rows.get(6).isAllOthers());
        Row others = rows.get(7);
        assertTrue(others.isAllOthers());
        assertEquals(Arrays.asList(BuiltInLabels.CATEGORIES.get(7).id,
            BuiltInLabels.CATEGORIES.get(8).id), others.categories);
        // Mar 9 to Apr 10: five of each day from Monday to Friday.
        assertArrayEquals(new long[] {1300_00 / 5, 1_00, 0, 0, 0, 0, 0}, others.averages);
    }

    @Test
    public void notSet_isLast_andCanBeAmongAllOthers() {
        add(LocalDate.of(2026, 3, 9), 9_000_00, null);
        addCategories(7);
        List<Row> rows = numbers().rows;
        assertEquals(8, rows.size());
        assertNull(rows.get(7).name);
        assertEquals(Collections.singletonList(SearchFilter.NOT_SET), rows.get(7).categories);
        add(LocalDate.of(2026, 3, 9), 1_00, BuiltInLabels.CATEGORIES.get(7).id);
        Row others = numbers().rows.get(7);
        assertEquals(Arrays.asList(BuiltInLabels.CATEGORIES.get(7).id, SearchFilter.NOT_SET),
            others.categories);
    }

    @Test
    public void categoryOfZeroOrLess_hasNoRow_butADayBelowZeroIsShown() {
        add(LocalDate.of(2026, 3, 9), 1_000, FOOD);
        add(LocalDate.of(2026, 3, 10), -1_000, FOOD);
        add(LocalDate.of(2026, 3, 9), 5_000, GROCERIES);
        add(LocalDate.of(2026, 3, 10), -2_500, GROCERIES);
        List<Row> rows = numbers().rows;
        assertEquals(1, rows.size());
        assertArrayEquals(new long[] {1_000, -500, 0, 0, 0, 0, 0}, rows.get(0).averages);
        assertArrayEquals(new int[] {5, 0, 0, 0, 0, 0, 0}, rows.get(0).levels);
    }

    @Test
    public void withoutRows_saysWhy() {
        assertEquals(State.HISTORY_TOO_SHORT, numbers().state);
        add(TODAY.minusDays(5), 100, FOOD);
        assertEquals("six days", State.HISTORY_TOO_SHORT, numbers().state);
        add(LocalDate.of(2026, 1, 1), 100, FOOD);
        assertEquals(State.ROWS, numbers().state);
        choose(LocalDate.of(2026, 5, 1), LocalDate.of(2026, 6, 30));
        assertEquals("in the future", State.NO_EXPENSES, numbers().state);
        add(LocalDate.of(2026, 5, 2), 100, FOOD);
        assertEquals("in the future", State.TIME_TOO_SHORT, numbers().state);

        choose(LocalDate.of(2026, 2, 1), LocalDate.of(2026, 2, 28));
        assertEquals(State.NO_EXPENSES, numbers().state);
        add(LocalDate.of(2026, 2, 2), 2_000, RENT, true);
        assertEquals(State.ONLY_RECURRING, numbers().state);
        mChoice.gridWithoutRecurring = false;
        assertEquals(State.ROWS, numbers().state);
        mSpending.remove(mSpending.size() - 1);
        add(LocalDate.of(2026, 2, 3), -500, FOOD);
        assertEquals(State.NO_EXPENSE_ABOVE_ZERO, numbers().state);
        add(LocalDate.of(2026, 2, 4), 500, FOOD);
        assertEquals(State.NO_CATEGORY_ABOVE_ZERO, numbers().state);
    }

    /** INS-32. */
    @Test
    public void cellsOfADay_addUpToThatOfDaysOfTheWeek() {
        Random random = new Random(4);
        for (int i = 0; i < 2_000; i++) {
            int category = random.nextInt(13);
            add(TODAY.plusDays(10 - random.nextInt(500)), 1 + random.nextInt(500_000),
                category == 12 ? null : BuiltInLabels.CATEGORIES.get(category).id,
                random.nextInt(4) == 0);
        }
        for (InsightsChoice.WeekSpan span : InsightsChoice.WeekSpan.values()) {
            for (boolean without : new boolean[] {false, true}) {
                choose(LocalDate.of(2025, 9, 3), LocalDate.of(2026, 1, 20));
                mChoice.gridSpan = span;
                mChoice.gridWithoutRecurring = without;
                mChoice.weekSpan = span;
                mChoice.weekDates = mChoice.gridDates;
                mChoice.withoutRecurring = without;
                Insights.Weekdays all = Insights.create(new SpendingHistory(mSpending),
                    BuiltInLabels.CATEGORIES, BuiltInLabels.TYPES, mChoice, null,
                    EnumSet.of(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY), TODAY,
                    Collections.singleton(InsightsSection.WEEKDAYS)).weekdays;
                CategoryWeekdays numbers = numbers();
                assertEquals(all.from, numbers.days.from);
                assertEquals(all.until, numbers.days.until);
                assertEquals(6, numbers.rows.get(7).categories.size());
                for (DayOfWeek day : DayOfWeek.values()) {
                    long sum = 0;
                    for (Row row : numbers.rows) sum += row.average(day);
                    assertEquals(span + " " + day, all.averages[day.ordinal()], sum, 4);
                }
            }
        }
    }

    @Test
    public void sameNumbers_areEqual() {
        addExample();
        List<Row> before = numbers().rows;
        mChoice.shares = true;
        assertEquals(before, numbers().rows);
        assertEquals(before.hashCode(), numbers().rows.hashCode());
        add(TODAY, 4, FOOD);
        assertFalse(before.equals(numbers().rows));
    }
}
