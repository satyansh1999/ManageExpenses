package androidsamples.java.ManageExpenses.logic.insights;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import androidsamples.java.ManageExpenses.data.database.BuiltInLabels;

/** How the money is divided among the categories. Today is Friday, April 10, 2026. */
public class CategorySharesTest {
    private static final LocalDate TODAY = LocalDate.of(2026, 4, 10);
    private static final UUID FOOD = BuiltInLabels.CATEGORIES.get(0).id;
    private static final UUID GROCERIES = BuiltInLabels.CATEGORIES.get(1).id;
    private static final UUID RENT = BuiltInLabels.CATEGORIES.get(3).id;
    private static final UUID SHOPPING = BuiltInLabels.CATEGORIES.get(5).id;

    private final List<Spending> mSpending = new ArrayList<>();

    private void add(String date, long amount, UUID category) {
        mSpending.add(new Spending(LocalDateTime.parse(date), amount * 100, category, null, false));
    }

    private CategoryShares shares() {
        return CategoryShares.of(new SpendingHistory(mSpending), BuiltInLabels.CATEGORIES,
            InsightsTime.of(new InsightsChoice(), TODAY));
    }

    /** For example "Rent 120000 60, Not set 5000 2". */
    private static String text(CategoryShares shares) {
        List<String> lines = new ArrayList<>();
        for (Comparison.Part part : shares.categories) {
            lines.add((part.name == null ? "Not set" : part.name) + " " + part.total / 100 + " "
                + part.percents[0]);
        }
        return String.join(", ", lines);
    }

    /** INS-2, 2.3 and INS-26 */
    @Test
    public void example() {
        for (int month = 0; month < 6; month++) {
            LocalDate first = LocalDate.of(2025, 11, 1).plusMonths(month);
            add(first + "T08:00", 20_000, RENT);
        }
        add("2026-01-05T10:00", 25_000, GROCERIES);
        add("2026-02-05T10:00", 20_000, GROCERIES);
        add("2025-11-01T00:00", 10_000, FOOD); // the first moment
        add("2026-04-30T23:59:59", 20_000, FOOD); // the last one, although it is after today
        add("2026-03-09T10:00", 1_000, SHOPPING);
        add("2026-03-10T10:00", -3_000, SHOPPING);
        add("2026-03-11T10:00", 5_000, null);
        // Outside of the time
        add("2025-10-31T23:59:59", 70_000, FOOD);
        add("2026-05-01T00:00", 70_000, SHOPPING);
        CategoryShares shares = shares();
        assertEquals("Rent 120000 60, Groceries 45000 23, Food 30000 15, Shopping -2000 0, "
            + "Not set 5000 2", text(shares));
        assertEquals(198_000_00, shares.total);
        assertEquals(120_000_00, shares.largest);
        assertTrue(shares.hasBelowZero);
    }

    @Test
    public void sharesAddUpToAHundred() {
        add("2026-04-01T08:00", 1, FOOD);
        add("2026-04-01T08:00", 1, RENT);
        add("2026-04-01T08:00", 1, null);
        assertEquals("Food 1 34, Rent 1 33, Not set 1 33", text(shares()));
        assertFalse(shares().hasBelowZero);
    }

    @Test
    public void notSet_isLast_andHasCategoriesDeletedAMomentAgo() {
        add("2026-04-01T08:00", 1, FOOD);
        add("2026-04-01T08:00", 5, null);
        add("2026-04-01T08:00", 4, UUID.randomUUID());
        assertEquals("Food 1 10, Not set 9 90", text(shares()));
        assertNull(shares().categories.get(1).id);
        assertEquals(9_00, shares().largest);
    }

    @Test
    public void nothingAboveZero_keepsTheLines_withoutShares() {
        add("2026-04-01T08:00", -7, FOOD);
        add("2026-04-01T08:00", 3, RENT);
        add("2026-04-02T08:00", -3, RENT);
        assertEquals("Rent 0 0, Food -7 0", text(shares()));
        assertEquals(0, shares().largest);
        assertEquals(-7_00, shares().total);
    }

    @Test
    public void nothingInThisTime() {
        add("2024-04-01T08:00", 7, FOOD);
        assertTrue(shares().categories.isEmpty());
        assertEquals(0, shares().total);
    }
}
