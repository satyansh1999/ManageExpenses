package androidsamples.java.ManageExpenses.data.model;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.ColumnInfo;

import java.time.LocalDateTime;
import java.util.Objects;
import java.util.UUID;

import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;

/**
 * One line of the trash: a group with all it had when it was deleted, or an expense that was deleted
 * on its own.
 */
public class TrashItem {
    /** After this many days an item is deleted for good. */
    public static final int DAYS_KEPT = 30;

    @NonNull
    @ColumnInfo(name = "id")
    public final UUID id;

    @ColumnInfo(name = "is_group")
    public final boolean isGroup;

    /** Name of the group or title of the expense; a title may be empty. */
    @NonNull
    @ColumnInfo(name = "name")
    public final String name;

    /** For an expense: the group it was in. */
    @Nullable
    @ColumnInfo(name = "group_name")
    public final String groupName;

    /** For an expense: its group is in the trash as well, and restoring it brings that back too. */
    @ColumnInfo(name = "group_in_trash")
    public final boolean groupInTrash;

    @NonNull
    @ColumnInfo(name = "trashed_at")
    public final LocalDateTime trashedAt;

    /** Amount of the expense, or total of the expenses that come back with the group. */
    @ColumnInfo(name = "amount_minor")
    public final long amountMinor;

    /** For a group: how many expenses come back with it. */
    @ColumnInfo(name = "expense_count")
    public final int expenseCount;

    /**
     * For a group: how many expenses are lost when it is deleted for good. Includes those that were
     * deleted from it earlier and have their own line in the trash, as they need their group.
     */
    @ColumnInfo(name = "all_expense_count")
    public final int allExpenseCount;

    /** Of the amount of an expense. Null for a group, whose total is in the currency of the app. */
    @Nullable
    @ColumnInfo(name = "currency")
    public final String currency;

    public TrashItem(@NonNull UUID id, boolean isGroup, @NonNull String name,
                     @Nullable String groupName, boolean groupInTrash,
                     @NonNull LocalDateTime trashedAt, long amountMinor, int expenseCount,
                     int allExpenseCount, @Nullable String currency) {
        this.id = id;
        this.isGroup = isGroup;
        this.name = name;
        this.groupName = groupName;
        this.groupInTrash = groupInTrash;
        this.trashedAt = trashedAt;
        this.amountMinor = amountMinor;
        this.expenseCount = expenseCount;
        this.allExpenseCount = allExpenseCount;
        this.currency = currency;
    }

    /**
     * Until this moment the item is certainly kept. After it, the app deletes the item for good at
     * one of its next starts; see {@link ExpenseRepository#purgeTrash}.
     */
    @NonNull
    public LocalDateTime removalDate() {
        return trashedAt.plusDays(DAYS_KEPT);
    }

    @Override
    public boolean equals(Object o) {
        if (!(o instanceof TrashItem)) return false;
        TrashItem other = (TrashItem) o;
        return id.equals(other.id) && isGroup == other.isGroup && name.equals(other.name)
            && Objects.equals(groupName, other.groupName) && groupInTrash == other.groupInTrash
            && trashedAt.equals(other.trashedAt) && amountMinor == other.amountMinor
            && expenseCount == other.expenseCount && allExpenseCount == other.allExpenseCount
            && Objects.equals(currency, other.currency);
    }

    @Override
    public int hashCode() {
        return id.hashCode();
    }
}
