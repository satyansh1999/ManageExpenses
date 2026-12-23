package androidsamples.java.ManageExpenses;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

import java.time.LocalDateTime;
import java.util.Objects;
import java.util.UUID;

/** One expense. Immutable: to change an expense, build a new one with the same {@link #id}. */
@Entity(
    tableName = "expenses",
    foreignKeys = @ForeignKey(
        entity = ExpenseGroup.class,
        parentColumns = "id",
        childColumns = "group_id",
        onDelete = ForeignKey.CASCADE),
    indices = {@Index("group_id"), @Index("date")})
public class Expense {
    @PrimaryKey
    @NonNull
    @ColumnInfo(name = "id")
    public final UUID id;

    @NonNull
    @ColumnInfo(name = "group_id")
    public final UUID groupId;

    /** May be empty: v1 to v3 allowed expenses without a title. */
    @NonNull
    @ColumnInfo(name = "title")
    public final String title;

    /** Local time without a zone, so that travelling does not move an expense to another day. */
    @NonNull
    @ColumnInfo(name = "date")
    public final LocalDateTime date;

    /** Amount in hundredths (12.50 is 1250), so that totals are exact. See {@link Money}. */
    @ColumnInfo(name = "amount_minor")
    public final long amountMinor;

    public Expense(@NonNull UUID id, @NonNull UUID groupId, @NonNull String title,
                   @NonNull LocalDateTime date, long amountMinor) {
        this.id = id;
        this.groupId = groupId;
        this.title = title;
        this.date = date;
        this.amountMinor = amountMinor;
    }

    @Override
    public boolean equals(Object o) {
        if (!(o instanceof Expense)) return false;
        Expense other = (Expense) o;
        return amountMinor == other.amountMinor && id.equals(other.id)
            && groupId.equals(other.groupId) && title.equals(other.title) && date.equals(other.date);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, groupId, title, date, amountMinor);
    }
}
