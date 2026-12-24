package androidsamples.java.ManageExpenses.logic.money;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Random;

import androidsamples.java.ManageExpenses.logic.money.Calculator.Result;
import androidsamples.java.ManageExpenses.logic.money.Calculator.Status;

public class CalculatorTest {
    private static void assertAmount(long expected, String text) {
        Result result = Calculator.evaluate(text);
        assertEquals(text, Status.OK, result.status);
        assertEquals(text, expected, result.amountMinor);
    }

    private static void assertStatus(Status expected, String... texts) {
        for (String text : texts) assertEquals(text, expected, Calculator.evaluate(text).status);
    }

    @Test
    public void plainNumbers() {
        assertAmount(1250, "12.5");
        assertAmount(1250, " 12.50 ");
        assertAmount(500, "5.");
        assertAmount(50, ".5");
        assertAmount(0, "0");
        assertAmount(-300, "-3");
        assertAmount(-300, "\u22123");
        assertAmount(1, "0.005");
        assertAmount(0, "0.0049999");
        assertAmount(Money.MAX_MINOR, "999999999.99");
        for (String text : new String[] {"12.5", "-3", " -3"}) {
            assertFalse(Calculator.evaluate(text).isSum);
        }
    }

    @Test
    public void precedenceAndBrackets() {
        assertAmount(700, "1+2*3");
        assertAmount(900, "(1+2)*3");
        assertAmount(500, "10-3-2");
        assertAmount(200, "12/3/2");
        assertAmount(1800, "12/2*3");
        assertAmount(-600, "2*-3");
        assertAmount(500, "2--3");
        assertAmount(-900, "-(1+2)*3");
        assertAmount(1000, "((((10))))");
        assertAmount(2100, " 3 \u00D7 ( 2 + 5 ) ");
        assertAmount(250, "5\u00F72");
        assertTrue(Calculator.evaluate("1+2").isSum);
        assertTrue(Calculator.evaluate("(1)").isSum);
        assertTrue(Calculator.evaluate("3-").isSum);
    }

    @Test
    public void isExact() {
        assertAmount(30, "0.1+0.2");
        assertAmount(1000, "10/3*3");
        assertAmount(333, "10/3");
        assertAmount(667, "20/3");
        assertAmount(100, "1/3+1/3+1/3");
        // Rounded only once, at the end.
        assertAmount(1, "0.004+0.004");
        assertAmount(101, "1.005");
        assertAmount(-101, "-1.005");
        assertAmount(100, "123456789123456789/123456789123456789");
    }

    @Test
    public void errors() {
        assertStatus(Status.EMPTY, "", "  ");
        assertStatus(Status.UNFINISHED, "12+", "12-", "3*", "3/", "(", "(3", "(3+", "3*(", "-", ".",
            "1+.", "2*-", "((3)");
        assertStatus(Status.DIVISION_BY_ZERO, "5/0", "5/0.0", "5/(1-1)", "0/0", "5/0+");
        assertStatus(Status.TOO_LARGE, "1000000000", "-1000000000", "999999999.995", "999999999*2");
        assertStatus(Status.INVALID, "abc", "1e5", "1 2", "3)", "()", "5+*3", "*3", "1.2.3",
            "..", "2(3)", "(2)3", "+5", "NaN", "\u0967", "5%", "--5", "$5");
        assertStatus(Status.INVALID, new String(new char[300]).replace('\0', '('));
    }

    /** A comma is accepted only where it cannot be meant to separate thousands. */
    @Test
    public void commas() {
        assertAmount(1250, "12,5");
        assertAmount(1250, "12,50");
        assertAmount(1500, "12,50+2,5");
        assertStatus(Status.UNFINISHED, "12,", "1+12,");
        assertStatus(Status.INVALID, "12,500", "1,20,000", "1,234.50", "1.234,50", "12,5000", ",5", ",",
            "12,+3", "1,2,3");
    }

    /** Whatever is typed, there is an answer and not an exception. */
    @Test
    public void nothingCrashes() {
        Random random = new Random(3);
        String alphabet = "0123456789..+-*/()\u00D7\u00F7 ,x";
        for (int run = 0; run < 200_000; run++) {
            StringBuilder text = new StringBuilder();
            for (int n = random.nextInt(12); n > 0; n--) {
                text.append(alphabet.charAt(random.nextInt(alphabet.length())));
            }
            Calculator.evaluate(text.toString());
        }
    }
}
