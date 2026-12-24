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
    /** In the currency of the app. */
    public final long totalMinor;
    /** How many of them were entered in another currency. */
    public final int converted;

    private SearchResult(SearchFilter filter, List<ExpenseItem> items, long totalMinor,
                         int converted) {
        this.filter = filter;
        this.items = Collections.unmodifiableList(items);
        this.totalMinor = totalMinor;
        this.converted = converted;
    }

    /** Keeps the order of the list. */
    @NonNull
    static SearchResult of(@NonNull SearchFilter filter, @NonNull List<ExpenseItem> all,
                           @NonNull String mainCurrency) {
        SearchFilter.Matcher matcher = new SearchFilter.Matcher(filter);
        List<ExpenseItem> items = new ArrayList<>();
        long total = 0;
        int converted = 0;
        for (ExpenseItem item : all) {
            if (!matcher.matches(item.expense)) continue;
            items.add(item);
            total += item.expense.mainMinor;
            if (!item.expense.currency.equals(mainCurrency)) converted++;
        }
        return new SearchResult(filter, items, total, converted);
    }
}
