package androidsamples.java.ManageExpenses.logic.insights;

import androidx.annotation.NonNull;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

import androidsamples.java.ManageExpenses.data.model.ExpenseItem;

/**
 * What the expenses of one group, or of a search, were spent on. Pure Java. Shares follow the rules of {@link
 * Comparison.Part#percents}: only amounts above zero have one.
 */
public final class GroupShares {
    /** With one amount each: the largest first and "Not set" last. */
    @NonNull public final List<Comparison.Part> categories;
    /** The same for the types. */
    @NonNull public final List<Comparison.Part> types;

    private GroupShares(List<Comparison.Part> categories, List<Comparison.Part> types) {
        this.categories = Collections.unmodifiableList(categories);
        this.types = Collections.unmodifiableList(types);
    }

    @NonNull
    public static GroupShares of(@NonNull List<ExpenseItem> items) {
        return new GroupShares(
            parts(items, item -> item.categoryName == null ? null : item.expense.categoryId,
                (item, amounts) -> new Comparison.Part(item.expense.categoryId, item.categoryName,
                    item.categoryColour, item.categoryIcon, amounts)),
            parts(items, item -> item.typeName == null ? null : item.expense.typeId,
                (item, amounts) -> new Comparison.Part(item.expense.typeId, item.typeName,
                    item.typeColour, null, amounts)));
    }

    private interface PartOf {
        Comparison.Part create(ExpenseItem item, long[] amounts);
    }

    /** @param idOf null for "Not set", also if the category or type was deleted a moment ago */
    private static List<Comparison.Part> parts(List<ExpenseItem> items,
                                               Function<ExpenseItem, UUID> idOf, PartOf partOf) {
        Map<UUID, long[]> amounts = new HashMap<>();
        Map<UUID, ExpenseItem> examples = new HashMap<>();
        for (ExpenseItem item : items) {
            UUID id = idOf.apply(item);
            Comparison.add(amounts, id, 0, item.expense.mainMinor, 1);
            examples.put(id, item);
        }
        long[] notSet = amounts.remove(null);
        List<Comparison.Part> parts = new ArrayList<>();
        for (Map.Entry<UUID, long[]> each : amounts.entrySet()) {
            parts.add(partOf.create(examples.get(each.getKey()), each.getValue()));
        }
        parts.sort((a, b) -> a.total != b.total ? Long.compare(b.total, a.total)
            : String.valueOf(a.name).compareTo(String.valueOf(b.name)));
        if (notSet != null) parts.add(new Comparison.Part(null, null, null, null, notSet));
        Comparison.setPercents(parts, 1);
        return parts;
    }

    /** Whether a bar of the categories says anything: there are several, and one has a share. */
    public boolean hasSeveralCategories() {
        return categories.size() > 1 && !largest(1).isEmpty();
    }

    /** The categories with the largest shares, also "Not set", largest first. */
    @NonNull
    public List<Comparison.Part> largest(int count) {
        List<Comparison.Part> largest = new ArrayList<>();
        for (Comparison.Part part : categories) if (part.total > 0) largest.add(part);
        largest.sort((a, b) -> Long.compare(b.total, a.total)); // stable
        return largest.subList(0, Math.min(count, largest.size()));
    }
}
