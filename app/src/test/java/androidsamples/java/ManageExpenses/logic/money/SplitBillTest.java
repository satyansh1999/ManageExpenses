package androidsamples.java.ManageExpenses.logic.money;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.util.Arrays;
import java.util.Random;

/** What is left of a bill; the examples E4 to E8 and E10 of the specification. */
public class SplitBillTest {
    private static SplitBill bill(long total, String... amounts) {
        return new SplitBill(total, Arrays.asList(amounts));
    }

    private static void assertBill(SplitBill.State state, long difference, SplitBill bill) {
        assertEquals(state, bill.state);
        assertEquals(difference, bill.differenceMinor());
    }

    @Test
    public void theWholeTotal_isAssignedAtFirst() {
        SplitBill bill = bill(1_200_00, "1200.00");
        assertBill(SplitBill.State.ASSIGNED, 0, bill);
        assertEquals(100, bill.percentAssigned());
        assertNull(bill.amountForNewRow());
        assertNull("it has all", bill.restFor(0));
    }

    /** E4. */
    @Test
    public void aNewRow_startsWithWhatIsLeft() {
        SplitBill bill = bill(1_200_00, "800");
        assertBill(SplitBill.State.LEFT, 400_00, bill);
        assertEquals(400_00L, (long) bill.amountForNewRow());
        assertEquals(67, bill.percentAssigned());
        assertBill(SplitBill.State.ASSIGNED, 0, bill(1_200_00, "800", "400.00"));
    }

    /** E6: every row is rounded by itself, and the last hundredth is not hidden. */
    @Test
    public void aThird_threeTimes_leavesOneHundredth() {
        SplitBill bill = bill(100_00, "100/3", "100/3", "100/3");
        assertBill(SplitBill.State.LEFT, 1, bill);
        assertEquals(99, bill.percentAssigned());
        assertEquals(33_34L, (long) bill.restFor(2));
        assertBill(SplitBill.State.ASSIGNED, 0, bill(100_00, "100/3", "100/3", "33.34"));
    }

    /** E7. */
    @Test
    public void tooMuch_leavesNothingForANewRow() {
        SplitBill bill = bill(500_00, "300", "250");
        assertBill(SplitBill.State.TOO_MUCH, 50_00, bill);
        assertEquals(-50_00, bill.leftMinor);
        assertEquals(100, bill.percentAssigned());
        assertNull(bill.amountForNewRow());
        assertEquals("a row can still make it right", 200_00L, (long) bill.restFor(1));
    }

    /** E8. */
    @Test
    public void aRefund_worksTheOtherWayRound() {
        SplitBill bill = bill(-500_00, "-300", "-150", "");
        assertBill(SplitBill.State.LEFT, 50_00, bill);
        assertEquals(-50_00L, (long) bill.restFor(2));
        assertEquals(-50_00L, (long) bill.amountForNewRow());
        assertEquals(90, bill.percentAssigned());
        assertBill(SplitBill.State.TOO_MUCH, 50_00, bill(-500_00, "-300", "-250"));
        assertBill(SplitBill.State.TOO_MUCH, 700_00, bill(-500_00, "200", "-1400"));
    }

    @Test
    public void rowsMayHaveEitherSign() {
        assertBill(SplitBill.State.ASSIGNED, 0, bill(900_00, "1000", "-100"));
        SplitBill onlyTheDiscount = bill(900_00, "-100");
        assertBill(SplitBill.State.LEFT, 1_000_00, onlyTheDiscount);
        assertEquals(0, onlyTheDiscount.percentAssigned());
    }

    @Test
    public void whatIsNoAmount_countsAsZero() {
        for (String text : new String[] {"", "  ", "12+", "(3", "5/0", "abc", "1,20,000",
            "999999999*9"}) {
            assertBill(SplitBill.State.LEFT, 60_00, bill(100_00, "40", text));
        }
        assertBill(SplitBill.State.LEFT, 45_00, bill(100_00, "40", "10+5"));
    }

    @Test
    public void aNewRow_startsEmpty_whileAnAmountCannotBeRead() {
        assertNull(bill(100_00, "40", "12+").amountForNewRow());
        assertEquals("nothing typed yet", 60_00L, (long) bill(100_00, "40", "").amountForNewRow());
        assertEquals("the rest of it is certain", 60_00L, (long) bill(100_00, "40", "12+").restFor(1));
    }

    @Test
    public void aRowThatWouldBeZero_cannotTakeTheRest() {
        SplitBill bill = bill(100_00, "100", "20");
        assertNull(bill.restFor(1));
        assertEquals(80_00L, (long) bill.restFor(0));
    }

    /** Old versions had no limit for amounts. */
    @Test
    public void moreThanTheLargestAmount_isNotOffered() {
        SplitBill bill = bill(Money.MAX_MINOR + 1, "", "");
        assertNull(bill.restFor(0));
        assertNull(bill.amountForNewRow());
        SplitBill enough = bill(Money.MAX_MINOR + 1, "0.01", "");
        assertEquals(Money.MAX_MINOR, (long) enough.restFor(1));
        assertEquals(Money.MAX_MINOR, (long) enough.amountForNewRow());
        SplitBill refund = bill(-Money.MAX_STORED_MINOR, "", "");
        assertBill(SplitBill.State.LEFT, Money.MAX_STORED_MINOR, refund);
        assertNull(refund.restFor(0));
    }

    /** A new expense without an amount. */
    @Test
    public void withoutATotal_everythingIsTooMuch() {
        assertBill(SplitBill.State.ASSIGNED, 0, bill(0, ""));
        assertBill(SplitBill.State.TOO_MUCH, 5_00, bill(0, "5"));
        assertBill(SplitBill.State.TOO_MUCH, 5_00, bill(0, "-5"));
    }

    /** Whatever the rows say: with the rest in one of them, nothing is left. */
    @Test
    public void takingTheRest_alwaysMakesItRight() {
        Random random = new Random(12);
        for (int i = 0; i < 2_000; i++) {
            long total = random.nextInt(2_000_000) - 1_000_000;
            String[] rows = new String[1 + random.nextInt(6)];
            for (int j = 0; j < rows.length; j++) {
                rows[j] = random.nextInt(5) == 0 ? "" : random.nextInt(9_000) + "/"
                    + (1 + random.nextInt(7)) + (random.nextBoolean() ? "" : "-7000");
            }
            int row = random.nextInt(rows.length);
            Long rest = bill(total, rows).restFor(row);
            if (rest == null) continue;
            rows[row] = Money.format(rest);
            SplitBill after = bill(total, rows);
            assertBill(SplitBill.State.ASSIGNED, 0, after);
            assertNull(after.restFor(row));
        }
    }
}
