package androidsamples.java.ManageExpenses.logic.insights;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

import androidsamples.java.ManageExpenses.logic.insights.InsightsChoice.Days;

/**
 * On how many days nothing was spent, and the longest run of such days. Pure Java, immutable.
 *
 * <p>A day counts as spent if it has an expense above zero, whatever its sum is: money that came back
 * on the same day does not undo the purchase.
 */
public final class NoSpendDays {
    /** A share of fewer days would say nothing. */
    private static final int MIN_DAYS = 7;

    /** Why there are numbers, or none. */
    public enum State {
        NUMBERS,
        /** The chosen time is too short, or too much of it is before the first expense or yet to come. */
        TIME_TOO_SHORT,
        NO_EXPENSES,
        /** The first expense is too recent. */
        HISTORY_TOO_SHORT
    }

    public final boolean withoutRecurring;
    @NonNull public final State state;
    /**
     * The days that count: not before the first expense, and not after yesterday, because today is
     * not over. Null without {@link State#NUMBERS}, as {@link #longest}.
     */
    @Nullable public final Days days;
    /** How many days that is. */
    public final int count;
    /** How many of them are without spending. */
    public final int free;
    /** Their share in whole percent. */
    public final int percent;
    /** The latest of the longest runs. Null if there is no day without spending. */
    @Nullable public final Days longest;
    /** Whether that run has lasted until yesterday. */
    public final boolean isGoingOn;

    /** Without numbers. */
    private NoSpendDays(boolean withoutRecurring, State state) {
        this.withoutRecurring = withoutRecurring;
        this.state = state;
        days = null;
        count = 0;
        free = 0;
        percent = 0;
        longest = null;
        isGoingOn = false;
    }

    /** @param spent for each of the days, whether something was spent */
    private NoSpendDays(boolean withoutRecurring, Days days, boolean[] spent, LocalDate yesterday) {
        this.withoutRecurring = withoutRecurring;
        state = State.NUMBERS;
        this.days = days;
        count = spent.length;
        int free = 0;
        int run = 0;
        int longestRun = 0;
        int end = 0;
        for (int i = 0; i < spent.length; i++) {
            run = spent[i] ? 0 : run + 1;
            if (run == 0) continue;
            free++;
            if (run >= longestRun) {
                longestRun = run;
                end = i;
            }
        }
        this.free = free;
        percent = ChartMath.percents(new long[] {free, count - free})[0];
        longest = longestRun == 0 ? null
            : new Days(days.from.plusDays(end - longestRun + 1), days.from.plusDays(end));
        isGoingOn = longest != null && longest.until.equals(yesterday);
    }

    /** How many days the longest run has. 0 if there is none. */
    public int longestLength() {
        return longest == null ? 0 : length(longest.from, longest.until);
    }

    /** @param time that of the chips; its day decides what is yesterday */
    @NonNull
    public static NoSpendDays of(@NonNull SpendingHistory history, @NonNull InsightsTime time,
                                 boolean withoutRecurring) {
        LocalDate yesterday = time.today.minusDays(1);
        LocalDate until = time.days.until.isAfter(yesterday) ? yesterday : time.days.until;
        if (length(time.days.from, until) < MIN_DAYS) {
            return new NoSpendDays(withoutRecurring, State.TIME_TOO_SHORT);
        }
        boolean any = false;
        for (Spending each : history.all) any |= time.contains(each.date.toLocalDate());
        if (!any || history.first == null) {
            return new NoSpendDays(withoutRecurring, State.NO_EXPENSES);
        }
        LocalDate from = time.days.from.isBefore(history.first) ? history.first : time.days.from;
        int count = length(from, until);
        if (count < MIN_DAYS) {
            return new NoSpendDays(withoutRecurring, history.hasWeekUntil(yesterday)
                ? State.TIME_TOO_SHORT : State.HISTORY_TOO_SHORT);
        }

        boolean[] spent = new boolean[count];
        for (Spending each : history.all) {
            LocalDate date = each.date.toLocalDate();
            if (each.mainMinor <= 0 || (withoutRecurring && each.isRecurring)
                || date.isBefore(from) || date.isAfter(until)) continue;
            spent[length(from, date) - 1] = true;
        }
        return new NoSpendDays(withoutRecurring, new Days(from, until), spent, yesterday);
    }

    /** With both ends. Zero or less if there is nothing between them. */
    private static int length(LocalDate from, LocalDate until) {
        return (int) ChronoUnit.DAYS.between(from, until) + 1;
    }
}
