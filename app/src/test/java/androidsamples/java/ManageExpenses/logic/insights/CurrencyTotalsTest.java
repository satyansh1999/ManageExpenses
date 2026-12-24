package androidsamples.java.ManageExpenses.logic.insights;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDate;
import java.util.Arrays;

import androidsamples.java.ManageExpenses.data.model.CurrencySum;

/** What was spent in each currency. InsightsQueriesTest has the sums of the database. */
public class CurrencyTotalsTest {
    private static CurrencyTotals totals(CurrencySum... sums) {
        return CurrencyTotals.of(Arrays.asList(sums), "INR",
            InsightsTime.of(new InsightsChoice(), LocalDate.of(2026, 4, 10)));
    }

    /** INS-2, 2.9 */
    @Test
    public void example() {
        CurrencyTotals totals = totals(new CurrencySum("INR", 150_000_00, 150_000_00, 40),
            new CurrencySum("USD", 400_00, 33_650_00, 4),
            new CurrencySum("JPY", 5_000_00, 2_800_00, 1),
            new CurrencySum("EUR", -50_00, -4_500_00, 1));
        assertArrayEquals(new int[] {80, 18, 2, 0}, totals.percents);
        assertEquals(181_950_00, totals.total);
        assertTrue(totals.hasBelowZero());
        assertFalse(totals.isOnlyMain());
        assertEquals(-4_500_00, totals.range.min, 0);
        assertEquals(150_000_00, totals.range.max, 0);
    }

    /** INS-35 */
    @Test
    public void onlyTheMainCurrency_isASentence_aSingleForeignOneIsNot() {
        assertTrue(totals(new CurrencySum("INR", 1, 1, 1)).isOnlyMain());
        CurrencyTotals foreign = totals(new CurrencySum("USD", 1, 85, 1));
        assertFalse(foreign.isOnlyMain());
        assertArrayEquals(new int[] {100}, foreign.percents);
        assertFalse(foreign.hasBelowZero());
        assertFalse(totals().isOnlyMain());
        assertEquals(0, totals().total);
    }
}
