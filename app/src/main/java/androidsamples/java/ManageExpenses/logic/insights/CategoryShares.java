package androidsamples.java.ManageExpenses.logic.insights;

import androidx.annotation.NonNull;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import androidsamples.java.ManageExpenses.data.model.Category;

/** How the money of a time is divided among the categories. Pure Java, immutable. */
public final class CategoryShares {
    @NonNull public final InsightsTime time;
    /**
     * The categories that have an expense, largest first and "Not set" last. Each has one amount, and
     * one share in {@link Comparison.Part#percents}.
     */
    @NonNull public final List<Comparison.Part> categories;
    /** What was spent, less what came back. */
    public final long total;
    /** The largest amount, or 0 if none is above zero; then there is nothing to divide. */
    public final long largest;
    public final boolean hasBelowZero;

    private CategoryShares(InsightsTime time, List<Comparison.Part> categories) {
        this.time = time;
        this.categories = Collections.unmodifiableList(categories);
        long total = 0;
        long largest = 0;
        boolean hasBelowZero = false;
        for (Comparison.Part category : categories) {
            total += category.total;
            largest = Math.max(largest, category.total);
            hasBelowZero |= category.total < 0;
        }
        this.total = total;
        this.largest = largest;
        this.hasBelowZero = hasBelowZero;
    }

    @NonNull
    public static CategoryShares of(@NonNull SpendingHistory history, @NonNull List<Category> categories,
                                    @NonNull InsightsTime time) {
        Map<UUID, long[]> sums = new HashMap<>(); // allows the key null, for "Not set"
        for (Spending each : history.all) {
            if (!time.contains(each.date.toLocalDate())) continue;
            Comparison.add(sums, each.categoryId, 0, each.mainMinor, 1);
        }
        return new CategoryShares(time, Comparison.categoryParts(sums, categories, 1));
    }
}
