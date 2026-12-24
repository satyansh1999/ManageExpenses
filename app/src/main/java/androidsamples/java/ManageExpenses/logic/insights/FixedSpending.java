package androidsamples.java.ManageExpenses.logic.insights;

import androidx.annotation.NonNull;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;

/**
 * How much of each month was decided in advance: what recurring expenses have added is fixed,
 * everything else is flexible. Pure Java, in hundredths of the main currency.
 */
public final class FixedSpending {
    @NonNull public final InsightsTime time;
    /** Whether the time has any expenses. */
    public final boolean hasExpenses;
    /** Whether any of them is recurring. */
    public final boolean hasRecurring;
    /** One value for each month of {@link #time}. */
    @NonNull public final long[] fixed;
    @NonNull public final long[] flexible;
    /** Both together. */
    @NonNull public final Insights.MonthAmounts all;

    private FixedSpending(SpendingHistory history, InsightsTime time) {
        this.time = time;
        int count = time.months.size();
        fixed = new long[count];
        flexible = new long[count];
        long[] sums = new long[count];
        boolean any = false;
        boolean anyRecurring = false;
        for (Spending each : history.all) {
            LocalDate date = each.date.toLocalDate();
            if (!time.contains(date)) continue;
            int month = (int) ChronoUnit.MONTHS.between(time.months.get(0), YearMonth.from(date));
            (each.isRecurring ? fixed : flexible)[month] += each.mainMinor;
            sums[month] += each.mainMinor;
            any = true;
            anyRecurring |= each.isRecurring;
        }
        hasExpenses = any;
        hasRecurring = anyRecurring;
        all = new Insights.MonthAmounts(sums, null);
    }

    @NonNull
    public static FixedSpending of(@NonNull SpendingHistory history, @NonNull InsightsTime time) {
        return new FixedSpending(history, time);
    }
}
