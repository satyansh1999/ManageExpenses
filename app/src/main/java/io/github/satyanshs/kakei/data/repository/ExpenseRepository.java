package io.github.satyanshs.kakei.data.repository;

import android.content.Context;
import android.content.SharedPreferences;
import android.database.sqlite.SQLiteFullException;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.system.ErrnoException;
import android.system.OsConstants;
import android.util.Log;

import androidx.annotation.MainThread;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.annotation.VisibleForTesting;
import androidx.annotation.WorkerThread;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.Transformations;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Function;
import java.util.function.Supplier;

import io.github.satyanshs.kakei.R;
import io.github.satyanshs.kakei.Upkeep;
import io.github.satyanshs.kakei.data.backup.BackupCrypto;
import io.github.satyanshs.kakei.data.backup.BackupJob;
import io.github.satyanshs.kakei.data.backup.BackupResult;
import io.github.satyanshs.kakei.data.backup.CsvBackup;
import io.github.satyanshs.kakei.data.backup.FileTags;
import io.github.satyanshs.kakei.data.backup.ImportPlan;
import io.github.satyanshs.kakei.data.backup.SettingsBackup;
import io.github.satyanshs.kakei.data.backup.UriFile;
import io.github.satyanshs.kakei.data.database.CurrencyDao;
import io.github.satyanshs.kakei.data.database.ExpenseDao;
import io.github.satyanshs.kakei.data.database.ExpenseDatabase;
import io.github.satyanshs.kakei.data.database.LegacyMigration;
import io.github.satyanshs.kakei.data.database.TagDao;
import io.github.satyanshs.kakei.data.model.Category;
import io.github.satyanshs.kakei.data.model.CurrencyRate;
import io.github.satyanshs.kakei.data.model.Expense;
import io.github.satyanshs.kakei.data.model.ExpenseGroup;
import io.github.satyanshs.kakei.data.model.ExpenseItem;
import io.github.satyanshs.kakei.data.model.ExpensePhoto;
import io.github.satyanshs.kakei.data.model.ExpenseTag;
import io.github.satyanshs.kakei.data.model.GroupSummary;
import io.github.satyanshs.kakei.data.model.ImportRow;
import io.github.satyanshs.kakei.data.model.PartCount;
import io.github.satyanshs.kakei.data.model.PeriodTotal;
import io.github.satyanshs.kakei.data.model.RecurringItem;
import io.github.satyanshs.kakei.data.model.RecurringRule;
import io.github.satyanshs.kakei.data.model.SavedSearch;
import io.github.satyanshs.kakei.data.model.SpendType;
import io.github.satyanshs.kakei.data.model.StoredExpense;
import io.github.satyanshs.kakei.data.model.Tag;
import io.github.satyanshs.kakei.data.model.TagItem;
import io.github.satyanshs.kakei.data.model.TagUses;
import io.github.satyanshs.kakei.data.model.TitleSuggestion;
import io.github.satyanshs.kakei.data.model.TrashItem;
import io.github.satyanshs.kakei.logic.insights.Comparison;
import io.github.satyanshs.kakei.logic.insights.InsightsChoice;
import io.github.satyanshs.kakei.logic.insights.InsightsData;
import io.github.satyanshs.kakei.logic.insights.InsightsLayout;
import io.github.satyanshs.kakei.logic.money.AppCurrency;
import io.github.satyanshs.kakei.logic.money.Rates;
import io.github.satyanshs.kakei.logic.search.SearchContent;
import io.github.satyanshs.kakei.logic.search.SearchFacts;
import io.github.satyanshs.kakei.logic.search.SearchFilter;
import io.github.satyanshs.kakei.logic.search.SearchResult;
import io.github.satyanshs.kakei.logic.search.SortOrder;
import io.github.satyanshs.kakei.logic.tags.TagInput;
import io.github.satyanshs.kakei.logic.tags.TagNames;
import io.github.satyanshs.kakei.logic.tags.TagSuggestions;
import io.github.satyanshs.kakei.logic.tags.Tags;
import io.github.satyanshs.kakei.logic.text.Texts;
import io.github.satyanshs.kakei.logic.time.Months;
import io.github.satyanshs.kakei.logic.time.Today;

/**
 * The only way the screens reach the data. Call it on the main thread.
 *
 * <p>Lists are {@link LiveData} that follow every change. Changes run one after the other on a
 * background thread, each completely or not at all, and callbacks arrive on the main thread.
 *
 * <p>If a change cannot be written, for example because the storage is full, nothing is changed;
 * {@link Callback#onError} is called instead of {@link Callback#onResult}, and {@link #getFailure}
 * emits the reason. A screen that observes {@link #getFailure} therefore needs {@code onError} only
 * to let the user try again.
 *
 * <p>Nothing here returns or counts what is in the trash, except the methods about the trash.
 */
public class ExpenseRepository {
    /** Receives a result on the main thread. */
    public interface Callback<T> {
        @MainThread
        void onResult(T result);

        /** The change was not made. {@link #getFailure} tells the user. */
        @MainThread
        default void onError(@NonNull Exception error) {}
    }

    /** What an export or import did. Exactly one of the counts or {@link #error} is meaningful. */
    public static final class TransferResult {
        /** Expenses written or added. Counts those that an import brought back from the trash. */
        public final int expenses;
        /** Import only: expenses that were already in the app and were left alone. */
        public final int alreadyPresent;
        /** Import only: rows that could not be read and wait in {@link #getImportRows}. */
        public final int unreadable;
        /** Null on success. On failure nothing was imported. */
        @Nullable public final Exception error;

        public TransferResult(int expenses, int alreadyPresent, int unreadable, @Nullable Exception error) {
            this.expenses = expenses;
            this.alreadyPresent = alreadyPresent;
            this.unreadable = unreadable;
            this.error = error;
        }
    }

    /** SQLite on old Android versions allows no more than 999 values in one statement. */
    private static final int MAX_IDS = 500;

    /** Of how many expenses the categories count for {@link #loadUsualCategories}. */
    private static final int LATEST_FOR_USUAL = 100;

    /** The file and key of what {@link #checkClock} remembers. */
    private static final String TRASH_PREFS = "trash";
    private static final String KEY_CLOCK = "clock";
    /** The last such time that fitted to the one before it. Not there after an update from v6. */
    private static final String KEY_CONFIRMED_CLOCK = "confirmed_clock";
    /** If the clock goes ahead by more days, no recurring expenses are added at first. */
    private static final int MAX_DAYS_AHEAD = 366;

    private static ExpenseRepository sInstance;

    private final Context mContext;
    private final ExpenseDatabase mDatabase;
    private final ExpenseDao mDao;
    private final CurrencyDao mCurrencies;
    private final Supplier<LocalDateTime> mClock;
    /** One thread, so that changes happen in the order in which the user makes them. */
    private final Executor mExecutor = Executors.newSingleThreadExecutor();
    /** For searching and calculating, which must not wait for a long import. */
    private final Executor mReadExecutor = Executors.newSingleThreadExecutor();
    /**
     * For encrypted and automatic backups, one at a time. They can take minutes, and nothing else may
     * wait for them.
     */
    private final ExecutorService mBackupExecutor = Executors.newSingleThreadExecutor();
    private final Handler mMainThread = new Handler(Looper.getMainLooper());
    private final MutableLiveData<Exception> mFailure = new MutableLiveData<>();
    private final PhotoStore mPhotos;
    private final TagStore mTags;
    private final MergedTags mMerged;
    private final RecurringExpenses mRecurring;
    private final RowsSaver mRows;
    private final BackupJob mBackupJob;
    /** Called on a background thread when there may be a rule that needs the background work. */
    private Runnable mOnRulesChanged = () -> {};

    /** Use {@link #getInstance}. For tests, which pass a database in memory and their own time. */
    @VisibleForTesting
    public ExpenseRepository(@NonNull Context context, @NonNull ExpenseDatabase database,
                             @NonNull Supplier<LocalDateTime> clock) {
        mContext = context;
        mDatabase = database;
        mDao = database.expenseDao();
        mCurrencies = database.currencyDao();
        mClock = clock;
        mPhotos = new PhotoStore(context, database.photoDao());
        mTags = new TagStore(database);
        mMerged = new MergedTags(context);
        mRecurring = new RecurringExpenses(database, mTags);
        mRows = new RowsSaver(database, mPhotos, mTags, this::withExistingLabels);
        mBackupJob = new BackupJob(context, database, mPhotos);
    }

    /** Called once, from {@code Application.onCreate}. Also removes what is in the trash too long. */
    public static void init(@NonNull Context context) {
        if (sInstance != null) return;
        Context app = context.getApplicationContext();
        sInstance = new ExpenseRepository(app,
            ExpenseDatabase.builder(app, ExpenseDatabase.FILE_NAME).build(), LocalDateTime::now);
        sInstance.mOnRulesChanged = () -> Upkeep.schedule(app);
        // If the process has ended in the middle of a merge.
        sInstance.mExecutor.execute(sInstance::forgetMergesOfExistingTags);
        sInstance.syncCurrency();
        sInstance.purgeTrash();
        sInstance.deleteUnusedTags();
        sInstance.mPhotos.cleanUp();
        sInstance.mBackupExecutor.execute(sInstance.mBackupJob::deleteLeftovers);
    }

    /** For tests of screens. */
    @VisibleForTesting
    public static void setInstance(@Nullable ExpenseRepository repository) {
        sInstance = repository;
    }

    @NonNull
    public static ExpenseRepository getInstance() {
        if (sInstance == null) throw new IllegalStateException("Call init first");
        return sInstance;
    }

    // Failures

    /**
     * The last change that could not be saved, until {@link #failureShown}. Observe it in one place,
     * the activity, and show {@link #describeFailure}.
     */
    @NonNull
    public LiveData<Exception> getFailure() {
        return mFailure;
    }

    /** Call this once the user has been told, so that a rotation does not tell it again. */
    @MainThread
    public void failureShown() {
        mFailure.setValue(null);
    }

    @StringRes
    public static int describeFailure(@NonNull Exception error) {
        if (error instanceof Rates.MissingException) return R.string.rate_missing;
        return isStorageFull(error) ? R.string.save_failed_storage_full : R.string.save_failed;
    }

    public static boolean isStorageFull(@NonNull Exception error) {
        for (Throwable t = error; t != null; t = t.getCause()) {
            if (t instanceof SQLiteFullException) return true;
            if (t instanceof ErrnoException && ((ErrnoException) t).errno == OsConstants.ENOSPC) {
                return true;
            }
        }
        return false;
    }

    /** To the second, as the database stores it, so that results equal what is loaded later. */
    private LocalDateTime now() {
        return mClock.get().truncatedTo(ChronoUnit.SECONDS);
    }

    /** Makes a change in one transaction and reports the result or the failure. */
    private <T> void change(@NonNull Callback<T> callback, @NonNull Callable<T> work) {
        mExecutor.execute(() -> run(callback, () -> inTransaction(work)));
    }

    private <T> T inTransaction(Callable<T> work) throws Exception {
        return mDatabase.transact(work);
    }

    private <T> void run(Callback<T> callback, Callable<T> work) {
        T result;
        try {
            result = work.call();
        } catch (Exception e) {
            mMainThread.post(() -> {
                mFailure.setValue(e);
                callback.onError(e);
            });
            return;
        }
        deliver(callback, result);
    }

    private <T> void deliver(Callback<T> callback, T result) {
        mMainThread.post(() -> callback.onResult(result));
    }

    // Groups

    /** All groups, newest first. */
    @NonNull
    public LiveData<List<ExpenseGroup>> getGroups() {
        return mDao.observeGroups();
    }

    /**
     * All groups with their totals: first the months, latest first, then the custom groups, newest
     * first.
     */
    @NonNull
    public LiveData<List<GroupSummary>> getGroupSummaries() {
        return mDao.observeGroupSummaries();
    }

    /** One group with its totals. Emits null when it does not exist or has been deleted. */
    @NonNull
    public LiveData<GroupSummary> getGroupSummary(@NonNull UUID id) {
        return mDao.observeGroupSummary(id);
    }

    /** Emits null when the group does not exist or has been deleted. */
    @NonNull
    public LiveData<ExpenseGroup> getGroup(@NonNull UUID id) {
        return mDao.observeGroup(id);
    }

    /** The total of all expenses in the app, in hundredths. */
    @NonNull
    public LiveData<Long> getOverallTotal() {
        return mDao.observeTotal();
    }

    /**
     * The total of all expenses of some days, whatever group they are in.
     *
     * @param from the first day, or null
     * @param until the last day, or null
     */
    @NonNull
    public LiveData<PeriodTotal> getTotalBetween(@Nullable LocalDate from,
                                                 @Nullable LocalDate until) {
        boolean isMonth = from != null && until != null
            && from.getDayOfMonth() == 1 && until.equals(from.plusMonths(1).minusDays(1));
        return mDao.observeTotalBetween(from == null ? null : from.atStartOfDay(),
            until == null ? null : until.plusDays(1).atStartOfDay(),
            isMonth ? YearMonth.from(from) : null);
    }

    // Currencies

    /** The currency of the app, and the latest rate of every other one that is or was in use. */
    @NonNull
    public LiveData<Rates> getRates() {
        return Transformations.map(mCurrencies.observeRows(), Rates::of);
    }

    /**
     * Sets the latest rate of a currency, for expenses that are added from now on. Those that are
     * there keep the rate they were entered with.
     *
     * @param rate what one unit is worth in the currency of the app, from {@link Rates#parse}
     */
    public void saveRate(@NonNull String currency, @NonNull String rate,
                         @NonNull Callback<Boolean> callback) {
        change(callback, () -> {
            mCurrencies.save(mCurrencies.rates().with(currency, rate));
            return true;
        });
    }

    /**
     * Shows all totals in another currency. The amounts stay as they were entered; only what they are
     * worth is worked out again, also in the trash.
     *
     * @param rate what one unit of the new currency is worth in the present one, from {@link
     *     Rates#parse}. Null only if {@link #isEmpty} said that there is nothing to convert
     */
    public void changeCurrency(@NonNull String currency, @Nullable String rate,
                               @NonNull Callback<Boolean> callback) {
        mExecutor.execute(() -> run(callback, () -> {
            try {
                inTransaction(() -> {
                    Rates old = mCurrencies.rates();
                    if (currency.equals(old.main)) return true;
                    String known = rate != null ? rate : old.of(currency);
                    if (known == null && !isEmptyNow()) throw new Rates.MissingException(currency);
                    Rates rates = known != null ? old.withMain(currency, known)
                        : Rates.of(Collections.singletonList(new CurrencyRate(currency, "1", true)));
                    List<Expense> expenses = new ArrayList<>();
                    for (Expense e : mDao.allExpensesAndTrash()) expenses.add(e.revalued(rates));
                    mCurrencies.save(rates);
                    mDao.updateExpenses(expenses);
                    // Before the lists hear of the change, so that they show the right sign.
                    AppCurrency.remember(mContext, currency);
                    return true;
                });
            } catch (Exception e) {
                AppCurrency.remember(mContext, mCurrencies.rates().main);
                throw e;
            }
            return true;
        }));
    }

    /** Whether the app has no amounts at all, not even in the trash. */
    public void isEmpty(@NonNull Callback<Boolean> callback) {
        mExecutor.execute(() -> run(callback, this::isEmptyNow));
    }

    private boolean isEmptyNow() {
        return mDao.countExpenses() == 0 && mDatabase.recurringDao().allRules().isEmpty();
    }

    /** The copy can be out of date if the app was closed at a bad moment. */
    private void syncCurrency() {
        mExecutor.execute(() -> run(done -> {}, () -> {
            AppCurrency.remember(mContext, mCurrencies.rates().main);
            return true;
        }));
    }

    /**
     * Gives an expense its worth in the currency of the app. A rate that the user has just entered
     * becomes the latest one of its currency. Must run in a transaction.
     *
     * @param stored what the database has under this id, or null
     */
    private Expense settle(Expense expense, @Nullable Expense stored) throws Rates.MissingException {
        Rates rates = mCurrencies.rates();
        Expense settled = expense.settled(rates, stored);
        Rates after = expense.rate != null && rates.main.equals(expense.rateCurrency)
            ? rates.with(expense.currency, expense.rate) : rates.knowing(settled);
        if (after != rates) mCurrencies.save(after);
        return settled;
    }

    // Changing groups

    /**
     * Adds the group of a month, named as {@link Months#format} does. {@link Months#nextFree} finds
     * a month to suggest.
     */
    public void addMonthGroup(@NonNull YearMonth month, @NonNull Callback<GroupResult> callback) {
        change(callback, () -> saveMonthGroup(null, month));
    }

    /**
     * Adds a custom group.
     *
     * @param start first day, or null
     * @param end last day, or null
     */
    public void addCustomGroup(@NonNull String name, @Nullable LocalDate start,
                               @Nullable LocalDate end, @NonNull Callback<GroupResult> callback) {
        change(callback, () -> saveCustomGroup(null, name, start, end));
    }

    /**
     * Makes a group the one of a month, whatever it was before. A name that already says this month,
     * such as "March 2026", stays as it is. The expenses stay, with their dates.
     */
    public void changeToMonthGroup(@NonNull UUID id, @NonNull YearMonth month,
                                   @NonNull Callback<GroupResult> callback) {
        change(callback, () -> {
            ExpenseGroup old = mDao.findGroup(id);
            return old == null ? new GroupResult(GroupResult.Status.GONE, null)
                : saveMonthGroup(old, month);
        });
    }

    /** Changes a custom group or makes a month group a custom one. The expenses stay. */
    public void changeToCustomGroup(@NonNull UUID id, @NonNull String name,
                                    @Nullable LocalDate start, @Nullable LocalDate end,
                                    @NonNull Callback<GroupResult> callback) {
        change(callback, () -> {
            ExpenseGroup old = mDao.findGroup(id);
            return old == null ? new GroupResult(GroupResult.Status.GONE, null)
                : saveCustomGroup(old, name, start, end);
        });
    }

    private GroupResult saveMonthGroup(@Nullable ExpenseGroup old, YearMonth month) {
        if (old != null && month.equals(old.month)) {
            return new GroupResult(GroupResult.Status.SAVED, old);
        }
        for (ExpenseGroup other : mDao.allGroups()) {
            if (month.equals(other.month) && (old == null || !other.id.equals(old.id))) {
                return new GroupResult(GroupResult.Status.MONTH_TAKEN, other);
            }
        }
        boolean keepName = old != null && month.equals(Months.recognise(old.name));
        return saveGroup(old, ExpenseGroup.month(idOf(old), keepName ? old.name : Months.format(month),
            createdAt(old), month));
    }

    private GroupResult saveCustomGroup(@Nullable ExpenseGroup old, String name,
                                        @Nullable LocalDate start, @Nullable LocalDate end) {
        String trimmed = name.trim();
        if (trimmed.isEmpty()) return new GroupResult(GroupResult.Status.NAME_MISSING, null);
        if (start != null && end != null && end.isBefore(start)) {
            return new GroupResult(GroupResult.Status.END_BEFORE_START, null);
        }
        return saveGroup(old, ExpenseGroup.custom(idOf(old), trimmed, createdAt(old), start, end));
    }

    private static UUID idOf(@Nullable ExpenseGroup group) {
        return group == null ? UUID.randomUUID() : group.id;
    }

    private LocalDateTime createdAt(@Nullable ExpenseGroup group) {
        return group == null ? now() : group.createdAt;
    }

    private GroupResult saveGroup(@Nullable ExpenseGroup old, ExpenseGroup group) {
        ExpenseGroup other = mDao.findGroupByName(group.name);
        if (other != null && !other.id.equals(group.id)) {
            return new GroupResult(GroupResult.Status.NAME_TAKEN, other);
        }
        if (old == null) mDao.insertGroup(group);
        else mDao.updateGroup(group);
        return new GroupResult(GroupResult.Status.SAVED, group);
    }

    /** Moves a group with its expenses to the trash. */
    public void deleteGroup(@NonNull UUID id, @NonNull Callback<UndoToken> callback) {
        changeTrash(callback, () -> trashGroups(Collections.singletonList(id)));
    }

    /**
     * Moves all groups and expenses to the trash, and pauses all recurring expenses, which would
     * otherwise soon fill the app again. {@link #undo} lets exactly those go on that this has paused.
     */
    public void deleteAll(@NonNull Callback<UndoToken> callback) {
        mExecutor.execute(() -> run(callback, () -> {
            LocalDate lastDay = lastDueDay(); // checks the clock, as in changeTrash
            return inTransaction(() -> {
                // First, as this can still add an expense, which then goes to the trash as well.
                List<UUID> paused = mRecurring.pauseAll(lastDay, now());
                List<UUID> ids = new ArrayList<>();
                for (ExpenseGroup group : mDao.allGroups()) ids.add(group.id);
                return new UndoToken(trashGroups(ids).groupIds, Collections.emptyList(), paused);
            });
        }));
    }

    private UndoToken trashGroups(List<UUID> ids) {
        LocalDateTime time = now();
        List<UUID> trashed = new ArrayList<>();
        for (UUID id : ids) {
            if (mDao.trashGroup(id, time) > 0) trashed.add(id);
        }
        return new UndoToken(trashed, Collections.emptyList());
    }

    // Expenses

    /** The expenses of a group, newest first. */
    @NonNull
    public LiveData<List<Expense>> getExpenses(@NonNull UUID groupId) {
        return mDao.observeExpenses(groupId);
    }

    /** The expenses of a group with their categories and types, newest first. */
    @NonNull
    public LiveData<List<ExpenseItem>> getExpenseItems(@NonNull UUID groupId) {
        return mDao.observeItems(groupId);
    }

    /** Counts all expenses once, with those in the trash. */
    public void countAllExpenses(@NonNull Callback<Integer> callback) {
        mReadExecutor.execute(() -> run(callback, mDao::countExpenses));
    }

    /** Loads an expense once; the result is null if it does not exist or is in the trash. */
    public void loadExpense(@NonNull UUID id, @NonNull Callback<Expense> callback) {
        mExecutor.execute(() -> run(callback, () -> mDao.findExpense(id)));
    }

    /**
     * Prepares a duplicate for the editor, dated as {@link Months#dateForNewExpense} says. It is not
     * saved: {@link #addExpense} does that. {@link #loadTagIds} says which tags the expense has. The
     * result is null if it does not exist.
     */
    public void loadDuplicate(@NonNull UUID id, @NonNull Callback<Expense> callback) {
        change(callback, () -> {
            Expense expense = mDao.findExpense(id);
            ExpenseGroup group = expense == null ? null : mDao.findGroup(expense.groupId);
            // Without the old rate: today's expense gets today's rate.
            return group == null ? null
                : expense.copy(UUID.randomUUID(), Months.dateForNewExpense(group, now()))
                    .withCurrency(expense.currency, null, null).settled(mCurrencies.rates(), null);
        });
    }

    /**
     * Adds an expense. Adding the same id twice, as a double tap may do, adds it once; the second
     * time it gets the new content, as {@link #updateExpense(Expense, Callback)} does. The user may
     * have changed it after it was saved, if Android closed the app before the editor was gone.
     *
     * @param callback receives false if its group has been deleted
     */
    public void addExpense(@NonNull Expense expense, @NonNull Callback<Boolean> callback) {
        change(callback, () -> {
            if (mDao.findGroup(expense.groupId) == null) return false;
            saveNew(expense, expense.groupId, null, null);
            return true;
        });
    }

    /**
     * Adds an expense with photos. The second time, it has only the photos that are in the list then.
     *
     * @param photoIds from {@link PhotoStore#add}, in the order to show them; at most
     *     {@link PhotoStore#MAX_PER_EXPENSE}
     * @param callback receives false if its group has been deleted
     */
    public void addExpense(@NonNull Expense expense, @NonNull List<UUID> photoIds,
                           @NonNull Callback<Boolean> callback) {
        List<UUID> photos = new ArrayList<>(photoIds);
        changeWithPhotos(callback, photos, () -> {
            if (mDao.findGroup(expense.groupId) == null) return false;
            saveNew(expense, expense.groupId, photos, null);
            return true;
        });
    }

    /**
     * Adds an expense with photos and tags. The second time, it has only those that are in the lists
     * then. The methods without a list of tags add none, and leave those that the expense has.
     *
     * @param photoIds as for {@link #addExpense(Expense, List, Callback)}
     * @param tags all that it has afterwards. Those that are new are added to the app
     * @param callback receives false if its group has been deleted
     */
    public void addExpense(@NonNull Expense expense, @NonNull List<UUID> photoIds,
                           @NonNull List<TagInput> tags, @NonNull Callback<Boolean> callback) {
        List<UUID> photos = new ArrayList<>(photoIds);
        List<TagInput> chosen = new ArrayList<>(tags);
        changeWithPhotos(callback, photos, () -> {
            if (mDao.findGroup(expense.groupId) == null) return false;
            saveNew(expense, expense.groupId, photos, chosen);
            return true;
        });
    }

    /**
     * Adds an expense to the group of the month of its date, which is created if there is none. For
     * quick adding. The {@link Expense#groupId} is ignored. Adding the same id twice is as for
     * {@link #addExpense(Expense, List, Callback)}; the group changes only if the month does.
     *
     * @param photoIds as for {@link #addExpense(Expense, List, Callback)}
     * @param callback receives the group
     */
    public void addExpenseToMonth(@NonNull Expense expense, @NonNull List<UUID> photoIds,
                                  @NonNull Callback<ExpenseGroup> callback) {
        addExpenseToMonth(expense, photoIds, null, callback);
    }

    /**
     * The same with tags, for the editor in the app.
     *
     * @param tags as for {@link #addExpense(Expense, List, List, Callback)}; null adds none, and
     *     leaves those that the expense has
     */
    public void addExpenseToMonth(@NonNull Expense expense, @NonNull List<UUID> photoIds,
                                  @Nullable List<TagInput> tags,
                                  @NonNull Callback<ExpenseGroup> callback) {
        List<UUID> photos = new ArrayList<>(photoIds);
        List<TagInput> chosen = tags == null ? null : new ArrayList<>(tags);
        changeWithPhotos(callback, photos, () -> {
            YearMonth month = YearMonth.from(expense.date);
            Expense known = mDao.findExpense(expense.id); // double tap
            ExpenseGroup group = known != null && YearMonth.from(known.date).equals(month)
                ? mDao.findGroup(known.groupId) : mRecurring.monthGroup(month, now());
            saveNew(expense, group.id, photos, chosen);
            return group;
        });
    }

    /**
     * Saves an expense that an editor regards as new. If it is there already, it is changed.
     *
     * @param photos all that it has afterwards; null leaves those that it has
     * @param tags as {@code photos}
     */
    private void saveNew(Expense expense, UUID groupId, @Nullable List<UUID> photos,
                         @Nullable List<TagInput> tags) throws Rates.MissingException {
        Expense stored = mDao.findExpenseOrTrash(expense.id);
        Expense saved = settle(withExistingLabels(withCleanNote(
            withStoredSplit(expense, stored).restoredTo(groupId),
            stored == null ? null : stored.note)), stored);
        if (stored == null) mDao.insertExpenses(Collections.singletonList(saved));
        else mDao.updateExpense(saved);
        if (photos != null) mPhotos.assign(expense.id, photos);
        if (tags != null) mTags.set(expense.id, tags, stored == null);
        mDao.deleteSettledImportRows();
    }

    /**
     * Changes an expense. With another {@link Expense#groupId} this moves it to that group. The
     * photos stay, and so does the note if {@link Expense#note} is null; "" takes it away. It stays
     * part of its split, whatever {@link Expense#splitId} is.
     *
     * @param callback receives false if the expense or the group has been deleted
     */
    public void updateExpense(@NonNull Expense expense, @NonNull Callback<Boolean> callback) {
        change(callback, () -> update(expense, null, null));
    }

    /**
     * Changes an expense and its photos. Photos that are not in the list are deleted for good.
     *
     * @param photoIds all photos that it has afterwards, old and new; see
     *     {@link #addExpense(Expense, List, Callback)}
     * @param callback receives false if the expense or the group has been deleted
     */
    public void updateExpense(@NonNull Expense expense, @NonNull List<UUID> photoIds,
                              @NonNull Callback<Boolean> callback) {
        List<UUID> photos = new ArrayList<>(photoIds);
        changeWithPhotos(callback, photos, () -> update(expense, photos, null));
    }

    /**
     * Changes an expense, its photos and its tags. The methods without a list of tags leave them as
     * they are.
     *
     * @param photoIds as for {@link #updateExpense(Expense, List, Callback)}
     * @param tags all that it has afterwards; see {@link #addExpense(Expense, List, List, Callback)}
     * @param callback receives false if the expense or the group has been deleted
     */
    public void updateExpense(@NonNull Expense expense, @NonNull List<UUID> photoIds,
                              @NonNull List<TagInput> tags, @NonNull Callback<Boolean> callback) {
        List<UUID> photos = new ArrayList<>(photoIds);
        List<TagInput> chosen = new ArrayList<>(tags);
        changeWithPhotos(callback, photos, () -> update(expense, photos, chosen));
    }

    private boolean update(Expense expense, @Nullable List<UUID> photos,
                           @Nullable List<TagInput> tags) throws Rates.MissingException {
        Expense stored = mDao.findExpense(expense.id);
        if (stored == null || mDao.findGroup(expense.groupId) == null) return false;
        mDao.updateExpense(settle(withExistingLabels(withCleanNote(
            withStoredSplit(expense, stored).restoredTo(expense.groupId), stored.note)), stored));
        if (photos != null) mPhotos.assign(expense.id, photos);
        if (tags != null) mTags.set(expense.id, tags, false);
        return true;
    }

    /**
     * Editors build an expense from their fields and know nothing of the split that it is part of.
     *
     * @param stored what the database has under this id, or null
     */
    private static Expense withStoredSplit(Expense expense, @Nullable Expense stored) {
        return stored == null ? expense : expense.withSplit(stored.splitId);
    }

    /** @param noteIfNull what a note of null means */
    static Expense withCleanNote(Expense e, @Nullable String noteIfNull) {
        return e.withNote(
            e.note == null ? noteIfNull : e.note.trim().isEmpty() ? null : e.note);
    }

    // Several expenses at once, and splitting

    /**
     * Saves all rows, completely or not at all, or nothing if they are there already.
     *
     * <p>Once they are saved, the photos belong to the expenses, and the receipt is deleted if it is
     * no photo of one of them: each has a copy. Otherwise all files are as before.
     *
     * @param callback receives how it went; {@code onError} if it cannot be written, or if a copy of
     *     the receipt cannot be made
     */
    public void saveRows(@NonNull RowsRequest request, @NonNull Callback<RowsResult> callback) {
        mExecutor.execute(() -> run(callback, () -> saveRowsNow(request)));
    }

    private RowsResult saveRowsNow(RowsRequest request) throws Exception {
        RowsSaver.check(request);
        // Before copying: once the rows are saved, the receipt may be gone.
        RowsResult result = inTransaction(() -> mRows.answerWithoutSaving(request));
        if (result == null) {
            List<UUID> copies = RowsSaver.copiesFor(request);
            try {
                for (UUID copy : copies) mPhotos.copyExactly(request.receiptId, copy);
                result = inTransaction(() -> mRows.save(request));
            } finally {
                if (result == null || !result.isSaved()) mPhotos.deleteLeftOver(copies);
            }
        }
        if (result.isSaved()) releasePhotosOf(request);
        return result;
    }

    /** The rows are saved: what is not a photo of an expense now is not needed any more. */
    private void releasePhotosOf(RowsRequest request) {
        mPhotos.release(RowsSaver.copiesFor(request));
        for (RowsRequest.Row row : request.rows) mPhotos.release(row.photoIds);
        if (request.receiptId != null) {
            mPhotos.deleteLeftOver(Collections.singletonList(request.receiptId));
        }
    }

    /**
     * Finds out whether {@link #saveRows} has already saved these rows, for a screen that was closed
     * by Android before it heard of it.
     *
     * @param callback receives what {@link #saveRows} said or would have said, or null if the rows
     *     are not saved
     */
    public void findSavedRows(@NonNull RowsRequest request,
                              @NonNull Callback<RowsResult> callback) {
        mExecutor.execute(() -> run(callback, () -> {
            RowsSaver.check(request);
            RowsResult saved = inTransaction(() -> mRows.findSaved(request));
            if (saved != null) releasePhotosOf(request);
            return saved;
        }));
    }

    /**
     * Takes back what {@link #saveRows} has done: what it added goes to the trash, and an expense
     * that was split is as before. Photos that it got with the split are deleted for good.
     *
     * @param callback receives false if that expense was changed since; then nothing is changed
     */
    public void undoRows(@NonNull RowsUndo undo, @NonNull Callback<Boolean> callback) {
        mExecutor.execute(() -> run(callback, () -> {
            checkClock(); // as in changeTrash
            return withPhotos(Collections.emptyList(), () -> mRows.undo(undo, now()));
        }));
    }

    /**
     * Loads an expense with its photos once, to be split; the result is null if it does not exist or
     * is in the trash.
     */
    public void loadStored(@NonNull UUID id, @NonNull Callback<StoredExpense> callback) {
        change(callback, () -> mRows.stored(id));
    }

    /** All parts of a split that are not in the trash, in whatever group, newest first. */
    @NonNull
    public LiveData<List<ExpenseItem>> getParts(@NonNull UUID splitId) {
        return mDao.observeParts(splitId);
    }

    /**
     * Counts the parts of several splits, without those in the trash.
     *
     * @param callback receives the number for each split that has any
     */
    public void countParts(@NonNull Collection<UUID> splitIds,
                           @NonNull Callback<Map<UUID, Integer>> callback) {
        List<UUID> requested = new ArrayList<>(new LinkedHashSet<>(splitIds));
        mExecutor.execute(() -> run(callback, () -> {
            Map<UUID, Integer> counts = new HashMap<>();
            for (List<UUID> part : inParts(requested)) {
                for (PartCount count : mDao.countParts(part)) {
                    counts.put(count.splitId, count.partCount);
                }
            }
            return counts;
        }));
    }

    // Photos

    /** The files of the photos: adding, discarding and loading them. */
    @NonNull
    public PhotoStore photos() {
        return mPhotos;
    }

    /** The photos of an expense in their order. */
    @NonNull
    public LiveData<List<ExpensePhoto>> getPhotos(@NonNull UUID expenseId) {
        return mDatabase.photoDao().observe(expenseId);
    }

    /** Loads the ids of the photos of an expense once, for an editor to start with. */
    public void loadPhotoIds(@NonNull UUID expenseId, @NonNull Callback<List<UUID>> callback) {
        mExecutor.execute(() -> run(callback, () -> mPhotos.idsOf(expenseId)));
    }

    /**
     * As {@link #change}, for changes that can delete photos. The files are deleted after the
     * transaction, so that they are still there if it fails.
     *
     * @param saved photos that belong to an expense afterwards, if the change is made
     */
    private <T> void changeWithPhotos(@NonNull Callback<T> callback, Collection<UUID> saved,
                                      @NonNull Callable<T> work) {
        mExecutor.execute(() -> run(callback, () -> withPhotos(saved, work)));
    }

    private <T> T withPhotos(Collection<UUID> saved, Callable<T> work) throws Exception {
        Set<UUID> removed = new HashSet<>();
        T result = inTransaction(() -> {
            List<UUID> before = mDatabase.photoDao().allIds();
            T value = work.call();
            removed.addAll(before);
            removed.removeAll(mDatabase.photoDao().allIds());
            return value;
        });
        if (!Boolean.FALSE.equals(result)) mPhotos.release(saved);
        mPhotos.deleteUnused(removed);
        return result;
    }

    /** A category or type may have been deleted while the editor was open. */
    private Expense withExistingLabels(Expense expense) {
        return expense.withLabels(existingCategory(expense.categoryId), existingType(expense.typeId));
    }

    @Nullable
    private UUID existingCategory(@Nullable UUID id) {
        for (Category category : mDao.allCategories()) if (category.id.equals(id)) return id;
        return null;
    }

    @Nullable
    private UUID existingType(@Nullable UUID id) {
        for (SpendType type : mDao.allTypes()) if (type.id.equals(id)) return id;
        return null;
    }

    /**
     * Sets the category, the type or both of several expenses.
     *
     * @param callback receives the number of expenses
     */
    public void setLabels(@NonNull Collection<UUID> expenseIds, @NonNull LabelChange change,
                          @NonNull Callback<Integer> callback) {
        List<UUID> requested = new ArrayList<>(expenseIds);
        change(callback, () -> {
            List<UUID> ids = activeAmong(requested);
            UUID category = existingCategory(change.categoryId);
            UUID type = existingType(change.typeId);
            for (List<UUID> part : inParts(ids)) {
                if (change.changesCategory) mDao.setCategory(part, category);
                if (change.changesType) mDao.setType(part, type);
            }
            return ids.size();
        });
    }

    /**
     * Moves expenses to another group. They keep their dates.
     *
     * @param callback receives false if the group has been deleted
     */
    public void moveExpenses(@NonNull Collection<UUID> expenseIds, @NonNull UUID groupId,
                             @NonNull Callback<Boolean> callback) {
        List<UUID> requested = new ArrayList<>(expenseIds);
        change(callback, () -> {
            if (mDao.findGroup(groupId) == null) return false;
            for (List<UUID> part : inParts(activeAmong(requested))) {
                mDao.moveExpenses(part, groupId);
            }
            return true;
        });
    }

    /** Moves one or more expenses to the trash. */
    public void deleteExpenses(@NonNull Collection<UUID> expenseIds,
                               @NonNull Callback<UndoToken> callback) {
        List<UUID> requested = new ArrayList<>(expenseIds);
        changeTrash(callback, () -> {
            List<UUID> ids = activeAmong(requested);
            LocalDateTime time = now();
            for (List<UUID> part : inParts(ids)) mDao.trashExpenses(part, time);
            return new UndoToken(Collections.emptyList(), ids);
        });
    }

    private List<UUID> activeAmong(List<UUID> ids) {
        List<UUID> active = new ArrayList<>();
        for (List<UUID> part : inParts(ids)) active.addAll(mDao.activeAmong(part));
        return active;
    }

    /** For statements with a list of ids; see {@link #MAX_IDS}. */
    static List<List<UUID>> inParts(List<UUID> ids) {
        List<List<UUID>> parts = new ArrayList<>();
        for (int i = 0; i < ids.size(); i += MAX_IDS) {
            parts.add(ids.subList(i, Math.min(i + MAX_IDS, ids.size())));
        }
        return parts;
    }

    // Undo and trash

    /**
     * Takes back a deletion: everything it moved to the trash is again where it was, and recurring
     * expenses that it paused go on.
     *
     * @param callback receives false if some of it is no longer in the trash
     */
    public void undo(@NonNull UndoToken token, @NonNull Callback<Boolean> callback) {
        mExecutor.execute(() -> run(callback, () -> {
            LocalDate lastDay = lastDueDay();
            return inTransaction(() -> {
                boolean complete = true;
                for (UUID id : token.groupIds) complete &= restoreGroup(id) != null;
                int expenses = 0;
                for (List<UUID> part : inParts(token.expenseIds)) {
                    expenses += mDao.restoreExpenses(part);
                }
                // Late, as this can add an expense to one of the groups.
                mRecurring.undoPause(token.pausedRuleIds, lastDay, now());
                mDao.deleteSettledImportRows();
                return complete && expenses == token.expenseIds.size();
            });
        }));
        // The background work may have ended while everything was paused.
        if (token.pausedRuleCount() > 0) scheduleUpkeepIfNeeded();
    }

    /** What is in the trash, latest deletion first. */
    @NonNull
    public LiveData<List<TrashItem>> getTrash() {
        return mDao.observeTrash();
    }

    /**
     * Takes a group with its expenses, or a single expense, out of the trash. If the group of an
     * expense is in the trash, that group comes back too, with the expenses deleted along with it.
     */
    public void restore(@NonNull TrashItem item, @NonNull Callback<RestoreResult> callback) {
        change(callback, () -> {
            if (item.isGroup) {
                ExpenseGroup group = restoreGroup(item.id);
                mDao.deleteSettledImportRows();
                return new RestoreResult(group != null, null, newName(item.name, group));
            }
            Expense expense = mDao.findExpenseOrTrash(item.id);
            if (expense == null || expense.trashedAt == null) {
                return new RestoreResult(false, null, null);
            }
            ExpenseGroup trashedGroup = mDao.findTrashedGroup(expense.groupId);
            mDao.restoreExpenses(Collections.singletonList(item.id));
            ExpenseGroup group = trashedGroup == null ? null : restoreGroup(trashedGroup.id);
            mDao.deleteSettledImportRows();
            if (group == null) return new RestoreResult(true, null, null);
            return new RestoreResult(true, group, newName(trashedGroup.name, group));
        });
    }

    @Nullable
    private static String newName(String oldName, @Nullable ExpenseGroup group) {
        return group == null || group.name.equals(oldName) ? null : group.name;
    }

    /** @return the group as it is now, or null if it was not in the trash */
    @Nullable
    private ExpenseGroup restoreGroup(UUID id) {
        ExpenseGroup trashed = mDao.findTrashedGroup(id);
        if (trashed == null) return null;
        Set<String> taken = new HashSet<>();
        for (ExpenseGroup group : mDao.allGroups()) taken.add(group.name);
        ExpenseGroup restored = trashed.restoredAs(Texts.uniqueName(trashed.name, taken));
        mDao.updateGroup(restored);
        return restored;
    }

    /**
     * Deletes one item of the trash for good. For a group see {@link TrashItem#allExpenseCount}.
     *
     * @param callback receives false if it was no longer in the trash
     */
    public void deleteForGood(@NonNull TrashItem item, @NonNull Callback<Boolean> callback) {
        changeWithPhotos(callback, Collections.emptyList(), () -> (item.isGroup
            ? mDao.deleteTrashedGroup(item.id) : mDao.deleteTrashedExpense(item.id)) > 0);
    }

    /** Deletes everything in the trash for good. */
    public void emptyTrash(@NonNull Callback<Boolean> callback) {
        changeWithPhotos(callback, Collections.emptyList(), () -> {
            mDao.deleteAllTrashedExpenses();
            mDao.deleteAllTrashedGroups();
            return true;
        });
    }

    /**
     * Deletes for good what has been in the trash for {@link TrashItem#DAYS_KEPT} days. Called at
     * the start of the app, also when Android starts it in the background, and once a day while it
     * runs. Goes by the time of an earlier day, not by the present one: what was not due then has to
     * wait, because the clock may be wrong just now.
     */
    public void purgeTrash() {
        mExecutor.execute(() -> run(done -> {}, this::purgeTrashNow));
    }

    /** As {@link #purgeTrash}, on the thread of the caller. Never call it in a transaction. */
    @WorkerThread
    public boolean purgeTrashNow() throws Exception {
        LocalDateTime earlier = checkClock();
        if (earlier == null) return false;
        LocalDateTime until = earlier.minusDays(TrashItem.DAYS_KEPT);
        return withPhotos(Collections.emptyList(), () -> {
            mDao.deleteExpensesTrashedUntil(until);
            mDao.deleteGroupsTrashedUntil(until);
            return true;
        });
    }

    /** As {@link #change}, for changes that date something in the trash. */
    private <T> void changeTrash(Callback<T> callback, Callable<T> work) {
        mExecutor.execute(() -> run(callback, () -> {
            checkClock();
            return inTransaction(work);
        }));
    }

    /**
     * Compares the clock with its time at an earlier start or deletion. The clock of a phone can be
     * wrong for a while, for example in 1970 after the battery was empty. If it went back, or
     * forward by more than an item is kept, nobody knows how long the trash is really there, so
     * everything in it is dated now and gets its full time again. After a long time without the
     * app that is longer than needed, but nothing is lost. A clock that is wrong by fewer days
     * cannot be told from days without the app. A day back is normal: the user may travel.
     *
     * <p>Who looks first on a day decides for that day, so {@link #purgeTrash} has to come before
     * everything else that calls this. Several threads do. Never call it in a transaction.
     *
     * @return the earlier time if it can be trusted and at least a day has passed since, else null
     */
    @Nullable
    private synchronized LocalDateTime checkClock() throws Exception {
        SharedPreferences prefs = mContext.getSharedPreferences(TRASH_PREFS, Context.MODE_PRIVATE);
        String stored = prefs.getString(KEY_CLOCK, null);
        LocalDateTime earlier = stored == null ? null : LocalDateTime.parse(stored);
        LocalDateTime now = now();
        boolean plausible = earlier != null && !now.isBefore(earlier.minusDays(1))
            && !now.isAfter(earlier.plusDays(TrashItem.DAYS_KEPT));
        if (plausible && now.isBefore(earlier.plusDays(1))) return null;
        if (!plausible) {
            inTransaction(() -> {
                mDao.dateTrashedExpenses(now);
                mDao.dateTrashedGroups(now);
                return true;
            });
        }
        SharedPreferences.Editor edit = prefs.edit().putString(KEY_CLOCK, now.toString());
        if (plausible || earlier == null) {
            edit.putString(KEY_CONFIRMED_CLOCK, now.toString());
        } else if (!prefs.contains(KEY_CONFIRMED_CLOCK)) {
            edit.putString(KEY_CONFIRMED_CLOCK, stored);
        }
        edit.apply(); // last, in case the dating fails
        return plausible ? earlier : null;
    }

    /**
     * The last day for which recurring expenses are added: today, unless the clock has gone ahead by
     * more than {@link #MAX_DAYS_AHEAD} days since it was last known to be right. Then it may be
     * wrong, and a daily rule would add thousands of expenses. The rest is added when the app is
     * started on a later day and the clock still fits. Never call this in a transaction.
     */
    private LocalDate lastDueDay() throws Exception {
        checkClock();
        SharedPreferences prefs = mContext.getSharedPreferences(TRASH_PREFS, Context.MODE_PRIVATE);
        LocalDateTime confirmed = LocalDateTime.parse(
            prefs.getString(KEY_CONFIRMED_CLOCK, prefs.getString(KEY_CLOCK, null)));
        LocalDateTime now = now();
        return (now.isAfter(confirmed.plusDays(MAX_DAYS_AHEAD)) ? confirmed : now).toLocalDate();
    }

    // Categories and types

    /** In the order to show them. */
    @NonNull
    public LiveData<List<Category>> getCategories() {
        return mDao.observeCategories();
    }

    /**
     * Finds the categories that the user needs most often, the most frequent first. Only the latest
     * expenses count, so that the answer follows the habits of the user.
     */
    public void loadUsualCategories(int limit, @NonNull Callback<List<UUID>> callback) {
        mReadExecutor.execute(() ->
            run(callback, () -> mDao.usualCategories(LATEST_FOR_USUAL, limit)));
    }

    /** Adds a category at the end of the list. */
    public void addCategory(@NonNull String name, @NonNull String icon, @NonNull String colour,
                            @Nullable UUID usualTypeId, boolean flexible,
                            @NonNull Callback<LabelResult> callback) {
        change(callback, () -> {
            int position = 0;
            for (Category c : mDao.allCategories()) position = Math.max(position, c.position + 1);
            return saveCategory(new Category(
                UUID.randomUUID(), name.trim(), icon, colour, usualTypeId, position, flexible), true);
        });
    }

    /** Changes the category with the same id. */
    public void updateCategory(@NonNull Category category, @NonNull Callback<LabelResult> callback) {
        change(callback, () -> saveCategory(new Category(category.id, category.name.trim(),
            category.icon, category.colour, category.usualTypeId, category.position,
            category.flexible), false));
    }

    /**
     * Puts the categories in another order. Those that are not in the list go to the end.
     *
     * @param callback receives true
     */
    public void orderCategories(@NonNull List<UUID> ids, @NonNull Callback<Boolean> callback) {
        change(callback, () -> {
            List<Category> ordered = Ordered.by(ids, mDao.allCategories(), c -> c.id);
            for (int i = 0; i < ordered.size(); i++) {
                Category category = ordered.get(i);
                if (category.position != i) mDao.updateCategory(category.at(i));
            }
            return true;
        });
    }

    private LabelResult saveCategory(Category category, boolean isNew) {
        if (category.name.isEmpty()) return LabelResult.NAME_MISSING;
        boolean exists = isNew;
        for (Category other : mDao.allCategories()) {
            if (other.id.equals(category.id)) {
                exists = true;
            } else if (Texts.nameKey(other.name).equals(Texts.nameKey(category.name))) {
                return LabelResult.NAME_TAKEN;
            }
        }
        if (!exists) return LabelResult.GONE;
        Category saved = new Category(category.id, category.name, category.icon, category.colour,
            existingType(category.usualTypeId), category.position, category.flexible);
        if (isNew) mDao.insertCategory(saved);
        else mDao.updateCategory(saved);
        return LabelResult.SAVED;
    }

    /**
     * Counts the expenses that would become "Not set", to tell the user before deleting. Includes
     * those in the trash; see {@link #countInTrash}.
     */
    public void countExpensesWithCategory(@NonNull UUID id, @NonNull Callback<Integer> callback) {
        mExecutor.execute(() -> run(callback, () -> mDao.countWithCategory(id)));
    }

    /** Counts the expenses in the trash that have this category or type. */
    public void countInTrash(@NonNull UUID labelId, @NonNull Callback<Integer> callback) {
        mExecutor.execute(() -> run(callback, () -> mDao.countInTrash(labelId)));
    }

    /**
     * Deletes a category for good. Its expenses become "Not set", also in the trash.
     *
     * @param callback receives the number of these expenses
     */
    public void deleteCategory(@NonNull UUID id, @NonNull Callback<Integer> callback) {
        change(callback, () -> {
            int count = mDao.countWithCategory(id);
            mDao.deleteCategory(id);
            return count;
        });
    }

    /** In the order to show them. */
    @NonNull
    public LiveData<List<SpendType>> getTypes() {
        return mDao.observeTypes();
    }

    /** Adds a type at the end of the list. */
    public void addType(@NonNull String name, @NonNull String colour,
                        @NonNull Callback<LabelResult> callback) {
        change(callback, () -> {
            int position = 0;
            for (SpendType t : mDao.allTypes()) position = Math.max(position, t.position + 1);
            return saveType(new SpendType(UUID.randomUUID(), name.trim(), colour, position), true);
        });
    }

    /** Changes the type with the same id. */
    public void updateType(@NonNull SpendType type, @NonNull Callback<LabelResult> callback) {
        change(callback, () -> saveType(
            new SpendType(type.id, type.name.trim(), type.colour, type.position), false));
    }

    /** As {@link #orderCategories}, for types. */
    public void orderTypes(@NonNull List<UUID> ids, @NonNull Callback<Boolean> callback) {
        change(callback, () -> {
            List<SpendType> ordered = Ordered.by(ids, mDao.allTypes(), t -> t.id);
            for (int i = 0; i < ordered.size(); i++) {
                SpendType type = ordered.get(i);
                if (type.position != i) mDao.updateType(type.at(i));
            }
            return true;
        });
    }

    private LabelResult saveType(SpendType type, boolean isNew) {
        if (type.name.isEmpty()) return LabelResult.NAME_MISSING;
        boolean exists = isNew;
        for (SpendType other : mDao.allTypes()) {
            if (other.id.equals(type.id)) {
                exists = true;
            } else if (Texts.nameKey(other.name).equals(Texts.nameKey(type.name))) {
                return LabelResult.NAME_TAKEN;
            }
        }
        if (!exists) return LabelResult.GONE;
        if (isNew) mDao.insertType(type);
        else mDao.updateType(type);
        return LabelResult.SAVED;
    }

    /** As {@link #countExpensesWithCategory}. */
    public void countExpensesWithType(@NonNull UUID id, @NonNull Callback<Integer> callback) {
        mExecutor.execute(() -> run(callback, () -> mDao.countWithType(id)));
    }

    /** As {@link #deleteCategory}. Categories that have it as their usual type then have none. */
    public void deleteType(@NonNull UUID id, @NonNull Callback<Integer> callback) {
        change(callback, () -> {
            int count = mDao.countWithType(id);
            mDao.deleteType(id);
            return count;
        });
    }

    // Tags

    /**
     * All tags that an expense outside the trash or a recurring expense has. The others are not
     * shown anywhere, and {@link #deleteUnusedTags} deletes them the next time the app starts.
     */
    @NonNull
    public LiveData<Tags> getTags() {
        return Transformations.map(mDatabase.tagDao().observeInUse(), Tags::of);
    }

    /**
     * Deletes the tags that nothing has. Not at once when the last expense loses one: "Undo" can
     * still give it back.
     */
    @VisibleForTesting
    void deleteUnusedTags() {
        mExecutor.execute(() -> {
            try {
                inTransaction(() -> {
                    mTags.deleteUnused();
                    return null;
                });
            } catch (Exception e) {
                // The user has not asked for this, and does not see them. The next start tries again.
                Log.w("Kakei", "Cannot delete unused tags: " + e.getClass().getName());
            }
        });
    }

    /** As {@link #getTags}, with the number of their expenses, in alphabetical order. */
    @NonNull
    public LiveData<List<TagItem>> getTagItems() {
        return Transformations.map(mDatabase.tagDao().observeItems(), items -> {
            List<TagItem> sorted = new ArrayList<>(items);
            sorted.sort((a, b) -> Tags.BY_NAME.compare(a.tag, b.tag));
            return sorted;
        });
    }

    /** Loads the tags of an expense once, for an editor to start with. */
    public void loadTagIds(@NonNull UUID expenseId, @NonNull Callback<List<UUID>> callback) {
        mExecutor.execute(() -> run(callback, () -> mDatabase.tagDao().of(expenseId)));
    }

    /** Loads the tags of a recurring expense once, for an editor to start with. */
    public void loadTagIdsOfRule(@NonNull UUID ruleId, @NonNull Callback<List<UUID>> callback) {
        mExecutor.execute(() -> run(callback, () -> mDatabase.tagDao().ofRule(ruleId)));
    }

    /**
     * Finds tags to offer while an expense is edited; see {@link TagSuggestions}. Results arrive in
     * the order of the calls.
     *
     * @param typed what is in the field for tags
     * @param title the title of the expense as it is typed; "" for several expenses
     * @param chosen the tags that it has already
     */
    public void suggestTags(@NonNull String typed, @NonNull String title,
                            @NonNull Collection<UUID> chosen, @NonNull Callback<List<Tag>> callback) {
        List<UUID> known = new ArrayList<>(chosen);
        mReadExecutor.execute(() -> run(callback, () -> {
            TagDao dao = mDatabase.tagDao();
            Tags tags = Tags.of(dao.inUse());
            if (tags.isEmpty()) return new ArrayList<>();
            Map<UUID, LocalDate> lastUsed = new HashMap<>();
            LocalDateTime tomorrow = now().toLocalDate().plusDays(1).atStartOfDay();
            for (TagDao.LastUse use : dao.lastUses(tomorrow)) {
                lastUsed.put(use.tagId, use.date.toLocalDate());
            }
            Expense last = title.trim().isEmpty() ? null
                : TagSuggestions.latestWithTitle(mDao.allExpensesNewestFirst(), title);
            List<UUID> ofTitle = last == null ? Collections.emptyList() : dao.of(last.id);
            return TagSuggestions.find(tags, lastUsed, ofTitle, typed, known);
        }));
    }

    /**
     * Counts how many of several expenses have each tag, without those in the trash.
     *
     * @param callback receives the number for each tag that any of them has
     */
    public void countTagsAmong(@NonNull Collection<UUID> expenseIds,
                               @NonNull Callback<Map<UUID, Integer>> callback) {
        List<UUID> requested = new ArrayList<>(new LinkedHashSet<>(expenseIds));
        change(callback, () -> {
            Map<UUID, Integer> counts = new HashMap<>();
            for (List<UUID> part : inParts(requested)) {
                for (TagDao.Count count : mDatabase.tagDao().countAmong(part)) {
                    counts.merge(count.tagId, count.expenseCount, Integer::sum);
                }
            }
            return counts;
        });
    }

    /**
     * Gives tags to several expenses, and takes others off them. Leaves an expense entirely as it is
     * if it would have more than {@link TagNames#MAX_PER_EXPENSE}, and more than before.
     */
    public void changeTags(@NonNull Collection<UUID> expenseIds, @NonNull TagChange change,
                           @NonNull Callback<TagsChanged> callback) {
        List<UUID> requested = new ArrayList<>(new LinkedHashSet<>(expenseIds));
        change(callback, () -> mTags.change(activeAmong(requested), change));
    }

    /**
     * Takes back {@link #changeTags}: each expense has exactly the tags again that it had, except for
     * tags that have been deleted.
     *
     * @param callback receives false if some of the expenses no longer exist
     */
    public void undoTags(@NonNull TagsChanged changed, @NonNull Callback<Boolean> callback) {
        change(callback, () -> mTags.undo(changed));
    }

    /** Gives a tag another name, wherever it is used. Also if only capital letters change. */
    public void renameTag(@NonNull UUID id, @NonNull String name,
                          @NonNull Callback<TagResult> callback) {
        change(callback, () -> mTags.rename(id, name));
    }

    /**
     * Makes one tag of two: all that has {@code from} gets {@code into}, also in the trash, and
     * {@code from} is gone. Saved searches look for {@code into} instead. This cannot be undone.
     *
     * @param callback receives false if one of them has been deleted, or if both are the same; then
     *     nothing is changed
     */
    public void mergeTags(@NonNull UUID from, @NonNull UUID into,
                          @NonNull Callback<Boolean> callback) {
        mExecutor.execute(() -> run(callback, () -> {
            try {
                return inTransaction(() -> {
                    boolean isMerged = mTags.merge(from, into);
                    if (isMerged) mMerged.add(from, into);
                    return isMerged;
                });
            } catch (Exception e) {
                forgetMergesOfExistingTags();
                throw e;
            }
        }));
    }

    private void forgetMergesOfExistingTags() {
        mMerged.forget(mDatabase.tagDao().all());
    }

    /**
     * The filter with the tags that others were merged into since it was made. Every filter that is
     * kept for longer has to go through this when it is used.
     */
    @NonNull
    public SearchFilter withMergedTags(@NonNull SearchFilter filter) {
        return mMerged.applyTo(filter);
    }

    /** Counts what uses a tag, to tell the user before {@link #deleteTag} or {@link #mergeTags}. */
    public void countTag(@NonNull UUID id, @NonNull Callback<TagUses> callback) {
        change(callback, () -> mTags.count(id));
    }

    /**
     * Deletes a tag for good. Its expenses stay and lose it, also in the trash. Saved searches keep it
     * and find nothing with it.
     *
     * @param callback receives false if it was gone already
     */
    public void deleteTag(@NonNull UUID id, @NonNull Callback<Boolean> callback) {
        change(callback, () -> mTags.delete(id));
    }

    // Saved searches

    /** In the order to show them. {@link SearchContent#read} says what they search for. */
    @NonNull
    public LiveData<List<SavedSearch>> getSavedSearches() {
        return mDatabase.savedSearchDao().observeAll();
    }

    /**
     * Saves a search at the end of the list, or in the place of the one that has this name.
     *
     * @param replaces whether it may do the latter; otherwise the result is NAME_TAKEN
     */
    public void addSavedSearch(@NonNull String name, @NonNull SearchFilter filter,
                               @NonNull SortOrder order, boolean replaces,
                               @NonNull Callback<SavedSearchResult> callback) {
        change(callback, () ->
            new SearchStore(mDatabase).add(
                name, withMergedTags(filter), order, replaces));
    }

    /** Makes a saved search look for something else. */
    public void updateSavedSearch(@NonNull UUID id, @NonNull SearchFilter filter,
                                  @NonNull SortOrder order,
                                  @NonNull Callback<SavedSearchResult> callback) {
        change(callback, () ->
            new SearchStore(mDatabase).update(id, withMergedTags(filter), order));
    }

    public void renameSavedSearch(@NonNull UUID id, @NonNull String name,
                                  @NonNull Callback<SavedSearchResult> callback) {
        change(callback, () -> new SearchStore(mDatabase).rename(id, name));
    }

    /** @param callback receives false if it was gone already */
    public void deleteSavedSearch(@NonNull UUID id, @NonNull Callback<Boolean> callback) {
        change(callback, () -> new SearchStore(mDatabase).delete(id));
    }

    /**
     * Puts the saved searches in another order. Those that are not in the list go to the end.
     *
     * @param callback receives true
     */
    public void orderSavedSearches(@NonNull List<UUID> ids, @NonNull Callback<Boolean> callback) {
        change(callback, () -> {
            new SearchStore(mDatabase).order(ids);
            return true;
        });
    }

    // Recurring expenses

    /** All rules for expenses that come again: first those that are not paused, oldest first. */
    @NonNull
    public LiveData<List<RecurringItem>> getRules() {
        return mDatabase.recurringDao().observeItems();
    }

    /** Loads a rule once; the result is null if it does not exist. */
    public void loadRule(@NonNull UUID id, @NonNull Callback<RecurringRule> callback) {
        mExecutor.execute(() -> run(callback, () -> mDatabase.recurringDao().findRule(id)));
    }

    /** Loads the rule that an expense was added by or that was made from it; null if there is none. */
    public void loadRuleOf(@NonNull UUID expenseId, @NonNull Callback<RecurringRule> callback) {
        mExecutor.execute(() -> run(callback, () -> mDatabase.recurringDao().findRuleOf(expenseId)));
    }

    /** Whether a recurring expense has added this one or was made from it. */
    @NonNull
    public LiveData<Boolean> isRecurring(@NonNull UUID expenseId) {
        return mDatabase.recurringDao().observeIsRecurring(expenseId);
    }

    /**
     * Prepares a rule that repeats an expense every month, for the editor. It is not saved: {@link
     * #addRuleFrom} does that. {@link #loadTagIds} says which tags the expense has. The result is
     * null if it does not exist.
     */
    public void loadNewRuleFrom(@NonNull UUID expenseId, @NonNull Callback<RecurringRule> callback) {
        change(callback, () -> {
            Expense expense = mDao.findExpense(expenseId);
            ExpenseGroup group = expense == null ? null : mDao.findGroup(expense.groupId);
            return group == null ? null : RecurringRule.create(expense.title, expense.amountMinor,
                expense.categoryId, expense.typeId, expense.note, group.isMonth() ? null : group.id,
                RecurringRule.Unit.MONTH, 1, expense.date.toLocalDate(), null)
                .withCurrency(expense.currency);
        });
    }

    /**
     * Adds a rule from {@link RecurringRule#create}, and at once the expenses of all its days until
     * today. {@link RecurringRule#countDue} says beforehand how many. Adding the same id again
     * changes the rule, as {@link #updateRule} does.
     */
    public void addRule(@NonNull RecurringRule rule, @NonNull Callback<RecurringResult> callback) {
        changeRules(callback, lastDay -> mRecurring.add(rule, null, null, lastDay, now()));
    }

    /**
     * Adds a rule with tags, or changes it if it is there. All expenses that it adds get them.
     *
     * @param tags all that it has afterwards. The method without them adds none, and leaves those
     *     that the rule has
     */
    public void addRule(@NonNull RecurringRule rule, @NonNull List<TagInput> tags,
                        @NonNull Callback<RecurringResult> callback) {
        List<TagInput> chosen = new ArrayList<>(tags);
        changeRules(callback, lastDay -> mRecurring.add(rule, chosen, null, lastDay, now()));
    }

    /**
     * Adds a rule that was made from an existing expense. If the rule starts on the day of that
     * expense, the expense is its first one and is not added again.
     */
    public void addRuleFrom(@NonNull UUID expenseId, @NonNull RecurringRule rule,
                            @NonNull Callback<RecurringResult> callback) {
        changeRules(callback, lastDay -> mRecurring.add(rule, null, expenseId, lastDay, now()));
    }

    /**
     * As above, with tags for the rule. The expense that it was made from keeps its own.
     *
     * @param tags as for {@link #addRule(RecurringRule, List, Callback)}
     */
    public void addRuleFrom(@NonNull UUID expenseId, @NonNull RecurringRule rule,
                            @NonNull List<TagInput> tags,
                            @NonNull Callback<RecurringResult> callback) {
        List<TagInput> chosen = new ArrayList<>(tags);
        changeRules(callback, lastDay -> mRecurring.add(rule, chosen, expenseId, lastDay, now()));
    }

    /**
     * Changes a rule; see {@link RecurringRule#edited}. Expenses that have been added stay as they
     * are, and nothing is added for days before today, even if the rule now starts earlier.
     */
    public void updateRule(@NonNull RecurringRule rule, @NonNull Callback<RecurringResult> callback) {
        changeRules(callback, lastDay -> mRecurring.update(rule, null, lastDay, now()));
    }

    /**
     * Changes a rule and its tags. Expenses that are due by now are added first, with the old ones.
     *
     * @param tags as for {@link #addRule(RecurringRule, List, Callback)}
     */
    public void updateRule(@NonNull RecurringRule rule, @NonNull List<TagInput> tags,
                           @NonNull Callback<RecurringResult> callback) {
        List<TagInput> chosen = new ArrayList<>(tags);
        changeRules(callback, lastDay -> mRecurring.update(rule, chosen, lastDay, now()));
    }

    /** Pauses a rule or lets it go on. The days that pass during a pause are not made up for. */
    public void setRulePaused(@NonNull UUID id, boolean paused,
                              @NonNull Callback<RecurringResult> callback) {
        changeRules(callback, lastDay -> mRecurring.setPaused(id, paused, lastDay, now()));
    }

    /**
     * Deletes a rule for good. Its expenses stay, and stay marked as recurring.
     *
     * @param callback receives false if it was gone already
     */
    public void deleteRule(@NonNull UUID id, @NonNull Callback<Boolean> callback) {
        change(callback, () -> mDatabase.recurringDao().deleteRule(id) > 0);
    }

    /** @param work receives {@link #lastDueDay} */
    private void changeRules(Callback<RecurringResult> callback,
                             Function<LocalDate, RecurringResult> work) {
        mExecutor.execute(() -> run(callback, () -> {
            LocalDate lastDay = lastDueDay();
            RecurringResult result = inTransaction(() -> {
                RecurringResult r = work.apply(lastDay);
                if (r.added > 0) mDao.deleteSettledImportRows();
                return r;
            });
            if (result.isSaved()) mOnRulesChanged.run();
            return result;
        }));
    }

    /**
     * Adds all recurring expenses whose day has come; see {@link #lastDueDay}. {@link Upkeep} does
     * this when the app is opened and in the background; calling it more often does no harm.
     *
     * @param callback receives the number of expenses added
     */
    public void addDueExpenses(@NonNull Callback<Integer> callback) {
        mExecutor.execute(() -> run(callback, this::addDueExpensesNow));
    }

    /** As {@link #addDueExpenses}, on the thread of the caller. */
    @WorkerThread
    public int addDueExpensesNow() throws Exception {
        LocalDate lastDay = lastDueDay();
        return inTransaction(() -> {
            int added = mRecurring.addDue(lastDay, now());
            if (added > 0) mDao.deleteSettledImportRows();
            return added;
        });
    }

    /** Whether there is a rule that is not paused. */
    @WorkerThread
    public boolean hasActiveRules() {
        return mDatabase.recurringDao().countActiveRules() > 0;
    }

    /** Starts the background work if there is a rule that needs it. */
    public void scheduleUpkeepIfNeeded() {
        mExecutor.execute(() -> {
            if (hasActiveRules()) mOnRulesChanged.run();
        });
    }

    // Search, suggestions, comparison and charts over time

    /** The date of today by the clock of this repository. Emits the next one after midnight. */
    @NonNull
    public LiveData<LocalDate> today() {
        return new Today(mContext, mClock);
    }

    /**
     * Searches all groups, again whenever the filter, the data or the day changes. A newer result
     * replaces an older one that is still being worked out.
     *
     * @param filter emits nothing as long as this is null
     */
    @NonNull
    public LiveData<SearchResult> search(@NonNull LiveData<SearchFilter> filter) {
        LiveData<List<ExpenseItem>> all = mDao.observeAllItems();
        LiveData<LocalDate> today = today();
        LiveData<Rates> rates = getRates();
        LiveData<Tags> tags = getTags();
        return new ComputedLiveData<>(mReadExecutor, () -> {
            SearchFilter chosen = filter.getValue();
            List<ExpenseItem> items = all.getValue();
            SearchFacts facts =
                new SearchFacts(today.getValue(), rates.getValue(), tags.getValue());
            return chosen == null || items == null ? null : () -> SearchResult.of(
                chosen, items, AppCurrency.get(mContext), facts);
        }, filter, all, today, rates, tags);
    }

    /**
     * Finds earlier titles that contain what was typed, most recent first. Results arrive in the
     * order of the calls.
     */
    public void suggestTitles(@NonNull String typed, int limit,
                              @NonNull Callback<List<TitleSuggestion>> callback) {
        mReadExecutor.execute(() -> run(callback,
            () -> TitleSuggestion.find(mDao.allExpensesNewestFirst(), typed, limit)));
    }

    /**
     * Compares groups, again whenever the choice or the data changes. Leaves out groups that have
     * been deleted, so the result may have fewer groups than were chosen.
     *
     * @param groupIds up to {@link Comparison#MAX_GROUPS}; see {@link Comparison#defaultChoice}
     * @param byDay which expenses the lines by day are about; everything else counts all. Only
     *     categories, types and tags; {@link SearchFilter#ALL} for all
     */
    @NonNull
    public LiveData<Comparison> compare(@NonNull LiveData<List<UUID>> groupIds,
                                        @NonNull LiveData<SearchFilter> byDay) {
        return Transformations.<List<UUID>, Comparison>switchMap(groupIds, ids -> {
            if (ids == null) return null;
            LiveData<List<ExpenseGroup>> groups = getGroups();
            LiveData<List<ExpenseItem>> items = mDao.observeItemsOf(ids);
            LiveData<List<Category>> categories = getCategories();
            LiveData<List<SpendType>> types = getTypes();
            return new ComputedLiveData<>(mReadExecutor, () -> {
                List<ExpenseGroup> chosen = new ArrayList<>();
                for (ExpenseGroup group : groups.getValue()) {
                    if (ids.contains(group.id)) chosen.add(group);
                }
                List<ExpenseItem> all = items.getValue();
                SearchFilter wanted = byDay.getValue();
                List<Category> c = categories.getValue();
                List<SpendType> t = types.getValue();
                LocalDate today = now().toLocalDate();
                return () -> Comparison.create(chosen, expensesOf(all),
                    expensesOf(wanted.among(all)), c, t, today);
            }, groups, items, categories, types, byDay);
        });
    }

    private static List<Expense> expensesOf(List<ExpenseItem> items) {
        List<Expense> expenses = new ArrayList<>();
        for (ExpenseItem item : items) expenses.add(item.expense);
        return expenses;
    }

    /**
     * What the sections of the tab Insights are made of. Nothing is read until it is observed.
     *
     * @param choice what the user has chosen inside the sections
     * @param calendarMonth the month of the calendar; null for the current one
     * @param layout which sections are shown
     * @param weekend the days of the weekend
     */
    @NonNull
    public InsightsData insightsData(@NonNull LiveData<InsightsChoice> choice,
                                     @NonNull LiveData<YearMonth> calendarMonth,
                                     @NonNull LiveData<LocalDate> today,
                                     @NonNull LiveData<InsightsLayout> layout,
                                     @NonNull Set<DayOfWeek> weekend) {
        return new InsightsData(mDao, mDatabase.recurringDao(), getRates(), mReadExecutor, choice,
            calendarMonth, today, layout, weekend);
    }


    // Encrypted backup

    /**
     * Writes everything, including photos, recurring expenses and the trash, to an encrypted file,
     * and checks the file afterwards. The result tells how it went; {@code onError} is not used. If
     * it failed, the incomplete file is deleted.
     *
     * @param file from the system's file picker; name it with {@link BackupJob#EXTENSION}
     * @param password not empty. It is copied, so the caller can wipe it at once
     */
    public void createBackup(@NonNull Uri file, @NonNull char[] password,
                             @NonNull Callback<BackupResult> callback) {
        char[] copy = password.clone();
        mBackupExecutor.execute(() -> {
            BackupResult result =
                BackupResult.of(() -> mBackupJob.write(new UriFile(mContext, file), copy, now()));
            Arrays.fill(copy, '\0');
            deliver(callback, result);
        });
    }

    /**
     * Adds what an encrypted backup has and the app does not have. Never changes or deletes anything,
     * but takes out of the trash what is not in the trash in the backup. All or nothing.
     *
     * @param password as for {@link #createBackup}
     */
    public void restoreBackup(@NonNull Uri file, @NonNull char[] password,
                              @NonNull Callback<BackupResult> callback) {
        char[] copy = password.clone();
        mBackupExecutor.execute(() -> {
            BackupResult result = BackupResult.of(() -> {
                checkClock(); // as in changeTrash: a backup has a trash, too
                return mBackupJob.restore(new UriFile(mContext, file), copy, now());
            });
            Arrays.fill(copy, '\0');
            if (result.error == null) {
                forgetMergesOfExistingTags();
                addDueAfterRestore();
            }
            deliver(callback, result, result.settings);
        });
    }

    /**
     * Takes over the settings of a backup first, now that its data is in the app. They cannot turn
     * the restore into a failure.
     *
     * @param settings null if the restore has failed, which changes no setting either
     */
    private void deliver(Callback<BackupResult> callback, BackupResult result,
                         @Nullable SettingsBackup settings) {
        boolean autoBackup = settings != null && settings.takeOverAutoBackup();
        mMainThread.post(() -> {
            boolean others = settings != null && settings.takeOver(mContext);
            callback.onResult(result.withSettingsTakenOver(autoBackup || others));
        });
    }

    private void addDueAfterRestore() {
        try {
            addDueExpensesNow();
        } catch (Exception e) {
            // The restore itself is complete, and the next start of the app does this again.
        }
        if (hasActiveRules()) mOnRulesChanged.run();
    }

    /**
     * Whether a file is an encrypted backup rather than a CSV file, so that one button can import
     * both. {@code onError} if it cannot be read.
     */
    public void isEncryptedBackup(@NonNull Uri file, @NonNull Callback<Boolean> callback) {
        mReadExecutor.execute(() -> {
            try (InputStream in = new UriFile(mContext, file).openInput()) {
                byte[] start = new byte[BackupCrypto.MAGIC_LENGTH];
                int length = 0;
                for (int n; length < start.length
                    && (n = in.read(start, length, start.length - length)) != -1; ) {
                    length += n;
                }
                deliver(callback, BackupCrypto.isEncryptedBackup(start));
            } catch (IOException | RuntimeException e) {
                mMainThread.post(() -> callback.onError(e));
            }
        });
    }

    /**
     * Deletes a file that the file picker has just created for a backup, because the user does not
     * want one after all. A file with content is not touched: it was there before.
     */
    public void deleteIfEmpty(@NonNull Uri file) {
        mBackupExecutor.execute(() -> {
            UriFile target = new UriFile(mContext, file);
            try (InputStream in = target.openInput()) {
                if (in.read() != -1) return;
            } catch (IOException | RuntimeException e) {
                return; // then it is not known to be empty
            }
            target.delete();
        });
    }

    @NonNull
    public ExecutorService backupExecutor() {
        return mBackupExecutor;
    }

    @NonNull
    public BackupJob backupJob() {
        return mBackupJob;
    }

    // Export and import

    /** Writes everything that is not in the trash to the file the user picked. */
    public void exportCsv(@NonNull Uri file, @NonNull Callback<TransferResult> callback) {
        mExecutor.execute(() -> deliver(callback, transfer(() -> writeCsv(file))));
    }

    /**
     * Adds the expenses in the file to those already in the app. All or nothing, except that rows
     * that cannot be read are kept for {@link #getImportRows}. Fails with
     * {@link CsvBackup.UnknownFormatException} if the file is not an export of this app.
     */
    public void importCsv(@NonNull Uri file, @NonNull Callback<TransferResult> callback) {
        mExecutor.execute(() -> deliver(callback, transfer(() -> readCsv(file))));
    }

    private static TransferResult transfer(Callable<TransferResult> work) {
        try {
            return work.call();
        } catch (Exception e) {
            return new TransferResult(0, 0, 0, e);
        }
    }

    private TransferResult writeCsv(Uri file) throws IOException {
        // Built in memory first: opening the file empties it, and it may be the user's only backup.
        List<Expense> expenses = mDao.allExpenses();
        byte[] bytes = csv(expenses);
        try (OutputStream out = new UriFile(mContext, file).openOutput()) {
            out.write(bytes);
        }
        return new TransferResult(expenses.size(), 0, 0, null);
    }

    /** What an export contains now. */
    @WorkerThread
    @NonNull
    public byte[] csv() throws Exception {
        return inTransaction(() -> csv(mDao.allExpenses()));
    }

    private byte[] csv(List<Expense> expenses) throws IOException {
        List<ExpenseTag> links = mDatabase.tagDao().allOfExpenses();
        StringWriter csv = new StringWriter();
        CsvBackup.write(csv, mDao.allGroups(), expenses, mDao.allCategories(), mDao.allTypes(),
            mCurrencies.rates(), Tags.of(mDatabase.tagDao().all()), links);
        return csv.toString().getBytes(StandardCharsets.UTF_8);
    }

    private TransferResult readCsv(Uri file) throws Exception {
        CsvBackup.Contents contents = CsvBackup.read(() -> {
            InputStream in = mContext.getContentResolver().openInputStream(file);
            if (in == null) throw new IOException("Cannot open the file for reading");
            return in;
        });
        ImportPlan plan = inTransaction(() -> {
            ImportPlan p = carryOut(contents);
            mDao.deleteSettledImportRows();
            return p;
        });
        return new TransferResult(plan.addedExpenses(), plan.alreadyPresent, plan.unreadable, null);
    }

    /** Must run in a transaction. */
    private ImportPlan carryOut(CsvBackup.Contents contents) throws Rates.MissingException {
        ImportPlan plan = ImportPlan.create(contents, new ImportPlan.AppData(
            mDao.allGroupsAndTrash(), mDao.allExpensesAndTrash(), mDao.allCategories(),
            mDao.allTypes(), mDao.allImportRows(), mCurrencies.rates(),
            mDatabase.tagDao().all()));
        mCurrencies.save(plan.rates);
        mDao.insertTypes(plan.newTypes);
        mDao.insertCategories(plan.newCategories);
        for (ExpenseGroup group : plan.restoredGroups) {
            mDao.separateFromTrashedGroup(group.id);
            mDao.updateGroup(group);
        }
        for (ExpenseGroup group : plan.newGroups) mDao.insertGroup(group);
        mDao.insertExpenses(plan.newExpenses);
        mDao.updateExpenses(plan.restoredExpenses);
        mDatabase.tagDao().insert(plan.newTags());
        mDatabase.tagDao().insertOfExpenses(plan.newExpenseTags);
        mDao.insertImportRows(plan.newImportRows);
        return plan;
    }

    /** The rows of imported files that could not be read and wait for the user, in file order. */
    @NonNull
    public LiveData<List<ImportRow>> getImportRows() {
        return mDao.observeImportRows();
    }

    /**
     * Adds the expense of an unreadable row as the user corrected it, and takes the row off the
     * list. Keeps the id, category, type, note and tags that the row has. Never changes an expense
     * that is not in the trash: if one has the id of the row by now, the new one gets another id.
     *
     * @param groupName a group with this name is created if there is none
     * @param callback receives false if the row is no longer on the list
     */
    public void addImportRow(@NonNull ImportRow row, @NonNull String groupName, @NonNull String title,
                             @NonNull LocalDateTime date, long amountMinor,
                             @NonNull Callback<Boolean> callback) {
        change(callback, () -> {
            ImportRow stored = mDao.findImportRow(row.id);
            if (stored == null) return false; // double tap
            // With an id, so that an equal expense in the app does not make this one superfluous:
            // the user has decided to add it.
            UUID id = stored.expenseId != null ? stored.expenseId : UUID.randomUUID();
            String group = LegacyMigration.groupName(groupName.trim());
            String currency = stored.currency == null ? Rates.RUPEE : stored.currency;
            Expense inApp = mDao.findExpense(id);
            if (inApp != null) {
                if (inApp.title.equals(title) && inApp.date.equals(date)
                    && inApp.amountMinor == amountMinor && inApp.currency.equals(currency)
                    && (stored.note == null || stored.note.equals(inApp.note))
                    && mDao.findGroup(inApp.groupId).name.equals(group)) {
                    mDao.markImportRowFixed(stored.id, id);
                    return true;
                }
                id = UUID.randomUUID();
            }
            CsvBackup.Row corrected =
                new CsvBackup.Row(group, date, amountMinor, title, id, false);
            if (stored.categoryName != null) corrected.category = stored.categoryName;
            if (stored.typeName != null) corrected.type = stored.typeName;
            corrected.note = stored.note;
            corrected.currency = currency;
            corrected.rate = stored.rate;
            corrected.rateCurrency = stored.rateCurrency;
            corrected.tags = stored.tags;
            CsvBackup.Contents contents = new CsvBackup.Contents();
            contents.rows.add(corrected);
            ImportPlan plan = carryOut(contents);
            // If the app had the expense in the trash, it gets the values that the user has just
            // entered.
            Expense saved = mDao.findExpenseOrTrash(id);
            mDao.updateExpense(new Expense(id, plan.groupIdOf(group), title, date, amountMinor,
                saved.categoryId, saved.typeId, null,
                saved.note != null ? saved.note : stored.note)
                .withCurrency(currency, stored.rate, stored.rateCurrency)
                .withSplit(saved.splitId) // of one from the trash; the row itself has none
                .withFlexible(saved.flexible)
                .settled(mCurrencies.rates(), null));
            // One from the trash keeps its tags, as it keeps its note. If it has none, it gets those of
            // the row.
            TagDao tags = mDatabase.tagDao();
            if (tags.of(id).isEmpty()) {
                FileTags fromRow = new FileTags(tags.all());
                List<ExpenseTag> links = fromRow.linksOf(id, stored.tags);
                tags.insert(fromRow.newTags);
                tags.insertOfExpenses(links);
            }
            mDao.markImportRowFixed(stored.id, id);
            mDao.deleteSettledImportRows();
            return true;
        });
    }

    /**
     * Takes an unreadable row off the list without adding anything.
     *
     * @param callback receives false if it is no longer on the list
     */
    public void dismissImportRow(@NonNull ImportRow row, @NonNull Callback<Boolean> callback) {
        change(callback, () -> mDao.deleteImportRow(row.id) > 0);
    }

    /**
     * Takes all unreadable rows off the list.
     *
     * @param callback receives their number
     */
    public void dismissAllImportRows(@NonNull Callback<Integer> callback) {
        change(callback, mDao::deleteImportRows);
    }
}
