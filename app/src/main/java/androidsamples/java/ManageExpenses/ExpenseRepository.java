package androidsamples.java.ManageExpenses;

import android.content.Context;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.MainThread;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.room.Room;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

/**
 * The only way the screens reach the data. Changes run one after the other on a background thread;
 * callbacks arrive on the main thread.
 */
public class ExpenseRepository {
    /** Receives a result on the main thread. */
    public interface Callback<T> {
        @MainThread
        void onResult(T result);
    }

    /** What an export or import did. Exactly one of the counts or {@link #error} is meaningful. */
    public static final class TransferResult {
        /** Expenses written or added. */
        public final int expenses;
        /** Import only: expenses that were already in the app and were left alone. */
        public final int alreadyPresent;
        /** Import only: rows that could not be read. */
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

    private static ExpenseRepository sInstance;

    private final Context mContext;
    private final ExpenseDatabase mDatabase;
    private final ExpenseDao mDao;
    private final Executor mExecutor = Executors.newSingleThreadExecutor();
    private final Handler mMainThread = new Handler(Looper.getMainLooper());

    private ExpenseRepository(Context context) {
        this(context, Room.databaseBuilder(context, ExpenseDatabase.class, ExpenseDatabase.FILE_NAME)
            .addMigrations(ExpenseDatabase.MIGRATIONS)
            .build());
    }

    /** For tests, which pass an in-memory database. */
    ExpenseRepository(@NonNull Context context, @NonNull ExpenseDatabase database) {
        mContext = context;
        mDatabase = database;
        mDao = database.expenseDao();
    }

    /** Called once, from {@code Application.onCreate}. */
    public static void init(@NonNull Context context) {
        if (sInstance == null) sInstance = new ExpenseRepository(context.getApplicationContext());
    }

    @NonNull
    public static ExpenseRepository getInstance() {
        if (sInstance == null) throw new IllegalStateException("Call init first");
        return sInstance;
    }

    /** All groups, newest first. */
    @NonNull
    public LiveData<List<ExpenseGroup>> getGroups() {
        return mDao.observeGroups();
    }

    /** Emits null when the group does not exist or has been deleted. */
    @NonNull
    public LiveData<ExpenseGroup> getGroup(@NonNull UUID id) {
        return mDao.observeGroup(id);
    }

    /** The expenses of a group, newest first. */
    @NonNull
    public LiveData<List<Expense>> getExpenses(@NonNull UUID groupId) {
        return mDao.observeExpenses(groupId);
    }

    /** Loads an expense once; the result is null if it does not exist. */
    public void loadExpense(@NonNull UUID id, @NonNull Callback<Expense> callback) {
        mExecutor.execute(() -> deliver(callback, mDao.findExpense(id)));
    }

    /** @param callback receives false if a group with this name already exists */
    public void addGroup(@NonNull String name, @NonNull Callback<Boolean> callback) {
        ExpenseGroup group = new ExpenseGroup(UUID.randomUUID(), name, LocalDateTime.now());
        mExecutor.execute(() -> deliver(callback, mDao.insertGroup(group) != -1));
    }

    /** @param callback receives false if another group already has this name */
    public void renameGroup(@NonNull UUID id, @NonNull String name,
                            @NonNull Callback<Boolean> callback) {
        mExecutor.execute(() -> deliver(callback, mDao.renameGroup(id, name) == 1));
    }

    /** Deletes a group together with its expenses. */
    public void deleteGroup(@NonNull UUID id) {
        mExecutor.execute(() -> mDao.deleteGroup(id));
    }

    public void deleteAll() {
        mExecutor.execute(mDao::deleteAll);
    }

    public void addExpense(@NonNull Expense expense) {
        mExecutor.execute(() -> mDao.insertExpense(expense));
    }

    public void updateExpense(@NonNull Expense expense) {
        mExecutor.execute(() -> mDao.updateExpense(expense));
    }

    public void deleteExpense(@NonNull UUID id) {
        mExecutor.execute(() -> mDao.deleteExpense(id));
    }

    /** Writes everything to the file the user picked. */
    public void exportCsv(@NonNull Uri file, @NonNull Callback<TransferResult> callback) {
        mExecutor.execute(() -> deliver(callback, transfer(() -> writeCsv(file))));
    }

    /**
     * Adds the expenses in the file to those already in the app. All or nothing. Fails with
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
        List<ExpenseGroup> groups = mDao.allGroups();
        List<Expense> expenses = mDao.allExpenses();
        // Built in memory first: opening the file empties it, and it may be the user's only backup.
        StringWriter csv = new StringWriter();
        CsvBackup.write(csv, groups, expenses);
        byte[] bytes = csv.toString().getBytes(StandardCharsets.UTF_8);
        // "t" truncates; with plain "w" a longer old file keeps its end.
        try (OutputStream out = mContext.getContentResolver().openOutputStream(file, "wt")) {
            if (out == null) throw new IOException("Cannot open the file for writing");
            out.write(bytes);
        }
        return new TransferResult(expenses.size(), 0, 0, null);
    }

    private TransferResult readCsv(Uri file) throws IOException {
        CsvBackup.Contents contents;
        try (InputStream in = mContext.getContentResolver().openInputStream(file)) {
            if (in == null) throw new IOException("Cannot open the file for reading");
            contents = CsvBackup.read(new InputStreamReader(in, StandardCharsets.UTF_8));
        }
        ImportPlan plan = mDatabase.runInTransaction(() -> {
            ImportPlan p = ImportPlan.create(contents.rows, mDao.allGroups(), mDao.allExpenses());
            for (ExpenseGroup group : p.newGroups) {
                if (mDao.insertGroup(group) == -1) throw new IllegalStateException("Group exists");
            }
            mDao.insertExpenses(p.newExpenses);
            return p;
        });
        return new TransferResult(
            plan.newExpenses.size(), plan.alreadyPresent, contents.unreadable, null);
    }

    private <T> void deliver(Callback<T> callback, T result) {
        mMainThread.post(() -> callback.onResult(result));
    }
}
