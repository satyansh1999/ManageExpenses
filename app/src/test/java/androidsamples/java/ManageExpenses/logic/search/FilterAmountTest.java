package androidsamples.java.ManageExpenses.logic.search;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import androidsamples.java.ManageExpenses.data.model.CurrencyRate;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.ExpenseItem;
import androidsamples.java.ManageExpenses.logic.money.Rates;

/** The limits of the amount, when the app has another currency than when they were typed. */
public class FilterAmountTest {
    private static final Rates RUPEES = Rates.NEW_APP.with("USD", "80");
    private static final Rates DOLLARS = RUPEES.withMain("USD", "80");
    private static final SearchFilter FROM_1000 =
        SearchFilter.ALL.withAmounts(1_000_00L, null, "INR");

    /** The amounts found of these, in hundredths of the currency of the app. */
    private static List<Long> found(SearchFilter filter, Rates rates, long... amounts) {
        List<ExpenseItem> all = new ArrayList<>();
        for (long amount : amounts) {
            Expense expense = new Expense(UUID.randomUUID(), UUID.randomUUID(), "Tea",
                LocalDateTime.of(2026, 12, 24, 12, 0), amount);
            all.add(new ExpenseItem(expense, "Trip", null, null, null, null, null));
        }
        List<Long> found = new ArrayList<>();
        for (ExpenseItem item : result(filter, all, rates).items) found.add(item.expense.mainMinor);
        return found;
    }

    private static SearchResult result(SearchFilter filter, List<ExpenseItem> all, Rates rates) {
        return SearchResult.of(
            filter, all, rates.main, new SearchFacts(LocalDate.of(2026, 12, 24), rates));
    }

    /** Example H. */
    @Test
    public void theLimit_isConverted_andBackAgain() {
        assertEquals(Long.valueOf(12_50), FROM_1000.minAmount(DOLLARS));
        assertNull(FROM_1000.maxAmount(DOLLARS));
        assertEquals(List.of(12_50L), found(FROM_1000, DOLLARS, 12_49, 12_50));
        Rates back = DOLLARS.withMain("INR", DOLLARS.of("INR"));
        assertEquals(Long.valueOf(1_000_00), FROM_1000.minAmount(back));
        assertEquals("what is stored stays", Long.valueOf(1_000_00), FROM_1000.minAmount());
        assertEquals(List.of(1_000_00L), found(FROM_1000, back, 999_99, 1_000_00));
    }

    @Test
    public void bothLimits_areRoundedToTwoDecimals_alsoNegativeOnes() {
        SearchFilter filter = SearchFilter.ALL.withAmounts(-100_00L, 100_00L, "USD");
        Rates rates = Rates.NEW_APP.with("USD", "0.33335");
        assertEquals(Long.valueOf(-33_34), filter.minAmount(rates));
        assertEquals(Long.valueOf(33_34), filter.maxAmount(rates));
        assertEquals(List.of(-33_34L, 33_34L),
            found(filter, rates, -33_35, -33_34, 33_34, 33_35));
    }

    @Test
    public void theLatestRate_counts() {
        SearchFilter filter = SearchFilter.ALL.withAmounts(1_00L, null, "USD");
        assertEquals(List.of(80_00L), found(filter, RUPEES, 79_99, 80_00));
        assertEquals(List.of(90_00L), found(filter, RUPEES.with("USD", "90"), 80_00, 90_00));
    }

    @Test
    public void withoutARate_nothingIsFound() {
        assertFalse(FROM_1000.lacksRate(Rates.NEW_APP.withMain("EUR", "90")));
        Rates onlyEuros = Rates.of(List.of(new CurrencyRate("EUR", "1", true)));
        assertTrue(FROM_1000.lacksRate(onlyEuros));
        assertNull(FROM_1000.minAmount(onlyEuros));
        assertEquals(List.of(), found(FROM_1000, onlyEuros, 1, 1_000_00, 9_000_000_00L));
        assertEquals("INR", result(FROM_1000, new ArrayList<>(), onlyEuros).missingRate);
        assertNull(result(FROM_1000, new ArrayList<>(), RUPEES).missingRate);
        assertFalse(FROM_1000.withAmounts(null, null, "INR").lacksRate(onlyEuros));
    }

    /** From before v13: the currency is not known, so it is that of the app. */
    @Test
    public void withoutACurrency_theyAreInThatOfTheApp() {
        SearchFilter old = SearchFilter.ALL.withAmounts(1_000_00L, null, null);
        assertEquals(List.of(1_000_00L), found(old, RUPEES, 999_99, 1_000_00));
        assertEquals(List.of(1_000_00L), found(old, DOLLARS, 999_99, 1_000_00));
        assertFalse(old.lacksRate(DOLLARS));
    }

    @Test
    public void theCurrency_isAPartOfTheFilter_onlyWithAmounts() throws Exception {
        assertNotEquals(FROM_1000, SearchFilter.ALL.withAmounts(1_000_00L, null, "USD"));
        assertTrue(FROM_1000.withAmounts(null, null, "INR").isEmpty());
        assertEquals("INR", FilterPeriodTest.copy(FROM_1000).amountCurrency());
    }
}
