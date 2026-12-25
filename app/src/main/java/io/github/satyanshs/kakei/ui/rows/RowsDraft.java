package io.github.satyanshs.kakei.ui.rows;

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
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import io.github.satyanshs.kakei.data.model.Expense;
import io.github.satyanshs.kakei.data.model.ExpenseGroup;
import io.github.satyanshs.kakei.data.model.StoredExpense;
import io.github.satyanshs.kakei.data.repository.PhotoStore;
import io.github.satyanshs.kakei.data.repository.RowsRequest;
import io.github.satyanshs.kakei.logic.money.Calculator;
import io.github.satyanshs.kakei.logic.money.ExpenseCheck;
import io.github.satyanshs.kakei.logic.money.Money;
import io.github.satyanshs.kakei.logic.money.Rates;
import io.github.satyanshs.kakei.logic.money.SplitBill;
import io.github.satyanshs.kakei.logic.tags.TagInput;
import io.github.satyanshs.kakei.logic.tags.TagNames;
import io.github.satyanshs.kakei.logic.tags.Tags;
import io.github.satyanshs.kakei.logic.time.Months;
import io.github.satyanshs.kakei.ui.editor.CurrencyChoice;
import io.github.satyanshs.kakei.ui.editor.EditedTags;
import io.github.satyanshs.kakei.ui.editor.LabelChoice;
import io.github.satyanshs.kakei.ui.photos.EditedPhotos;

/**
 * Several expenses while the user types them, one below the other: the rules for new, removed and
 * empty rows, for the receipt that they share, and for what is saved. Knows nothing of views. All
 * texts are in here with every key, so the fields on the screen only show the row that is open.
 *
 * <p>The rows can also be the parts of one expense that is split. Then there is a {@link BillDraft},
 * which says what they have to add up to.
 *
 * <p>The view model keeps it in its saved state; see {@link #toBundle}. Call {@link #discardPhotos}
 * when the screen closes for good.
 */
public final class RowsDraft {
    public static final int MAX_ROWS = 30;

    private static final String ROWS = "rows";
    private static final String OPEN = "open";
    private static final String RECEIPT = "receipt";
    private static final String LEFT_OVER = "left_over";
    private static final String BILL = "bill";
    private static final String FLEXIBLE = "flexible";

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
    private static final String START_TITLE = "start_title";
    private static final String IS_ORIGINAL = "is_original";
    private static final String TAGS = "tags";
    private static final String START_TAGS = "start_tags";

    /** Why the parts of a split cannot be saved, although nothing is wrong with any of them. */
    public enum Refusal {
        /** Some of the total is not in any part. */
        LEFT,
        TOO_MUCH,
        /** An expense that is saved already would stay in one piece. */
        ONE_PART
    }

    /** One expense. Its id is fixed from the start, so that saving twice adds it once. */
    public static final class Row {
        @NonNull public final UUID id;
        /** The texts of the fields, as they are typed. */
        @NonNull public String title = "";
        @NonNull public String amount = "";
        @NonNull public String rate = "";
        @NonNull String note = "";
        boolean noteOpen;
        @NonNull final LabelChoice labels;
        @NonNull public final CurrencyChoice currency;
        @NonNull final EditedPhotos photos;
        /** Those that it is saved with, and what is in the field for them. */
        @NonNull final EditedTags tags;
        /** What the app has put in as the tags, as {@link #mStartTitle} for the title. */
        @NonNull private List<TagInput> mStartTags = Collections.emptyList();
        /** Null only in the first row, until the group is known. */
        @Nullable private LocalDateTime mDate;
        /** Whether Save was refused because of it, and it has not been right since. */
        private boolean mMarked;
        /** Whether it has the receipt, as long as there is one. */
        private boolean mWantsReceipt = true;
        /** What the app has put in as the title. As long as it is that, the user has typed none. */
        @NonNull private String mStartTitle = "";
        /** Whether it is the saved expense that is being split. */
        private boolean mIsOriginal;

        private Row(PhotoStore store, CurrencyChoice currency) {
            id = UUID.randomUUID();
            labels = LabelChoice.forOne(null, null);
            this.currency = currency;
            photos = new EditedPhotos(store);
            photos.start(Collections.emptyList());
            tags = new EditedTags();
        }

        /** For the first part of an expense that is split. */
        private Row(UUID id, LabelChoice labels, EditedPhotos photos) {
            this.id = id;
            this.labels = labels;
            this.photos = photos;
            currency = new CurrencyChoice(null); // the bill has the one that counts
            tags = new EditedTags();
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
            mStartTitle = saved.getString(START_TITLE, "");
            mIsOriginal = saved.getBoolean(IS_ORIGINAL);
            tags = new EditedTags(saved.getBundle(TAGS));
            mStartTags = TagInput.fromStrings(saved.getStringArrayList(START_TAGS));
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
            bundle.putString(START_TITLE, mStartTitle);
            bundle.putBoolean(IS_ORIGINAL, mIsOriginal);
            bundle.putBundle(TAGS, tags.toBundle());
            bundle.putStringArrayList(START_TAGS, TagInput.toStrings(mStartTags));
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

        /** Whether it is the saved expense that is split. It cannot be removed, and is never empty. */
        boolean isOriginal() {
            return mIsOriginal;
        }

        /** In the order in which they were chosen. */
        @NonNull
        List<TagInput> tags() {
            return tags.inputs();
        }

        void setTags(@NonNull List<TagInput> tags) {
            this.tags.set(tags);
        }

        /** Whether they are the ones that a new part starts with, in whatever order. */
        private boolean hasStartTags() {
            return hasTags(mStartTags);
        }

        /** Whether it has exactly these, and nothing is typed that would become another one. */
        private boolean hasTags(List<TagInput> expected) {
            return TagNames.clean(tags.text()).isEmpty()
                && new HashSet<>(tags()).equals(new HashSet<>(expected));
        }

        /** Whether the title is the one that a new part starts with. */
        boolean hasStartTitle() {
            return !mStartTitle.isEmpty() && title.trim().equals(mStartTitle);
        }

        /** Whether there is nothing to save. What a new row copies does not count, nor a receipt. */
        boolean isEmpty() {
            return !mIsOriginal && (title.trim().isEmpty() || hasStartTitle())
                && amount.trim().isEmpty() && note.trim().isEmpty()
                && labels.category() == null && labels.type() == null && photos.count() == 0
                && hasStartTags();
        }

        /** Whether this photo is one of its own, or was one until the user removed it here. */
        private boolean knowsPhoto(@Nullable UUID photo) {
            for (EditedPhotos.Item item : Objects.requireNonNull(photos.items().getValue())) {
                if (item.id.equals(photo)) return true;
            }
            return false;
        }
    }

    /** Whether the rows are parts of one expense, and not expenses of their own. */
    public final boolean isSplit;
    /** What the parts divide. Null for no split, and until the expense to be split is loaded. */
    @Nullable private BillDraft mBill;
    /** What the expense that is split says about being flexible. All parts say the same. */
    @Nullable private Boolean mFlexible;
    private final PhotoStore mStore;
    private final List<Row> mRows = new ArrayList<>();
    @Nullable private Row mOpen;
    private final SharedReceipt mReceipt;
    private final MutableLiveData<Integer> mPhotoChanges = new MutableLiveData<>(0);
    /** Null until the database has answered. */
    @Nullable private Rates mRates;
    /** Null until the database has answered. */
    @Nullable private Tags mTags;

    /** The row that was removed last, as long as it can come back. */
    @Nullable private Row mRemoved;
    private int mRemovedIndex;
    /** The empty row that came in its place because it was the only one. */
    @Nullable private Row mReplacement;

    /** @param saved from {@link #toBundle}, or null to start with one empty row, which is open */
    public RowsDraft(@NonNull PhotoStore store, @Nullable Bundle saved) {
        this(store, saved, false);
    }

    /** @param isSplit whether one of {@link #startSplit} follows, unless it is in the saved state */
    public RowsDraft(@NonNull PhotoStore store, @Nullable Bundle saved, boolean isSplit) {
        this.isSplit = isSplit;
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
        Bundle bill = saved.getBundle(BILL);
        if (bill != null) mBill = new BillDraft(bill);
        if (saved.containsKey(FLEXIBLE)) mFlexible = saved.getBoolean(FLEXIBLE);
        for (Bundle row : bundles(saved, ROWS)) insert(mRows.size(), new Row(store, row));
        int open = saved.getInt(OPEN);
        mOpen = open == -1 ? null : mRows.get(open);
        // The row that had just been removed cannot come back any more.
        Bundle leftOver = saved.getBundle(LEFT_OVER);
        if (leftOver != null) discard(new EditedPhotos(store, leftOver));
    }

    @SuppressWarnings("deprecation") // the new method needs Android 13
    private static List<Bundle> bundles(Bundle saved, String key) {
        return Objects.requireNonNull(saved.getParcelableArrayList(key));
    }

    @NonNull
    public Bundle toBundle() {
        ArrayList<Bundle> rows = new ArrayList<>();
        for (Row row : mRows) rows.add(row.toBundle());
        Bundle bundle = new Bundle();
        bundle.putParcelableArrayList(ROWS, rows);
        bundle.putInt(OPEN, mRows.indexOf(mOpen));
        bundle.putBundle(RECEIPT, mReceipt.toBundle());
        bundle.putBundle(BILL, mBill == null ? null : mBill.toBundle());
        if (mFlexible != null) bundle.putBoolean(FLEXIBLE, mFlexible);
        if (mRemoved != null) bundle.putBundle(LEFT_OVER, mRemoved.photos.toBundle());
        return bundle;
    }

    // Rows

    /** At least one. */
    @NonNull
    public List<Row> rows() {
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
    public Row open() {
        return mOpen;
    }

    /** Opens a row, and closes the one that was open. Never fails, whatever is in that one. */
    public void open(@Nullable Row row) {
        if (mOpen != null && mOpen != row) {
            finishTags(mOpen); // so that the closed row shows what it will be saved with
            unmarkIfRight(mOpen);
        }
        mOpen = row;
    }

    /**
     * Gives the first row its date, once the group is known.
     *
     * @param start that of a new expense in this group; see {@link Months#dateForNewExpense}
     */
    public void start(@NonNull LocalDateTime start) {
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
    public void add() {
        if (!canAdd()) return;
        if (mOpen != null) finishTags(mOpen); // a new part may take them over
        Row last = mRows.get(mRows.size() - 1);
        if (last.isEmpty()) {
            fillWithRest(last);
            open(last);
            return;
        }
        Row row = new Row(mStore, last.currency.copyForNextRow(last.rate.trim()));
        if (isSplit) {
            row.mStartTitle = mRows.get(0).title.trim();
            row.title = row.mStartTitle;
            // It is the same bill.
            row.mStartTags = mRows.get(0).tags();
            row.setTags(row.mStartTags);
            fillWithRest(row);
        } else {
            row.rate = isForeign(last) ? last.rate.trim() : "";
        }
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
        if (index == -1 || row.mIsOriginal) return false;
        boolean empty = row.isEmpty();
        if (!empty) forgetRemoved();
        mRows.remove(index);
        if (mOpen == row) mOpen = null;
        if (mRows.isEmpty()) {
            Row first = new Row(mStore, new CurrencyChoice(null));
            first.mDate = start;
            insert(0, first);
            mOpen = first;
            // After a double tap on the only row, this is what the second tap has removed.
            if (!empty || mReplacement == row) mReplacement = first;
        }
        if (empty) {
            if (mRemoved != null && index < mRemovedIndex) mRemovedIndex--;
            discard(row.photos);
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
        if (mRemoved != null) discard(mRemoved.photos);
        mRemoved = null;
        mReplacement = null;
    }

    /** Deletes the new photos of a row that is gone, except one that the others have as receipt. */
    private void discard(EditedPhotos photos) {
        mReceipt.takeOverFrom(photos);
        photos.discardNew();
    }

    // The bill of a split

    /** Null for no split, and until the expense to be split is loaded. */
    @Nullable
    public BillDraft bill() {
        return mBill;
    }

    /** Splits an expense that is saved: it is the first part, and has the whole amount at first. */
    public void startSplit(@NonNull StoredExpense original) {
        Expense expense = original.expense;
        EditedPhotos photos = new EditedPhotos(mStore);
        photos.start(original.photoIds);
        Row first =
            new Row(expense.id, LabelChoice.forOne(expense.categoryId, expense.typeId), photos);
        first.mIsOriginal = true;
        first.title = expense.title;
        first.note = expense.note == null ? "" : expense.note;
        first.noteOpen = expense.hasNote();
        first.mDate = expense.date;
        first.setTags(TagInput.existing(original.tagIds));
        mFlexible = expense.flexible;
        startSplit(new BillDraft(original), first);
    }

    /** Splits an expense that is not saved yet, from its editor. */
    public void startSplit(@NonNull SplitStart start) {
        Row first = new Row(start.id, new LabelChoice(start.labels),
            new EditedPhotos(mStore, start.photos));
        first.title = start.title;
        first.note = start.note == null ? "" : start.note;
        first.noteOpen = start.note != null;
        first.mDate = start.date;
        first.setTags(start.tags);
        mFlexible = start.flexible;
        startSplit(
            new BillDraft(start.amount, start.rate, new CurrencyChoice(start.currency)), first);
    }

    private void startSplit(BillDraft bill, Row first) {
        mBill = bill;
        if (mRates != null) bill.onRates(mRates);
        long total = bill.totalMinor();
        first.amount = total == 0 ? "" : Money.format(total);
        mRows.remove(0).photos.discardNew(); // the empty one, which was there for the time being
        insert(0, first);
        mOpen = first;
    }

    /**
     * Changes the bill of a new expense. The rows stay as they are, but if there is only one, without
     * an amount, it gets the whole total.
     *
     * @return that row, or null
     */
    @Nullable
    Row changeBill(@NonNull String amount, @NonNull String rate, @NonNull CurrencyChoice currency) {
        if (mBill == null) return null;
        mBill.change(amount, rate, currency);
        if (mRates != null) mBill.onRates(mRates);
        Row first = mRows.get(0);
        if (mRows.size() > 1 || !first.amount.trim().isEmpty() || mBill.totalMinor() == 0) return null;
        first.amount = Money.format(mBill.totalMinor());
        return first;
    }

    /** Whether a split has all it needs besides its parts: a total, and the rate if it needs one. */
    public boolean isBillRight() {
        return !isSplit || (mBill != null && mRates != null && mBill.isRight(mRates));
    }

    /** How far the bill has been divided by now. Nothing is left as long as there is no bill. */
    @NonNull
    public SplitBill divided() {
        List<String> amounts = new ArrayList<>();
        for (Row row : mRows) amounts.add(row.amount);
        return new SplitBill(mBill == null ? 0 : mBill.totalMinor(), amounts);
    }

    private void fillWithRest(Row row) {
        if (mBill == null || !row.amount.trim().isEmpty()) return;
        Long rest = divided().amountForNewRow();
        if (rest != null) row.amount = Money.format(rest);
    }

    /** Whether the row can have all that the others leave of the total. */
    public boolean canTakeRest(@NonNull Row row) {
        return mBill != null && mBill.totalMinor() != 0
            && divided().restFor(mRows.indexOf(row)) != null;
    }

    /** Gives a row all that the others leave of the total, if that is possible. */
    public void takeRest(@NonNull Row row) {
        Long rest = mBill == null || mBill.totalMinor() == 0
            ? null : divided().restFor(mRows.indexOf(row));
        if (rest != null) row.amount = Money.format(rest);
    }

    /** What keeps the parts from being saved once each of them is right; null for nothing. */
    @Nullable
    public Refusal refusal() {
        if (mBill == null) return null;
        switch (divided().state) {
            case LEFT:
                return Refusal.LEFT;
            case TOO_MUCH:
                return Refusal.TOO_MUCH;
            default:
                return mBill.isFixed() && count() < 2 ? Refusal.ONE_PART : null;
        }
    }

    /** Whether anything about the saved expense itself is not as it was. */
    private boolean isOriginalChanged(StoredExpense original) {
        Row row = mRows.get(0);
        Expense expense = original.expense;
        Calculator.Result amount = Calculator.evaluate(row.amount);
        return !row.title.trim().equals(expense.title.trim())
            || amount.status != Calculator.Status.OK || amount.amountMinor != expense.amountMinor
            || !row.note.trim().equals(expense.note == null ? "" : expense.note.trim())
            || !Objects.equals(row.labels.category(), expense.categoryId)
            || !Objects.equals(row.labels.type(), expense.typeId)
            || !expense.date.equals(row.mDate) || !row.photos.changes().isEmpty()
            || !row.hasTags(TagInput.existing(original.tagIds));
    }

    // Empty, incomplete, right

    public void setRates(@NonNull Rates rates) {
        mRates = rates;
        if (mBill != null) mBill.onRates(rates);
    }

    /** Null until the database has answered. */
    @Nullable
    public Rates rates() {
        return mRates;
    }

    void setTags(@NonNull Tags tags) {
        mTags = tags;
    }

    /** Whether the database has answered. */
    boolean knowsTags() {
        return mTags != null;
    }

    private Tags allTags() {
        return mTags == null ? Tags.NONE : mTags;
    }

    /** Text that is still in the field for tags becomes tags, if it can. */
    private void finishTags(Row row) {
        if (mTags != null) row.tags.finish(mTags);
    }

    /** Why the text in the field for tags cannot become a tag; null if it can, or there is none. */
    @Nullable
    EditedTags.Problem tagProblem(@NonNull Row row) {
        return row.tags.problem(allTags());
    }

    /** That of the bill, if the row is a part of one. */
    @NonNull
    CurrencyChoice currencyOf(@NonNull Row row) {
        return mBill == null ? row.currency : mBill.currency();
    }

    private String rateOf(Row row) {
        return mBill == null ? row.rate.trim() : mBill.rate();
    }

    private boolean isForeign(Row row) {
        return mRates != null && !currencyOf(row).currency(mRates).equals(mRates.main);
    }

    /** What is wrong with it, by the same rules as in the editor of one expense. */
    @NonNull
    ExpenseCheck check(@NonNull Row row) {
        if (mBill != null) {
            // Without a rate, or with a wrong one, it is the bill that is wrong, and not each part.
            boolean hasRate = isForeign(row) && Rates.parseTyped(mBill.rate()) != null;
            return ExpenseCheck.of(row.title, allowedTitle(row), row.amount, null,
                hasRate ? mBill.rate() : null);
        }
        return ExpenseCheck.of(row.title, row.amount, isForeign(row) ? row.rate : null);
    }

    private boolean isRight(Row row) {
        return check(row).isRight() && tagProblem(row) == null;
    }

    /** The title of an old expense, which may stay as it is, however short or long; else null. */
    @Nullable
    String allowedTitle(@NonNull Row row) {
        return row.mIsOriginal && mBill != null && mBill.original != null
            ? mBill.original.expense.title : null;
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
    public List<Row> markIncomplete() {
        List<Row> incomplete = new ArrayList<>();
        for (Row row : mRows) {
            finishTags(row);
            row.mMarked = !row.isEmpty() && !isRight(row);
            if (row.mMarked) incomplete.add(row);
        }
        return incomplete;
    }

    /** How many of those that were marked are still not right. */
    int countIncomplete() {
        int count = 0;
        for (Row row : mRows) if (row.mMarked && !row.isEmpty() && !isRight(row)) count++;
        return count;
    }

    private void unmarkIfRight(Row row) {
        if (row.isEmpty() || isRight(row)) row.mMarked = false;
    }

    /** Whether something would be lost if the screen closed. */
    boolean hasContent() {
        if (mBill != null && mBill.original != null) {
            return count() > 1 || isOriginalChanged(mBill.original) || mReceipt.isActive()
                || mReceipt.isAdding();
        }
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
    public boolean isAddingPhotos() {
        for (Row row : mRows) if (row.photos.isAdding()) return true;
        return mReceipt.isAdding();
    }

    @NonNull
    public SharedReceipt receipt() {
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
    public void setReceipt(@NonNull Row row, boolean attached) {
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
        for (Row row : mRows) discard(row.photos);
        mReceipt.photos().discardNew();
    }

    // Saving

    /**
     * What to save: all rows that are not empty, which must be right, and the rates must be known.
     * Every row gets the rate that its field shows, whatever the others have.
     */
    @NonNull
    public RowsRequest toRequest(@NonNull UUID groupId) {
        Rates rates = Objects.requireNonNull(mRates);
        List<RowsRequest.Row> rows = new ArrayList<>();
        boolean isFixed = mBill != null && mBill.isFixed(); // its rate counts, whatever is said here
        for (Row row : filled()) {
            String rate = rateOf(row);
            CurrencyChoice currency = currencyOf(row);
            Expense expense = new Expense(row.id, groupId, row.title.trim(),
                Objects.requireNonNull(row.mDate), Objects.requireNonNull(check(row).amountMinor),
                row.labels.category(), row.labels.type())
                .withNote(row.note)
                .withFlexible(mFlexible)
                .withCurrency(currency.currency(rates),
                    isFixed ? null : currency.rateForRow(rates, rate), isFixed ? null : rates.main);
            rows.add(new RowsRequest.Row(expense, row.photos.idsToSave(), hasReceipt(row),
                !isFixed && isForeign(row) && currency.isRateByHand(rate), row.tags()));
        }
        // A new expense in one piece is one like any other.
        return new RowsRequest(groupId, rows, mReceipt.isActive() ? mReceipt.id() : null,
            isSplit && (isFixed || rows.size() > 1), mBill == null ? null : mBill.original);
    }
}
