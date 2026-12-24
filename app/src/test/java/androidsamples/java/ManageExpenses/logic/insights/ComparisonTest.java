package androidsamples.java.ManageExpenses.logic.insights;

import static org.junit.Assert.assertArrayEquals;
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
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import androidsamples.java.ManageExpenses.data.database.BuiltInLabels;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.ExpenseGroup;
import androidsamples.java.ManageExpenses.logic.money.Money;
import androidsamples.java.ManageExpenses.logic.search.SearchFilter;
import androidsamples.java.ManageExpenses.logic.time.Months;

public class ComparisonTest {
    private static final LocalDateTime DAY = LocalDateTime.of(2026, 1, 1, 0, 0);
    private static final LocalDate TODAY = LocalDate.of(2026, 3, 10);
    private static final UUID FOOD = BuiltInLabels.CATEGORIES.get(0).id;
    private static final UUID TRAVEL = BuiltInLabels.CATEGORIES.get(2).id;

    private final ExpenseGroup mFeb = month(2);
    private final ExpenseGroup mMar = month(3);
    private final ExpenseGroup mApr = month(4);
    private final ExpenseGroup mTrip = ExpenseGroup.custom(UUID.randomUUID(), "Goa", DAY.plusDays(90),
        LocalDate.of(2026, 2, 10), null);
    private final List<Expense> mExpenses = new ArrayList<>();

    private static ExpenseGroup month(int number) {
        YearMonth month = YearMonth.of(2026, number);
        return ExpenseGroup.month(UUID.randomUUID(), Months.format(month), DAY, month);
    }

    private void add(ExpenseGroup group, int month, int day, long amount, UUID category, UUID type) {
        mExpenses.add(new Expense(UUID.randomUUID(), group.id, "x",
            LocalDateTime.of(2026, month, day, 23, 59), amount, category, type));
    }

    private Comparison compare(ExpenseGroup... groups) {
        return Comparison.create(Arrays.asList(groups), mExpenses, BuiltInLabels.CATEGORIES,
            BuiltInLabels.TYPES, TODAY);
    }

    @Test
    public void totalsPerGroupCategoryAndType() {
        add(mMar, 3, 1, 100, FOOD, BuiltInLabels.NEED);
        add(mMar, 3, 2, 900, TRAVEL, BuiltInLabels.WANT);
        add(mFeb, 2, 1, 300, FOOD, BuiltInLabels.NEED);
        add(mFeb, 2, 1, 50, null, null);
        add(mApr, 4, 1, 7777, FOOD, null); // not chosen
        Comparison c = compare(mMar, mFeb);

        assertEquals("from old to new", Arrays.asList(mFeb, mMar), c.groups);
        assertArrayEquals(new long[] {350, 1000}, c.totals);
        assertArrayEquals(new int[] {2, 2}, c.counts);

        assertEquals(3, c.categories.size());
        assertEquals("largest first", TRAVEL, c.categories.get(0).id);
        assertArrayEquals(new long[] {0, 900}, c.categories.get(0).amounts);
        assertEquals("Food", c.categories.get(1).name);
        assertEquals(400, c.categories.get(1).total);
        assertArrayEquals(new int[] {86, 10}, c.categories.get(1).percents);
        assertNull("Not set is last", c.categories.get(2).id);
        assertEquals(SearchFilter.NOT_SET, c.categories.get(2).filterId());

        assertEquals("in the user's order", "Need", c.types.get(0).name);
        assertEquals("Want", c.types.get(1).name);
        assertEquals(3, c.types.size());
    }

    @Test
    public void percentsAlwaysAddUpTo100() {
        for (UUID id : new UUID[] {FOOD, TRAVEL, null}) add(mMar, 3, 1, 1, id, id == null ? null
            : id == FOOD ? BuiltInLabels.NEED : BuiltInLabels.WANT);
        assertPercents(compare(mFeb, mMar), 0, 100);
        mExpenses.clear();
        for (int i = 0; i < 12; i++) {
            add(mMar, 3, 1, 1 + i * 17L, BuiltInLabels.CATEGORIES.get(i).id, null);
            add(mFeb, 2, 1, Money.MAX_STORED_MINOR - i, BuiltInLabels.CATEGORIES.get(i).id, null);
        }
        assertPercents(compare(mFeb, mMar), 100, 100);
    }

    private static void assertPercents(Comparison c, int... expected) {
        for (List<Comparison.Part> parts : Arrays.asList(c.categories, c.types)) {
            int[] sums = new int[expected.length];
            for (Comparison.Part part : parts) {
                for (int i = 0; i < sums.length; i++) {
                    assertTrue(part.percents[i] >= 0);
                    sums[i] += part.percents[i];
                }
            }
            assertArrayEquals(expected, sums);
        }
    }

    @Test
    public void negativeAndZeroAmounts() {
        add(mMar, 3, 1, -500, FOOD, BuiltInLabels.NEED);
        add(mMar, 3, 2, 200, TRAVEL, BuiltInLabels.WANT);
        add(mFeb, 2, 1, 0, FOOD, BuiltInLabels.NEED);
        Comparison c = compare(mFeb, mMar);
        assertArrayEquals(new long[] {0, -300}, c.totals);
        assertPercents(c, 0, 100);
        assertArrayEquals(new long[] {0, -500}, c.categories.get(1).amounts);
        assertEquals(0, c.categories.get(1).percents[1]);
        assertEquals(-500, c.cumulative.get(1)[0]);
        assertEquals(-300, c.cumulative.get(1)[1]);
    }

    @Test
    public void cumulativeByDay() {
        add(mFeb, 2, 3, 100, null, null);
        add(mFeb, 2, 3, 100, null, null);
        add(mFeb, 2, 28, 50, null, null);
        add(mFeb, 1, 31, 7, null, null); // before the month: counts for its first day
        add(mFeb, 3, 5, 9, null, null); // after it: for its last day
        add(mMar, 3, 2, 10, null, null);
        Comparison c = compare(mFeb, mMar, mApr);
        assertTrue(c.isAllMonths());
        long[] feb = c.cumulative.get(0);
        assertEquals(28, feb.length);
        assertEquals(7, feb[0]);
        assertEquals(7, feb[1]);
        assertEquals(207, feb[2]);
        assertEquals(207, feb[26]);
        assertEquals("ends at the total", c.totals[0], feb[27]);
        assertEquals("this month ends today", 10, c.cumulative.get(1).length);
        assertEquals(10, c.cumulative.get(1)[9]);
        assertEquals("nothing in a future month yet", 0, c.cumulative.get(2).length);

        add(mMar, 3, 20, 5, null, null);
        add(mApr, 4, 2, 5, null, null);
        c = compare(mMar, mApr);
        assertEquals("planned expenses count", 20, c.cumulative.get(0).length);
        assertArrayEquals(new long[] {0, 5}, c.cumulative.get(1));
    }

    @Test
    public void customGroups() {
        Comparison c = compare(mTrip, mMar, mFeb);
        assertEquals("by start date", Arrays.asList(mFeb, mTrip, mMar), c.groups);
        assertFalse(c.isAllMonths());
        assertTrue(c.categories.isEmpty() && c.types.isEmpty());
        assertArrayEquals(new long[3], c.totals);
    }

    @Test
    public void defaultChoice() {
        ExpenseGroup jan = month(1);
        assertEquals(Arrays.asList(mApr.id, mMar.id, mFeb.id),
            Comparison.defaultChoice(Arrays.asList(jan, mApr, mTrip, mFeb, mMar)));
        assertEquals(Arrays.asList(mMar.id, mFeb.id),
            Comparison.defaultChoice(Arrays.asList(mFeb, mTrip, mMar)));
        assertEquals(Arrays.asList(mFeb.id, mTrip.id),
            Comparison.defaultChoice(Arrays.asList(mTrip, mFeb)));
        Collection<ExpenseGroup> custom = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            custom.add(new ExpenseGroup(new UUID(0, i), "g" + i, DAY.plusDays(i)));
        }
        assertEquals(Arrays.asList(new UUID(0, 4), new UUID(0, 3), new UUID(0, 2)),
            Comparison.defaultChoice(custom));
        assertTrue(Comparison.defaultChoice(Collections.emptyList()).isEmpty());
    }
}
