package androidsamples.java.ManageExpenses;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

import java.time.LocalDateTime;
import java.util.Objects;
import java.util.UUID;

/**
 * A named group of expenses, such as "Goa trip" or "Groceries".
 *
 * <p>Up to v4 a group was not stored on its own: it was a fake expense titled "_" with amount 0.
 * {@link LegacyMigration} turns those rows into real groups.
 */
@Entity(tableName = "expense_groups", indices = @Index(value = "name", unique = true))
public class ExpenseGroup {
    @PrimaryKey
    @NonNull
    @ColumnInfo(name = "id")
    public final UUID id;

    /** Unique, so that a group can never silently merge with another one. */
    @NonNull
    @ColumnInfo(name = "name")
    public final String name;

    /** Local time without a zone. The groups screen lists the newest group first. */
    @NonNull
    @ColumnInfo(name = "created_at")
    public final LocalDateTime createdAt;

    public ExpenseGroup(@NonNull UUID id, @NonNull String name, @NonNull LocalDateTime createdAt) {
        this.id = id;
        this.name = name;
        this.createdAt = createdAt;
    }

    @Override
    public boolean equals(Object o) {
        if (!(o instanceof ExpenseGroup)) return false;
        ExpenseGroup other = (ExpenseGroup) o;
        return id.equals(other.id) && name.equals(other.name) && createdAt.equals(other.createdAt);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, name, createdAt);
    }
}
