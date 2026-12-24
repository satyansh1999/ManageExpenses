package androidsamples.java.ManageExpenses.data.repository;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import androidsamples.java.ManageExpenses.data.model.StoredExpense;

/** What {@link ExpenseRepository#undoRows} needs to take back {@link ExpenseRepository#saveRows}. */
public final class RowsUndo {
    /** The expenses that were added. Without the one that was split. */
    @NonNull public final List<UUID> addedIds;
    /** The expense that was split, as it was before; null if there was none. */
    @Nullable public final StoredExpense before;
    /** The same one as the split has left it; null if there was none. */
    @Nullable public final StoredExpense after;
    /** The currency of the app, in which {@link #before} has its worth. */
    @NonNull final String mainCurrency;

    /** @param after null exactly if {@code before} is */
    RowsUndo(@NonNull List<UUID> addedIds, @Nullable StoredExpense before,
             @Nullable StoredExpense after, @NonNull String mainCurrency) {
        if ((before == null) != (after == null)) {
            throw new IllegalArgumentException("Both or none");
        }
        this.addedIds = Collections.unmodifiableList(new ArrayList<>(addedIds));
        this.before = before;
        this.after = after;
        this.mainCurrency = mainCurrency;
    }
}
