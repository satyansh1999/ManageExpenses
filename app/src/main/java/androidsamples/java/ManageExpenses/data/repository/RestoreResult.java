package androidsamples.java.ManageExpenses.data.repository;

import androidx.annotation.Nullable;

import androidsamples.java.ManageExpenses.data.model.ExpenseGroup;

/** What became of restoring something from the trash. */
public final class RestoreResult {
    /** False if it was no longer in the trash. */
    public final boolean restored;
    /**
     * For an expense whose group was in the trash too: the group that came back with it, under the
     * name it has now. Else null.
     */
    @Nullable public final ExpenseGroup groupBroughtBack;
    /** The new name of the group, such as "Food (2)", if its old one was taken. Else null. */
    @Nullable public final String newGroupName;

    RestoreResult(boolean restored, @Nullable ExpenseGroup groupBroughtBack,
                  @Nullable String newGroupName) {
        this.restored = restored;
        this.groupBroughtBack = groupBroughtBack;
        this.newGroupName = newGroupName;
    }
}
