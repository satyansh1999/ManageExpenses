package androidsamples.java.ManageExpenses.data.repository;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/** What {@link ExpenseRepository#saveRows} did. If it did not save, it has changed nothing. */
public final class RowsResult {
    public enum Status {
        SAVED,
        /** The group has been deleted. */
        GROUP_GONE,
        /** The expense to split is not as it was when the split began, or it is gone. */
        ORIGINAL_CHANGED
    }

    @NonNull public final Status status;
    /** For {@link ExpenseRepository#undoRows}; null if nothing was saved. */
    @Nullable public final RowsUndo undo;

    private RowsResult(Status status, @Nullable RowsUndo undo) {
        this.status = status;
        this.undo = undo;
    }

    @NonNull
    static RowsResult saved(@NonNull RowsUndo undo) {
        return new RowsResult(Status.SAVED, undo);
    }

    /** @param status not {@link Status#SAVED} */
    @NonNull
    static RowsResult refused(@NonNull Status status) {
        if (status == Status.SAVED) throw new IllegalArgumentException("Saved, so it needs an undo");
        return new RowsResult(status, null);
    }

    public boolean isSaved() {
        return status == Status.SAVED;
    }
}
