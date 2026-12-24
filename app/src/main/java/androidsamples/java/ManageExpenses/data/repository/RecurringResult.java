package androidsamples.java.ManageExpenses.data.repository;

import androidx.annotation.NonNull;

import androidsamples.java.ManageExpenses.data.model.RecurringRule;

/** What became of adding or changing a {@link RecurringRule}. */
public final class RecurringResult {
    public enum Status {
        SAVED,
        TITLE_MISSING,
        /** {@link RecurringRule#every} is not between 1 and {@link RecurringRule#MAX_EVERY}. */
        EVERY_OUT_OF_RANGE,
        /** Before {@link RecurringRule#MIN_START} or after {@link RecurringRule#MAX_START}. */
        START_OUT_OF_RANGE,
        END_BEFORE_START,
        /** The rule to change, or the group that was chosen, has been deleted. */
        GONE
    }

    @NonNull public final Status status;
    /** Expenses that were added at once, because their day has come. */
    public final int added;

    RecurringResult(@NonNull Status status, int added) {
        this.status = status;
        this.added = added;
    }

    public boolean isSaved() {
        return status == Status.SAVED;
    }
}
