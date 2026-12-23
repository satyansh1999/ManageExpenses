package androidsamples.java.ManageExpenses;

import androidx.annotation.NonNull;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** The expenses that match a {@link SearchFilter}, with their total. */
public final class SearchResult {
    /** The filter that these are the results of; the user may have changed it since. */
    @NonNull public final SearchFilter filter;
    /** Newest first. */
    @NonNull public final List<ExpenseItem> items;
    public final long totalMinor;

    private SearchResult(SearchFilter filter, List<ExpenseItem> items, long totalMinor) {
        this.filter = filter;
        this.items = Collections.unmodifiableList(items);
        this.totalMinor = totalMinor;
    }

    /** Keeps the order of the list. */
    @NonNull
    static SearchResult of(@NonNull SearchFilter filter, @NonNull List<ExpenseItem> all) {
        SearchFilter.Matcher matcher = new SearchFilter.Matcher(filter);
        List<ExpenseItem> items = new ArrayList<>();
        long total = 0;
        for (ExpenseItem item : all) {
            if (!matcher.matches(item.expense)) continue;
            items.add(item);
            total += item.expense.amountMinor;
        }
        return new SearchResult(filter, items, total);
    }
}
