package androidsamples.java.ManageExpenses;

import androidx.annotation.NonNull;

import java.time.LocalDate;

/**
 * What a {@link SearchFilter} has to know from outside to find something: the filter says "this
 * month", and this says which month that is. Immutable, and pure Java.
 */
final class SearchFacts {
    @NonNull final LocalDate today;
    /** The currency of the app, and what an amount in another one is worth in it. */
    @NonNull final Rates rates;
    /** All tags of the app, for their names and to know which have been deleted. */
    @NonNull final Tags tags;

    SearchFacts(@NonNull LocalDate today, @NonNull Rates rates, @NonNull Tags tags) {
        this.today = today;
        this.rates = rates;
        this.tags = tags;
    }

    /** In an app without tags. */
    SearchFacts(@NonNull LocalDate today, @NonNull Rates rates) {
        this(today, rates, Tags.NONE);
    }
}
