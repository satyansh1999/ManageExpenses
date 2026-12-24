package androidsamples.java.ManageExpenses.logic.insights;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import androidsamples.java.ManageExpenses.data.model.Category;
import androidsamples.java.ManageExpenses.data.model.SpendType;
import androidsamples.java.ManageExpenses.logic.search.SearchFilter;

/**
 * The numbers behind the first five sections of the tab Insights: spending by month, categories and
 * types by month, the calendar, and the days of the week. Pure Java.
 *
 * <p>An expense belongs to the month and the day of its own date, whatever group it is in. Amounts
 * are in hundredths, in the currency of the app.
 */
public final class Insights {
    /** More would be too narrow to tell apart, or to touch. */
    public static final int MAX_MONTHS = 36;
    /** More lines would be hard to follow. */
    public static final int MAX_CATEGORIES = 5;
    /** An average of one month says nothing that the month itself does not. */
    private static final int MIN_MONTHS_FOR_AVERAGE = 2;
    /** Shades of the calendar, apart from that of a day without spending. */
    public static final int LEVELS = 5;
    private static final int DAYS_OF_WEEK = 7;

    /** One value per month, in the order of {@link #months}, and what they are on average. */
    public static final class MonthAmounts {
        @NonNull public final long[] amounts;
        public final long total;
        /**
         * Of the months that are over and entirely in the chosen time, from that of the first expense
         * of the app on. Null if there are fewer than two.
         */
        @Nullable public final Long average;

        MonthAmounts(@NonNull long[] amounts, @Nullable Long average) {
            this.amounts = amounts;
            this.total = sum(amounts);
            this.average = average;
        }
    }

    /** One month as a calendar. */
    public static final class CalendarMonth {
        @NonNull public final YearMonth month;
        /** One per day; the first is day 1. */
        @NonNull public final long[] amounts;
        /**
         * How dark each day is: 0 if not more was spent than came back, else 1 to {@link #LEVELS}.
         * By rank among the days of the month, because a single large amount such as the rent would
         * make all other days look the same.
         */
        @NonNull public final int[] levels;
        public final long total;
        /** The day with the largest amount, or 0 if none is above zero. */
        public final int highest;
        /** Whether there is anything to see further back or ahead. */
        public final boolean hasPrevious;
        public final boolean hasNext;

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
    public static final class Weekdays {
        /** The days that count: not before the first expense, and not after today. */
        @NonNull public final LocalDate from;
        @NonNull public final LocalDate until;
        /** From Monday to Sunday. */
        @NonNull public final long[] averages;
        /** Of a single day that is not on the weekend, and of one that is. */
        public final long weekday;
        public final long weekend;

        private Weekdays(LocalDate from, LocalDate until, long[] averages, long weekday,
                         long weekend) {
            this.from = from;
            this.until = until;
            this.averages = averages;
            this.weekday = weekday;
            this.weekend = weekend;
        }
    }

    @NonNull public final InsightsChoice choice;
    @NonNull public final LocalDate today;
    /** False if the app has no expenses at all. */
    final boolean hasExpenses;
    /** False if the first expense is too recent for {@link #weekdays}, whatever time is chosen. */
    public final boolean hasWeek;
    /** The parts that were asked for. */
    private final Set<InsightsSection> mWanted;

    /** The time of all parts by month. */
    @NonNull public final InsightsTime time;
    /** As {@link InsightsTime#months}. */
    @NonNull protected final List<YearMonth> months;
    /** As {@link InsightsTime#isShortened}. */
    final boolean isShortened;
    /** Whether there are any expenses in {@link #months}. */
    public final boolean hasExpensesInMonths;
    /**
     * All spending. Null unless {@link InsightsSection#MONTHS} or {@link InsightsSection#TYPES} is
     * wanted.
     */
    public final MonthAmounts all;
    /** How many months the averages are made of. */
    public final int averagedMonths;

    /**
     * The chosen categories, largest total first and "Not set" last. Empty if there is none. Null
     * unless {@link InsightsSection#CATEGORIES} is wanted.
     */
    public final List<Comparison.Part> categories;
    /** The sum of {@link #categories}; null like them. */
    public final MonthAmounts chosenCategories;

    /** As {@link Comparison#types}. Null unless {@link InsightsSection#TYPES} is wanted. */
    public final List<Comparison.Part> types;
    /** The share of each type in all months together; see {@link ChartMath#percents}. */
    public final int[] typePercents;

    /** Null unless {@link InsightsSection#CALENDAR} is wanted. */
    public final CalendarMonth calendar;
    /** The months beside it, which a finger can pull in. Null if there is nothing to see there. */
    @Nullable public final CalendarMonth calendarBefore;
    @Nullable public final CalendarMonth calendarAfter;
    /**
     * Null if there is less than a week to look at, or unless {@link InsightsSection#WEEKDAYS} is
     * wanted.
     */
    @Nullable public final Weekdays weekdays;

    /**
     * @param calendarMonth what the calendar shows; null for the current month
     * @param weekend the days of the weekend
     * @param wanted the sections that are shown. What none of them needs is not worked out
     */
    @NonNull
    static Insights create(@NonNull SpendingHistory history, @NonNull List<Category> categories,
                           @NonNull List<SpendType> types, @NonNull InsightsChoice choice,
                           @Nullable YearMonth calendarMonth, @NonNull Set<DayOfWeek> weekend,
                           @NonNull LocalDate today, @NonNull Collection<InsightsSection> wanted) {
        return new Insights(history, categories, types, choice, calendarMonth, weekend, today, wanted);
    }

    private Insights(SpendingHistory history, List<Category> everyCategory,
                     List<SpendType> everyType, InsightsChoice choice,
                     @Nullable YearMonth calendarMonth, Set<DayOfWeek> weekend, LocalDate today,
                     Collection<InsightsSection> wanted) {
        this.choice = choice;
        this.today = today;
        mWanted = EnumSet.noneOf(InsightsSection.class);
        mWanted.addAll(wanted);
        hasExpenses = !history.all.isEmpty();
        hasWeek = history.hasWeekUntil(today);
        LocalDate first = history.first == null || history.first.isAfter(today)
            ? today : history.first;
        LocalDate last = history.last == null || history.last.isBefore(today)
            ? today : history.last;

        time = InsightsTime.of(choice, today);
        months = time.months;
        isShortened = time.isShortened;
        boolean wantsCategories = has(InsightsSection.CATEGORIES);
        boolean wantsTypes = has(InsightsSection.TYPES);

        long[] totals = new long[months.size()];
        // HashMap allows the key null, which stands for "Not set".
        Map<UUID, long[]> byCategory = new HashMap<>();
        Map<UUID, long[]> byType = new HashMap<>();
        boolean any = false;
        if (has(InsightsSection.MONTHS) || wantsCategories || wantsTypes) {
            for (Spending each : history.all) {
                LocalDate date = each.date.toLocalDate();
                if (!time.contains(date)) continue;
                int month = (int) ChronoUnit.MONTHS.between(months.get(0), YearMonth.from(date));
                totals[month] += each.mainMinor;
                if (wantsCategories) {
                    Comparison.add(byCategory, each.categoryId, month, each.mainMinor, totals.length);
                }
                if (wantsTypes) {
                    Comparison.add(byType, each.typeId, month, each.mainMinor, totals.length);
                }
                any = true;
            }
        }
        hasExpensesInMonths = any;

        boolean[] counts = new boolean[totals.length];
        int counted = 0;
        for (int i = 0; i < counts.length; i++) {
            YearMonth month = months.get(i);
            counts[i] = month.isBefore(YearMonth.from(today))
                && !month.isBefore(YearMonth.from(first))
                && time.contains(month.atDay(1)) && time.contains(month.atEndOfMonth());
            if (counts[i]) counted++;
        }
        averagedMonths = counted;
        all = has(InsightsSection.MONTHS) || wantsTypes ? withAverage(totals, counts) : null;

        if (wantsCategories) {
            categories = chosen(choice.categories,
                Comparison.categoryParts(byCategory, everyCategory, totals.length), everyCategory,
                totals.length);
            long[] sums = new long[totals.length];
            for (Comparison.Part part : categories) {
                for (int i = 0; i < sums.length; i++) sums[i] += part.amounts[i];
            }
            chosenCategories = withAverage(sums, counts);
        } else {
            categories = null;
            chosenCategories = null;
        }

        if (wantsTypes) {
            types = Collections.unmodifiableList(
                Comparison.typeParts(byType, everyType, totals.length));
            long[] typeTotals = new long[types.size()];
            for (int i = 0; i < typeTotals.length; i++) typeTotals[i] = types.get(i).total;
            typePercents = ChartMath.percents(typeTotals);
        } else {
            types = null;
            typePercents = null;
        }

        calendar = has(InsightsSection.CALENDAR) ? calendar(history.all,
            calendarMonth != null ? calendarMonth : YearMonth.from(today), first, last) : null;
        calendarBefore = calendar == null || !calendar.hasPrevious ? null
            : calendar(history.all, calendar.month.minusMonths(1), first, last);
        calendarAfter = calendar == null || !calendar.hasNext ? null
            : calendar(history.all, calendar.month.plusMonths(1), first, last);
        weekdays = has(InsightsSection.WEEKDAYS)
            ? weekdays(history.all, choice, weekend, first, today) : null;
    }

    /** Whether the numbers of a section were asked for. */
    boolean has(@NonNull InsightsSection section) {
        return mWanted.contains(section);
    }

    private MonthAmounts withAverage(long[] amounts, boolean[] counts) {
        long sum = 0;
        for (int i = 0; i < amounts.length; i++) if (counts[i]) sum += amounts[i];
        return new MonthAmounts(amounts,
            averagedMonths < MIN_MONTHS_FOR_AVERAGE ? null : ChartMath.average(sum, averagedMonths));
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
            if (date.getMonthValue() == month.getMonthValue() && date.getYear() == month.getYear()) {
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
            averages[i] = ChartMath.average(sums[i], counts[i]);
            int part = weekend.contains(DayOfWeek.of(i + 1)) ? 1 : 0;
            sum[part] += sums[i];
            count[part] += counts[i];
        }
        return new Weekdays(from, until, averages, ChartMath.average(sum[0], count[0]),
            ChartMath.average(sum[1], count[1]));
    }

    private static long sum(long[] amounts) {
        long sum = 0;
        for (long amount : amounts) sum += amount;
        return sum;
    }

    /** As {@link InsightsTime#firstDay}. */
    @NonNull
    LocalDate firstDay(int month) {
        return time.firstDay(month);
    }

    /** As {@link InsightsTime#lastDay}. */
    @NonNull
    LocalDate lastDay(int month) {
        return time.lastDay(month);
    }

    /** As {@link InsightsTime#currentMonth}. */
    int currentMonth() {
        return time.currentMonth();
    }
}
