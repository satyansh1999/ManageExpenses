package androidsamples.java.ManageExpenses;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.math.BigInteger;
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

    /** One category or one type, in all groups. */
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

        private Part(@Nullable UUID id, @Nullable String name, @Nullable String colour,
                     @Nullable String icon, long[] amounts) {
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
     * day.
     */
    @NonNull public final List<long[]> cumulative;

    private Comparison(List<ExpenseGroup> groups, long[] totals, int[] counts, List<Part> categories,
                       List<Part> types, List<long[]> cumulative) {
        this.groups = Collections.unmodifiableList(groups);
        this.totals = totals;
        this.counts = counts;
        this.categories = Collections.unmodifiableList(categories);
        this.types = Collections.unmodifiableList(types);
        this.cumulative = Collections.unmodifiableList(cumulative);
    }

    /** True if the view by day makes sense. */
    public boolean isAllMonths() {
        return !cumulative.isEmpty();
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
        List<ExpenseGroup> months = new ArrayList<>();
        List<ExpenseGroup> others = new ArrayList<>();
        for (ExpenseGroup group : groups) (group.isMonth() ? months : others).add(group);
        Comparator<ExpenseGroup> latestFirst = OLD_TO_NEW.reversed();
        Collections.sort(months, latestFirst);
        Collections.sort(others, latestFirst);
        List<UUID> chosen = new ArrayList<>();
        for (ExpenseGroup group : months) {
            if (chosen.size() < DEFAULT_GROUPS) chosen.add(group.id);
        }
        int wanted = months.isEmpty() ? DEFAULT_GROUPS : MIN_GROUPS;
        for (ExpenseGroup group : others) {
            if (chosen.size() < wanted) chosen.add(group.id);
        }
        return chosen;
    }

    private static final Comparator<ExpenseGroup> OLD_TO_NEW =
        Comparator.comparing(Comparison::startOf).thenComparing(group -> group.createdAt)
            .thenComparing(group -> group.name);

    private static LocalDateTime startOf(ExpenseGroup group) {
        if (group.month != null) return group.month.atDay(1).atStartOfDay();
        return group.startDate != null ? group.startDate.atStartOfDay() : group.createdAt;
    }

    /**
     * @param chosen the groups to compare, in any order
     * @param expenses the expenses of these groups; those of other groups are ignored
     * @param today where the line of the current month ends
     */
    @NonNull
    static Comparison create(@NonNull Collection<ExpenseGroup> chosen,
                             @NonNull List<Expense> expenses, @NonNull List<Category> categories,
                             @NonNull List<SpendType> types, @NonNull LocalDate today) {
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
        List<List<Expense>> byGroup = new ArrayList<>();
        for (int i = 0; i < groups.size(); i++) byGroup.add(new ArrayList<>());
        for (Expense expense : expenses) {
            Integer i = indexes.get(expense.groupId);
            if (i == null) continue;
            totals[i] += expense.amountMinor;
            counts[i]++;
            byGroup.get(i).add(expense);
            add(byCategory, expense.categoryId, i, expense.amountMinor, groups.size());
            add(byType, expense.typeId, i, expense.amountMinor, groups.size());
        }

        List<Part> categoryParts = new ArrayList<>();
        for (Category c : categories) {
            long[] amounts = byCategory.remove(c.id);
            if (amounts != null) categoryParts.add(new Part(c.id, c.name, c.colour, c.icon, amounts));
        }
        Collections.sort(categoryParts, (a, b) -> Long.compare(b.total, a.total)); // stable
        List<Part> typeParts = new ArrayList<>();
        for (SpendType t : types) {
            long[] amounts = byType.remove(t.id);
            if (amounts != null) typeParts.add(new Part(t.id, t.name, t.colour, null, amounts));
        }
        addNotSet(categoryParts, byCategory, groups.size());
        addNotSet(typeParts, byType, groups.size());
        setPercents(categoryParts, groups.size());
        setPercents(typeParts, groups.size());

        List<long[]> cumulative = new ArrayList<>();
        for (int i = 0; allMonths && i < groups.size(); i++) {
            cumulative.add(cumulativeByDay(groups.get(i).month, byGroup.get(i), today));
        }
        return new Comparison(groups, totals, counts, categoryParts, typeParts, cumulative);
    }

    private static void add(Map<UUID, long[]> map, @Nullable UUID id, int group, long amount,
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

    /** Rounds down, then gives the missing percents to the parts that lost most by the rounding. */
    private static void setPercents(List<Part> parts, int groupCount) {
        for (int g = 0; g < groupCount; g++) {
            int group = g;
            // BigInteger, because a hundred times a very large amount does not fit in a long.
            BigInteger sum = BigInteger.ZERO;
            for (Part part : parts) sum = sum.add(positive(part, group));
            if (sum.signum() == 0) continue;
            int left = 100;
            Map<Part, BigInteger> remainders = new HashMap<>();
            for (Part part : parts) {
                BigInteger[] share =
                    positive(part, group).multiply(BigInteger.valueOf(100)).divideAndRemainder(sum);
                part.percents[group] = share[0].intValue();
                left -= part.percents[group];
                remainders.put(part, share[1]);
            }
            List<Part> byRemainder = new ArrayList<>(parts);
            Collections.sort(byRemainder,
                (a, b) -> remainders.get(b).compareTo(remainders.get(a)));
            for (int i = 0; i < left; i++) byRemainder.get(i).percents[group]++;
        }
    }

    private static BigInteger positive(Part part, int group) {
        return BigInteger.valueOf(Math.max(0, part.amounts[group]));
    }

    private static long[] cumulativeByDay(YearMonth month, List<Expense> expenses, LocalDate today) {
        long[] days = new long[month.lengthOfMonth()];
        int lastDay = 0;
        for (Expense expense : expenses) {
            LocalDate date = expense.date.toLocalDate();
            int day = date.isBefore(month.atDay(1)) ? 1
                : date.isAfter(month.atEndOfMonth()) ? days.length : date.getDayOfMonth();
            days[day - 1] += expense.amountMinor;
            lastDay = Math.max(lastDay, day);
        }
        YearMonth thisMonth = YearMonth.from(today);
        if (month.isBefore(thisMonth)) lastDay = days.length;
        else if (month.equals(thisMonth)) lastDay = Math.max(lastDay, today.getDayOfMonth());
        for (int i = 1; i < days.length; i++) days[i] += days[i - 1];
        return Arrays.copyOf(days, lastDay);
    }
}
