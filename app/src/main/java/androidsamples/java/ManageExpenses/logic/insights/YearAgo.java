package androidsamples.java.ManageExpenses.logic.insights;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import androidsamples.java.ManageExpenses.logic.insights.InsightsChoice.Days;

/**
 * The months of the shared time beside the same months a year before. Both sides always have the
 * same days, so the current month counts only until today on both. Pure Java, in hundredths of the
 * main currency.
 */
public final class YearAgo {
    public static final int MAX_MONTHS = 12;

    /** The months to compare, oldest first. None is before the first expense or after today. */
    @NonNull public final List<YearMonth> months;
    /** Whether the shared time has more months than {@link #MAX_MONTHS}, not counting later ones. */
    public final boolean isShortened;
    /** Whether all of the shared time is after today. */
    public final boolean isInFuture;
    /** Whether the shared time has expenses, also after today. */
    public final boolean hasExpenses;
    /** Whether there are expenses from a year ago or earlier, so that some time has a comparison. */
    public final boolean hasYear;
    /** The index of the current month, or -1. */
    public final int currentMonth;
    /** What each month has cost. */
    @NonNull public final long[] own;
    /** The same a year before; 0 for a month without a comparison. */
    @NonNull public final long[] before;
    /**
     * The first month with a comparison; the ones before it have none, because the year before was
     * then before the first expense of the app. As many as there are months if none has one.
     */
    public final int firstCompared;
    /** The sums of the months with a comparison. */
    public final long ownTotal;
    public final long beforeTotal;

    /** The days that count, by month. */
    private final List<Days> mOwnDays = new ArrayList<>();
    private final List<Days> mBeforeDays = new ArrayList<>();

    private YearAgo(SpendingHistory history, InsightsTime time) {
        LocalDate today = time.today;
        isInFuture = time.days.from.isAfter(today);
        YearMonth start = history.first == null ? null : YearMonth.from(history.first);
        hasYear = start != null && !start.isAfter(YearMonth.from(today).minusYears(1));

        int end = 0; // after the last month that has begun
        while (end < time.months.size() && !time.firstDay(end).isAfter(today)) end++;
        isShortened = end > MAX_MONTHS;
        List<YearMonth> months = new ArrayList<>();
        for (int i = Math.max(0, end - MAX_MONTHS); i < end; i++) {
            YearMonth month = time.months.get(i);
            if (start == null || month.isBefore(start)) continue;
            months.add(month);
            LocalDate last = time.lastDay(i);
            Days days = new Days(time.firstDay(i), last.isAfter(today) ? today : last);
            mOwnDays.add(days);
            mBeforeDays.add(yearBefore(days));
        }
        this.months = Collections.unmodifiableList(months);
        currentMonth = months.indexOf(YearMonth.from(today));
        int compared = 0;
        while (compared < months.size() && months.get(compared).minusYears(1).isBefore(start)) {
            compared++;
        }
        firstCompared = compared;

        own = new long[months.size()];
        before = new long[months.size()];
        boolean any = false;
        for (Spending each : history.all) {
            LocalDate date = each.date.toLocalDate();
            any |= time.contains(date);
            add(own, mOwnDays, 0, date, each.mainMinor);
            add(before, mBeforeDays, firstCompared, date, each.mainMinor);
        }
        hasExpenses = any;
        long ownTotal = 0;
        long beforeTotal = 0;
        for (int i = firstCompared; i < own.length; i++) {
            ownTotal += own[i];
            beforeTotal += before[i];
        }
        this.ownTotal = ownTotal;
        this.beforeTotal = beforeTotal;
    }

    @NonNull
    public static YearAgo of(@NonNull SpendingHistory history, @NonNull InsightsTime time) {
        return new YearAgo(history, time);
    }

    /**
     * The same days a year before. The last day of a month stays the last one, so February is
     * complete on both sides if it is on one, whichever year has a day more.
     */
    @NonNull
    static Days yearBefore(@NonNull Days days) {
        YearMonth last = YearMonth.from(days.until);
        return new Days(days.from.minusYears(1), days.until.equals(last.atEndOfMonth())
            ? last.minusYears(1).atEndOfMonth() : days.until.minusYears(1));
    }

    /** @param months the days of consecutive months */
    private static void add(long[] amounts, List<Days> months, int from, LocalDate date, long amount) {
        if (months.isEmpty()) return;
        long month = ChronoUnit.MONTHS.between(
            YearMonth.from(months.get(0).from), YearMonth.from(date));
        if (month < from || month >= amounts.length) return;
        Days days = months.get((int) month);
        if (!date.isBefore(days.from) && !date.isAfter(days.until)) amounts[(int) month] += amount;
    }

    /** Whether any month has a comparison. */
    public boolean hasComparison() {
        return firstCompared < months.size();
    }

    public boolean isCompared(int month) {
        return month >= firstCompared;
    }

    /** @param month index of a month, or -1 for all that have a comparison */
    @NonNull
    public Days ownDays(int month) {
        return month < 0 ? compared(mOwnDays) : mOwnDays.get(month);
    }

    /** As {@link #ownDays}, a year before. */
    @NonNull
    public Days beforeDays(int month) {
        return month < 0 ? compared(mBeforeDays) : mBeforeDays.get(month);
    }

    private Days compared(List<Days> days) {
        return new Days(days.get(firstCompared).from, days.get(days.size() - 1).until);
    }

    /** The current month if only a part of it counts, or null. */
    @Nullable
    public Days unfinished() {
        if (currentMonth < 0) return null;
        Days days = mOwnDays.get(currentMonth);
        return days.until.equals(months.get(currentMonth).atEndOfMonth()) ? null : days;
    }
}
