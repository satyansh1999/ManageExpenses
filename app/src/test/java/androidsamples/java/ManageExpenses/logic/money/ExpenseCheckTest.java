package androidsamples.java.ManageExpenses.logic.money;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.List;

/** What can be wrong with an expense, whether it is on the screen or in a closed row. */
public class ExpenseCheckTest {
    @Test
    public void title_from1To200Characters_withoutSpacesAround() {
        assertEquals(ExpenseCheck.Title.MISSING, title(""));
        assertEquals(ExpenseCheck.Title.MISSING, title("  \n"));
        assertEquals(ExpenseCheck.Title.RIGHT, title(" x "));
        assertEquals(ExpenseCheck.Title.RIGHT, title("  " + "x".repeat(200) + "  "));
        assertEquals(ExpenseCheck.Title.TOO_LONG, title("x".repeat(201)));
    }

    @Test
    public void title_ofAnOldExpense_mayStay_butNotBecomeAnotherWrongOne() {
        String tooLong = "x".repeat(300);
        assertEquals(ExpenseCheck.Title.RIGHT, old("", "").title);
        assertEquals(ExpenseCheck.Title.RIGHT, old(tooLong, " " + tooLong).title);
        assertEquals(ExpenseCheck.Title.MISSING, old("", "Taxi").title);
        assertEquals(ExpenseCheck.Title.TOO_LONG, old(tooLong + "x", tooLong).title);
    }

    @Test
    public void amount_isTheResultOfTheSum() {
        assertEquals(5_750L, (long) check("45.50+12").amountMinor);
        assertEquals("half up", 3_333L, (long) check("100/3").amountMinor);
        assertEquals(-50_000L, (long) check("-500").amountMinor);
        assertEquals(Money.MAX_MINOR, (long) check("999999999.99").amountMinor);
        assertEquals(-Money.MAX_MINOR, (long) check("-999999999.99").amountMinor);
        assertTrue(check(" 12 ").isRight());
    }

    @Test
    public void amount_thatIsNone_countsAsMissing_andTheResultSaysWhy() {
        assertMissing("", Calculator.Status.EMPTY);
        assertMissing("12+", Calculator.Status.UNFINISHED);
        assertMissing("1/0", Calculator.Status.DIVISION_BY_ZERO);
        assertMissing("1000000000", Calculator.Status.TOO_LARGE);
        assertMissing("-1000000000", Calculator.Status.TOO_LARGE);
        assertMissing("1,20,000", Calculator.Status.INVALID);
    }

    @Test
    public void amount_isNotZero_alsoAfterRounding() {
        for (String zero : List.of("0", "-0.00", "5-5", "0.004")) {
            ExpenseCheck check = check(zero);
            assertEquals(zero, ExpenseCheck.Amount.ZERO, check.amount);
            assertNull(zero, check.amountMinor);
            assertFalse(zero, check.isRight());
        }
    }

    @Test
    public void amount_ofAnOldExpense_isTakenAsItIs() {
        ExpenseCheck check = ExpenseCheck.of("Taxi", null, "0", 0L, null);
        assertTrue(check.isRight());
        assertEquals(0L, (long) check.amountMinor);
    }

    @Test
    public void rate_isOnlyNeededForAForeignAmount() {
        assertEquals(ExpenseCheck.Rate.RIGHT, rate("10", null));
        assertEquals(ExpenseCheck.Rate.MISSING, rate("10", " "));
        assertEquals(ExpenseCheck.Rate.INVALID, rate("10", "0"));
        assertEquals(ExpenseCheck.Rate.INVALID, rate("10", "1,200"));
        assertEquals(ExpenseCheck.Rate.RIGHT, rate("10", "84,5"));
    }

    @Test
    public void rate_mustNotMakeTheAmountTooLarge() {
        assertEquals(ExpenseCheck.Rate.RIGHT, rate("999999999.99", "1"));
        assertEquals(ExpenseCheck.Rate.WORTH_TOO_LARGE, rate("999999999.99", "1.1"));
        assertEquals(ExpenseCheck.Rate.WORTH_TOO_LARGE, rate("-999999999.99", "1.1"));
        assertEquals("one mistake is enough", ExpenseCheck.Rate.RIGHT, rate("", "1.1"));
    }

    @Test
    public void severalMistakes_areAllFound() {
        ExpenseCheck check = ExpenseCheck.of("", "0", "x");
        assertEquals(ExpenseCheck.Title.MISSING, check.title);
        assertEquals(ExpenseCheck.Amount.ZERO, check.amount);
        assertEquals(ExpenseCheck.Rate.INVALID, check.rate);
        assertFalse(check.isRight());
        assertFalse("each is enough", ExpenseCheck.of("", "1", null).isRight());
        assertFalse(ExpenseCheck.of("Taxi", "1", "").isRight());
        assertTrue(ExpenseCheck.of("Taxi", "1", "84.5").isRight());
    }

    private static ExpenseCheck.Title title(String title) {
        return ExpenseCheck.of(title, "1", null).title;
    }

    private static ExpenseCheck old(String title, String allowed) {
        return ExpenseCheck.of(title, allowed, "1", null, null);
    }

    private static ExpenseCheck check(String amount) {
        return ExpenseCheck.of("Taxi", amount, null);
    }

    private static ExpenseCheck.Rate rate(String amount, String rate) {
        return ExpenseCheck.of("Taxi", amount, rate).rate;
    }

    private static void assertMissing(String amount, Calculator.Status status) {
        ExpenseCheck check = check(amount);
        assertEquals(amount, ExpenseCheck.Amount.MISSING, check.amount);
        assertEquals(amount, status, check.result.status);
        assertNull(amount, check.amountMinor);
        assertFalse(amount, check.isRight());
    }
}
