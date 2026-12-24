package androidsamples.java.ManageExpenses;

import androidx.annotation.NonNull;

import java.util.Collections;
import java.util.List;

/** What was spent in each currency, and what it was worth. Pure Java, immutable. */
final class CurrencyTotals {
    @NonNull final InsightsTime time;
    /** The code of the currency of the app. */
    @NonNull final String main;
    /** One for each currency that was used, the largest worth first. */
    @NonNull final List<CurrencySum> currencies;
    /** The share of the worth of each, in whole percent. 0 if it is not above zero. */
    @NonNull final int[] percents;
    /** The worth of all, in the currency of the app. */
    final long total;
    /** Room for the bars of all. */
    @NonNull final ChartMath.Range range;

    private CurrencyTotals(InsightsTime time, String main, List<CurrencySum> currencies) {
        this.time = time;
        this.main = main;
        this.currencies = Collections.unmodifiableList(currencies);
        long[] worth = new long[currencies.size()];
        long total = 0;
        for (int i = 0; i < worth.length; i++) {
            worth[i] = currencies.get(i).worthMinor;
            total += worth[i];
        }
        this.total = total;
        percents = ChartMath.percents(worth);
        range = ChartMath.Range.of(Collections.singleton(worth));
    }

    /** @param currencies as {@link InsightsData#currencySums} sorts them */
    @NonNull
    static CurrencyTotals of(@NonNull List<CurrencySum> currencies, @NonNull String main,
                             @NonNull InsightsTime time) {
        return new CurrencyTotals(time, main, currencies);
    }

    /** Whether there is nothing to tell apart. */
    boolean isOnlyMain() {
        return currencies.size() == 1 && currencies.get(0).currency.equals(main);
    }

    boolean hasBelowZero() {
        return range.min < 0;
    }
}
