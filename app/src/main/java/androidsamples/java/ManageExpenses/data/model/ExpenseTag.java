package androidsamples.java.ManageExpenses.data.model;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;

import java.util.Objects;
import java.util.UUID;

/** Says that an expense has a tag. Goes with either of them. */
@Entity(
    tableName = "expense_tags",
    primaryKeys = {"expense_id", "tag_id"},
    foreignKeys = {
        @ForeignKey(entity = Expense.class, parentColumns = "id", childColumns = "expense_id",
            onDelete = ForeignKey.CASCADE),
        @ForeignKey(entity = Tag.class, parentColumns = "id", childColumns = "tag_id",
            onDelete = ForeignKey.CASCADE)},
    indices = @Index("tag_id"))
public class ExpenseTag {
    @NonNull
    @ColumnInfo(name = "expense_id")
    public final UUID expenseId;

    @NonNull
    @ColumnInfo(name = "tag_id")
    public final UUID tagId;

    public ExpenseTag(@NonNull UUID expenseId, @NonNull UUID tagId) {
        this.expenseId = expenseId;
        this.tagId = tagId;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof ExpenseTag && expenseId.equals(((ExpenseTag) o).expenseId)
            && tagId.equals(((ExpenseTag) o).tagId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(expenseId, tagId);
    }
}
