package androidsamples.java.ManageExpenses.logic.insights;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.ExpenseItem;
import androidsamples.java.ManageExpenses.logic.search.SearchFilter;
import androidsamples.java.ManageExpenses.logic.search.SortOrder;

/** What a group was spent on, and the orders of its list. */
public class GroupSharesTest {
    private static final LocalDateTime DATE = LocalDateTime.of(2026, 3, 1, 12, 0);
    private static final UUID GROUP = UUID.randomUUID();
    private static final UUID FOOD = new UUID(1, 1);
    private static final UUID RENT = new UUID(1, 2);
    private static final UUID TRAVEL = new UUID(1, 3);
    private static final UUID NEED = new UUID(2, 1);
    private static final UUID WANT = new UUID(2, 2);

    @Test
    public void largestFirst_notSetLast_andTheSharesMake100() {
        GroupShares shares = GroupShares.of(Arrays.asList(item(FOOD, "Food", WANT, "Want", 1_000),
            item(null, null, null, null, 5_000), item(RENT, "Rent", NEED, "Need", 2_000),
            item(FOOD, "Food", WANT, "Want", 1_500), item(TRAVEL, "Travel", NEED, "Need", 100)));
        assertEquals("[Food 2500 26%, Rent 2000 21%, Travel 100 1%, null 5000 52%]",
            describe(shares.categories));
        assertEquals("[Want 2500 26%, Need 2100 22%, null 5000 52%]", describe(shares.types));
        assertEquals("[null 5000 52%, Food 2500 26%, Rent 2000 21%]", describe(shares.largest(3)));
        assertTrue(shares.hasSeveralCategories());
        assertEquals(SearchFilter.NOT_SET, shares.categories.get(3).filterId());
    }

    @Test
    public void amountsBelowZero_haveNoShare() {
        GroupShares shares = GroupShares.of(Arrays.asList(item(FOOD, "Food", null, null, 1_000),
            item(RENT, "Rent", null, null, -300), item(TRAVEL, "Travel", null, null, 50),
            item(TRAVEL, "Travel", null, null, -50)));
        assertEquals("[Food 1000 100%, Travel 0 0%, Rent -300 0%]", describe(shares.categories));
        assertEquals("[Food 1000 100%]", describe(shares.largest(3)));
        assertTrue(shares.hasSeveralCategories());
    }

    @Test
    public void withoutTwoCategories_orAnyShare_thereIsNothingToShow() {
        assertFalse(GroupShares.of(Collections.emptyList()).hasSeveralCategories());
        assertFalse(GroupShares.of(Arrays.asList(item(FOOD, "Food", NEED, "Need", 5),
            item(FOOD, "Food", WANT, "Want", 7))).hasSeveralCategories());
        assertFalse(GroupShares.of(Arrays.asList(item(FOOD, "Food", NEED, "Need", -5),
            item(RENT, "Rent", WANT, "Want", -7))).hasSeveralCategories());
    }

    /** For a moment, its expenses still have the id of a category that was just deleted. */
    @Test
    public void aDeletedCategory_isNotSet() {
        assertEquals("[Food 10 50%, null 10 50%]", describe(GroupShares.of(Arrays.asList(
            item(FOOD, "Food", null, null, 10), item(RENT, null, null, null, 4),
            item(null, null, null, null, 6))).categories));
    }

    @Test
    public void orders() {
        ExpenseItem newest = item(null, null, null, null, 5);
        ExpenseItem middle = item(null, null, null, null, 900);
        ExpenseItem refund = item(null, null, null, null, -1_000);
        ExpenseItem oldest = item(null, null, null, null, 5);
        List<ExpenseItem> list = Collections.unmodifiableList(
            Arrays.asList(newest, middle, refund, oldest));
        assertSame(list, SortOrder.NEWEST_FIRST.sort(list));
        assertEquals(Arrays.asList(oldest, refund, middle, newest),
            SortOrder.OLDEST_FIRST.sort(list));
        assertEquals("the newest first of those that are equal",
            Arrays.asList(middle, newest, oldest, refund), SortOrder.LARGEST_FIRST.sort(list));
    }

    /** 100 dollars are more than 500 rupees. */
    @Test
    public void largest_goesByTheCurrencyOfTheApp() {
        ExpenseItem rupees = item(null, null, null, null, 50_000);
        Expense dollars = new Expense(UUID.randomUUID(), GROUP, "Hotel", DATE, 10_000,
            null, null, null, null, "USD", "80", "INR", 800_000);
        ExpenseItem hotel = new ExpenseItem(dollars, "Trip", null, null, null, null, null);
        assertEquals(Arrays.asList(hotel, rupees),
            SortOrder.LARGEST_FIRST.sort(Arrays.asList(rupees, hotel)));
    }

    private static ExpenseItem item(UUID category, String categoryName, UUID type, String typeName,
                                    long amount) {
        return new ExpenseItem(
            new Expense(UUID.randomUUID(), GROUP, "Something", DATE, amount, category, type),
            "Mar 2026", categoryName, categoryName == null ? null : "food",
            categoryName == null ? null : "orange", typeName, typeName == null ? null : "blue");
    }

    private static String describe(List<Comparison.Part> parts) {
        List<String> texts = new ArrayList<>();
        for (Comparison.Part part : parts) {
            texts.add(part.name + " " + part.total + " " + part.percents[0] + "%");
        }
        return texts.toString();
    }
}
