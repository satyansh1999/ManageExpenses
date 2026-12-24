package androidsamples.java.ManageExpenses.data.model;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.logic.money.Rates;
import androidsamples.java.ManageExpenses.logic.text.Texts;
import androidsamples.java.ManageExpenses.logic.time.RecurringDates;

/**
 * An expense that comes again, such as the rent: what to add, and when. {@link ExpenseRepository}
 * adds the expense of each day that is due and remembers it as a {@link RecurringOccurrence}.
 *
 * <p>Immutable. {@link #create} makes a new rule, {@link #edited} a changed one with the same id.
 */
@Entity(
    tableName = "recurring_rules",
    foreignKeys = {
        @ForeignKey(entity = Category.class, parentColumns = "id", childColumns = "category_id",
            onDelete = ForeignKey.SET_NULL),
        @ForeignKey(entity = SpendType.class, parentColumns = "id", childColumns = "type_id",
            onDelete = ForeignKey.SET_NULL),
        // Without its group, a rule goes on in the month groups.
        @ForeignKey(entity = ExpenseGroup.class, parentColumns = "id", childColumns = "group_id",
            onDelete = ForeignKey.SET_NULL)},
    indices = {@Index("category_id"), @Index("type_id"), @Index("group_id")})
public class RecurringRule {
    /** The database and backups contain these names: never change them. */
    public enum Unit { DAY, WEEK, MONTH, YEAR }

    /** The largest {@link #every}. */
    public static final int MAX_EVERY = 999;
    /** The range of {@link #startDate}, the same as for month groups. */
    public static final LocalDate MIN_START = LocalDate.of(1970, 1, 1);
    public static final LocalDate MAX_START = LocalDate.of(2099, 12, 31);

    @PrimaryKey
    @NonNull
    @ColumnInfo(name = "id")
    public final UUID id;

    @NonNull
    @ColumnInfo(name = "title")
    public final String title;

    @ColumnInfo(name = "amount_minor")
    public final long amountMinor;

    @Nullable
    @ColumnInfo(name = "category_id")
    public final UUID categoryId;

    @Nullable
    @ColumnInfo(name = "type_id")
    public final UUID typeId;

    @Nullable
    @ColumnInfo(name = "note")
    public final String note;

    /** The group that the expenses go to, or null for the month group of each date. */
    @Nullable
    @ColumnInfo(name = "group_id")
    public final UUID groupId;

    @NonNull
    @ColumnInfo(name = "unit")
    public final Unit unit;

    /** 1 for every month, 2 for every second month, and so on. */
    @ColumnInfo(name = "every")
    public final int every;

    /**
     * The first day. The others are counted from it, so with the 31st each month has its last day at
     * the latest; see {@link RecurringDates}.
     */
    @NonNull
    @ColumnInfo(name = "start_date")
    public final LocalDate startDate;

    /** The last day on which it may be added, or null. */
    @Nullable
    @ColumnInfo(name = "end_date")
    public final LocalDate endDate;

    /**
     * Nothing is added for days before this one. Moved forward when the rule is changed or goes on
     * after a pause, so that neither adds anything for days that have passed.
     */
    @NonNull
    @ColumnInfo(name = "active_from")
    public final LocalDate activeFrom;

    @ColumnInfo(name = "paused")
    public final boolean paused;

    @NonNull
    @ColumnInfo(name = "created_at")
    public final LocalDateTime createdAt;

    /** Of {@link #amountMinor}. Each expense gets the latest rate of the day when it is added. */
    @NonNull
    @ColumnInfo(name = "currency", defaultValue = Rates.RUPEE)
    public final String currency;

    /** For Room. Elsewhere use {@link #create} and {@link #edited}. */
    public RecurringRule(@NonNull UUID id, @NonNull String title, long amountMinor,
                         @Nullable UUID categoryId, @Nullable UUID typeId, @Nullable String note,
                         @Nullable UUID groupId, @NonNull Unit unit, int every,
                         @NonNull LocalDate startDate, @Nullable LocalDate endDate,
                         @NonNull LocalDate activeFrom, boolean paused,
                         @NonNull LocalDateTime createdAt, @NonNull String currency) {
        this.id = id;
        this.title = title;
        this.amountMinor = amountMinor;
        this.categoryId = categoryId;
        this.typeId = typeId;
        this.note = Texts.cut(note, Expense.MAX_NOTE_LENGTH);
        this.groupId = groupId;
        this.unit = unit;
        this.every = every;
        this.startDate = startDate;
        this.endDate = endDate;
        this.activeFrom = activeFrom;
        this.paused = paused;
        this.createdAt = createdAt;
        this.currency = currency;
    }

    /**
     * A new rule in rupees, for {@link ExpenseRepository#addRule}. See {@link #withCurrency}.
     *
     * @param note may be null or empty
     * @param groupId a group, or null for the month group of each date
     * @param endDate last possible day, or null
     */
    @NonNull
    public static RecurringRule create(@NonNull String title, long amountMinor,
                                       @Nullable UUID categoryId, @Nullable UUID typeId,
                                       @Nullable String note, @Nullable UUID groupId,
                                       @NonNull Unit unit, int every, @NonNull LocalDate startDate,
                                       @Nullable LocalDate endDate) {
        // The repository sets the real time.
        return new RecurringRule(UUID.randomUUID(), title, amountMinor, categoryId, typeId, note,
            groupId, unit, every, startDate, endDate, startDate, false, startDate.atStartOfDay(),
            Rates.RUPEE);
    }

    /** The same rule with its amount in a currency. */
    @NonNull
    public RecurringRule withCurrency(@NonNull String newCurrency) {
        return new RecurringRule(id, title, amountMinor, categoryId, typeId, note, groupId, unit,
            every, startDate, endDate, activeFrom, paused, createdAt, newCurrency);
    }

    /** This rule with other content, for {@link ExpenseRepository#updateRule}. */
    @NonNull
    public RecurringRule edited(@NonNull String newTitle, long newAmountMinor,
                                @Nullable UUID newCategoryId, @Nullable UUID newTypeId,
                                @Nullable String newNote, @Nullable UUID newGroupId,
                                @NonNull Unit newUnit, int newEvery, @NonNull LocalDate newStartDate,
                                @Nullable LocalDate newEndDate) {
        return new RecurringRule(id, newTitle, newAmountMinor, newCategoryId, newTypeId, newNote,
            newGroupId, newUnit, newEvery, newStartDate, newEndDate, activeFrom, paused, createdAt,
            currency);
    }

    /** What the repository decides, whatever the screen passes. */
    @NonNull
    public RecurringRule with(@NonNull LocalDate newActiveFrom, boolean newPaused,
                              @NonNull LocalDateTime newCreatedAt) {
        return new RecurringRule(id, title, amountMinor, categoryId, typeId, note, groupId, unit,
            every, startDate, endDate, newActiveFrom, newPaused, newCreatedAt, currency);
    }

    /** The days on which this rule adds an expense, from {@link #activeFrom} up to a day. */
    @NonNull
    public List<LocalDate> datesUntil(@NonNull LocalDate day) {
        return RecurringDates.between(startDate, unit, every, activeFrom,
            endDate != null && endDate.isBefore(day) ? endDate : day);
    }

    /**
     * The next day after {@code today} on which an expense will be added, whether or not the rule is
     * paused; null if it has ended.
     */
    @Nullable
    public LocalDate nextDate(@NonNull LocalDate today) {
        LocalDate from = today.plusDays(1);
        LocalDate next = RecurringDates.next(startDate, unit, every,
            activeFrom.isAfter(from) ? activeFrom : from);
        return endDate != null && next.isAfter(endDate) ? null : next;
    }

    /** Whether it will add anything after {@code today}. */
    public boolean isRunning(@NonNull LocalDate today) {
        return !paused && nextDate(today) != null;
    }

    /**
     * How many expenses {@link ExpenseRepository#addRule} would add at once for a new rule, because
     * its first day is today or has passed. Ask the user first if that is many.
     */
    public int countDue(@NonNull LocalDate today) {
        return datesUntil(today).size();
    }

    @Override
    public boolean equals(Object o) {
        if (!(o instanceof RecurringRule)) return false;
        RecurringRule other = (RecurringRule) o;
        return id.equals(other.id) && title.equals(other.title) && amountMinor == other.amountMinor
            && Objects.equals(categoryId, other.categoryId) && Objects.equals(typeId, other.typeId)
            && Objects.equals(note, other.note) && Objects.equals(groupId, other.groupId)
            && unit == other.unit && every == other.every && startDate.equals(other.startDate)
            && Objects.equals(endDate, other.endDate) && activeFrom.equals(other.activeFrom)
            && paused == other.paused && createdAt.equals(other.createdAt)
            && currency.equals(other.currency);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, title, amountMinor, unit, every, startDate, activeFrom, paused);
    }

    /** Without the content, so that no user data can end up in a log. */
    @NonNull
    @Override
    public String toString() {
        return "RecurringRule " + id;
    }
}
