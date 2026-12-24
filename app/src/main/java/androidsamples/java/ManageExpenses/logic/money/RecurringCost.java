package androidsamples.java.ManageExpenses.logic.money;

import androidx.annotation.NonNull;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;

import androidsamples.java.ManageExpenses.data.model.RecurringItem;
import androidsamples.java.ManageExpenses.data.model.RecurringRule;

/**
 * What the recurring expenses cost together in an average month, in the main currency. Without
 * Android dependencies.
 *
 * <p>A year has 365 days, 52 weeks and 12 months here, whatever the calendar says. Rules that are
 * paused or have ended cost nothing.
 */
public final class RecurringCost {
    private static final BigDecimal MONTHS = BigDecimal.valueOf(12);

    /** Rounded half up, and kept within what the database can add up. */
    public final long monthlyMinor;
    /** How many rules are in {@link #monthlyMinor}. */
    public final int counted;
    /** How many are not, because the user has never entered a rate for their currency. */
    public final int leftOut;

    private RecurringCost(long monthlyMinor, int counted, int leftOut) {
        this.monthlyMinor = monthlyMinor;
        this.counted = counted;
        this.leftOut = leftOut;
    }

    @NonNull
    public static RecurringCost of(@NonNull List<RecurringItem> items, @NonNull Rates rates,
                                   @NonNull LocalDate today) {
        BigDecimal yearly = BigDecimal.ZERO;
        int counted = 0;
        int leftOut = 0;
        for (RecurringItem item : items) {
            RecurringRule rule = item.rule;
            if (!rule.isRunning(today)) continue;
            String rate = rates.of(rule.currency);
            if (rate == null) {
                leftOut++;
                continue;
            }
            counted++;
            yearly = yearly.add(BigDecimal.valueOf(rule.amountMinor)
                .multiply(new BigDecimal(rate))
                .multiply(BigDecimal.valueOf(timesAYear(rule.unit)))
                .divide(BigDecimal.valueOf(rule.every), MathContext.DECIMAL128));
        }
        BigDecimal limit = BigDecimal.valueOf(Money.MAX_STORED_MINOR);
        long monthly = yearly.divide(MONTHS, 0, RoundingMode.HALF_UP)
            .min(limit).max(limit.negate()).longValue();
        return new RecurringCost(monthly, counted, leftOut);
    }

    private static int timesAYear(RecurringRule.Unit unit) {
        switch (unit) {
            case DAY: return 365;
            case WEEK: return 52;
            case MONTH: return 12;
            default: return 1;
        }
    }
}
