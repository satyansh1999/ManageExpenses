package io.github.satyanshs.kakei.logic.insights;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import io.github.satyanshs.kakei.data.database.BuiltInLabels;
import io.github.satyanshs.kakei.data.model.Category;
import io.github.satyanshs.kakei.data.model.SpendType;
import io.github.satyanshs.kakei.logic.insights.FlexibleRule.Reason;

/** What is not flexible against all others. Today is Friday, April 10, 2026. */
public class FixedSpendingTest {
    private static final LocalDate TODAY = LocalDate.of(2026, 4, 10);

    private final List<Spending> mSpending = new ArrayList<>();

    private void add(int month, int day, long amount, boolean recurring) {
        mSpending.add(new Spending(LocalDate.of(2026, month, day).atTime(23, 59, 59), amount, null,
            null, recurring));
    }

    private FixedSpending spending(Consumer<InsightsChoice> change) {
        return FixedSpending.of(new SpendingHistory(mSpending),
            InsightsTime.of(new InsightsChoice().with(change), TODAY),
            BuiltInLabels.CATEGORIES, BuiltInLabels.TYPES);
    }

    private FixedSpending thisYear() {
        return spending(choice -> choice.span = InsightsChoice.Span.THIS_YEAR);
    }

    @Test
    public void example() {
        long[] flexible = {800_000, 600_000, 1_300_000, -200_000};
        for (int month = 1; month <= 4; month++) {
            add(month, 1, 2_000_000, true);
            add(month, 5, 200_000, true);
            add(month, 20, flexible[month - 1], false);
        }
        FixedSpending result = thisYear();
        assertTrue(result.hasExpenses && result.hasFixed);
        assertArrayEquals(new long[] {2_200_000, 2_200_000, 2_200_000, 2_200_000}, result.fixed);
        assertArrayEquals(flexible, result.flexible);
        assertEquals(11_300_000, result.all.total);
        assertEquals("April", 2_000_000, result.all.amounts[3]);
        assertArrayEquals(new int[] {78, 22},
            ChartMath.percents(new long[] {8_800_000, 2_500_000}));
    }

    /** Each rule only counts if none before it has decided. */
    @Test
    public void whatDecides() {
        Category food = BuiltInLabels.CATEGORIES.get(0);
        Category rent = null;
        for (Category c : BuiltInLabels.CATEGORIES) if (c.name.equals("Rent")) rent = c;
        SpendType need = BuiltInLabels.TYPES.get(0);
        SpendType want = BuiltInLabels.TYPES.get(1);
        assertRule(true, Reason.NOTHING, null, false, null, null);
        assertRule(true, Reason.CATEGORY, null, false, need, food);
        assertRule(false, Reason.CATEGORY, null, false, need, rent);
        assertRule(true, Reason.WANT, null, false, want, rent);
        assertRule(true, Reason.WANT, null, false,
            new SpendType(UUID.randomUUID(), " WANTS", "red", 9), rent);
        assertRule(false, Reason.RECURRING, null, true, want, food);
        assertRule(true, Reason.BY_HAND, true, true, need, rent);
        assertRule(false, Reason.BY_HAND, false, false, want, food);
    }

    private static void assertRule(boolean isFlexible, Reason reason, Boolean byHand,
                                   boolean isRecurring, SpendType type, Category category) {
        FlexibleRule rule = FlexibleRule.of(byHand, isRecurring, type, category);
        assertEquals(reason, rule.reason);
        assertEquals(isFlexible, rule.isFlexible);
    }

    @Test
    public void onlyTheChosenDaysCount() {
        add(1, 14, 1, true);
        add(1, 15, 10, true);
        add(2, 10, 100, false);
        add(2, 11, 1_000, false);
        FixedSpending result = spending(choice -> {
            choice.span = InsightsChoice.Span.DATES;
            choice.dates = new InsightsChoice.Days(
                LocalDate.of(2026, 1, 15), LocalDate.of(2026, 2, 10));
        });
        assertArrayEquals(new long[] {10, 0}, result.fixed);
        assertArrayEquals(new long[] {0, 100}, result.flexible);
        assertArrayEquals(new long[] {10, 100}, result.all.amounts);
    }

    @Test
    public void nothing_orNothingRecurring() {
        assertFalse(thisYear().hasExpenses);
        add(2, 3, 500, false);
        assertTrue(thisYear().hasExpenses);
        assertFalse(thisYear().hasFixed);
        add(3, 3, 0, true);
        assertTrue("also if it costs nothing", thisYear().hasFixed);
    }
}
