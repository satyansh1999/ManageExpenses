package androidsamples.java.ManageExpenses.logic.insights;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import androidsamples.java.ManageExpenses.data.model.Category;
import androidsamples.java.ManageExpenses.logic.search.SearchFilter;

/**
 * Which categories went up or down most: the last full month against the average of the months before
 * it. The current month never counts, because half a month would make everything fall. Pure Java,
 * immutable.
 */
public final class CategoryChanges {
    static final int MAX_AVERAGED_MONTHS = 6;
    private static final int MIN_AVERAGED_MONTHS = 2;
    /** Of each direction. */
    static final int MAX_LINES = 3;

    // What is added up for each category
    private static final int BEFORE = 0;
    private static final int IN_MONTH = 1;
    private static final int COUNT_IN_MONTH = 2;

    /** A category that has changed. */
    public static final class Line {
        /** Only for its name and looks; its amounts are not those of a chart. */
        @NonNull public final Comparison.Part category;
        public final long month;
        public final long average;
        /** Whether it has expenses in the month; they can add up to zero. */
        public final boolean isInMonth;

        private Line(Comparison.Part category, int averagedMonths) {
            this.category = category;
            month = category.amounts[IN_MONTH];
            average = ChartMath.average(category.amounts[BEFORE], averagedMonths);
            isInMonth = category.amounts[COUNT_IN_MONTH] > 0;
        }

        /** Above zero if more was spent. */
        public long change() {
            return month - average;
        }

        /** The change in whole percent, or null if that would say nothing. */
        @Nullable
        public Long percent() {
            return ChartMath.change(average, month);
        }

        /** Whether nothing was spent on it before. */
        public boolean isNew() {
            return average == 0 && month > 0;
        }
    }

    /** The last full month. */
    @NonNull public final YearMonth month;
    /** The first of the months before it that count; null if there are too few for an average. */
    @Nullable public final YearMonth averagedFrom;
    /** At most {@link #MAX_LINES}, the largest rise first. */
    @NonNull public final List<Line> up;
    /** At most {@link #MAX_LINES}, the largest fall first. */
    @NonNull public final List<Line> down;

    private CategoryChanges(YearMonth month, @Nullable YearMonth averagedFrom, List<Line> up,
                            List<Line> down) {
        this.month = month;
        this.averagedFrom = averagedFrom;
        this.up = Collections.unmodifiableList(up);
        this.down = Collections.unmodifiableList(down);
    }

    @NonNull
    public static CategoryChanges of(@NonNull SpendingHistory history, @NonNull List<Category> categories,
                                     @NonNull LocalDate today) {
        YearMonth month = YearMonth.from(today).minusMonths(1);
        YearMonth from = month.minusMonths(MAX_AVERAGED_MONTHS);
        if (history.first != null && from.isBefore(YearMonth.from(history.first))) {
            from = YearMonth.from(history.first);
        }
        int averagedMonths = (int) from.until(month, ChronoUnit.MONTHS);
        if (history.first == null || averagedMonths < MIN_AVERAGED_MONTHS) {
            return new CategoryChanges(month, null, new ArrayList<>(), new ArrayList<>());
        }

        LocalDate firstDay = from.atDay(1);
        LocalDate firstOfMonth = month.atDay(1);
        LocalDate lastDay = month.atEndOfMonth();
        Map<UUID, long[]> sums = new HashMap<>(); // allows the key null, for "Not set"
        for (Spending each : history.all) {
            LocalDate date = each.date.toLocalDate();
            if (date.isBefore(firstDay) || date.isAfter(lastDay)) continue;
            boolean isInMonth = !date.isBefore(firstOfMonth);
            Comparison.add(sums, each.categoryId, isInMonth ? IN_MONTH : BEFORE, each.mainMinor, 3);
            if (isInMonth) Comparison.add(sums, each.categoryId, COUNT_IN_MONTH, 1, 3);
        }
        List<Line> up = new ArrayList<>();
        List<Line> down = new ArrayList<>();
        for (Comparison.Part category : Comparison.categoryParts(sums, categories, 3)) {
            Line line = new Line(category, averagedMonths);
            if (line.change() > 0) up.add(line);
            else if (line.change() < 0) down.add(line);
        }
        return new CategoryChanges(month, from,
            largest(up, Comparator.comparingLong(Line::change).reversed()),
            largest(down, Comparator.comparingLong(Line::change)));
    }

    /** Of equal changes, the larger amount in the month comes first, then the name. */
    private static List<Line> largest(List<Line> lines, Comparator<Line> byChange) {
        lines.sort(byChange
            .thenComparing(Comparator.comparingLong((Line line) -> line.month).reversed())
            .thenComparing(line -> line.category.name,
                Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)));
        return new ArrayList<>(lines.subList(0, Math.min(MAX_LINES, lines.size())));
    }

    public boolean isTooShort() {
        return averagedFrom == null;
    }

    /** Room for the bars of all lines, with zero at the same place in each. */
    @NonNull
    public ChartMath.Range range() {
        return new ChartMath.Range(down.isEmpty() ? 0 : down.get(0).change(),
            up.isEmpty() ? 0 : up.get(0).change());
    }

    /**
     * The expenses of a category in the month. If it has none there, those of all months that were
     * compared, so that there is always something to see.
     */
    @NonNull
    public SearchFilter expensesOf(@NonNull Line line) {
        YearMonth from = line.isInMonth || averagedFrom == null ? month : averagedFrom;
        return SearchFilter.ALL.withDates(from.atDay(1), month.atEndOfMonth())
            .withCategories(Collections.singleton(line.category.filterId()));
    }
}
