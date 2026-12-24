package androidsamples.java.ManageExpenses.data.repository;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.StoredExpense;
import androidsamples.java.ManageExpenses.logic.tags.TagInput;

/**
 * Several expenses to save in one step; see {@link ExpenseRepository#saveRows}.
 *
 * <p>The amounts must be in the currency of {@link Expense#currency}. Each expense gets the {@link
 * Expense#rate} it has here, or the latest one if that is null. All parts of a split must have the same
 * currency and rate. If an existing expense is split, they get its rate, whatever they have here; they
 * must be at least two and add up to it, and the first one must have all photos that it had.
 */
public final class RowsRequest {
    /** One of the expenses. */
    public static final class Row {
        /**
         * With the id that it was given when the row was made, so that saving twice adds it once. In a
         * split of an expense that exists, the first row has the id of that one.
         */
        @NonNull public final Expense expense;
        /** Its own photos in their order, without the receipt; from {@link PhotoStore#add}. */
        @NonNull public final List<UUID> photoIds;
        /** Whether it gets a copy of {@link RowsRequest#receiptId}. */
        public final boolean getsReceipt;
        /**
         * Whether the user typed the rate, or it was copied from a row with a typed one. The last such
         * rate becomes the latest one of its currency, except in a split of an expense that exists.
         */
        public final boolean isRateTyped;
        /** All tags that it has afterwards. Null for none, or for those that an existing one has. */
        @Nullable public final List<TagInput> tags;

        public Row(@NonNull Expense expense, @NonNull List<UUID> photoIds, boolean getsReceipt,
                   boolean isRateTyped) {
            this(expense, photoIds, getsReceipt, isRateTyped, null);
        }

        public Row(@NonNull Expense expense, @NonNull List<UUID> photoIds, boolean getsReceipt,
                   boolean isRateTyped, @Nullable List<TagInput> tags) {
            this.expense = expense;
            this.photoIds = Collections.unmodifiableList(new ArrayList<>(photoIds));
            this.getsReceipt = getsReceipt;
            this.isRateTyped = isRateTyped;
            this.tags = tags == null ? null : Collections.unmodifiableList(new ArrayList<>(tags));
        }
    }

    /** Where all of them go. That of {@link Row#expense} is ignored. */
    @NonNull public final UUID groupId;
    /** In the order of the screen, without empty ones. */
    @NonNull public final List<Row> rows;
    /** A photo for several rows, or null. Every expense gets a file of its own. */
    @Nullable public final UUID receiptId;
    /** Whether the expenses are parts of one, so that they are linked. */
    public final boolean isSplit;
    /** The expense that is split, as it was at the beginning; null for a new one or no split. */
    @Nullable public final StoredExpense original;

    public RowsRequest(@NonNull UUID groupId, @NonNull List<Row> rows, @Nullable UUID receiptId,
                       boolean isSplit, @Nullable StoredExpense original) {
        this.groupId = groupId;
        this.rows = Collections.unmodifiableList(new ArrayList<>(rows));
        this.receiptId = receiptId;
        this.isSplit = isSplit;
        this.original = original;
    }
}
