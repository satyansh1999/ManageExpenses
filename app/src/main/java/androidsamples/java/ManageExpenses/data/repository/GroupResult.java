package androidsamples.java.ManageExpenses.data.repository;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import androidsamples.java.ManageExpenses.data.model.ExpenseGroup;

/** What became of adding or changing a group. */
public final class GroupResult {
    public enum Status {
        SAVED,
        /** The name is blank. */
        NAME_MISSING,
        /** Another group has this name. */
        NAME_TAKEN,
        /** Another group stands for this month. */
        MONTH_TAKEN,
        END_BEFORE_START,
        /** The group to change has been deleted. */
        GONE
    }

    @NonNull public final Status status;
    /** The group as saved, or for NAME_TAKEN and MONTH_TAKEN the group that is in the way. */
    @Nullable public final ExpenseGroup group;

    GroupResult(@NonNull Status status, @Nullable ExpenseGroup group) {
        this.status = status;
        this.group = group;
    }

    public boolean isSaved() {
        return status == Status.SAVED;
    }
}
