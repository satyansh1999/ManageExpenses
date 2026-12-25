package io.github.satyanshs.kakei.data.model;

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

import io.github.satyanshs.kakei.data.repository.ExpenseRepository;
import io.github.satyanshs.kakei.logic.insights.FlexibleRule;
import io.github.satyanshs.kakei.logic.money.Money;
import io.github.satyanshs.kakei.logic.money.Rates;
import io.github.satyanshs.kakei.logic.text.Texts;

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
    indices = {@Index("group_id"), @Index("date"), @Index("category_id"), @Index("type_id"),
        @Index("split_id")})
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

    /** Code of the currency of {@link #amountMinor}, such as "INR". */
    @NonNull
    @ColumnInfo(name = "currency", defaultValue = Rates.RUPEE)
    public final String currency;

    /**
     * What one unit was worth when the expense was entered, in {@link #rateCurrency}; see
     * {@link Rates}. Kept as it was, so that a later rate does not change old totals. In a change,
     * null means that the expense keeps its rate, or gets the latest one if it has none. In the
     * database, null means that it was entered in the currency of the app.
     */
    @Nullable
    @ColumnInfo(name = "rate")
    public final String rate;

    /** The currency of the app at that time. Null if there is no {@link #rate}. */
    @Nullable
    @ColumnInfo(name = "rate_currency")
    public final String rateCurrency;

    /**
     * What the expense is worth in the currency of the app, in hundredths. All totals are made of
     * this. Set by the {@link ExpenseRepository} whenever it saves; before that, it is only right if
     * the amount is in the currency of the app.
     */
    @ColumnInfo(name = "main_minor", defaultValue = "0")
    public final long mainMinor;

    /**
     * The same random value in all parts of an expense that was split, or null. No reference to
     * another expense, so any part can go. What the database has always wins when an expense is
     * saved, so an editor does not have to know it; see {@link ExpenseRepository#updateExpense(Expense,
     * ExpenseRepository.Callback)}.
     */
    @Nullable
    @ColumnInfo(name = "split_id")
    public final UUID splitId;

    /**
     * Whether this is flexible spending, set by hand; null if the {@link FlexibleRule} decides, which
     * looks at the type and the category as they are now.
     */
    @Nullable
    @ColumnInfo(name = "flexible")
    public final Boolean flexible;

    /**
     * For Room. Elsewhere use one of the shorter constructors, {@link #withNote}, {@link
     * #withCurrency}, {@link #withSplit} and {@link #withFlexible}.
     */
    public Expense(@NonNull UUID id, @NonNull UUID groupId, @NonNull String title,
                   @NonNull LocalDateTime date, long amountMinor, @Nullable UUID categoryId,
                   @Nullable UUID typeId, @Nullable LocalDateTime trashedAt,
                   @Nullable String note, @NonNull String currency, @Nullable String rate,
                   @Nullable String rateCurrency, long mainMinor, @Nullable UUID splitId,
                   @Nullable Boolean flexible) {
        this.id = id;
        this.groupId = groupId;
        this.title = title;
        this.date = date;
        this.amountMinor = amountMinor;
        this.categoryId = categoryId;
        this.typeId = typeId;
        this.trashedAt = trashedAt;
        this.note = Texts.cut(note, MAX_NOTE_LENGTH);
        this.currency = currency;
        this.rate = rate;
        this.rateCurrency = rateCurrency;
        this.mainMinor = mainMinor;
        this.splitId = splitId;
        this.flexible = flexible;
    }

    /**
     * An expense that is no part of a split and does not say whether it is flexible, as are those of
     * all shorter constructors. Whoever rebuilds a stored expense with this one drops both.
     */
    @Ignore
    public Expense(@NonNull UUID id, @NonNull UUID groupId, @NonNull String title,
                   @NonNull LocalDateTime date, long amountMinor, @Nullable UUID categoryId,
                   @Nullable UUID typeId, @Nullable LocalDateTime trashedAt,
                   @Nullable String note, @NonNull String currency, @Nullable String rate,
                   @Nullable String rateCurrency, long mainMinor) {
        this(id, groupId, title, date, amountMinor, categoryId, typeId, trashedAt, note, currency,
            rate, rateCurrency, mainMinor, null, null);
    }

    /** An expense in rupees, as are those of all shorter constructors. */
    @Ignore
    public Expense(@NonNull UUID id, @NonNull UUID groupId, @NonNull String title,
                   @NonNull LocalDateTime date, long amountMinor, @Nullable UUID categoryId,
                   @Nullable UUID typeId, @Nullable LocalDateTime trashedAt,
                   @Nullable String note) {
        this(id, groupId, title, date, amountMinor, categoryId, typeId, trashedAt, note, Rates.RUPEE,
            null, null, amountMinor);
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

    /** The same content on another date, and no part of a split. For "Duplicate". */
    @NonNull
    public Expense copy(@NonNull UUID newId, @NonNull LocalDateTime newDate) {
        return new Expense(newId, groupId, title, newDate, amountMinor, categoryId, typeId, null,
            note, currency, rate, rateCurrency, mainMinor, null, flexible);
    }

    @NonNull
    public Expense withLabels(@Nullable UUID newCategoryId, @Nullable UUID newTypeId) {
        return new Expense(id, groupId, title, date, amountMinor, newCategoryId, newTypeId, trashedAt,
            note, currency, rate, rateCurrency, mainMinor, splitId, flexible);
    }

    /**
     * The same expense with its amount in a currency.
     *
     * @param newRate what one unit is worth, from {@link Rates#parse}; null as for {@link #rate}
     * @param newRateCurrency the currency of the app; null if there is no rate
     */
    @NonNull
    public Expense withCurrency(@NonNull String newCurrency, @Nullable String newRate,
                                @Nullable String newRateCurrency) {
        return worth(newCurrency, newRate, newRateCurrency, amountMinor);
    }

    private Expense worth(String newCurrency, @Nullable String newRate,
                          @Nullable String newRateCurrency, long newMainMinor) {
        return new Expense(id, groupId, title, date, amountMinor, categoryId, typeId, trashedAt, note,
            newCurrency, newRate, newRate == null ? null : newRateCurrency, newMainMinor,
            splitId, flexible);
    }

    /**
     * The same expense as it has to be stored: with a rate, if it needs one, and its worth in the
     * currency of the app.
     *
     * @param stored what the database has under this id, or null
     */
    @NonNull
    public Expense settled(@NonNull Rates rates, @Nullable Expense stored) throws Rates.MissingException {
        if (rate == null && stored != null && stored.currency.equals(currency)) {
            if (stored.amountMinor == amountMinor) {
                return worth(currency, stored.rate, stored.rateCurrency, stored.mainMinor);
            }
            if (stored.rate != null) {
                return withCurrency(currency, stored.rate, stored.rateCurrency).revalued(rates);
            }
        }
        if (rate == null && !currency.equals(rates.main)) {
            return withCurrency(currency, rates.of(currency), rates.main).revalued(rates);
        }
        return revalued(rates);
    }

    /** The same expense, worth what these rates say. Its own rate stays and comes first. */
    @NonNull
    public Expense revalued(@NonNull Rates rates) throws Rates.MissingException {
        Long worth = rates.convert(amountMinor, currency, rate, rateCurrency);
        if (worth == null) throw new Rates.MissingException(currency);
        return worth(currency, rate, rateCurrency, worth);
    }

    /** The same expense with another note; "" for none, null as for {@link #note}. */
    @NonNull
    public Expense withNote(@Nullable String newNote) {
        return new Expense(id, groupId, title, date, amountMinor, categoryId, typeId, trashedAt,
            newNote, currency, rate, rateCurrency, mainMinor, splitId, flexible);
    }

    public boolean hasNote() {
        return note != null && !note.trim().isEmpty();
    }

    /** The same expense outside the trash. */
    @NonNull
    public Expense restoredTo(@NonNull UUID newGroupId) {
        return new Expense(id, newGroupId, title, date, amountMinor, categoryId, typeId, null, note,
            currency, rate, rateCurrency, mainMinor, splitId, flexible);
    }

    /** The same expense with this {@link #splitId}. */
    @NonNull
    public Expense withSplit(@Nullable UUID newSplitId) {
        return new Expense(id, groupId, title, date, amountMinor, categoryId, typeId, trashedAt, note,
            currency, rate, rateCurrency, mainMinor, newSplitId, flexible);
    }

    /** The same expense with this {@link #flexible}. */
    @NonNull
    public Expense withFlexible(@Nullable Boolean newFlexible) {
        return new Expense(id, groupId, title, date, amountMinor, categoryId, typeId, trashedAt, note,
            currency, rate, rateCurrency, mainMinor, splitId, newFlexible);
    }

    @Override
    public boolean equals(Object o) {
        if (!(o instanceof Expense)) return false;
        Expense other = (Expense) o;
        return amountMinor == other.amountMinor && id.equals(other.id)
            && groupId.equals(other.groupId) && title.equals(other.title) && date.equals(other.date)
            && Objects.equals(categoryId, other.categoryId) && Objects.equals(typeId, other.typeId)
            && Objects.equals(trashedAt, other.trashedAt) && Objects.equals(note, other.note)
            && currency.equals(other.currency) && Objects.equals(rate, other.rate)
            && Objects.equals(rateCurrency, other.rateCurrency) && mainMinor == other.mainMinor
            && Objects.equals(splitId, other.splitId)
            && Objects.equals(flexible, other.flexible);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, groupId, title, date, amountMinor, categoryId, typeId, trashedAt,
            note, currency, rate, mainMinor, splitId, flexible);
    }

    /** Without the content, so that no user data can end up in a log. */
    @NonNull
    @Override
    public String toString() {
        return "Expense " + id;
    }
}
