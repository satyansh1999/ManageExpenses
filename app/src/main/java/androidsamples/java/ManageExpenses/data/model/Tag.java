package androidsamples.java.ManageExpenses.data.model;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

import java.util.Objects;
import java.util.UUID;

import androidsamples.java.ManageExpenses.logic.tags.TagNames;

/**
 * A word that the user puts on expenses, such as "Goa 2026". {@link ExpenseTag} says which expense has
 * which; an {@link Expense} itself knows nothing of its tags, so no copy of it can lose them.
 */
@Entity(tableName = "tags")
public class Tag {
    @PrimaryKey
    @NonNull
    @ColumnInfo(name = "id")
    public final UUID id;

    /**
     * As {@link TagNames#clean} returns it. No two tags have the same {@link TagNames#key}. The
     * database does not check that, as SQLite knows only the letters a to z.
     */
    @NonNull
    @ColumnInfo(name = "name")
    public final String name;

    public Tag(@NonNull UUID id, @NonNull String name) {
        this.id = id;
        this.name = name;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof Tag && id.equals(((Tag) o).id) && name.equals(((Tag) o).name);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, name);
    }

    @NonNull
    @Override
    public String toString() {
        return name;
    }
}
