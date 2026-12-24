package androidsamples.java.ManageExpenses;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Ignore;
import androidx.room.Index;
import androidx.room.PrimaryKey;

import java.time.LocalDateTime;
import java.util.Objects;
import java.util.UUID;

/** One expense. Immutable: to change an expense, build a new one with the same {@link #id}. */
@Entity(
    tableName = "expenses",
    foreignKeys = {
        @ForeignKey(entity = ExpenseGroup.class, parentColumns = "id", childColumns = "group_id",
            onDelete = ForeignKey.CASCADE),
        // Deleting a category or a type makes its expenses "Not set".
        @ForeignKey(entity = Category.class, parentColumns = "id", childColumns = "category_id",
            onDelete = ForeignKey.SET_NULL),
        @ForeignKey(entity = SpendType.class, parentColumns = "id", childColumns = "type_id",
            onDelete = ForeignKey.SET_NULL)},
    indices = {@Index("group_id"), @Index("date"), @Index("category_id"), @Index("type_id")})
public class Expense {
    /** Longer notes are cut, wherever they come from. */
    public static final int MAX_NOTE_LENGTH = 2000;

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

    /** A {@link Category}, or null for "Not set". */
    @Nullable
    @ColumnInfo(name = "category_id")
    public final UUID categoryId;

    /** A {@link SpendType}, or null for "Not set". */
    @Nullable
    @ColumnInfo(name = "type_id")
    public final UUID typeId;

    /**
     * When this expense was moved to the trash on its own, or null. An expense whose group is in the
     * trash is in the trash too, whatever this says.
     */
    @Nullable
    @ColumnInfo(name = "trashed_at")
    public final LocalDateTime trashedAt;

    /**
     * Null if there is none. In a change, null means that the expense keeps the note it has, and ""
     * takes the note away; see {@link ExpenseRepository#updateExpense(Expense,
     * ExpenseRepository.Callback)}.
     */
    @Nullable
    @ColumnInfo(name = "note")
    public final String note;

    /** For Room. Elsewhere use one of the shorter constructors, and {@link #withNote}. */
    public Expense(@NonNull UUID id, @NonNull UUID groupId, @NonNull String title,
                   @NonNull LocalDateTime date, long amountMinor, @Nullable UUID categoryId,
                   @Nullable UUID typeId, @Nullable LocalDateTime trashedAt,
                   @Nullable String note) {
        this.id = id;
        this.groupId = groupId;
        this.title = title;
        this.date = date;
        this.amountMinor = amountMinor;
        this.categoryId = categoryId;
        this.typeId = typeId;
        this.trashedAt = trashedAt;
        this.note = Texts.cut(note, MAX_NOTE_LENGTH);
    }

    @Ignore
    public Expense(@NonNull UUID id, @NonNull UUID groupId, @NonNull String title,
                   @NonNull LocalDateTime date, long amountMinor, @Nullable UUID categoryId,
                   @Nullable UUID typeId, @Nullable LocalDateTime trashedAt) {
        this(id, groupId, title, date, amountMinor, categoryId, typeId, trashedAt, null);
    }

    @Ignore
    public Expense(@NonNull UUID id, @NonNull UUID groupId, @NonNull String title,
                   @NonNull LocalDateTime date, long amountMinor, @Nullable UUID categoryId,
                   @Nullable UUID typeId) {
        this(id, groupId, title, date, amountMinor, categoryId, typeId, null);
    }

    /** An expense whose category and type are "Not set". */
    @Ignore
    public Expense(@NonNull UUID id, @NonNull UUID groupId, @NonNull String title,
                   @NonNull LocalDateTime date, long amountMinor) {
        this(id, groupId, title, date, amountMinor, null, null, null);
    }

    /** The same content as another expense, on another date. For "Duplicate". */
    @NonNull
    public Expense copy(@NonNull UUID newId, @NonNull LocalDateTime newDate) {
        return new Expense(newId, groupId, title, newDate, amountMinor, categoryId, typeId, null,
            note);
    }

    @NonNull
    Expense withLabels(@Nullable UUID newCategoryId, @Nullable UUID newTypeId) {
        return new Expense(id, groupId, title, date, amountMinor, newCategoryId, newTypeId, trashedAt,
            note);
    }

    /** The same expense with another note; "" for none. */
    @NonNull
    public Expense withNote(@NonNull String newNote) {
        return new Expense(id, groupId, title, date, amountMinor, categoryId, typeId, trashedAt,
            newNote);
    }

    public boolean hasNote() {
        return note != null && !note.trim().isEmpty();
    }

    /** The same expense outside the trash. */
    @NonNull
    Expense restoredTo(@NonNull UUID newGroupId) {
        return new Expense(id, newGroupId, title, date, amountMinor, categoryId, typeId, null, note);
    }

    @Override
    public boolean equals(Object o) {
        if (!(o instanceof Expense)) return false;
        Expense other = (Expense) o;
        return amountMinor == other.amountMinor && id.equals(other.id)
            && groupId.equals(other.groupId) && title.equals(other.title) && date.equals(other.date)
            && Objects.equals(categoryId, other.categoryId) && Objects.equals(typeId, other.typeId)
            && Objects.equals(trashedAt, other.trashedAt) && Objects.equals(note, other.note);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, groupId, title, date, amountMinor, categoryId, typeId, trashedAt,
            note);
    }

    /** Without the content, so that no user data can end up in a log. */
    @NonNull
    @Override
    public String toString() {
        return "Expense " + id;
    }
}
