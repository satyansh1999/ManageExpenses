package androidsamples.java.ManageExpenses;

import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Several expenses while the user types them, one below the other: the rules for new, removed and
 * empty rows, for the receipt that they share, and for what is saved. Knows nothing of views. All
 * texts are in here with every key, so the fields on the screen only show the row that is open.
 *
 * <p>The view model keeps it in its saved state; see {@link #toBundle}. Call {@link #discardPhotos}
 * when the screen closes for good.
 */
final class RowsDraft {
    static final int MAX_ROWS = 30;

    private static final String ROWS = "rows";
    private static final String OPEN = "open";
    private static final String RECEIPT = "receipt";
    private static final String LEFT_OVER = "left_over";

    private static final String ID = "id";
    private static final String TITLE = "title";
    private static final String AMOUNT = "amount";
    private static final String RATE = "rate";
    private static final String NOTE = "note";
    private static final String NOTE_OPEN = "note_open";
    private static final String DATE = "date";
    private static final String LABELS = "labels";
    private static final String CURRENCY = "currency";
    private static final String PHOTOS = "photos";
    private static final String MARKED = "marked";
    private static final String WANTS_RECEIPT = "wants_receipt";

    /** One expense. Its id is fixed from the start, so that saving twice adds it once. */
    static final class Row {
        @NonNull final UUID id;
        /** The texts of the fields, as they are typed. */
        @NonNull String title = "";
        @NonNull String amount = "";
        @NonNull String rate = "";
        @NonNull String note = "";
        boolean noteOpen;
        @NonNull final LabelChoice labels;
        @NonNull final CurrencyChoice currency;
        @NonNull final EditedPhotos photos;
        /** Null only in the first row, until the group is known. */
        @Nullable private LocalDateTime mDate;
        /** Whether Save was refused because of it, and it has not been right since. */
        private boolean mMarked;
        /** Whether it has the receipt, as long as there is one. */
        private boolean mWantsReceipt = true;

        private Row(PhotoStore store, CurrencyChoice currency) {
            id = UUID.randomUUID();
            labels = LabelChoice.forOne(null, null);
            this.currency = currency;
            photos = new EditedPhotos(store);
            photos.start(Collections.emptyList());
        }

        private Row(PhotoStore store, Bundle saved) {
            id = UUID.fromString(saved.getString(ID));
            title = saved.getString(TITLE, "");
            amount = saved.getString(AMOUNT, "");
            rate = saved.getString(RATE, "");
            note = saved.getString(NOTE, "");
            noteOpen = saved.getBoolean(NOTE_OPEN);
            String date = saved.getString(DATE);
            mDate = date == null ? null : LocalDateTime.parse(date);
            labels = new LabelChoice(Objects.requireNonNull(saved.getBundle(LABELS)));
            currency = new CurrencyChoice(saved.getBundle(CURRENCY));
            photos = new EditedPhotos(store, Objects.requireNonNull(saved.getBundle(PHOTOS)));
            mMarked = saved.getBoolean(MARKED);
            mWantsReceipt = saved.getBoolean(WANTS_RECEIPT);
        }

        private Bundle toBundle() {
            Bundle bundle = new Bundle();
            bundle.putString(ID, id.toString());
            bundle.putString(TITLE, title);
            bundle.putString(AMOUNT, amount);
            bundle.putString(RATE, rate);
            bundle.putString(NOTE, note);
            bundle.putBoolean(NOTE_OPEN, noteOpen);
            bundle.putString(DATE, mDate == null ? null : mDate.toString());
            bundle.putBundle(LABELS, labels.toBundle());
            bundle.putBundle(CURRENCY, currency.toBundle());
            bundle.putBundle(PHOTOS, photos.toBundle());
            bundle.putBoolean(MARKED, mMarked);
            bundle.putBoolean(WANTS_RECEIPT, mWantsReceipt);
            return bundle;
        }

        /** Null only until the group is known. */
        @Nullable
        LocalDateTime date() {
            return mDate;
        }

        /** Changes the day and keeps the time, which decides the order of the rows once saved. */
        void setDay(@NonNull LocalDate day) {
            if (mDate != null) mDate = day.atTime(mDate.toLocalTime());
        }

        boolean isMarked() {
            return mMarked;
        }

        /** Whether there is nothing to save. What a new row copies does not count, nor a receipt. */
        boolean isEmpty() {
            return title.trim().isEmpty() && amount.trim().isEmpty() && note.trim().isEmpty()
                && labels.category() == null && labels.type() == null && photos.count() == 0;
        }

        /** Whether this photo is one of its own, or was one until the user removed it here. */
        private boolean knowsPhoto(@Nullable UUID photo) {
            for (EditedPhotos.Item item : Objects.requireNonNull(photos.items().getValue())) {
                if (item.id.equals(photo)) return true;
            }
            return false;
        }
    }

    private final PhotoStore mStore;
    private final List<Row> mRows = new ArrayList<>();
    @Nullable private Row mOpen;
    private final SharedReceipt mReceipt;
    private final MutableLiveData<Integer> mPhotoChanges = new MutableLiveData<>(0);
    /** Null until the database has answered. */
    @Nullable private Rates mRates;

    /** The row that was removed last, as long as it can come back. */
    @Nullable private Row mRemoved;
    private int mRemovedIndex;
    /** The empty row that came in its place because it was the only one. */
    @Nullable private Row mReplacement;

    /** @param saved from {@link #toBundle}, or null to start with one empty row, which is open */
    RowsDraft(@NonNull PhotoStore store, @Nullable Bundle saved) {
        mStore = store;
        mReceipt = new SharedReceipt(store, saved == null ? null : saved.getBundle(RECEIPT),
            this::onReceiptArrived);
        mReceipt.photos().items().observeForever(items -> onPhotosChanged());
        if (saved == null) {
            Row first = new Row(store, new CurrencyChoice(null));
            insert(0, first);
            mOpen = first;
            return;
        }
        for (Bundle row : bundles(saved, ROWS)) insert(mRows.size(), new Row(store, row));
        int open = saved.getInt(OPEN);
        mOpen = open == -1 ? null : mRows.get(open);
        // The row that had just been removed cannot come back any more.
        Bundle leftOver = saved.getBundle(LEFT_OVER);
        if (leftOver != null) new EditedPhotos(store, leftOver).discardNew();
    }

    @SuppressWarnings("deprecation") // the new method needs Android 13
    private static List<Bundle> bundles(Bundle saved, String key) {
        return Objects.requireNonNull(saved.getParcelableArrayList(key));
    }

    @NonNull
    Bundle toBundle() {
        ArrayList<Bundle> rows = new ArrayList<>();
        for (Row row : mRows) rows.add(row.toBundle());
        Bundle bundle = new Bundle();
        bundle.putParcelableArrayList(ROWS, rows);
        bundle.putInt(OPEN, mRows.indexOf(mOpen));
        bundle.putBundle(RECEIPT, mReceipt.toBundle());
        if (mRemoved != null) bundle.putBundle(LEFT_OVER, mRemoved.photos.toBundle());
        return bundle;
    }

    // Rows

    /** At least one. */
    @NonNull
    List<Row> rows() {
        return Collections.unmodifiableList(mRows);
    }

    @Nullable
    Row find(@Nullable UUID id) {
        for (Row row : mRows) if (row.id.equals(id)) return row;
        return mRemoved != null && mRemoved.id.equals(id) ? mRemoved : null;
    }

    /** Counts from 1. */
    int numberOf(@NonNull Row row) {
        return mRows.indexOf(row) + 1;
    }

    boolean isLast(@NonNull Row row) {
        return row == mRows.get(mRows.size() - 1);
    }

    /** Null if all are closed. */
    @Nullable
    Row open() {
        return mOpen;
    }

    /** Opens a row, and closes the one that was open. Never fails, whatever is in that one. */
    void open(@Nullable Row row) {
        if (mOpen != null && mOpen != row) unmarkIfRight(mOpen);
        mOpen = row;
    }

    /**
     * Gives the first row its date, once the group is known.
     *
     * @param start that of a new expense in this group; see {@link Months#dateForNewExpense}
     */
    void start(@NonNull LocalDateTime start) {
        if (mRows.get(0).mDate == null) mRows.get(0).mDate = start;
    }

    boolean isFull() {
        return mRows.size() >= MAX_ROWS;
    }

    boolean canAdd() {
        return !isFull() && mRows.get(mRows.size() - 1).mDate != null;
    }

    /**
     * Opens a new row at the end, with the date, the currency and the rate of the last one. If the
     * last one is still empty, that one opens instead.
     */
    void add() {
        if (!canAdd()) return;
        Row last = mRows.get(mRows.size() - 1);
        if (last.isEmpty()) {
            open(last);
            return;
        }
        Row row = new Row(mStore, last.currency.copyForNextRow(last.rate.trim()));
        row.rate = isForeign(last) ? last.rate.trim() : "";
        row.mDate = after(Objects.requireNonNull(last.mDate));
        insert(mRows.size(), row);
        open(row);
        if (isFull()) forgetRemoved(); // or there could be one too many
    }

    /** A second later, so that the list shows the last row on top. Never on the next day. */
    private static LocalDateTime after(LocalDateTime date) {
        LocalDateTime next = date.plusSeconds(1);
        return next.toLocalDate().equals(date.toLocalDate()) ? next : date;
    }

    private void insert(int index, Row row) {
        mRows.add(index, row);
        if (mReceipt.isActive() && row.mWantsReceipt) giveReceipt(row);
        reservePlace(row);
        if (row.photos.items().hasObservers()) return; // it was here before
        row.photos.items().observeForever(items -> {
            reservePlace(row);
            onPhotosChanged();
        });
    }

    /**
     * Removes a row. No other one opens, unless it was the only one: then there is a new, empty one.
     *
     * @param start as in {@link #start}
     * @return whether it can come back, because there was something in it
     */
    boolean remove(@NonNull Row row, @NonNull LocalDateTime start) {
        int index = mRows.indexOf(row);
        if (index == -1) return false;
        boolean empty = row.isEmpty();
        if (!empty) forgetRemoved();
        mRows.remove(index);
        if (mOpen == row) mOpen = null;
        if (mRows.isEmpty()) {
            Row first = new Row(mStore, new CurrencyChoice(null));
            first.mDate = start;
            insert(0, first);
            mOpen = first;
            if (!empty) mReplacement = first;
        }
        if (empty) {
            row.photos.discardNew();
            return false;
        }
        mRemoved = row;
        mRemovedIndex = index;
        return true;
    }

    /** Brings the row back that was removed last, closed and at its place, if it is still possible. */
    @Nullable
    Row bringBack() {
        Row row = mRemoved;
        if (row == null) return null;
        Row replacement = mReplacement;
        mRemoved = null;
        mReplacement = null;
        if (replacement != null && mRows.size() == 1 && mRows.get(0) == replacement
            && replacement.isEmpty()) {
            mRows.clear();
            if (mOpen == replacement) mOpen = null;
            replacement.photos.discardNew();
        }
        insert(Math.min(mRemovedIndex, mRows.size()), row);
        return row;
    }

    /** The row that was removed last cannot come back from now on. */
    void forgetRemoved() {
        if (mRemoved != null) mRemoved.photos.discardNew();
        mRemoved = null;
        mReplacement = null;
    }

    // Empty, incomplete, right

    void setRates(@NonNull Rates rates) {
        mRates = rates;
    }

    /** Null until the database has answered. */
    @Nullable
    Rates rates() {
        return mRates;
    }

    private boolean isForeign(Row row) {
        return mRates != null && !row.currency.currency(mRates).equals(mRates.main);
    }

    /** What is wrong with it, by the same rules as in the editor of one expense. */
    @NonNull
    ExpenseCheck check(@NonNull Row row) {
        return ExpenseCheck.of(row.title, row.amount, isForeign(row) ? row.rate : null);
    }

    /** How many expenses Save would add: the rows that are not empty. */
    int count() {
        return filled().size();
    }

    private List<Row> filled() {
        List<Row> filled = new ArrayList<>();
        for (Row row : mRows) if (!row.isEmpty()) filled.add(row);
        return filled;
    }

    /** Marks all rows that keep the others from being saved, and returns them. */
    @NonNull
    List<Row> markIncomplete() {
        List<Row> incomplete = new ArrayList<>();
        for (Row row : mRows) {
            row.mMarked = !row.isEmpty() && !check(row).isRight();
            if (row.mMarked) incomplete.add(row);
        }
        return incomplete;
    }

    private void unmarkIfRight(Row row) {
        if (row.isEmpty() || check(row).isRight()) row.mMarked = false;
    }

    /** Whether something would be lost if the screen closed. */
    boolean hasContent() {
        return count() > 0 || mReceipt.isActive() || mReceipt.isAdding();
    }

    /** Whether the date is not one of the days that the group is for. */
    static boolean isOutside(@NonNull Row row, @NonNull ExpenseGroup group) {
        if (row.mDate == null) return false;
        if (group.isMonth()) return !YearMonth.from(row.mDate).equals(group.month);
        LocalDate day = row.mDate.toLocalDate();
        return (group.startDate != null && day.isBefore(group.startDate))
            || (group.endDate != null && day.isAfter(group.endDate));
    }

    // Photos and the receipt

    /** Changes whenever a photo of any row, or the receipt, has been added, removed or copied. */
    @NonNull
    LiveData<Integer> photoChanges() {
        return mPhotoChanges;
    }

    private void onPhotosChanged() {
        Integer count = mPhotoChanges.getValue();
        mPhotoChanges.setValue(count == null ? 1 : count + 1);
    }

    /** Whether a picture is still being copied, for a row or as the receipt. */
    boolean isAddingPhotos() {
        for (Row row : mRows) if (row.photos.isAdding()) return true;
        return mReceipt.isAdding();
    }

    @NonNull
    SharedReceipt receipt() {
        return mReceipt;
    }

    private void onReceiptArrived(boolean replaces) {
        for (Row row : mRows) {
            if (!replaces) row.mWantsReceipt = true;
            giveReceipt(row);
            reservePlace(row);
        }
    }

    /** Takes it back from a row that wants it but has no room. */
    private void giveReceipt(Row row) {
        if (row.mWantsReceipt && !isOwnReceipt(row)) {
            row.mWantsReceipt = row.photos.count() < PhotoStore.MAX_PER_EXPENSE;
        }
    }

    /** The receipt is one of the five photos that an expense can have. */
    private void reservePlace(Row row) {
        row.photos.setReserved(takesPlace(row) ? 1 : 0);
    }

    private boolean takesPlace(Row row) {
        return mReceipt.isActive() && row.mWantsReceipt && !isOwnReceipt(row);
    }

    /** Whether the expense would be saved with the receipt. */
    boolean hasReceipt(@NonNull Row row) {
        return takesPlace(row)
            || (mReceipt.isActive() && row.photos.idsToSave().contains(mReceipt.id()));
    }

    /** Whether the receipt is a photo of the row itself, so that it is among {@link Row#photos}. */
    private boolean isOwnReceipt(Row row) {
        return row.knowsPhoto(mReceipt.id());
    }

    /** How many photos the expense would be saved with. */
    int countPhotos(@NonNull Row row) {
        return row.photos.count() + (takesPlace(row) ? 1 : 0);
    }

    /** Whether the row shows it after its own photos, maybe as one that was removed there. */
    boolean showsReceipt(@NonNull Row row) {
        return takesPlace(row) || (mReceipt.isActive() && !isOwnReceipt(row)
            && row.photos.room() > 0);
    }

    /** Whether it has five photos of its own, so that the receipt cannot be added. */
    boolean hasNoRoomForReceipt(@NonNull Row row) {
        return mReceipt.isActive() && !hasReceipt(row) && !showsReceipt(row)
            && !isOwnReceipt(row);
    }

    /** Takes the receipt away from one row, or puts it back if there is room. */
    void setReceipt(@NonNull Row row, boolean attached) {
        row.mWantsReceipt = attached;
        if (mReceipt.isActive()) giveReceipt(row);
        reservePlace(row);
    }

    /** Takes it away from all rows. */
    void removeReceipt() {
        mReceipt.remove();
        for (Row row : mRows) reservePlace(row);
    }

    /** Gives it back to the rows that had it. */
    void bringBackReceipt() {
        mReceipt.bringBack();
        for (Row row : mRows) {
            giveReceipt(row);
            reservePlace(row);
        }
    }

    /** Of the rows that are not empty, those with the receipt. */
    int countWithReceipt() {
        int count = 0;
        for (Row row : filled()) if (hasReceipt(row)) count++;
        return count;
    }

    /** Of the rows that are not empty, those without room for the receipt. */
    int countWithoutRoom() {
        int count = 0;
        for (Row row : filled()) if (hasNoRoomForReceipt(row)) count++;
        return count;
    }

    /** Deletes all new photos that no expense has by now. */
    void discardPhotos() {
        forgetRemoved();
        for (Row row : mRows) row.photos.discardNew();
        mReceipt.photos().discardNew();
    }

    // Saving

    /**
     * What to save: all rows that are not empty, which must be right, and the rates must be known.
     * Every row gets the rate that its field shows, whatever the others have.
     */
    @NonNull
    RowsRequest toRequest(@NonNull UUID groupId) {
        Rates rates = Objects.requireNonNull(mRates);
        List<RowsRequest.Row> rows = new ArrayList<>();
        for (Row row : filled()) {
            String rate = row.rate.trim();
            Expense expense = new Expense(row.id, groupId, row.title.trim(),
                Objects.requireNonNull(row.mDate), Objects.requireNonNull(check(row).amountMinor),
                row.labels.category(), row.labels.type())
                .withNote(row.note)
                .withCurrency(row.currency.currency(rates), row.currency.rateForRow(rates, rate),
                    rates.main);
            rows.add(new RowsRequest.Row(expense, row.photos.idsToSave(), hasReceipt(row),
                isForeign(row) && row.currency.isRateByHand(rate)));
        }
        return new RowsRequest(groupId, rows, mReceipt.isActive() ? mReceipt.id() : null, false, null);
    }
}
