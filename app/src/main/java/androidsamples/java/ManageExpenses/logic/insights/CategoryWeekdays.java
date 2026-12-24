package androidsamples.java.ManageExpenses.logic.insights;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import androidsamples.java.ManageExpenses.data.model.Category;
import androidsamples.java.ManageExpenses.logic.insights.InsightsChoice.Days;
import androidsamples.java.ManageExpenses.logic.search.SearchFilter;

/**
 * What is spent on average in each category on an average Monday, Tuesday and so on. The averages are
 * those of {@link Insights.Weekdays}, divided into categories. Pure Java, immutable.
 */
public final class CategoryWeekdays {
    /** With more, the smallest share the last row. */
    static final int MAX_ROWS = 8;
    private static final int DAYS_OF_WEEK = 7;

    /** Why there are rows, or none. */
    public enum State {
        ROWS,
        /** The first expense is too recent for a whole week. */
        HISTORY_TOO_SHORT,
        /** The chosen time has expenses, but less than a week that counts. */
        TIME_TOO_SHORT,
        NO_EXPENSES,
        /** There would be some if recurring expenses were not left out. */
        ONLY_RECURRING,
        NO_EXPENSE_ABOVE_ZERO,
        /** In every category at least as much came back as was spent. */
        NO_CATEGORY_ABOVE_ZERO
    }

    /** A category, or the last row with all that have none of their own. */
    public static final class Row {
        /** Null for "Not set" and for several categories. */
        @Nullable public final String name;
        /** For {@link SearchFilter#withCategories}. More than one in the row for all others. */
        @NonNull public final List<UUID> categories;
        /** From Monday to Sunday. */
        @NonNull final long[] averages;
        /**
         * How dark each day is, from Monday to Sunday: 0 for zero or less, else 1 to {@link
         * Insights#LEVELS}, in proportion to the largest of this row. Compared with other rows, all
         * but the rent would look empty.
         */
        @NonNull final int[] levels;

        private Row(@Nullable String name, List<UUID> categories, long[] sums, long[] counts) {
            this.name = name;
            this.categories = Collections.unmodifiableList(categories);
            averages = new long[DAYS_OF_WEEK];
            long largest = 0;
            for (int i = 0; i < DAYS_OF_WEEK; i++) {
                averages[i] = ChartMath.average(sums[i], counts[i]);
                largest = Math.max(largest, averages[i]);
            }
            levels = new int[DAYS_OF_WEEK];
            for (int i = 0; i < DAYS_OF_WEEK; i++) {
                if (averages[i] <= 0) continue;
                levels[i] = (int) Math.ceil((double) Insights.LEVELS * averages[i] / largest);
            }
        }

        public boolean isAllOthers() {
            return categories.size() > 1;
        }

        public long average(@NonNull DayOfWeek day) {
            return averages[day.ordinal()];
        }

        public int level(@NonNull DayOfWeek day) {
            return levels[day.ordinal()];
        }

        @Override
        public boolean equals(Object o) {
            if (!(o instanceof Row)) return false;
            Row other = (Row) o;
            return categories.equals(other.categories) && String.valueOf(name).equals(
                String.valueOf(other.name)) && Arrays.equals(averages, other.averages);
        }

        @Override
        public int hashCode() {
            return 31 * categories.hashCode() + Arrays.hashCode(averages);
        }
    }

    @NonNull public final InsightsChoice choice;
    @NonNull public final State state;
    /**
     * The days that count: not before the first expense, and not after today. The chosen ones if that
     * leaves less than a week.
     */
    @NonNull public final Days days;
    /** Whether recurring expenses of these days are left out. */
    public final boolean leavesOutRecurring;
    /** Largest total first and "Not set" after them, then all others. Empty without {@link State#ROWS}. */
    @NonNull public final List<Row> rows;

    private CategoryWeekdays(InsightsChoice choice, State state, Days days, boolean leavesOutRecurring,
                             List<Row> rows) {
        this.choice = choice;
        this.state = state;
        this.days = days;
        this.leavesOutRecurring = leavesOutRecurring;
        this.rows = Collections.unmodifiableList(rows);
    }

    @NonNull
    public static CategoryWeekdays of(@NonNull SpendingHistory history, @NonNull List<Category> categories,
                                      @NonNull InsightsChoice choice, @NonNull LocalDate today) {
        Days chosen = InsightsChoice.daysOf(choice.gridSpan, choice.gridDates, today);
        LocalDate first = history.first == null || history.first.isAfter(today)
            ? today : history.first;
        Days days = new Days(chosen.from.isBefore(first) ? first : chosen.from,
            chosen.until.isAfter(today) ? today : chosen.until);
        long length = ChronoUnit.DAYS.between(days.from, days.until) + 1;
        if (length < DAYS_OF_WEEK) {
            State why = !history.hasWeekUntil(today) ? State.HISTORY_TOO_SHORT : State.NO_EXPENSES;
            for (Spending each : history.all) {
                LocalDate date = each.date.toLocalDate();
                if (why == State.NO_EXPENSES && !date.isBefore(chosen.from)
                    && !date.isAfter(chosen.until)) why = State.TIME_TOO_SHORT;
            }
            return new CategoryWeekdays(choice, why, chosen, false, Collections.emptyList());
        }

        // HashMap allows the key null, which stands for "Not set".
        Map<UUID, long[]> sums = new HashMap<>();
        boolean any = false;
        boolean anyAboveZero = false;
        boolean anyLeftOut = false;
        boolean anyLeftOutAboveZero = false;
        for (Spending each : history.all) {
            LocalDate date = each.date.toLocalDate();
            if (date.isBefore(days.from) || date.isAfter(days.until)) continue;
            any = true;
            if (choice.gridWithoutRecurring && each.isRecurring) {
                anyLeftOut = true;
                anyLeftOutAboveZero |= each.mainMinor > 0;
                continue;
            }
            anyAboveZero |= each.mainMinor > 0;
            Comparison.add(sums, each.categoryId, date.getDayOfWeek().ordinal(), each.mainMinor,
                DAYS_OF_WEEK);
        }
        List<Comparison.Part> parts = Comparison.categoryParts(sums, categories, DAYS_OF_WEEK);
        parts.removeIf(part -> part.total <= 0);
        State state = !parts.isEmpty() ? State.ROWS : !any ? State.NO_EXPENSES
            : anyAboveZero ? State.NO_CATEGORY_ABOVE_ZERO
            : anyLeftOutAboveZero ? State.ONLY_RECURRING : State.NO_EXPENSE_ABOVE_ZERO;
        return new CategoryWeekdays(
            choice, state, days, anyLeftOut, rows(parts, counts(days.from, length)));
    }

    /** How many Mondays, Tuesdays and so on there are. */
    private static long[] counts(LocalDate from, long length) {
        long[] counts = new long[DAYS_OF_WEEK];
        Arrays.fill(counts, length / DAYS_OF_WEEK);
        for (int i = 0; i < length % DAYS_OF_WEEK; i++) {
            counts[from.plusDays(i).getDayOfWeek().ordinal()]++;
        }
        return counts;
    }

    private static List<Row> rows(List<Comparison.Part> parts, long[] counts) {
        int own = parts.size() > MAX_ROWS ? MAX_ROWS - 1 : parts.size();
        List<Row> rows = new ArrayList<>();
        for (Comparison.Part part : parts.subList(0, own)) {
            rows.add(new Row(part.name, Collections.singletonList(part.filterId()), part.amounts,
                counts));
        }
        if (own == parts.size()) return rows;
        List<UUID> others = new ArrayList<>();
        long[] sums = new long[DAYS_OF_WEEK];
        for (Comparison.Part part : parts.subList(own, parts.size())) {
            others.add(part.filterId());
            for (int i = 0; i < DAYS_OF_WEEK; i++) sums[i] += part.amounts[i];
        }
        rows.add(new Row(null, others, sums, counts));
        return rows;
    }
}
