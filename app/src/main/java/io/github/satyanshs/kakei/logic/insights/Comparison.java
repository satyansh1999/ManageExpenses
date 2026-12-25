package io.github.satyanshs.kakei.logic.insights;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.VisibleForTesting;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import io.github.satyanshs.kakei.data.model.Category;
import io.github.satyanshs.kakei.data.model.Expense;
import io.github.satyanshs.kakei.data.model.ExpenseGroup;
import io.github.satyanshs.kakei.data.model.SpendType;
import io.github.satyanshs.kakei.logic.search.SearchFilter;

/**
 * The numbers behind the charts that compare groups. Pure Java.
 *
 * <p>Every array has one value per group, in the order of {@link #groups}. Amounts are in
 * hundredths.
 */
public final class Comparison {
    public static final int MIN_GROUPS = 2;
    public static final int MAX_GROUPS = 12;
    private static final int DEFAULT_GROUPS = 3;

    /**
     * One category or one type, in all groups. {@link Insights} uses it for months: there it has one
     * value per month in place of one per group.
     */
    public static final class Part {
        /** Null for "Not set"; then so are the name and the colour. */
        @Nullable public final UUID id;
        @Nullable public final String name;
        /** Key for {@code CategoryLook.Colour.of}. */
        @Nullable public final String colour;
        /** Key for {@code CategoryLook.Icon.of}. Null for types. */
        @Nullable public final String icon;
        @NonNull public final long[] amounts;
        /**
         * Share of the group in whole percent. The shares of one group add up to exactly 100. Only
         * amounts above zero have a share: a bar cannot be stacked from negative pieces. A group
         * without such amounts has only zeros.
         */
        @NonNull public final int[] percents;
        /** Sum of {@link #amounts}. */
        public final long total;

        public Part(@Nullable UUID id, @Nullable String name, @Nullable String colour,
                    @Nullable String icon, @NonNull long[] amounts) {
            this.id = id;
            this.name = name;
            this.colour = colour;
            this.icon = icon;
            this.amounts = amounts;
            this.percents = new int[amounts.length];
            long sum = 0;
            for (long amount : amounts) sum += amount;
            this.total = sum;
        }

        /** What to give to {@link SearchFilter#withCategories} or {@link SearchFilter#withTypes}. */
        @NonNull
        public UUID filterId() {
            return id == null ? SearchFilter.NOT_SET : id;
        }
    }

    /** From old to new: months by month, other groups by start date or else creation date. */
    @NonNull public final List<ExpenseGroup> groups;
    @NonNull public final long[] totals;
    /** Number of expenses. */
    @NonNull public final int[] counts;
    /** Categories that any of the groups uses, largest total first and "Not set" last. */
    @NonNull public final List<Part> categories;
    /** Types that any of the groups uses, in the user's order and "Not set" last. */
    @NonNull public final List<Part> types;
    /**
     * Spent until the end of each day: one array per group, whose first value is day 1. Empty unless
     * all groups are months. This month ends today, or at its last expense if that is later, and a
     * future month at its last expense; so arrays differ in length and can be empty. The last value
     * is always the total: an expense dated before or after the month counts for its first or last
     * day. Unlike everything else, this can be about a part of the expenses only.
     */
    @NonNull public final List<long[]> cumulative;
    /** Whether there are any expenses in {@link #cumulative}. */
    public final boolean hasExpensesByDay;

    private Comparison(List<ExpenseGroup> groups, long[] totals, int[] counts, List<Part> categories,
                       List<Part> types, List<long[]> cumulative, boolean hasExpensesByDay) {
        this.groups = Collections.unmodifiableList(groups);
        this.totals = totals;
        this.counts = counts;
        this.categories = Collections.unmodifiableList(categories);
        this.types = Collections.unmodifiableList(types);
        this.cumulative = Collections.unmodifiableList(cumulative);
        this.hasExpensesByDay = hasExpensesByDay;
    }

    /** True if the view by day makes sense. */
    public boolean isAllMonths() {
        return !cumulative.isEmpty();
    }

    /** True if all groups are months, each following the one before it. */
    public boolean isMonthsInARow() {
        for (int i = 0; i < groups.size(); i++) {
            YearMonth month = groups.get(i).month;
            if (month == null) return false;
            if (i > 0 && !month.minusMonths(1).equals(groups.get(i - 1).month)) return false;
        }
        return groups.size() >= MIN_GROUPS;
    }

    /**
     * The groups to start with when the user has not chosen any: the latest 3 months, or the latest 3
     * groups if there are no months. A single month is joined by the latest other group, because one
     * group cannot be compared.
     *
     * @param groups all groups that are not in the trash
     */
    @NonNull
    public static List<UUID> defaultChoice(@NonNull Collection<ExpenseGroup> groups) {
        List<UUID> chosen = latestMonths(groups, DEFAULT_GROUPS);
        List<ExpenseGroup> others = new ArrayList<>();
        for (ExpenseGroup group : groups) if (!group.isMonth()) others.add(group);
        Collections.sort(others, OLD_TO_NEW.reversed());
        int wanted = chosen.isEmpty() ? DEFAULT_GROUPS : MIN_GROUPS;
        for (ExpenseGroup group : others) {
            if (chosen.size() < wanted) chosen.add(group.id);
        }
        return chosen;
    }

    /** @return at most that many months that have a group, latest first */
    @NonNull
    static List<UUID> latestMonths(@NonNull Collection<ExpenseGroup> groups, int count) {
        List<ExpenseGroup> months = new ArrayList<>();
        for (ExpenseGroup group : groups) if (group.isMonth()) months.add(group);
        Collections.sort(months, OLD_TO_NEW.reversed());
        List<UUID> latest = new ArrayList<>();
        for (ExpenseGroup group : months) if (latest.size() < count) latest.add(group.id);
        return latest;
    }

    private static final Comparator<ExpenseGroup> OLD_TO_NEW =
        Comparator.comparing(Comparison::startOf).thenComparing(group -> group.createdAt)
            .thenComparing(group -> group.name);

    private static LocalDateTime startOf(ExpenseGroup group) {
        if (group.month != null) return group.month.atDay(1).atStartOfDay();
        return group.startDate != null ? group.startDate.atStartOfDay() : group.createdAt;
    }

    /** With all expenses in {@link #cumulative}. */
    @VisibleForTesting
    @NonNull
    public static Comparison create(@NonNull Collection<ExpenseGroup> chosen,
                                    @NonNull List<Expense> expenses, @NonNull List<Category> categories,
                                    @NonNull List<SpendType> types, @NonNull LocalDate today) {
        return create(chosen, expenses, expenses, categories, types, today);
    }

    /**
     * @param chosen the groups to compare, in any order
     * @param expenses the expenses of these groups; those of other groups are ignored
     * @param byDay those of them that count in {@link #cumulative}
     * @param today where the line of the current month ends
     */
    @NonNull
    public static Comparison create(@NonNull Collection<ExpenseGroup> chosen,
                                    @NonNull List<Expense> expenses, @NonNull List<Expense> byDay,
                                    @NonNull List<Category> categories, @NonNull List<SpendType> types,
                                    @NonNull LocalDate today) {
        List<ExpenseGroup> groups = new ArrayList<>(chosen);
        Collections.sort(groups, OLD_TO_NEW);
        Map<UUID, Integer> indexes = new HashMap<>();
        boolean allMonths = !groups.isEmpty();
        for (int i = 0; i < groups.size(); i++) {
            indexes.put(groups.get(i).id, i);
            allMonths &= groups.get(i).isMonth();
        }

        long[] totals = new long[groups.size()];
        int[] counts = new int[groups.size()];
        // HashMap allows the key null, which stands for "Not set".
        Map<UUID, long[]> byCategory = new HashMap<>();
        Map<UUID, long[]> byType = new HashMap<>();
        for (Expense expense : expenses) {
            Integer i = indexes.get(expense.groupId);
            if (i == null) continue;
            totals[i] += expense.mainMinor;
            counts[i]++;
            add(byCategory, expense.categoryId, i, expense.mainMinor, groups.size());
            add(byType, expense.typeId, i, expense.mainMinor, groups.size());
        }

        List<List<Expense>> byGroup = new ArrayList<>();
        for (int i = 0; i < groups.size(); i++) byGroup.add(new ArrayList<>());
        boolean anyByDay = false;
        for (Expense expense : byDay) {
            Integer i = indexes.get(expense.groupId);
            if (i == null) continue;
            byGroup.get(i).add(expense);
            anyByDay = true;
        }
        List<long[]> cumulative = new ArrayList<>();
        for (int i = 0; allMonths && i < groups.size(); i++) {
            cumulative.add(cumulativeByDay(groups.get(i).month, byGroup.get(i), today));
        }
        return new Comparison(groups, totals, counts,
            categoryParts(byCategory, categories, groups.size()),
            typeParts(byType, types, groups.size()), cumulative, anyByDay);
    }

    /**
     * @param amounts by id of the category; null stands for "Not set"
     * @param count how many amounts each has
     * @return as {@link #categories}
     */
    @NonNull
    static List<Part> categoryParts(@NonNull Map<UUID, long[]> amounts,
                                    @NonNull List<Category> categories, int count) {
        Map<UUID, long[]> left = new HashMap<>(amounts);
        List<Part> parts = new ArrayList<>();
        for (Category c : categories) {
            long[] own = left.remove(c.id);
            if (own != null) parts.add(new Part(c.id, c.name, c.colour, c.icon, own));
        }
        Collections.sort(parts, (a, b) -> Long.compare(b.total, a.total)); // stable
        addNotSet(parts, left, count);
        setPercents(parts, count);
        return parts;
    }

    /** As {@link #categoryParts}, for {@link #types}. */
    @NonNull
    static List<Part> typeParts(@NonNull Map<UUID, long[]> amounts, @NonNull List<SpendType> types,
                                int count) {
        Map<UUID, long[]> left = new HashMap<>(amounts);
        List<Part> parts = new ArrayList<>();
        for (SpendType t : types) {
            long[] own = left.remove(t.id);
            if (own != null) parts.add(new Part(t.id, t.name, t.colour, null, own));
        }
        addNotSet(parts, left, count);
        setPercents(parts, count);
        return parts;
    }

    static void add(@NonNull Map<UUID, long[]> map, @Nullable UUID id, int group, long amount,
                    int groupCount) {
        long[] amounts = map.get(id);
        if (amounts == null) map.put(id, amounts = new long[groupCount]);
        amounts[group] += amount;
    }

    /** Whatever is left in the map is null, or an id deleted a moment ago. */
    private static void addNotSet(List<Part> parts, Map<UUID, long[]> left, int groupCount) {
        if (left.isEmpty()) return;
        long[] amounts = new long[groupCount];
        for (long[] each : left.values()) {
            for (int i = 0; i < groupCount; i++) amounts[i] += each[i];
        }
        parts.add(new Part(null, null, null, null, amounts));
    }

    public static void setPercents(List<Part> parts, int groupCount) {
        for (int g = 0; g < groupCount; g++) {
            long[] amounts = new long[parts.size()];
            for (int i = 0; i < amounts.length; i++) amounts[i] = parts.get(i).amounts[g];
            int[] percents = ChartMath.percents(amounts);
            for (int i = 0; i < amounts.length; i++) parts.get(i).percents[g] = percents[i];
        }
    }

    private static long[] cumulativeByDay(YearMonth month, List<Expense> expenses, LocalDate today) {
        long[] days = new long[month.lengthOfMonth()];
        int lastDay = 0;
        for (Expense expense : expenses) {
            LocalDate date = expense.date.toLocalDate();
            int day = date.isBefore(month.atDay(1)) ? 1
                : date.isAfter(month.atEndOfMonth()) ? days.length : date.getDayOfMonth();
            days[day - 1] += expense.mainMinor;
            lastDay = Math.max(lastDay, day);
        }
        YearMonth thisMonth = YearMonth.from(today);
        if (month.isBefore(thisMonth)) lastDay = days.length;
        else if (month.equals(thisMonth)) lastDay = Math.max(lastDay, today.getDayOfMonth());
        for (int i = 1; i < days.length; i++) days[i] += days[i - 1];
        return Arrays.copyOf(days, lastDay);
    }
}
