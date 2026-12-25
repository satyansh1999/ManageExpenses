package io.github.satyanshs.kakei.logic.insights;

import androidx.annotation.NonNull;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import io.github.satyanshs.kakei.data.model.Category;
import io.github.satyanshs.kakei.data.model.SpendType;

/**
 * How much of each month was flexible; everything else is fixed. The {@link FlexibleRule} decides which
 * is which. Pure Java, in hundredths of the main currency.
 */
public final class FixedSpending {
    @NonNull public final InsightsTime time;
    /** Whether the time has any expenses. */
    public final boolean hasExpenses;
    /** Whether any of them is fixed. */
    public final boolean hasFixed;
    /** One value for each month of {@link #time}. */
    @NonNull public final long[] fixed;
    @NonNull public final long[] flexible;
    /** Both together. */
    @NonNull public final Insights.MonthAmounts all;

    private FixedSpending(SpendingHistory history, InsightsTime time, List<Category> categories,
                          List<SpendType> types) {
        Map<UUID, Category> categoriesById = new HashMap<>();
        for (Category category : categories) categoriesById.put(category.id, category);
        Map<UUID, SpendType> typesById = new HashMap<>();
        for (SpendType type : types) typesById.put(type.id, type);
        this.time = time;
        int count = time.months.size();
        fixed = new long[count];
        flexible = new long[count];
        long[] sums = new long[count];
        boolean any = false;
        boolean anyFixed = false;
        for (Spending each : history.all) {
            LocalDate date = each.date.toLocalDate();
            if (!time.contains(date)) continue;
            int month = (int) ChronoUnit.MONTHS.between(time.months.get(0), YearMonth.from(date));
            boolean isFlexible = FlexibleRule.of(each.flexible, each.isRecurring,
                typesById.get(each.typeId), categoriesById.get(each.categoryId)).isFlexible;
            (isFlexible ? flexible : fixed)[month] += each.mainMinor;
            sums[month] += each.mainMinor;
            any = true;
            anyFixed |= !isFlexible;
        }
        hasExpenses = any;
        hasFixed = anyFixed;
        all = new Insights.MonthAmounts(sums, null);
    }

    @NonNull
    public static FixedSpending of(@NonNull SpendingHistory history, @NonNull InsightsTime time,
                                   @NonNull List<Category> categories, @NonNull List<SpendType> types) {
        return new FixedSpending(history, time, categories, types);
    }
}
