package androidsamples.java.ManageExpenses.data.model;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

import java.util.Objects;
import java.util.UUID;

import androidsamples.java.ManageExpenses.data.repository.PhotoStore;

/** A photo of an expense, such as its receipt. The picture is a file; see {@link PhotoStore}. */
@Entity(
    tableName = "expense_photos",
    foreignKeys = @ForeignKey(entity = Expense.class, parentColumns = "id",
        childColumns = "expense_id", onDelete = ForeignKey.CASCADE),
    indices = @Index("expense_id"))
public class ExpensePhoto {
    /** Also the name of the file. */
    @PrimaryKey
    @NonNull
    @ColumnInfo(name = "id")
    public final UUID id;

    @NonNull
    @ColumnInfo(name = "expense_id")
    public final UUID expenseId;

    /** Order within the expense. */
    @ColumnInfo(name = "position")
    public final int position;

    public ExpensePhoto(@NonNull UUID id, @NonNull UUID expenseId, int position) {
        this.id = id;
        this.expenseId = expenseId;
        this.position = position;
    }

    @Override
    public boolean equals(Object o) {
        if (!(o instanceof ExpensePhoto)) return false;
        ExpensePhoto other = (ExpensePhoto) o;
        return id.equals(other.id) && expenseId.equals(other.expenseId)
            && position == other.position;
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, expenseId, position);
    }
}
