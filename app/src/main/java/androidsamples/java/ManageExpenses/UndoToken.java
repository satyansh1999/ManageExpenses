package androidsamples.java.ManageExpenses;

import androidx.annotation.NonNull;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

/** Remembers exactly what one deletion moved to the trash, for {@link ExpenseRepository#undo}. */
public final class UndoToken {
    final List<UUID> groupIds;
    final List<UUID> expenseIds;

    UndoToken(@NonNull Collection<UUID> groupIds, @NonNull Collection<UUID> expenseIds) {
        this.groupIds = new ArrayList<>(groupIds);
        this.expenseIds = new ArrayList<>(expenseIds);
    }

    /** Groups moved to the trash. */
    public int groupCount() {
        return groupIds.size();
    }

    /** Expenses moved to the trash on their own; does not count those inside the groups. */
    public int expenseCount() {
        return expenseIds.size();
    }

    /** True if nothing was deleted, for example because it was gone already. */
    public boolean isEmpty() {
        return groupIds.isEmpty() && expenseIds.isEmpty();
    }
}
