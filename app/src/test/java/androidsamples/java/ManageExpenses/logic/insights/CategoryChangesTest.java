package androidsamples.java.ManageExpenses.logic.insights;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import androidsamples.java.ManageExpenses.data.database.BuiltInLabels;
import androidsamples.java.ManageExpenses.data.model.Category;
import androidsamples.java.ManageExpenses.logic.search.SearchFilter;

/** Which categories went up or down most. Today is Friday, April 10, 2026. */
public class CategoryChangesTest {
    private static final UUID FOOD = BuiltInLabels.CATEGORIES.get(0).id;
    private static final UUID GROCERIES = BuiltInLabels.CATEGORIES.get(1).id;
    private static final UUID TRAVEL = BuiltInLabels.CATEGORIES.get(2).id;
    private static final UUID RENT = BuiltInLabels.CATEGORIES.get(3).id;
    private static final UUID BILLS = BuiltInLabels.CATEGORIES.get(4).id;
    private static final UUID SHOPPING = BuiltInLabels.CATEGORIES.get(5).id;
    private static final UUID HEALTH = BuiltInLabels.CATEGORIES.get(6).id;
    private static final UUID GIFTS = category("Gifts");

    private final List<Spending> mSpending = new ArrayList<>();
    private LocalDate mToday = LocalDate.of(2026, 4, 10);

    private static UUID category(String name) {
        for (Category each : BuiltInLabels.CATEGORIES) if (each.name.equals(name)) return each.id;
        throw new AssertionError(name);
    }

    private void add(String date, double amount, UUID category) {
        mSpending.add(new Spending(LocalDate.parse(date).atTime(12, 0), Math.round(amount * 100),
            category, null, false));
    }

    private CategoryChanges changes() {
        return CategoryChanges.of(
            new SpendingHistory(mSpending), BuiltInLabels.CATEGORIES, mToday);
    }

    /** For example "Food 3000.0 50%, Not set 700.0 new". */
    private static String text(List<CategoryChanges.Line> lines) {
        List<String> texts = new ArrayList<>();
        for (CategoryChanges.Line line : lines) {
            texts.add((line.category.name == null ? "Not set" : line.category.name) + " "
                + line.change() / 100.0
                + (line.isNew() ? " new" : line.percent() == null ? "" : " " + line.percent() + "%"));
        }
        return String.join(", ", texts);
    }

    private void addExample() {
        // Sums of September to February, partly at the very edges
        add("2025-09-01", 6_000, FOOD);
        add("2025-12-24", 30_000, FOOD);
        for (int month = 0; month < 6; month++) {
            add(LocalDate.of(2025, 9, 1).plusMonths(month).toString(), 20_000, RENT);
        }
        add("2025-10-10", 24_000, SHOPPING);
        add("2026-02-28", 3_000, TRAVEL);
        add("2025-11-11", 1_500, GIFTS);
        add("2026-01-15", 6_000, HEALTH);
        // March
        add("2026-03-01", 4_000, FOOD);
        add("2026-03-31", 5_000, FOOD);
        add("2026-03-01", 20_000, RENT);
        add("2026-03-15", 500, SHOPPING);
        add("2026-03-15", 8_000, TRAVEL);
        add("2026-03-15", 1_100, HEALTH);
        add("2026-03-15", 700, null);
        // These never count
        add("2025-08-31", 99_000, GIFTS);
        add("2026-04-01", 99_000, SHOPPING);
        add("2026-04-30", 99_000, GROCERIES);
    }

    /** INS-2, 2.4 */
    @Test
    public void example() {
        addExample();
        CategoryChanges changes = changes();
        assertEquals(YearMonth.of(2026, 3), changes.month);
        assertEquals(YearMonth.of(2025, 9), changes.averagedFrom);
        assertEquals("Travel 7500.0 1500%, Food 3000.0 50%, Not set 700.0 new", text(changes.up));
        assertEquals("Shopping -3500.0 -88%, Gifts -250.0 -100%", text(changes.down));
        assertEquals(500_00, changes.up.get(0).average);
        assertEquals(8_000_00, changes.up.get(0).month);
        assertEquals(-3_500_00, changes.range().min, 0);
        assertEquals(7_500_00, changes.range().max, 0);
    }

    /** INS-29 */
    @Test
    public void tapOnACategory_opensTheMonth_orAllMonthsIfItHasNothingThere() {
        addExample();
        CategoryChanges changes = changes();
        SearchFilter march = SearchFilter.ALL.withDates(
            LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 31));
        assertEquals(march.withCategories(Collections.singleton(TRAVEL)),
            changes.expensesOf(changes.up.get(0)));
        assertEquals(march.withCategories(Collections.singleton(SearchFilter.NOT_SET)),
            changes.expensesOf(changes.up.get(2)));
        assertEquals(march.withCategories(Collections.singleton(GIFTS))
                .withDates(LocalDate.of(2025, 9, 1), LocalDate.of(2026, 3, 31)),
            changes.expensesOf(changes.down.get(1)));
        // Expenses that add up to nothing can be seen.
        add("2026-03-20", 50, GIFTS);
        add("2026-03-21", -50, GIFTS);
        changes = changes();
        assertEquals(march.withCategories(Collections.singleton(GIFTS)),
            changes.expensesOf(changes.down.get(1)));
    }

    /** INS-27 */
    @Test
    public void month_isTheLastFullOne() {
        add("2025-01-01", 1, FOOD);
        mToday = LocalDate.of(2026, 4, 1);
        assertEquals(YearMonth.of(2026, 3), changes().month);
        mToday = LocalDate.of(2026, 3, 31);
        assertEquals(YearMonth.of(2026, 2), changes().month);
        assertEquals(YearMonth.of(2025, 8), changes().averagedFrom);
        mToday = LocalDate.of(2026, 1, 15);
        assertEquals(YearMonth.of(2025, 12), changes().month);
        assertEquals(YearMonth.of(2025, 6), changes().averagedFrom);
    }

    /** INS-28 */
    @Test
    public void needsTwoMonthsForAnAverage() {
        assertTrue("without any expense", changes().isTooShort());
        add("2026-02-01", 100, FOOD);
        add("2026-03-01", 300, FOOD);
        assertTrue(changes().isTooShort());
        assertNull(changes().averagedFrom);
        assertTrue(changes().up.isEmpty());
        add("2026-01-31", 100, RENT);
        assertFalse(changes().isTooShort());
        assertEquals(YearMonth.of(2026, 1), changes().averagedFrom);
        assertEquals("January counts as 0 for Food", "Food 250.0 500%", text(changes().up));
        assertEquals("Rent -50.0 -100%", text(changes().down));
    }

    @Test
    public void onlyExpensesInTheFuture_areTooShort() {
        add("2026-04-20", 100, FOOD);
        assertTrue(changes().isTooShort());
        add("2027-04-20", 100, FOOD);
        assertTrue(changes().isTooShort());
    }

    @Test
    public void noChange_isNotListed() {
        for (String month : Arrays.asList("2025-12", "2026-01", "2026-02", "2026-03")) {
            add(month + "-05", 100, FOOD);
        }
        assertFalse(changes().isTooShort());
        assertTrue(changes().up.isEmpty() && changes().down.isEmpty());
        // Nothing at all for months is no change either.
        mToday = LocalDate.of(2027, 1, 1);
        assertFalse(changes().isTooShort());
        assertTrue(changes().up.isEmpty() && changes().down.isEmpty());
    }

    @Test
    public void equalChanges_theLargerAmountFirst_thenByName() {
        add("2026-01-01", 200, HEALTH); // 100 on average
        add("2026-03-01", 150, HEALTH); // +50
        add("2026-03-01", 50, TRAVEL);
        add("2026-03-01", 50, null);
        add("2026-03-01", 50, BILLS);
        add("2026-03-01", 50, FOOD);
        assertEquals("Health 50.0 50%, Bills 50.0 new, Food 50.0 new", text(changes().up));
        mSpending.clear();
        add("2026-01-01", 100, null);
        add("2026-01-01", 100, TRAVEL);
        add("2026-01-01", 100, FOOD);
        add("2026-01-01", 300, HEALTH);
        add("2026-03-01", 100, HEALTH);
        assertEquals("Health -50.0 -33%, Food -50.0 -100%, Travel -50.0 -100%",
            text(changes().down));
    }

    @Test
    public void amountsBelowZero_haveNoPercent() {
        add("2026-01-01", -100, FOOD); // -50 on average
        add("2026-03-01", 100, FOOD);
        add("2026-01-01", 100, RENT);
        add("2026-03-01", -100, RENT);
        add("2026-03-01", -20, TRAVEL);
        assertEquals("Food 150.0", text(changes().up));
        assertEquals("Rent -150.0, Travel -20.0", text(changes().down));
        assertEquals("a bar needs its zero", 0, changes().range().fraction(-150_00), 0);
    }

    @Test
    public void onlyRises_haveBarsFromTheEdge() {
        add("2026-01-01", 1, FOOD);
        add("2026-03-01", 5, FOOD);
        assertEquals(0, changes().range().min, 0);
        assertEquals(4_50, changes().range().max, 0);
    }

    @Test
    public void anExpenseOnTheLastSecondOfAMonth_isInIt() {
        add("2026-01-01", 1, RENT);
        mSpending.add(new Spending(
            LocalDateTime.of(2026, 3, 31, 23, 59, 59), 700, FOOD, null, true));
        mSpending.add(new Spending(LocalDateTime.of(2026, 4, 1, 0, 0), 900, FOOD, null, true));
        assertEquals("recurring ones count", "Food 7.0 new", text(changes().up));
    }
}
