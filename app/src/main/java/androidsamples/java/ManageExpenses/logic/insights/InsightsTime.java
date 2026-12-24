package androidsamples.java.ManageExpenses.logic.insights;

import androidx.annotation.NonNull;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import androidsamples.java.ManageExpenses.logic.insights.InsightsChoice.Days;
import androidsamples.java.ManageExpenses.logic.search.SearchFilter;

/**
 * The time that the chips at the top of the tab Insights choose, which several sections share. Pure
 * Java, immutable.
 */
public final class InsightsTime {
    @NonNull public final LocalDate today;
    /** The first and the last day that count, after leaving out what does not fit. */
    @NonNull public final Days days;
    /** The months of {@link #days}, oldest first. At least one. */
    @NonNull public final List<YearMonth> months;
    /** Whether the chosen time has more months than fit; then these are the latest. */
    public final boolean isShortened;

    private InsightsTime(LocalDate today, Days days, List<YearMonth> months, boolean isShortened) {
        this.today = today;
        this.days = days;
        this.months = Collections.unmodifiableList(months);
        this.isShortened = isShortened;
    }

    @NonNull
    public static InsightsTime of(@NonNull InsightsChoice choice, @NonNull LocalDate today) {
        Days days = choice.days(today);
        YearMonth last = YearMonth.from(days.until);
        YearMonth earliest = last.minusMonths(Insights.MAX_MONTHS - 1);
        boolean isShortened = YearMonth.from(days.from).isBefore(earliest);
        if (isShortened) days = new Days(earliest.atDay(1), days.until);
        List<YearMonth> months = new ArrayList<>();
        for (YearMonth m = YearMonth.from(days.from); !m.isAfter(last); m = m.plusMonths(1)) {
            months.add(m);
        }
        return new InsightsTime(today, days, months, isShortened);
    }

    /** The first day of a month that is in this time. */
    @NonNull
    public LocalDate firstDay(int month) {
        LocalDate day = months.get(month).atDay(1);
        return day.isBefore(days.from) ? days.from : day;
    }

    /** The last day of a month that is in this time. */
    @NonNull
    public LocalDate lastDay(int month) {
        LocalDate day = months.get(month).atEndOfMonth();
        return day.isAfter(days.until) ? days.until : day;
    }

    /** Whether every month is there from its first to its last day. */
    public boolean isWholeMonths() {
        return days.from.getDayOfMonth() == 1
            && days.until.equals(YearMonth.from(days.until).atEndOfMonth());
    }

    /** Whether a month is there from its first day to its last one, or to today. */
    public boolean isWhole(int month) {
        LocalDate last = months.get(month).atEndOfMonth();
        if (month == currentMonth()) last = today;
        return firstDay(month).getDayOfMonth() == 1 && !days.until.isBefore(last);
    }

    /** The index of the current month in {@link #months}, or -1. */
    public int currentMonth() {
        return months.indexOf(YearMonth.from(today));
    }

    boolean contains(@NonNull LocalDate date) {
        return !date.isBefore(days.from) && !date.isAfter(days.until);
    }

    // For the database

    /** The first moment. */
    @NonNull
    public LocalDateTime from() {
        return days.from.atStartOfDay();
    }

    /** The moment after the last one. */
    @NonNull
    public LocalDateTime before() {
        return days.until.plusDays(1).atStartOfDay();
    }

    // For opening the expenses

    /**
     * What to open for a part of this time.
     *
     * @param month index in {@link #months}, or -1 for all of them
     */
    @NonNull
    public SearchFilter during(int month, @NonNull SearchFilter filter) {
        return month < 0 ? filter.withDates(days.from, days.until)
            : filter.withDates(firstDay(month), lastDay(month));
    }

    @Override
    public boolean equals(Object o) {
        if (!(o instanceof InsightsTime)) return false;
        InsightsTime other = (InsightsTime) o;
        return today.equals(other.today) && days.equals(other.days)
            && isShortened == other.isShortened;
    }

    @Override
    public int hashCode() {
        return 31 * today.hashCode() + days.hashCode();
    }
}
