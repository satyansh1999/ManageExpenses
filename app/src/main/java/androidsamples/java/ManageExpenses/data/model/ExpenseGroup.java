package androidsamples.java.ManageExpenses.data.model;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.Ignore;
import androidx.room.PrimaryKey;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.Objects;
import java.util.UUID;

import androidsamples.java.ManageExpenses.data.database.LegacyMigration;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;

/**
 * A named group of expenses: a month, such as "Mar 2026", or anything else, such as "Goa trip".
 * Immutable: to change a group, build a new one with the same {@link #id}.
 *
 * <p>Up to v4 a group was not stored on its own: it was a fake expense titled "_" with amount 0.
 * {@link LegacyMigration} turns those rows into real groups.
 */
@Entity(tableName = "expense_groups")
public class ExpenseGroup {
    /** The database and CSV files contain these names: never change them. */
    public enum Kind { MONTH, CUSTOM }

    @PrimaryKey
    @NonNull
    @ColumnInfo(name = "id")
    public final UUID id;

    /**
     * Unique among the groups that are not in the trash, so that a group can never silently merge
     * with another one. {@link ExpenseRepository} checks this; an index cannot, because of the trash.
     */
    @NonNull
    @ColumnInfo(name = "name")
    public final String name;

    /** Local time without a zone. */
    @NonNull
    @ColumnInfo(name = "created_at")
    public final LocalDateTime createdAt;

    @NonNull
    @ColumnInfo(name = "kind", defaultValue = "CUSTOM")
    public final Kind kind;

    /** Set exactly if {@link #kind} is MONTH. Two groups may have the same month after an update. */
    @Nullable
    @ColumnInfo(name = "month")
    public final YearMonth month;

    /** First day of a custom group, if the user gave one. */
    @Nullable
    @ColumnInfo(name = "start_date")
    public final LocalDate startDate;

    /** Last day of a custom group, if the user gave one. */
    @Nullable
    @ColumnInfo(name = "end_date")
    public final LocalDate endDate;

    /**
     * When the group was moved to the trash, or null. Its expenses are then in the trash with it,
     * although their own {@link Expense#trashedAt} stays null.
     */
    @Nullable
    @ColumnInfo(name = "trashed_at")
    public final LocalDateTime trashedAt;

    /** For Room. Elsewhere use {@link #month} and {@link #custom}. */
    public ExpenseGroup(@NonNull UUID id, @NonNull String name, @NonNull LocalDateTime createdAt,
                        @NonNull Kind kind, @Nullable YearMonth month, @Nullable LocalDate startDate,
                        @Nullable LocalDate endDate, @Nullable LocalDateTime trashedAt) {
        this.id = id;
        this.name = name;
        this.createdAt = createdAt;
        this.kind = kind;
        this.month = month;
        this.startDate = startDate;
        this.endDate = endDate;
        this.trashedAt = trashedAt;
    }

    /** A custom group without dates. */
    @Ignore
    public ExpenseGroup(@NonNull UUID id, @NonNull String name, @NonNull LocalDateTime createdAt) {
        this(id, name, createdAt, Kind.CUSTOM, null, null, null, null);
    }

    @NonNull
    public static ExpenseGroup month(@NonNull UUID id, @NonNull String name,
                                     @NonNull LocalDateTime createdAt, @NonNull YearMonth month) {
        return new ExpenseGroup(id, name, createdAt, Kind.MONTH, month, null, null, null);
    }

    @NonNull
    public static ExpenseGroup custom(@NonNull UUID id, @NonNull String name,
                                      @NonNull LocalDateTime createdAt, @Nullable LocalDate startDate,
                                      @Nullable LocalDate endDate) {
        return new ExpenseGroup(id, name, createdAt, Kind.CUSTOM, null, startDate, endDate, null);
    }

    public boolean isMonth() {
        return kind == Kind.MONTH && month != null;
    }

    /** The same group outside the trash, under a name that may differ. */
    @NonNull
    public ExpenseGroup restoredAs(@NonNull String newName) {
        return new ExpenseGroup(id, newName, createdAt, kind, month, startDate, endDate, null);
    }

    @Override
    public boolean equals(Object o) {
        if (!(o instanceof ExpenseGroup)) return false;
        ExpenseGroup other = (ExpenseGroup) o;
        return id.equals(other.id) && name.equals(other.name) && createdAt.equals(other.createdAt)
            && kind == other.kind && Objects.equals(month, other.month)
            && Objects.equals(startDate, other.startDate) && Objects.equals(endDate, other.endDate)
            && Objects.equals(trashedAt, other.trashedAt);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, name, createdAt, kind, month, startDate, endDate, trashedAt);
    }

    /** Without the name, so that no user data can end up in a log. */
    @NonNull
    @Override
    public String toString() {
        return "ExpenseGroup " + id;
    }
}
