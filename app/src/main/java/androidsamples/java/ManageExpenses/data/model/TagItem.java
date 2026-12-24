package androidsamples.java.ManageExpenses.data.model;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Embedded;

/** A tag with what the list in the settings shows of it. */
public class TagItem {
    @NonNull
    @Embedded
    public final Tag tag;

    /** Without those in the trash. */
    @ColumnInfo(name = "expense_count")
    public final int expenseCount;

    public TagItem(@NonNull Tag tag, int expenseCount) {
        this.tag = tag;
        this.expenseCount = expenseCount;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof TagItem && tag.equals(((TagItem) o).tag)
            && expenseCount == ((TagItem) o).expenseCount;
    }

    @Override
    public int hashCode() {
        return tag.hashCode();
    }
}
