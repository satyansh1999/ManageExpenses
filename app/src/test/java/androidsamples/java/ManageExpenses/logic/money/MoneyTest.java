package androidsamples.java.ManageExpenses.logic.money;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.util.Locale;

public class MoneyTest {
    private static void assertParses(long expected, String text) {
        assertEquals(text, Long.valueOf(expected), Money.parse(text));
    }

    @Test
    public void parse_readsPlainNumbers() {
        assertParses(1250, "12.5");
        assertParses(1250, " 12.50 ");
        assertParses(-300, "-3");
        assertParses(50, ".5");
        assertParses(500, "5.");
        assertParses(0, "0");
        assertParses(0, "-0.00");
        assertParses(1_200_000, "1.2E4"); // Double.toString, in v3 files.
    }

    @Test
    public void parse_roundsHalfUp() {
        assertParses(1235, "12.345");
        assertParses(-1235, "-12.345");
        assertParses(1234, "12.3449");
        assertParses(30, "0.30000000000000004"); // 0.1 + 0.2
        assertParses(1, "0.005");
        assertParses(0, "0.0049");
        assertParses(1, "0.00999");
    }

    @Test
    public void parse_rejectsWhatIsNotANumber() {
        for (String text : new String[] {"", " ", "abc", "NaN", "Infinity", "-Infinity", "1,5", "1 2",
            "5d", "0x10", "--1", "1e99999999999"}) {
            assertNull(text, Money.parse(text));
        }
    }

    @Test
    public void parse_hasAnUpperLimit() {
        assertParses(Money.MAX_MINOR, "999999999.99");
        assertParses(-Money.MAX_MINOR, "-999999999.99");
        assertNull(Money.parse("1000000000"));
        assertNull(Money.parse("999999999.995"));
        assertNull(Money.parse("-92233720368547758.08")); // Long.MIN_VALUE has no positive twin.
        assertNull(Money.parse("99999999999999999999999"));
    }

    @Test(timeout = 2000)
    public void parse_survivesHugeExponents() {
        assertNull(Money.parse("1e999999999"));
        assertParses(0, "1e-999999999");
        assertParses(0, "0e999999999");
        assertParses(0, "0e-999999999");
    }

    @Test
    public void parse_forStoredAmounts_allowsMore() {
        assertEquals(Long.valueOf(100_000_000_000L),
            Money.parse("1000000000", Money.MAX_STORED_MINOR));
        assertEquals(Long.valueOf(Money.MAX_STORED_MINOR),
            Money.parse(Money.format(Money.MAX_STORED_MINOR), Money.MAX_STORED_MINOR));
        assertNull(Money.parse("1e11", Money.MAX_STORED_MINOR));
        assertNull(Money.parse("-92233720368547758.08", Money.MAX_STORED_MINOR));
    }

    @Test
    public void format_isTheSameInEveryLanguage() {
        Locale before = Locale.getDefault();
        try {
            for (Locale locale : new Locale[] {Locale.US, Locale.GERMANY, new Locale("ar", "EG")}) {
                Locale.setDefault(locale);
                assertEquals("12.50", Money.format(1250));
                assertEquals("-0.05", Money.format(-5));
                assertEquals("0.00", Money.format(0));
                assertEquals("999999999.99", Money.format(Money.MAX_MINOR));
            }
        } finally {
            Locale.setDefault(before);
        }
    }
}
