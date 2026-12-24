package androidsamples.java.ManageExpenses.logic.insights;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import androidsamples.java.ManageExpenses.data.model.RecurringOccurrence;
import androidsamples.java.ManageExpenses.data.model.RecurringRule;
import androidsamples.java.ManageExpenses.logic.money.Rates;
import androidsamples.java.ManageExpenses.logic.time.RecurringDates;

/**
 * What the current month will probably cost: what is spent and entered already, what recurring
 * expenses will still add, and the rest of the days at the pace so far. Pure Java, in hundredths of
 * the main currency.
 */
public final class MonthEstimate {
    /** Fewer days say nothing about the rest of the month. */
    static final int MIN_DAYS = 5;

    @NonNull public final LocalDate today;
    @NonNull public final YearMonth month;
    /** From the first of the month until today. */
    public final long spent;
    /** Of any kind, for later days of this month. */
    public final long entered;
    /** What recurring expenses will still add until the end of the month. */
    public final long due;
    /** How many recurring expenses are missing in {@link #due}: their currency has no rate. */
    public final int leftOut;
    /** The days after today. */
    public final int daysLeft;
    /** Whether there are enough days for {@link #perDay}, {@link #pace} and {@link #total}. */
    public final boolean hasEstimate;
    /**
     * What an average day so far has cost, without recurring expenses and without the most expensive
     * day. 0 if more came back than was spent, because that does not go on.
     */
    public final long perDay;
    /** As {@link #perDay}, for all of {@link #daysLeft}, rounded only once. */
    public final long pace;
    public final long total;
    /** The first day with an estimate, if there is none yet. Null if this month will have none. */
    @Nullable public final LocalDate startsOn;

    private MonthEstimate(SpendingHistory history, List<RecurringRule> rules,
                          List<RecurringOccurrence> recorded, Rates rates, LocalDate today) {
        this.today = today;
        month = YearMonth.from(today);
        LocalDate end = month.atEndOfMonth();
        daysLeft = end.getDayOfMonth() - today.getDayOfMonth();

        long spent = 0;
        long entered = 0;
        long[] byDay = new long[today.getDayOfMonth()]; // without recurring expenses
        for (Spending each : history.all) {
            LocalDate date = each.date.toLocalDate();
            if (!YearMonth.from(date).equals(month)) continue;
            if (date.isAfter(today)) {
                entered += each.mainMinor;
                continue;
            }
            spent += each.mainMinor;
            if (!each.isRecurring) byDay[date.getDayOfMonth() - 1] += each.mainMinor;
        }
        this.spent = spent;
        this.entered = entered;

        Set<RecurringOccurrence> done = new HashSet<>();
        for (RecurringOccurrence each : recorded) done.add(dayOf(each.ruleId, each.day));
        long due = 0;
        int leftOut = 0;
        for (RecurringRule rule : rules) {
            int days = countDue(rule, done, today.plusDays(1), end);
            if (days == 0) continue;
            Long worth = rates.convert(rule.amountMinor, rule.currency, null, null);
            if (worth == null) leftOut++;
            else due += worth * days;
        }
        this.due = due;
        this.leftOut = leftOut;

        LocalDate first = month.atDay(1);
        if (history.first != null && history.first.isAfter(first)) first = history.first;
        long days = ChronoUnit.DAYS.between(first, today) + 1; // not above zero if it is after today
        hasEstimate = days >= MIN_DAYS;
        LocalDate starts = first.plusDays(MIN_DAYS - 1);
        startsOn = hasEstimate || starts.isAfter(end) ? null : starts;
        long usual = hasEstimate ? Math.max(0, withoutHighest(byDay, first.getDayOfMonth())) : 0;
        perDay = hasEstimate ? ChartMath.average(usual, days - 1) : 0;
        pace = hasEstimate ? ChartMath.average(usual * daysLeft, days - 1) : 0;
        total = spent + entered + due + pace;
    }

    /**
     * @param rules all recurring expenses, also those that are paused
     * @param recorded the days after today that a recurring expense has added, or that were left to
     *     another expense; see {@link InsightsData#occurrencesAfterToday}
     */
    @NonNull
    public static MonthEstimate of(@NonNull SpendingHistory history, @NonNull List<RecurringRule> rules,
                                   @NonNull List<RecurringOccurrence> recorded, @NonNull Rates rates,
                                   @NonNull LocalDate today) {
        return new MonthEstimate(history, rules, recorded, rates, today);
    }

    private static int countDue(RecurringRule rule, Set<RecurringOccurrence> done, LocalDate from,
                                LocalDate end) {
        if (rule.paused) return 0;
        int count = 0;
        for (LocalDate day : RecurringDates.between(rule.startDate, rule.unit, rule.every,
            rule.activeFrom.isAfter(from) ? rule.activeFrom : from,
            rule.endDate != null && rule.endDate.isBefore(end) ? rule.endDate : end)) {
            if (!done.contains(dayOf(rule.id, day))) count++;
        }
        return count;
    }

    /** Equal for the same rule and day, whichever expense a record is about. */
    private static RecurringOccurrence dayOf(UUID rule, LocalDate day) {
        return new RecurringOccurrence(rule, day, rule);
    }

    /**
     * The sum of all days but the most expensive one, which says little about the others.
     *
     * @param firstDay the first day of the month that counts; earlier ones have no expenses
     */
    private static long withoutHighest(long[] byDay, int firstDay) {
        long sum = 0;
        long highest = byDay[firstDay - 1];
        for (int i = firstDay - 1; i < byDay.length; i++) {
            sum += byDay[i];
            highest = Math.max(highest, byDay[i]);
        }
        return sum - highest;
    }
}
