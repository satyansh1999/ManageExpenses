package androidsamples.java.ManageExpenses;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The numbers behind the charts that show spending over time. Pure Java.
 *
 * <p>An expense belongs to the month and the day of its own date, whatever group it is in. Amounts
 * are in hundredths, in the currency of the app.
 */
public final class Insights {
    /** More would be too narrow to tell apart, or to touch. */
    static final int MAX_MONTHS = 36;
    /** More lines would be hard to follow. */
    static final int MAX_CATEGORIES = 5;
    /** An average of one month says nothing that the month itself does not. */
    private static final int MIN_MONTHS_FOR_AVERAGE = 2;
    /** Shades of the calendar, apart from that of a day without spending. */
    static final int LEVELS = 5;
    private static final int DAYS_OF_WEEK = 7;

    /** One value per month, in the order of {@link #months}, and what they are on average. */
    static final class MonthAmounts {
        @NonNull final long[] amounts;
        final long total;
        /**
         * Of the months that are over and entirely in the chosen time, from that of the first expense
         * of the app on. Null if there are fewer than two.
         */
        @Nullable final Long average;

        private MonthAmounts(long[] amounts, @Nullable Long average) {
            this.amounts = amounts;
            this.total = sum(amounts);
            this.average = average;
        }
    }

    /** One month as a calendar. */
    static final class CalendarMonth {
        @NonNull final YearMonth month;
        /** One per day; the first is day 1. */
        @NonNull final long[] amounts;
        /**
         * How dark each day is: 0 if not more was spent than came back, else 1 to {@link #LEVELS}.
         * By rank among the days of the month, because a single large amount such as the rent would
         * make all other days look the same.
         */
        @NonNull final int[] levels;
        final long total;
        /** The day with the largest amount, or 0 if none is above zero. */
        final int highest;
        /** Whether there is anything to see further back or ahead. */
        final boolean hasPrevious;
        final boolean hasNext;

        private CalendarMonth(YearMonth month, long[] amounts, boolean hasPrevious,
                              boolean hasNext) {
            this.month = month;
            this.amounts = amounts;
            this.levels = levels(amounts);
            this.total = sum(amounts);
            this.hasPrevious = hasPrevious;
            this.hasNext = hasNext;
            int day = 0;
            for (int i = 0; i < amounts.length; i++) {
                if (amounts[i] > (day == 0 ? 0 : amounts[day - 1])) day = i + 1;
            }
            this.highest = day;
        }
    }

    /** What is spent on an average Monday, Tuesday and so on, also counting days without spending. */
    static final class Weekdays {
        /** The days that count: not before the first expense, and not after today. */
        @NonNull final LocalDate from;
        @NonNull final LocalDate until;
        /** From Monday to Sunday. */
        @NonNull final long[] averages;
        /** Of a single day that is not on the weekend, and of one that is. */
        final long weekday;
        final long weekend;

        private Weekdays(LocalDate from, LocalDate until, long[] averages, long weekday,
                         long weekend) {
            this.from = from;
            this.until = until;
            this.averages = averages;
            this.weekday = weekday;
            this.weekend = weekend;
        }
    }

    @NonNull final InsightsChoice choice;
    @NonNull final LocalDate today;
    /** False if the app has no expenses at all. */
    final boolean hasExpenses;

    /** The months of the chosen time, oldest first. At least one. */
    @NonNull final List<YearMonth> months;
    /** Whether the chosen time has more months than fit; then these are the latest. */
    final boolean isShortened;
    private final InsightsChoice.Days mDays;
    /** Whether there are any expenses in {@link #months}. */
    final boolean hasExpensesInMonths;
    @NonNull final MonthAmounts all;
    /** How many months the averages are made of. */
    final int averagedMonths;

    /** The chosen categories, largest total first and "Not set" last. Empty if there is none. */
    @NonNull final List<Comparison.Part> categories;
    /** The sum of {@link #categories}. */
    @NonNull final MonthAmounts chosenCategories;

    /** As {@link Comparison#types}. */
    @NonNull final List<Comparison.Part> types;
    /** The share of each type in all months together; see {@link ChartMath#percents}. */
    @NonNull final int[] typePercents;

    @NonNull final CalendarMonth calendar;
    /** Null if there is less than a week to look at. */
    @Nullable final Weekdays weekdays;

    /**
     * @param calendarMonth what the calendar shows; null for the current month
     * @param weekend the days of the weekend
     */
    @NonNull
    static Insights create(@NonNull List<Spending> spending, @NonNull List<Category> categories,
                           @NonNull List<SpendType> types, @NonNull InsightsChoice choice,
                           @Nullable YearMonth calendarMonth, @NonNull Set<DayOfWeek> weekend,
                           @NonNull LocalDate today) {
        return new Insights(spending, categories, types, choice, calendarMonth, weekend, today);
    }

    private Insights(List<Spending> spending, List<Category> allCategories,
                     List<SpendType> allTypes, InsightsChoice choice,
                     @Nullable YearMonth calendarMonth, Set<DayOfWeek> weekend, LocalDate today) {
        this.choice = choice;
        this.today = today;
        hasExpenses = !spending.isEmpty();
        LocalDate first = today;
        LocalDate last = today;
        for (Spending each : spending) {
            LocalDate date = each.date.toLocalDate();
            if (date.isBefore(first)) first = date;
            if (date.isAfter(last)) last = date;
        }

        InsightsChoice.Days days = choice.days(today);
        YearMonth lastMonth = YearMonth.from(days.until);
        YearMonth earliest = lastMonth.minusMonths(MAX_MONTHS - 1);
        isShortened = YearMonth.from(days.from).isBefore(earliest);
        if (isShortened) days = new InsightsChoice.Days(earliest.atDay(1), days.until);
        mDays = days;
        List<YearMonth> shown = new ArrayList<>();
        for (YearMonth m = YearMonth.from(days.from); !m.isAfter(lastMonth); m = m.plusMonths(1)) {
            shown.add(m);
        }
        months = Collections.unmodifiableList(shown);

        long[] totals = new long[shown.size()];
        // HashMap allows the key null, which stands for "Not set".
        Map<UUID, long[]> byCategory = new HashMap<>();
        Map<UUID, long[]> byType = new HashMap<>();
        boolean any = false;
        for (Spending each : spending) {
            LocalDate date = each.date.toLocalDate();
            if (date.isBefore(days.from) || date.isAfter(days.until)) continue;
            int month = (int) ChronoUnit.MONTHS.between(shown.get(0), YearMonth.from(date));
            totals[month] += each.mainMinor;
            Comparison.add(byCategory, each.categoryId, month, each.mainMinor, totals.length);
            Comparison.add(byType, each.typeId, month, each.mainMinor, totals.length);
            any = true;
        }
        hasExpensesInMonths = any;

        boolean[] counts = new boolean[totals.length];
        int counted = 0;
        for (int i = 0; i < counts.length; i++) {
            YearMonth month = shown.get(i);
            counts[i] = month.isBefore(YearMonth.from(today))
                && !month.isBefore(YearMonth.from(first))
                && !month.atDay(1).isBefore(days.from) && !month.atEndOfMonth().isAfter(days.until);
            if (counts[i]) counted++;
        }
        averagedMonths = counted;
        all = withAverage(totals, counts);
        categories = chosen(choice.categories,
            Comparison.categoryParts(byCategory, allCategories, totals.length), allCategories,
            totals.length);
        long[] sums = new long[totals.length];
        for (Comparison.Part part : categories) {
            for (int i = 0; i < sums.length; i++) sums[i] += part.amounts[i];
        }
        chosenCategories = withAverage(sums, counts);
        types = Collections.unmodifiableList(
            Comparison.typeParts(byType, allTypes, totals.length));
        long[] typeTotals = new long[types.size()];
        for (int i = 0; i < typeTotals.length; i++) typeTotals[i] = types.get(i).total;
        typePercents = ChartMath.percents(typeTotals);

        calendar = calendar(spending,
            calendarMonth != null ? calendarMonth : YearMonth.from(today), first, last);
        weekdays = weekdays(spending, choice, weekend, first, today);
    }

    private MonthAmounts withAverage(long[] amounts, boolean[] counts) {
        long sum = 0;
        for (int i = 0; i < amounts.length; i++) if (counts[i]) sum += amounts[i];
        return new MonthAmounts(amounts,
            averagedMonths < MIN_MONTHS_FOR_AVERAGE ? null : average(sum, averagedMonths));
    }

    /**
     * @param chosen see {@link InsightsChoice#categories}
     * @param used what the months have, largest total first and "Not set" last
     */
    private static List<Comparison.Part> chosen(List<UUID> chosen, List<Comparison.Part> used,
                                                List<Category> all, int months) {
        List<Comparison.Part> parts = new ArrayList<>();
        for (Comparison.Part part : used) if (chosen.contains(part.filterId())) parts.add(part);
        // Those that exist but have nothing in these months, before "Not set".
        for (Category c : all) {
            if (!chosen.contains(c.id) || contains(parts, c.id)) continue;
            int end = !parts.isEmpty() && parts.get(parts.size() - 1).id == null
                ? parts.size() - 1 : parts.size();
            parts.add(end, new Comparison.Part(c.id, c.name, c.colour, c.icon, new long[months]));
        }
        if (chosen.contains(SearchFilter.NOT_SET) && !contains(parts, null)) {
            parts.add(new Comparison.Part(null, null, null, null, new long[months]));
        }
        if (parts.isEmpty() && !used.isEmpty()) {
            // Nothing chosen, or it was deleted. "Not set" is last although it can be the largest.
            parts.add(used.get(0));
        }
        return Collections.unmodifiableList(
            parts.size() > MAX_CATEGORIES ? parts.subList(0, MAX_CATEGORIES) : parts);
    }

    private static boolean contains(List<Comparison.Part> parts, @Nullable UUID id) {
        for (Comparison.Part part : parts) {
            if (id == null ? part.id == null : id.equals(part.id)) return true;
        }
        return false;
    }

    private static CalendarMonth calendar(List<Spending> spending, YearMonth month, LocalDate first,
                                          LocalDate last) {
        long[] amounts = new long[month.lengthOfMonth()];
        for (Spending each : spending) {
            LocalDate date = each.date.toLocalDate();
            if (YearMonth.from(date).equals(month)) {
                amounts[date.getDayOfMonth() - 1] += each.mainMinor;
            }
        }
        return new CalendarMonth(month, amounts, month.isAfter(YearMonth.from(first)),
            month.isBefore(YearMonth.from(last)));
    }

    /** The same amount always has the same level, and the largest one the highest. */
    private static int[] levels(long[] amounts) {
        int count = 0;
        for (long amount : amounts) if (amount > 0) count++;
        int[] levels = new int[amounts.length];
        for (int i = 0; i < amounts.length; i++) {
            if (amounts[i] <= 0) continue;
            int upTo = 0;
            for (long other : amounts) if (other > 0 && other <= amounts[i]) upTo++;
            levels[i] = (LEVELS * upTo + count - 1) / count; // rounded up
        }
        return levels;
    }

    @Nullable
    private static Weekdays weekdays(List<Spending> spending, InsightsChoice choice,
                                     Set<DayOfWeek> weekend, LocalDate first, LocalDate today) {
        InsightsChoice.Days days =
            InsightsChoice.daysOf(choice.weekSpan, choice.weekDates, today);
        LocalDate from = days.from.isBefore(first) ? first : days.from;
        LocalDate until = days.until.isAfter(today) ? today : days.until;
        long length = ChronoUnit.DAYS.between(from, until) + 1;
        if (spending.isEmpty() || length < DAYS_OF_WEEK) return null;

        long[] sums = new long[DAYS_OF_WEEK];
        for (Spending each : spending) {
            LocalDate date = each.date.toLocalDate();
            if (date.isBefore(from) || date.isAfter(until)
                || (choice.withoutRecurring && each.isRecurring)) continue;
            sums[date.getDayOfWeek().ordinal()] += each.mainMinor;
        }
        long[] counts = new long[DAYS_OF_WEEK];
        Arrays.fill(counts, length / DAYS_OF_WEEK);
        for (int i = 0; i < length % DAYS_OF_WEEK; i++) {
            counts[from.plusDays(i).getDayOfWeek().ordinal()]++;
        }
        long[] averages = new long[DAYS_OF_WEEK];
        long[] sum = new long[2];
        long[] count = new long[2];
        for (int i = 0; i < DAYS_OF_WEEK; i++) {
            averages[i] = average(sums[i], counts[i]);
            int part = weekend.contains(DayOfWeek.of(i + 1)) ? 1 : 0;
            sum[part] += sums[i];
            count[part] += counts[i];
        }
        return new Weekdays(from, until, averages, average(sum[0], count[0]),
            average(sum[1], count[1]));
    }

    private static long average(long sum, long count) {
        return count == 0 ? 0 : BigDecimal.valueOf(sum)
            .divide(BigDecimal.valueOf(count), 0, RoundingMode.HALF_UP).longValue();
    }

    private static long sum(long[] amounts) {
        long sum = 0;
        for (long amount : amounts) sum += amount;
        return sum;
    }

    /** The first day of a month that is in the chosen time. */
    @NonNull
    LocalDate firstDay(int month) {
        LocalDate day = months.get(month).atDay(1);
        return day.isBefore(mDays.from) ? mDays.from : day;
    }

    /** The last day of a month that is in the chosen time. */
    @NonNull
    LocalDate lastDay(int month) {
        LocalDate day = months.get(month).atEndOfMonth();
        return day.isAfter(mDays.until) ? mDays.until : day;
    }

    /** The index of the current month in {@link #months}, or -1. */
    int currentMonth() {
        return months.indexOf(YearMonth.from(today));
    }
}
