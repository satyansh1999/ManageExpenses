package androidsamples.java.ManageExpenses.logic.money;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.List;

/**
 * How far a bill has been divided: what is left of its total, in hundredths and exact. Made anew after
 * every key, from what the rows say at that moment. Immutable, and without Android.
 */
public final class SplitBill {
    public enum State {
        /** Some of the total is not in any row yet. */
        LEFT,
        /** The rows add up to the total. */
        ASSIGNED,
        /** The rows come to more than the total, or to less than one below zero. */
        TOO_MUCH
    }

    @NonNull public final State state;
    /** The total minus all rows. Of a refund it is below zero as long as something is left. */
    public final long leftMinor;
    private final long mTotal;
    private final long[] mAmounts;
    private final boolean mHasUnreadable;

    /**
     * @param totalMinor of the bill; 0 if it is not known yet
     * @param amounts what is typed in each row. What is no amount, or not yet, counts as zero
     */
    public SplitBill(long totalMinor, @NonNull List<String> amounts) {
        mTotal = totalMinor;
        mAmounts = new long[amounts.size()];
        long left = totalMinor;
        boolean hasUnreadable = false;
        for (int i = 0; i < mAmounts.length; i++) {
            Calculator.Result result = Calculator.evaluate(amounts.get(i));
            mAmounts[i] = result.amountMinor; // rounded, and 0 unless it is right
            left -= mAmounts[i];
            hasUnreadable |= result.status != Calculator.Status.OK
                && result.status != Calculator.Status.EMPTY;
        }
        leftMinor = left;
        mHasUnreadable = hasUnreadable;
        state = left == 0 ? State.ASSIGNED
            : Long.signum(left) == Long.signum(totalMinor) ? State.LEFT : State.TOO_MUCH;
    }

    /** What is left, or too much, to be shown: without a sign, also for a refund. */
    public long differenceMinor() {
        return Math.abs(leftMinor);
    }

    /**
     * The amount with which a row would make the sum right: the total minus all other rows.
     *
     * @return null if the row cannot have it: it is zero, too large, or what the row has already
     */
    @Nullable
    public Long restFor(int row) {
        long rest = leftMinor + mAmounts[row];
        return leftMinor == 0 || !isPossible(rest) ? null : Long.valueOf(rest);
    }

    /**
     * What a new row starts with: all that is left. Null to leave it empty, because nothing is left,
     * or because it is not certain what is.
     */
    @Nullable
    public Long amountForNewRow() {
        return state != State.LEFT || mHasUnreadable || !isPossible(leftMinor)
            ? null : Long.valueOf(leftMinor);
    }

    private static boolean isPossible(long amount) {
        return amount != 0 && Math.abs(amount) <= Money.MAX_MINOR;
    }

    /** How much of the total is in the rows, from 0 to 100. 100 only if nothing is left. */
    public int percentAssigned() {
        if (state != State.LEFT) return 100;
        double share = 1 - (double) leftMinor / mTotal;
        return Math.max(0, Math.min(99, (int) Math.round(share * 100)));
    }
}
