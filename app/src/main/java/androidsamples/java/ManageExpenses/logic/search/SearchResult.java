package androidsamples.java.ManageExpenses.logic.search;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.VisibleForTesting;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import androidsamples.java.ManageExpenses.data.model.CurrencyRate;
import androidsamples.java.ManageExpenses.data.model.ExpenseItem;
import androidsamples.java.ManageExpenses.logic.money.Rates;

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
    /** The currency of the limits of the amount, if its rate is missing and so nothing was found. */
    @Nullable public final String missingRate;

    private SearchResult(SearchFilter filter, List<ExpenseItem> items, long totalMinor,
                         int converted, @Nullable String missingRate) {
        this.filter = filter;
        this.items = Collections.unmodifiableList(items);
        this.totalMinor = totalMinor;
        this.converted = converted;
        this.missingRate = missingRate;
    }

    /** The newest of the items, without those that are dated after today. */
    @NonNull
    public List<ExpenseItem> latest(@NonNull LocalDate today, int count) {
        List<ExpenseItem> latest = new ArrayList<>();
        for (ExpenseItem item : items) {
            if (latest.size() == count) break;
            if (!item.expense.date.toLocalDate().isAfter(today)) latest.add(item);
        }
        return latest;
    }

    /** As below, today and without any rates. */
    @VisibleForTesting
    public static SearchResult of(@NonNull SearchFilter filter, @NonNull List<ExpenseItem> all,
                                  @NonNull String mainCurrency) {
        return of(filter, all, mainCurrency, new SearchFacts(LocalDate.now(), Rates.of(
            Collections.singletonList(new CurrencyRate(mainCurrency, "1", true)))));
    }

    /** Keeps the order of the list. */
    @NonNull
    public static SearchResult of(@NonNull SearchFilter filter, @NonNull List<ExpenseItem> all,
                                  @NonNull String mainCurrency, @NonNull SearchFacts facts) {
        SearchFilter.Matcher matcher = new SearchFilter.Matcher(filter, facts);
        List<ExpenseItem> items = new ArrayList<>();
        long total = 0;
        int converted = 0;
        for (ExpenseItem item : all) {
            if (!matcher.matches(item)) continue;
            items.add(item);
            total += item.expense.mainMinor;
            if (!item.expense.currency.equals(mainCurrency)) converted++;
        }
        return new SearchResult(filter, items, total, converted,
            filter.lacksRate(facts.rates) ? filter.amountCurrency() : null);
    }
}
