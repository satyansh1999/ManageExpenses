package androidsamples.java.ManageExpenses.data.model;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Ignore;
import androidx.room.Index;
import androidx.room.PrimaryKey;

import java.time.LocalDateTime;
import java.util.UUID;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.database.LegacyDate;
import androidsamples.java.ManageExpenses.logic.money.Money;
import androidsamples.java.ManageExpenses.logic.tags.TagNames;
import androidsamples.java.ManageExpenses.logic.text.Texts;

/**
 * A row of an imported file that could not be read, kept until the user corrects or dismisses it.
 * The parts that could be told apart are here as text, to fill the fields of the screen.
 */
@Entity(
    tableName = "import_rows",
    foreignKeys = @ForeignKey(entity = Expense.class, parentColumns = "id",
        childColumns = "fixed_expense_id", onDelete = ForeignKey.CASCADE),
    indices = @Index("fixed_expense_id"))
public class ImportRow {
    /** The database contains these names: never change them. */
    public enum Reason {
        /** The date is missing or cannot be read. */
        DATE(R.string.import_reason_date),
        /** The amount is missing, not a number or too large. */
        AMOUNT(R.string.import_reason_amount),
        DATE_AND_AMOUNT(R.string.import_reason_date_and_amount),
        /** Too few columns to be an expense. */
        COLUMNS(R.string.import_reason_columns),
        /** A quotation mark is opened but not closed. */
        QUOTES(R.string.import_reason_quotes),
        /** The title or a name is so long that the app could not load it again. */
        TOO_LONG(R.string.import_reason_too_long);

        /** A sentence that explains the reason to the user. */
        @StringRes public final int text;

        Reason(@StringRes int text) {
            this.text = text;
        }
    }

    /** Longer texts are cut: Android cannot load a database row of more than about 2 MB. */
    private static final int MAX_LENGTH = 5000;

    /** Given by the database; 0 before. */
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    public final long id;

    /** Line of the file on which the row starts, counted from 1. */
    @ColumnInfo(name = "line_number")
    public final int lineNumber;

    /** The row as it is in the file. */
    @NonNull
    @ColumnInfo(name = "raw_text")
    public final String rawText;

    @NonNull
    @ColumnInfo(name = "reason")
    public final Reason reason;

    @Nullable
    @ColumnInfo(name = "group_name")
    public final String groupName;

    @Nullable
    @ColumnInfo(name = "date_text")
    public final String dateText;

    @Nullable
    @ColumnInfo(name = "amount_text")
    public final String amountText;

    @Nullable
    @ColumnInfo(name = "title")
    public final String title;

    /** The id that the row gives the expense. Prevents that it is added a second time later. */
    @Nullable
    @ColumnInfo(name = "expense_id")
    public final UUID expenseId;

    @Nullable
    @ColumnInfo(name = "category_name")
    public final String categoryName;

    @Nullable
    @ColumnInfo(name = "type_name")
    public final String typeName;

    /**
     * The expense that the user made of this row. Such rows are no longer shown, but kept so that
     * importing the same file again does not ask for them again.
     */
    @Nullable
    @ColumnInfo(name = "fixed_expense_id")
    public final UUID fixedExpenseId;

    @Nullable
    @ColumnInfo(name = "note")
    public final String note;

    /** Code of the currency of {@link #amountText}; null in files from before v8. */
    @Nullable
    @ColumnInfo(name = "currency")
    public final String currency;

    /** As {@link Expense#rate}. */
    @Nullable
    @ColumnInfo(name = "rate")
    public final String rate;

    @Nullable
    @ColumnInfo(name = "rate_currency")
    public final String rateCurrency;

    /** The names of the tags as they are in the file; see {@link TagNames#split}. */
    @Nullable
    @ColumnInfo(name = "tags")
    public final String tags;

    public ImportRow(long id, int lineNumber, @NonNull String rawText, @NonNull Reason reason,
                     @Nullable String groupName, @Nullable String dateText,
                     @Nullable String amountText, @Nullable String title, @Nullable UUID expenseId,
                     @Nullable String categoryName, @Nullable String typeName,
                     @Nullable UUID fixedExpenseId, @Nullable String note,
                     @Nullable String currency, @Nullable String rate,
                     @Nullable String rateCurrency, @Nullable String tags) {
        this.id = id;
        this.lineNumber = lineNumber;
        this.rawText = cut(rawText);
        this.reason = reason;
        this.groupName = cut(groupName);
        this.dateText = cut(dateText);
        this.amountText = cut(amountText);
        this.title = cut(title);
        this.expenseId = expenseId;
        this.categoryName = cut(categoryName);
        this.typeName = cut(typeName);
        this.fixedExpenseId = fixedExpenseId;
        this.note = Texts.cut(note, Expense.MAX_NOTE_LENGTH);
        this.currency = currency;
        this.rate = rate;
        this.rateCurrency = rateCurrency;
        // Without the sign for a cut, which would become a part of the last name.
        this.tags = Texts.cut(tags, MAX_LENGTH);
    }

    /** Without tags, as in all files from before v13. */
    @Ignore
    public ImportRow(long id, int lineNumber, @NonNull String rawText, @NonNull Reason reason,
                     @Nullable String groupName, @Nullable String dateText,
                     @Nullable String amountText, @Nullable String title, @Nullable UUID expenseId,
                     @Nullable String categoryName, @Nullable String typeName,
                     @Nullable UUID fixedExpenseId, @Nullable String note,
                     @Nullable String currency, @Nullable String rate,
                     @Nullable String rateCurrency) {
        this(id, lineNumber, rawText, reason, groupName, dateText, amountText, title, expenseId,
            categoryName, typeName, fixedExpenseId, note, currency, rate, rateCurrency, null);
    }

    /** Without a note, a currency and tags, as in all files from before v7. */
    @Ignore
    public ImportRow(long id, int lineNumber, @NonNull String rawText, @NonNull Reason reason,
                     @Nullable String groupName, @Nullable String dateText,
                     @Nullable String amountText, @Nullable String title, @Nullable UUID expenseId,
                     @Nullable String categoryName, @Nullable String typeName,
                     @Nullable UUID fixedExpenseId) {
        this(id, lineNumber, rawText, reason, groupName, dateText, amountText, title, expenseId,
            categoryName, typeName, fixedExpenseId, null, null, null, null);
    }

    private static String cut(@Nullable String text) {
        return text == null || text.length() <= MAX_LENGTH
            ? text : text.substring(0, MAX_LENGTH - 1) + "\u2026";
    }

    @NonNull
    public ImportRow withExpenseId(@NonNull UUID newExpenseId) {
        return new ImportRow(id, lineNumber, rawText, reason, groupName, dateText, amountText, title,
            newExpenseId, categoryName, typeName, fixedExpenseId, note, currency, rate,
            rateCurrency, tags);
    }

    /** The date to start with in the screen, or null if that is what could not be read. */
    @Nullable
    public LocalDateTime readDate() {
        return dateText == null ? null : LegacyDate.parse(dateText);
    }

    /** The amount to start with in the screen, or null if that is what could not be read. */
    @Nullable
    public Long readAmount() {
        return amountText == null ? null : Money.parse(amountText);
    }
}
