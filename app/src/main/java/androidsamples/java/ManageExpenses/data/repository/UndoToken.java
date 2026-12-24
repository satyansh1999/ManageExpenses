package androidsamples.java.ManageExpenses.data.repository;

import androidx.annotation.NonNull;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * Remembers exactly what one deletion moved to the trash, and which recurring expenses it paused, for
 * {@link ExpenseRepository#undo}.
 */
public final class UndoToken {
    final List<UUID> groupIds;
    final List<UUID> expenseIds;
    final List<UUID> pausedRuleIds;

    UndoToken(@NonNull Collection<UUID> groupIds, @NonNull Collection<UUID> expenseIds) {
        this(groupIds, expenseIds, Collections.emptyList());
    }

    UndoToken(@NonNull Collection<UUID> groupIds, @NonNull Collection<UUID> expenseIds,
              @NonNull Collection<UUID> pausedRuleIds) {
        this.groupIds = new ArrayList<>(groupIds);
        this.expenseIds = new ArrayList<>(expenseIds);
        this.pausedRuleIds = new ArrayList<>(pausedRuleIds);
    }

    /** Whether nothing but single expenses was moved to the trash. */
    public boolean hasOnlyExpenses() {
        return !expenseIds.isEmpty() && groupIds.isEmpty() && pausedRuleIds.isEmpty();
    }

    /** One for the expenses of both. */
    @NonNull
    public UndoToken and(@NonNull UndoToken other) {
        List<UUID> expenses = new ArrayList<>(expenseIds);
        expenses.addAll(other.expenseIds);
        return new UndoToken(Collections.emptyList(), expenses);
    }

    /** Groups moved to the trash. */
    public int groupCount() {
        return groupIds.size();
    }

    /** Expenses moved to the trash on their own; does not count those inside the groups. */
    public int expenseCount() {
        return expenseIds.size();
    }

    /** Recurring expenses that were paused; only {@link ExpenseRepository#deleteAll} does that. */
    public int pausedRuleCount() {
        return pausedRuleIds.size();
    }

    /** True if nothing was deleted or paused, for example because it was gone already. */
    public boolean isEmpty() {
        return groupIds.isEmpty() && expenseIds.isEmpty() && pausedRuleIds.isEmpty();
    }
}
