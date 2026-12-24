package androidsamples.java.ManageExpenses.logic.money;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;

import org.junit.Test;

import java.util.Collections;
import java.util.List;

import androidsamples.java.ManageExpenses.data.model.CurrencyRate;

/** Exchange rates: reading what is typed, and converting without losing money. */
public class RatesTest {
    private static final Rates DOLLARS = Rates.NEW_APP.with("USD", "84.5");

    @Test
    public void parse_takesOnlyRatesThatCanBeRight() {
        assertEquals("84.5", Rates.parse(" 84.50 "));
        assertEquals("0.012", Rates.parse("0.012"));
        assertEquals("1000", Rates.parse("1e3"));
        for (String wrong : List.of("", "x", "0", "-3", "1e999999999", "1e-999999999", "NaN",
            "99999999999", "0.0000000000001", "1,5")) {
            assertNull(wrong, Rates.parse(wrong));
        }
    }

    @Test
    public void parseTyped_takesACommaForThePoint_butNotForThousands() {
        assertEquals("84.5", Rates.parseTyped("84,5"));
        assertEquals("0.125", Rates.parseTyped("0,125"));
        assertEquals("1200", Rates.parseTyped("1200"));
        for (String wrong : List.of("1,200", "1,200.5", "1,2,3", "5,", "")) {
            assertNull(wrong, Rates.parseTyped(wrong));
        }
    }

    @Test
    public void convert_roundsHalfUp_alsoBelowZero() {
        assertEquals(84_500L, (long) DOLLARS.convert(1_000, "USD", null, null));
        assertEquals(85L, (long) DOLLARS.convert(1, "USD", null, null));
        assertEquals(-85L, (long) DOLLARS.convert(-1, "USD", null, null));
        assertEquals(7L, (long) DOLLARS.convert(7, "INR", null, null));
        assertNull(DOLLARS.convert(1, "EUR", null, null));
        assertEquals("more than the database can add up", Money.MAX_STORED_MINOR,
            (long) DOLLARS.with("USD", "1000000000")
                .convert(Money.MAX_STORED_MINOR, "USD", null, null));
        assertNull(Rates.convert(Money.MAX_MINOR, "2"));
        assertEquals(Money.MAX_MINOR, (long) Rates.convert(Money.MAX_MINOR, "1"));
    }

    @Test
    public void theRateOfAnExpense_goesBeforeTheLatestOne() {
        assertEquals(80_00L, (long) DOLLARS.convert(100, "USD", "80", "INR"));
        // It was entered while the app was in euros, which are worth 90 rupees.
        assertEquals(81_00L, (long) DOLLARS.with("EUR", "90").convert(100, "USD", "0.9", "EUR"));
        assertEquals("nothing leads from there", 84_50L,
            (long) DOLLARS.convert(100, "USD", "0.9", "EUR"));
    }

    @Test
    public void anotherMainCurrency_turnsAllRatesAround() {
        Rates seenFromUsd = DOLLARS.with("EUR", "101.4").withMain("USD", "84.5");
        assertEquals("USD", seenFromUsd.main);
        assertEquals(List.of("USD", "EUR", "INR"), seenFromUsd.codes());
        assertEquals("1.2", seenFromUsd.of("EUR"));
        assertEquals("0.0118343", seenFromUsd.readable("INR"));
        assertEquals(1_000L, (long) seenFromUsd.convert(84_500, "INR", null, null));
        assertSame(seenFromUsd, seenFromUsd.withMain("USD", "5"));
    }

    @Test
    public void rows_leadBackToTheSameRates() {
        assertEquals(DOLLARS, Rates.of(DOLLARS.toRows()));
        assertEquals(Rates.NEW_APP, Rates.of(Collections.emptyList()));
    }

    @Test
    public void aBackup_addsWhatTheAppDoesNotKnow() {
        Rates other = Rates.of(List.of(new CurrencyRate("USD", "1", true),
            new CurrencyRate("INR", "0.0125", false), new CurrencyRate("EUR", "1.1", false)));
        Rates both = DOLLARS.completedBy(other);
        assertEquals("INR", both.main);
        assertEquals("the own rate stays", "84.5", both.of("USD"));
        assertEquals("92.95", both.of("EUR"));
        assertEquals("80", Rates.NEW_APP.completedBy(other).of("USD"));
        Rates unrelated = Rates.of(List.of(new CurrencyRate("CHF", "1", true)));
        assertSame(DOLLARS, DOLLARS.completedBy(unrelated));
    }

    @Test
    public void anImportedExpense_teachesARate_inBothDirections() {
        assertEquals("83", Rates.NEW_APP.learnFrom("USD", "83", "INR").of("USD"));
        assertEquals("80", Rates.NEW_APP.learnFrom("INR", "0.0125", "USD").of("USD"));
        assertSame("a known one stays", DOLLARS, DOLLARS.learnFrom("USD", "83", "INR"));
        assertSame(Rates.NEW_APP, Rates.NEW_APP.learnFrom("USD", "0.9", "EUR"));
    }
}
