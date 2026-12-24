package androidsamples.java.ManageExpenses.logic.time;

import androidx.annotation.NonNull;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

import androidsamples.java.ManageExpenses.data.model.RecurringRule;

/**
 * Works out the days of a {@link RecurringRule}. Pure Java.
 *
 * <p>Every day is counted from the first one, never from the one before. So a rule that starts on
 * January 31 comes on February 28 and then on March 31, and one that starts on February 29 comes on
 * February 28 in most years and on the 29th in leap years.
 */
public final class RecurringDates {
    private RecurringDates() {}

    /** @param number 0 for the first day */
    @NonNull
    static LocalDate date(@NonNull LocalDate start, @NonNull RecurringRule.Unit unit, int every,
                          long number) {
        long amount = number * every;
        switch (unit) {
            case DAY: return start.plusDays(amount);
            case WEEK: return start.plusWeeks(amount);
            case MONTH: return start.plusMonths(amount);
            default: return start.plusYears(amount);
        }
    }

    /** @return the number of the first day that is not before {@code from} */
    private static long firstNumber(LocalDate start, RecurringRule.Unit unit, int every,
                                    LocalDate from) {
        if (!from.isAfter(start)) return 0;
        ChronoUnit chrono = unit == RecurringRule.Unit.DAY ? ChronoUnit.DAYS
            : unit == RecurringRule.Unit.WEEK ? ChronoUnit.WEEKS
            : unit == RecurringRule.Unit.MONTH ? ChronoUnit.MONTHS : ChronoUnit.YEARS;
        // Only complete units, so this is the day looked for or one before it.
        long number = chrono.between(start, from) / every;
        while (date(start, unit, every, number).isBefore(from)) number++;
        return number;
    }

    /** The first day that is not before {@code from}. */
    @NonNull
    public static LocalDate next(@NonNull LocalDate start, @NonNull RecurringRule.Unit unit, int every,
                                 @NonNull LocalDate from) {
        return date(start, unit, every, firstNumber(start, unit, every, from));
    }

    /** All days from {@code from} to {@code to}, both included, in order. */
    @NonNull
    public static List<LocalDate> between(@NonNull LocalDate start, @NonNull RecurringRule.Unit unit,
                                          int every, @NonNull LocalDate from, @NonNull LocalDate to) {
        List<LocalDate> dates = new ArrayList<>();
        for (long number = firstNumber(start, unit, every, from); ; number++) {
            LocalDate date = date(start, unit, every, number);
            if (date.isAfter(to)) return dates;
            dates.add(date);
        }
    }
}
