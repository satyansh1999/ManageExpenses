package androidsamples.java.ManageExpenses;

import android.content.Context;
import android.content.SharedPreferences;
import android.database.sqlite.SQLiteFullException;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.MainThread;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.annotation.VisibleForTesting;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.Transformations;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.function.Supplier;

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

        TransferResult(int expenses, int alreadyPresent, int unreadable, @Nullable Exception error) {
            this.expenses = expenses;
            this.alreadyPresent = alreadyPresent;
            this.unreadable = unreadable;
            this.error = error;
        }
    }

    /** SQLite on old Android versions allows no more than 999 values in one statement. */
    private static final int MAX_IDS = 500;

    /** The file and key of what {@link #checkClock} remembers. */
    private static final String TRASH_PREFS = "trash";
    private static final String KEY_CLOCK = "clock";

    private static ExpenseRepository sInstance;

    private final Context mContext;
    private final ExpenseDatabase mDatabase;
    private final ExpenseDao mDao;
    private final Supplier<LocalDateTime> mClock;
    /** One thread, so that changes happen in the order in which the user makes them. */
    private final Executor mExecutor = Executors.newSingleThreadExecutor();
    /** For searching and calculating, which must not wait for a long import. */
    private final Executor mReadExecutor = Executors.newSingleThreadExecutor();
    private final Handler mMainThread = new Handler(Looper.getMainLooper());
    private final MutableLiveData<Exception> mFailure = new MutableLiveData<>();

    /** Use {@link #getInstance}. For tests, which pass a database in memory and their own time. */
    @VisibleForTesting
    ExpenseRepository(@NonNull Context context, @NonNull ExpenseDatabase database,
                      @NonNull Supplier<LocalDateTime> clock) {
        mContext = context;
        mDatabase = database;
        mDao = database.expenseDao();
        mClock = clock;
    }

    /** Called once, from {@code Application.onCreate}. Also removes what is in the trash too long. */
    public static void init(@NonNull Context context) {
        if (sInstance != null) return;
        Context app = context.getApplicationContext();
        sInstance = new ExpenseRepository(app,
            ExpenseDatabase.builder(app, ExpenseDatabase.FILE_NAME).build(), LocalDateTime::now);
        sInstance.purgeTrash();
    }

    /** For tests of screens. */
    @VisibleForTesting
    static void setInstance(@Nullable ExpenseRepository repository) {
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
        return isStorageFull(error) ? R.string.save_failed_storage_full : R.string.save_failed;
    }

    static boolean isStorageFull(@NonNull Exception error) {
        for (Throwable t = error; t != null; t = t.getCause()) {
            if (t instanceof SQLiteFullException) return true;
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

    /**
     * When the storage is full, SQLite ends the transaction itself, and Android then fails to end it
     * again. This throws the first exception, which tells the reason, instead of the second one.
     */
    private <T> T inTransaction(Callable<T> work) throws Exception {
        Exception[] reason = new Exception[1];
        try {
            return mDatabase.runInTransaction(() -> {
                try {
                    return work.call();
                } catch (Exception e) {
                    reason[0] = e;
                    throw e;
                }
            });
        } catch (Exception e) {
            throw reason[0] != null ? reason[0] : e;
        }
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

    /** Moves all groups and expenses to the trash. */
    public void deleteAll(@NonNull Callback<UndoToken> callback) {
        changeTrash(callback, () -> {
            List<UUID> ids = new ArrayList<>();
            for (ExpenseGroup group : mDao.allGroups()) ids.add(group.id);
            return trashGroups(ids);
        });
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

    /** Loads an expense once; the result is null if it does not exist or is in the trash. */
    public void loadExpense(@NonNull UUID id, @NonNull Callback<Expense> callback) {
        mExecutor.execute(() -> run(callback, () -> mDao.findExpense(id)));
    }

    /**
     * Prepares a duplicate for the editor, dated as {@link Months#dateForNewExpense} says. It is not
     * saved: {@link #addExpense} does that. The result is null if the expense does not exist.
     */
    public void loadDuplicate(@NonNull UUID id, @NonNull Callback<Expense> callback) {
        change(callback, () -> {
            Expense expense = mDao.findExpense(id);
            ExpenseGroup group = expense == null ? null : mDao.findGroup(expense.groupId);
            return group == null ? null
                : expense.copy(UUID.randomUUID(), Months.dateForNewExpense(group, now()));
        });
    }

    /**
     * Adds an expense. Adding the same id twice, as a double tap may do, adds it once; the second
     * time it gets the new content, as the user may have changed it after it was saved.
     *
     * @param callback receives false if its group has been deleted
     */
    public void addExpense(@NonNull Expense expense, @NonNull Callback<Boolean> callback) {
        change(callback, () -> {
            if (mDao.findGroup(expense.groupId) == null) return false;
            Expense added = withExistingLabels(expense.restoredTo(expense.groupId));
            if (mDao.insertExpenseIfNew(added) < 0) mDao.updateExpense(added);
            mDao.deleteSettledImportRows();
            return true;
        });
    }

    /**
     * Changes an expense. With another {@link Expense#groupId} this moves it to that group.
     *
     * @param callback receives false if the expense or the group has been deleted
     */
    public void updateExpense(@NonNull Expense expense, @NonNull Callback<Boolean> callback) {
        change(callback, () -> {
            if (mDao.findExpense(expense.id) == null || mDao.findGroup(expense.groupId) == null) {
                return false;
            }
            mDao.updateExpense(withExistingLabels(expense.restoredTo(expense.groupId)));
            return true;
        });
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

    private static List<List<UUID>> inParts(List<UUID> ids) {
        List<List<UUID>> parts = new ArrayList<>();
        for (int i = 0; i < ids.size(); i += MAX_IDS) {
            parts.add(ids.subList(i, Math.min(i + MAX_IDS, ids.size())));
        }
        return parts;
    }

    // Undo and trash

    /**
     * Takes back a deletion: everything it moved to the trash is again where it was.
     *
     * @param callback receives false if some of it is no longer in the trash
     */
    public void undo(@NonNull UndoToken token, @NonNull Callback<Boolean> callback) {
        change(callback, () -> {
            boolean complete = true;
            for (UUID id : token.groupIds) complete &= restoreGroup(id) != null;
            int expenses = 0;
            for (List<UUID> part : inParts(token.expenseIds)) expenses += mDao.restoreExpenses(part);
            mDao.deleteSettledImportRows();
            return complete && expenses == token.expenseIds.size();
        });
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
        change(callback, () -> (item.isGroup
            ? mDao.deleteTrashedGroup(item.id) : mDao.deleteTrashedExpense(item.id)) > 0);
    }

    /** Deletes everything in the trash for good. */
    public void emptyTrash(@NonNull Callback<Boolean> callback) {
        change(callback, () -> {
            mDao.deleteAllTrashedExpenses();
            mDao.deleteAllTrashedGroups();
            return true;
        });
    }

    /**
     * Deletes for good what has been in the trash for {@link TrashItem#DAYS_KEPT} days. Called at
     * the start of the app. Goes by the time of an earlier day, not by the present one: what was not
     * due then has to wait, because the clock may be wrong just now.
     */
    void purgeTrash() {
        mExecutor.execute(() -> run(done -> {}, () -> {
            LocalDateTime earlier = checkClock();
            if (earlier == null) return false;
            LocalDateTime until = earlier.minusDays(TrashItem.DAYS_KEPT);
            return inTransaction(() -> {
                mDao.deleteExpensesTrashedUntil(until);
                mDao.deleteGroupsTrashedUntil(until);
                return true;
            });
        }));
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
     * @return the earlier time if it can be trusted and at least a day has passed since, else null
     */
    @Nullable
    private LocalDateTime checkClock() throws Exception {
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
        prefs.edit().putString(KEY_CLOCK, now.toString()).apply(); // last, in case that fails
        return plausible ? earlier : null;
    }

    // Categories and types

    /** In the order to show them. */
    @NonNull
    public LiveData<List<Category>> getCategories() {
        return mDao.observeCategories();
    }

    /** Adds a category at the end of the list. */
    public void addCategory(@NonNull String name, @NonNull String icon, @NonNull String colour,
                            @Nullable UUID usualTypeId, @NonNull Callback<LabelResult> callback) {
        change(callback, () -> {
            int position = 0;
            for (Category c : mDao.allCategories()) position = Math.max(position, c.position + 1);
            return saveCategory(new Category(
                UUID.randomUUID(), name.trim(), icon, colour, usualTypeId, position), true);
        });
    }

    /** Changes the category with the same id. */
    public void updateCategory(@NonNull Category category, @NonNull Callback<LabelResult> callback) {
        change(callback, () -> saveCategory(new Category(category.id, category.name.trim(),
            category.icon, category.colour, category.usualTypeId, category.position), false));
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
            existingType(category.usualTypeId), category.position);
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

    // Search, suggestions and comparison

    /**
     * Searches all groups, again whenever the filter or the data changes. A newer result replaces an
     * older one that is still being worked out.
     *
     * @param filter emits nothing as long as this is null
     */
    @NonNull
    public LiveData<SearchResult> search(@NonNull LiveData<SearchFilter> filter) {
        LiveData<List<ExpenseItem>> all = mDao.observeAllItems();
        return new ComputedLiveData<>(mReadExecutor, () -> {
            SearchFilter chosen = filter.getValue();
            List<ExpenseItem> items = all.getValue();
            return chosen == null || items == null ? null : () -> SearchResult.of(chosen, items);
        }, filter, all);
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
     */
    @NonNull
    public LiveData<Comparison> compare(@NonNull LiveData<List<UUID>> groupIds) {
        return Transformations.<List<UUID>, Comparison>switchMap(groupIds, ids -> {
            if (ids == null) return null;
            LiveData<List<ExpenseGroup>> groups = getGroups();
            LiveData<List<Expense>> expenses = mDao.observeExpensesOf(ids);
            LiveData<List<Category>> categories = getCategories();
            LiveData<List<SpendType>> types = getTypes();
            return new ComputedLiveData<>(mReadExecutor, () -> {
                List<ExpenseGroup> chosen = new ArrayList<>();
                for (ExpenseGroup group : groups.getValue()) {
                    if (ids.contains(group.id)) chosen.add(group);
                }
                List<Expense> e = expenses.getValue();
                List<Category> c = categories.getValue();
                List<SpendType> t = types.getValue();
                LocalDate today = now().toLocalDate();
                return () -> Comparison.create(chosen, e, c, t, today);
            }, groups, expenses, categories, types);
        });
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
        StringWriter csv = new StringWriter();
        List<Expense> expenses = mDao.allExpenses();
        CsvBackup.write(csv, mDao.allGroups(), expenses, mDao.allCategories(), mDao.allTypes());
        byte[] bytes = csv.toString().getBytes(StandardCharsets.UTF_8);
        // "t" truncates; with plain "w" a longer old file keeps its end.
        try (OutputStream out = mContext.getContentResolver().openOutputStream(file, "wt")) {
            if (out == null) throw new IOException("Cannot open the file for writing");
            out.write(bytes);
        }
        return new TransferResult(expenses.size(), 0, 0, null);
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
    private ImportPlan carryOut(CsvBackup.Contents contents) {
        ImportPlan plan = ImportPlan.create(contents, new ImportPlan.AppData(
            mDao.allGroupsAndTrash(), mDao.allExpensesAndTrash(), mDao.allCategories(),
            mDao.allTypes(), mDao.allImportRows()));
        mDao.insertTypes(plan.newTypes);
        mDao.insertCategories(plan.newCategories);
        for (ExpenseGroup group : plan.restoredGroups) {
            mDao.separateFromTrashedGroup(group.id);
            mDao.updateGroup(group);
        }
        for (ExpenseGroup group : plan.newGroups) mDao.insertGroup(group);
        mDao.insertExpenses(plan.newExpenses);
        mDao.updateExpenses(plan.restoredExpenses);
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
     * list. Keeps the id, category and type that the row has. Never changes an expense that is not
     * in the trash: if one has the id of the row by now, the new expense gets another id.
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
            Expense inApp = mDao.findExpense(id);
            if (inApp != null) {
                if (inApp.title.equals(title) && inApp.date.equals(date)
                    && inApp.amountMinor == amountMinor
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
            CsvBackup.Contents contents = new CsvBackup.Contents();
            contents.rows.add(corrected);
            ImportPlan plan = carryOut(contents);
            // If the app had the expense in the trash, it gets the values that the user has just
            // entered.
            Expense saved = mDao.findExpenseOrTrash(id);
            mDao.updateExpense(new Expense(id, plan.groupIdOf(group), title, date, amountMinor,
                saved.categoryId, saved.typeId));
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
