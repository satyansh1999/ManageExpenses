package androidsamples.java.ManageExpenses.data.repository;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.UnaryOperator;

import androidsamples.java.ManageExpenses.data.database.CurrencyDao;
import androidsamples.java.ManageExpenses.data.database.ExpenseDao;
import androidsamples.java.ManageExpenses.data.database.ExpenseDatabase;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.StoredExpense;
import androidsamples.java.ManageExpenses.logic.money.Rates;
import androidsamples.java.ManageExpenses.logic.tags.TagInput;

/**
 * Saves several expenses in one step, splits an expense, and takes both back. For {@link
 * ExpenseRepository}: every method that is not static must run in a transaction.
 *
 * <p>Whether something has been saved is decided by the ids of the new expenses, which the screen
 * has chosen. So nothing is added twice, however often the same request comes.
 */
final class RowsSaver {
    private final ExpenseDao mDao;
    private final CurrencyDao mCurrencies;
    private final PhotoStore mPhotos;
    private final TagStore mTags;
    private final UnaryOperator<Expense> mWithExistingLabels;

    /** @param withExistingLabels takes away a category or type that has been deleted */
    RowsSaver(@NonNull ExpenseDatabase database, @NonNull PhotoStore photos,
              @NonNull TagStore tags, @NonNull UnaryOperator<Expense> withExistingLabels) {
        mDao = database.expenseDao();
        mCurrencies = database.currencyDao();
        mPhotos = photos;
        mTags = tags;
        mWithExistingLabels = withExistingLabels;
    }

    // What is asked for

    /**
     * Finds mistakes of a screen that would damage data. The user can do nothing about them, so the
     * screens have to check all of this themselves.
     *
     * @throws IllegalArgumentException if there is one
     */
    static void check(@NonNull RowsRequest request) {
        List<RowsRequest.Row> rows = request.rows;
        require(!rows.isEmpty(), "No rows");
        Set<UUID> ids = new HashSet<>();
        for (RowsRequest.Row row : rows) {
            require(ids.add(row.expense.id), "Two rows with the same id");
            require(!row.getsReceipt || request.receiptId != null, "No receipt");
            require(photosOf(request, row).size() <= PhotoStore.MAX_PER_EXPENSE, "Too many photos");
        }
        require(request.isSplit || request.original == null, "An original, but no split");
        if (!request.isSplit) return;
        Expense first = rows.get(0).expense;
        long sum = 0;
        for (RowsRequest.Row row : rows) {
            Expense e = row.expense;
            require(e.currency.equals(first.currency), "Parts in several currencies");
            require(request.original != null || Objects.equals(e.rate, first.rate)
                && Objects.equals(e.rateCurrency, first.rateCurrency), "Parts with several rates");
            sum += e.amountMinor;
        }
        if (request.original == null) return;
        Expense original = request.original.expense;
        require(first.id.equals(original.id), "The first row is not the original");
        require(rows.size() > 1, "Only one part");
        require(request.groupId.equals(original.groupId), "Another group");
        require(first.currency.equals(original.currency), "Another currency");
        require(sum == original.amountMinor, "The parts are not the whole");
        // Removed photos are deleted for good, and then nothing could bring them back.
        require(rows.get(0).photoIds.containsAll(request.original.photoIds), "A photo is missing");
    }

    private static void require(boolean condition, String otherwise) {
        if (!condition) throw new IllegalArgumentException(otherwise);
    }

    /** The files that have to be there before {@link #save}: exact copies of the receipt. */
    @NonNull
    static List<UUID> copiesFor(@NonNull RowsRequest request) {
        List<UUID> copies = new ArrayList<>();
        for (RowsRequest.Row row : request.rows) {
            if (needsCopy(request, row)) copies.add(copyId(request, row));
        }
        return copies;
    }

    /** Not if the receipt is one of the photos of the expense itself. */
    private static boolean needsCopy(RowsRequest request, RowsRequest.Row row) {
        return row.getsReceipt && !row.photoIds.contains(request.receiptId);
    }

    /** Always the same one, so that a second try makes no second file. */
    private static UUID copyId(RowsRequest request, RowsRequest.Row row) {
        return UUID.nameUUIDFromBytes(
            (row.expense.id + "/" + request.receiptId).getBytes(StandardCharsets.UTF_8));
    }

    private static List<UUID> photosOf(RowsRequest request, RowsRequest.Row row) {
        List<UUID> photos = new ArrayList<>(row.photoIds);
        if (needsCopy(request, row)) photos.add(copyId(request, row));
        return photos;
    }

    /** All but the expense that is split. */
    private static List<UUID> newIds(RowsRequest request) {
        List<UUID> ids = new ArrayList<>();
        for (RowsRequest.Row row : request.rows) {
            if (!isOriginal(request, row.expense)) ids.add(row.expense.id);
        }
        return ids;
    }

    private static boolean isOriginal(RowsRequest request, Expense expense) {
        return request.original != null && request.original.expense.id.equals(expense.id);
    }

    // Saving

    /** What the database has now, or null if the expense does not exist or is in the trash. */
    @Nullable
    StoredExpense stored(@NonNull UUID id) {
        Expense expense = mDao.findExpense(id);
        return expense == null ? null
            : new StoredExpense(expense, mPhotos.idsOf(id), mTags.of(id));
    }

    /** What {@link #save} returns if it has nothing to write, or null if it has. Writes nothing. */
    @Nullable
    RowsResult answerWithoutSaving(@NonNull RowsRequest request) throws Rates.MissingException {
        RowsResult saved = findSaved(request); // before all other checks: they may fail because of it
        if (saved != null) return saved;
        if (request.original != null
            && !request.original.equals(stored(request.original.expense.id))) {
            return RowsResult.refused(RowsResult.Status.ORIGINAL_CHANGED);
        }
        return mDao.findGroup(request.groupId) == null
            ? RowsResult.refused(RowsResult.Status.GROUP_GONE) : null;
    }

    /**
     * What {@link #save} returned if these rows are saved already, else null. They count as saved if
     * they are in the trash.
     */
    @Nullable
    RowsResult findSaved(@NonNull RowsRequest request) throws Rates.MissingException {
        List<UUID> newIds = newIds(request);
        List<UUID> existing = mDao.existing(newIds);
        if (existing.isEmpty()) return null;
        Rates rates = mCurrencies.rates();
        if (request.original == null) {
            return RowsResult.saved(new RowsUndo(newIds, null, null, rates.main));
        }
        // Worked out, and not taken from the database: if the original has been changed since, an undo
        // has to notice.
        RowsRequest.Row first = request.rows.get(0);
        UUID link = mDao.findExpenseOrTrash(existing.get(0)).splitId;
        StoredExpense after = new StoredExpense(
            toStore(request, first.expense, link, rates), photosOf(request, first),
            mTags.existing(first.tags != null ? first.tags
                : TagInput.existing(request.original.tagIds)));
        return RowsResult.saved(new RowsUndo(newIds, request.original, after, rates.main));
    }

    /** Saves all rows, unless {@link #answerWithoutSaving} has an answer. */
    @NonNull
    RowsResult save(@NonNull RowsRequest request) throws Rates.MissingException {
        RowsResult answer = answerWithoutSaving(request);
        if (answer != null) return answer;
        // The same ones for all rows. Otherwise a rate typed in one could change the next.
        Rates rates = mCurrencies.rates();
        Rates latest = rates;
        UUID link = linkFor(request);
        List<Expense> added = new ArrayList<>();
        for (RowsRequest.Row row : request.rows) {
            Expense expense = toStore(request, row.expense, link, rates);
            if (isOriginal(request, expense)) {
                mDao.updateExpense(expense);
            } else {
                added.add(expense);
                if (request.original == null && row.isRateTyped && expense.rate != null
                    && rates.main.equals(expense.rateCurrency)) {
                    latest = latest.with(expense.currency, expense.rate);
                }
            }
        }
        for (Expense expense : added) latest = latest.knowing(expense);
        if (latest != rates) mCurrencies.save(latest);
        mDao.insertExpenses(added);
        for (RowsRequest.Row row : request.rows) {
            mPhotos.assign(row.expense.id, photosOf(request, row));
            if (row.tags != null) {
                mTags.set(row.expense.id, row.tags, !isOriginal(request, row.expense));
            }
        }
        mDao.deleteSettledImportRows();
        StoredExpense after =
            request.original == null ? null : stored(request.original.expense.id);
        return RowsResult.saved(
            new RowsUndo(newIds(request), request.original, after, rates.main));
    }

    /** One set of parts, also if a part is split again. A new expense in one piece is no split. */
    @Nullable
    private static UUID linkFor(RowsRequest request) {
        if (!request.isSplit || request.rows.size() < 2) return null;
        UUID link = request.original == null ? null : request.original.expense.splitId;
        return link != null ? link : UUID.randomUUID();
    }

    /**
     * An expense of the request as the database gets it. Not through {@code settle} of the repository,
     * which would make every rate the latest one.
     */
    private Expense toStore(RowsRequest request, Expense expense, @Nullable UUID link, Rates rates)
        throws Rates.MissingException {
        Expense original = request.original == null ? null : request.original.expense;
        Expense clean = mWithExistingLabels.apply(ExpenseRepository.withCleanNote(
            expense.withSplit(link).restoredTo(request.groupId),
            isOriginal(request, expense) ? original.note : null));
        // Every part has the rate of the original, whatever the request says; one in the currency of
        // the app needs none.
        if (original != null || clean.currency.equals(rates.main)) {
            clean = clean.withCurrency(clean.currency, null, null);
        }
        return clean.settled(rates, original);
    }

    // Undo

    /**
     * Moves what was added to the trash, and gives the expense that was split everything back.
     *
     * @return false if that expense is not as the split has left it; then nothing is changed
     */
    boolean undo(@NonNull RowsUndo undo, @NonNull LocalDateTime now) {
        if (undo.before != null) {
            UUID id = undo.before.expense.id;
            // In another currency of the app, the worth from before would be wrong.
            if (!undo.mainCurrency.equals(mCurrencies.rates().main)
                || !Objects.equals(undo.after, stored(id))) {
                return false;
            }
            mDao.updateExpense(mWithExistingLabels.apply(undo.before.expense));
            mPhotos.assign(id, undo.before.photoIds);
            mTags.restore(id, undo.before.tagIds);
        }
        mDao.trashExpenses(mDao.activeAmong(undo.addedIds), now);
        return true;
    }
}
