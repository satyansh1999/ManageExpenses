package androidsamples.java.ManageExpenses.logic.time;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;

import java.time.LocalDate;
import java.time.YearMonth;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.logic.search.SearchFilter;

/**
 * A span of time that moves on with the calendar. A {@link SearchFilter} is saved with the name of
 * its constant, so the names must never change.
 */
public enum Period {
    THIS_MONTH(R.string.period_this_month),
    LAST_MONTH(R.string.period_last_month),
    THIS_YEAR(R.string.period_this_year);

    @StringRes public final int label;

    Period(@StringRes int label) {
        this.label = label;
    }

    @NonNull
    public LocalDate firstDay(@NonNull LocalDate today) {
        switch (this) {
            case THIS_MONTH: return today.withDayOfMonth(1);
            case LAST_MONTH: return YearMonth.from(today).minusMonths(1).atDay(1);
            default: return today.withDayOfYear(1);
        }
    }

    @NonNull
    public LocalDate lastDay(@NonNull LocalDate today) {
        LocalDate first = firstDay(today);
        return this == THIS_YEAR ? first.plusYears(1).minusDays(1) : first.plusMonths(1).minusDays(1);
    }

    /** The one that has exactly these days, or null. */
    @Nullable
    public static Period of(@Nullable LocalDate from, @Nullable LocalDate until, @NonNull LocalDate today) {
        for (Period period : values()) {
            if (period.firstDay(today).equals(from) && period.lastDay(today).equals(until)) return period;
        }
        return null;
    }
}
