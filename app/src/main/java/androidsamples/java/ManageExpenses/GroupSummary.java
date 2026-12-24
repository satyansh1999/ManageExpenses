package androidsamples.java.ManageExpenses;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Embedded;

/** A group with its totals. Nothing in it counts expenses that are in the trash. */
public class GroupSummary {
    @NonNull
    @Embedded
    public final ExpenseGroup group;

    @ColumnInfo(name = "total_minor")
    public final long totalMinor;

    @ColumnInfo(name = "expense_count")
    public final int expenseCount;

    /** How many expenses have no category, for "N without a category". */
    @ColumnInfo(name = "without_category")
    public final int withoutCategory;

    public GroupSummary(@NonNull ExpenseGroup group, long totalMinor, int expenseCount,
                        int withoutCategory) {
        this.group = group;
        this.totalMinor = totalMinor;
        this.expenseCount = expenseCount;
        this.withoutCategory = withoutCategory;
    }

    @Override
    public boolean equals(Object o) {
        if (!(o instanceof GroupSummary)) return false;
        GroupSummary other = (GroupSummary) o;
        return group.equals(other.group) && totalMinor == other.totalMinor
            && expenseCount == other.expenseCount && withoutCategory == other.withoutCategory;
    }

    @Override
    public int hashCode() {
        return group.hashCode();
    }
}
