package androidsamples.java.ManageExpenses.data.backup;

import android.content.Context;
import android.os.Build;

import androidx.annotation.NonNull;
import androidx.annotation.WorkerThread;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.SyncFailedException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import androidsamples.java.ManageExpenses.data.database.ExpenseDao;
import androidsamples.java.ManageExpenses.data.database.ExpenseDatabase;
import androidsamples.java.ManageExpenses.data.model.Category;
import androidsamples.java.ManageExpenses.data.model.ExpenseGroup;
import androidsamples.java.ManageExpenses.data.model.ExpensePhoto;
import androidsamples.java.ManageExpenses.data.model.SpendType;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.data.repository.PhotoStore;
import androidsamples.java.ManageExpenses.logic.money.AppCurrency;

/**
 * Writes encrypted backups ({@link BackupContent} inside {@link BackupCrypto}) and restores them. For
 * {@link ExpenseRepository} and {@link AutoBackup}, on the backup thread only.
 */
public final class BackupJob {
    public static final String EXTENSION = ".mebackup";
    /** Has no type of its own, and with a wrong one some file apps would append another extension. */
    public static final String MIME_TYPE = "application/octet-stream";

    private final Context mContext;
    private final ExpenseDatabase mDatabase;
    private final PhotoStore mPhotos;
    /** Photos of a backup that is being restored. In the same storage as the others, to move them. */
    private final File mRestoreDirectory;

    public BackupJob(@NonNull Context context, @NonNull ExpenseDatabase database,
                     @NonNull PhotoStore photos) {
        mContext = context;
        mDatabase = database;
        mPhotos = photos;
        mRestoreDirectory = new File(context.getFilesDir(), "restore");
    }

    /** Everything in the database, as it is at one moment. */
    private BackupContent.Data readAll() {
        return mDatabase.runInTransaction(() -> {
            BackupContent.Data data = new BackupContent.Data();
            ExpenseDao dao = mDatabase.expenseDao();
            data.types.addAll(dao.allTypes());
            data.categories.addAll(dao.allCategories());
            data.groups.addAll(dao.allGroupsAndTrash());
            data.expenses.addAll(dao.allExpensesAndTrash());
            data.photos.addAll(mDatabase.photoDao().all());
            data.rules.addAll(mDatabase.recurringDao().allRules());
            data.occurrences.addAll(mDatabase.recurringDao().allOccurrences());
            data.tags.addAll(mDatabase.tagDao().all());
            data.expenseTags.addAll(mDatabase.tagDao().allOfExpenses());
            data.ruleTags.addAll(mDatabase.tagDao().allOfRules());
            data.searches.addAll(mDatabase.savedSearchDao().all());
            data.rates = mDatabase.currencyDao().rates();
            return data;
        });
    }

    // Writing

    /** Writes a backup and checks it. Deletes the file if either fails. */
    @WorkerThread
    @NonNull
    public BackupResult write(@NonNull BackupTarget file, @NonNull char[] password,
                              @NonNull LocalDateTime now) throws IOException {
        // First, because opening the file empties it, and it may be the user's only backup.
        BackupContent.Data data = readAll();
        data.settings = SettingsBackup.collect(mContext);
        Start written = new Start();
        int missing;
        OutputStream out = file.openOutput();
        try {
            try (BackupCrypto.Writer encrypted =
                     BackupCrypto.encrypt(written.copyFrom(out), password)) {
                missing = BackupContent.write(encrypted, data, mPhotos::file, now);
                encrypted.finish();
                sync(out);
            } finally {
                out.close(); // if deriving the key has failed, nothing else does
            }
            check(file, password, written);
        } catch (IOException | RuntimeException e) {
            file.delete();
            throw e;
        }
        return new BackupResult(data.expenses.size(), data.photos.size() - missing,
            data.rules.size(), 0, missing, 0);
    }

    /** Has Android write the file to the storage now, if it is a real file. */
    static void sync(OutputStream out) throws IOException {
        if (!(out instanceof FileOutputStream)) return;
        try {
            ((FileOutputStream) out).getFD().sync();
        } catch (SyncFailedException e) {
            // Goes through a pipe to another app, such as one for a cloud.
        }
    }

    /**
     * Reads the whole file again. {@link BackupCrypto} finds every changed or missing byte, but a file
     * app could still return an older backup with the same password, so the start is compared too.
     */
    private static void check(BackupTarget file, char[] password, Start written) throws IOException {
        Start read = new Start();
        BackupCrypto.open(() -> read.copyFrom(file.openInput()), password).close();
        if (!Arrays.equals(read.bytes, written.bytes)) {
            throw new BackupException(BackupException.Reason.DAMAGED);
        }
    }

    /** The first bytes of a file as they pass by. They contain the salt, which no other file has. */
    private static final class Start {
        final byte[] bytes = new byte[BackupCrypto.HEADER_LENGTH];
        private int mLength;

        private void add(byte[] from, int offset, int count) {
            int added = Math.min(count, bytes.length - mLength);
            if (added <= 0) return;
            System.arraycopy(from, offset, bytes, mLength, added);
            mLength += added;
        }

        OutputStream copyFrom(OutputStream out) {
            return new OutputStream() {
                @Override
                public void write(int b) throws IOException {
                    write(new byte[] {(byte) b}, 0, 1);
                }

                @Override
                public void write(@NonNull byte[] from, int offset, int count) throws IOException {
                    add(from, offset, count);
                    out.write(from, offset, count);
                }

                @Override
                public void flush() throws IOException {
                    out.flush();
                }

                @Override
                public void close() throws IOException {
                    out.close();
                }
            };
        }

        InputStream copyFrom(InputStream in) {
            return new InputStream() {
                @Override
                public int read() throws IOException {
                    byte[] one = new byte[1];
                    return read(one, 0, 1) < 0 ? -1 : one[0] & 0xFF;
                }

                @Override
                public int read(@NonNull byte[] to, int offset, int count) throws IOException {
                    int n = in.read(to, offset, count);
                    add(to, offset, n);
                    return n;
                }

                @Override
                public void close() throws IOException {
                    in.close();
                }
            };
        }
    }

    // Restoring

    /**
     * Adds what the backup has and the app does not have, also the files of photos that the app only
     * has in its database: Android's own backup leaves the files out.
     *
     * <p>The photos are first copied to a directory of their own. They are moved to their place inside
     * the transaction, and deleted again if that fails. If the app is closed at that moment, the
     * database takes back the transaction, and {@link PhotoStore#cleanUp} finds the files later.
     *
     * <p>Changes no settings: whoever calls this takes over {@link BackupResult#settings}.
     */
    @WorkerThread
    @NonNull
    public BackupResult restore(@NonNull BackupTarget file, @NonNull char[] password,
                                @NonNull LocalDateTime now) throws Exception {
        deleteLeftovers();
        try (BackupCrypto.Verified backup = BackupCrypto.open(
                 () -> new BufferedInputStream(file.openInput(), 64 * 1024), password);
             InputStream content = backup.content()) {
            BackupContent.Reader reader = new BackupContent.Reader(content);
            BackupContent.Data data = reader.readData();
            Set<UUID> known = new HashSet<>(mDatabase.photoDao().allIds());
            Set<UUID> wanted = new HashSet<>();
            for (ExpensePhoto photo : data.photos) {
                if (!known.contains(photo.id) || !mPhotos.file(photo.id).exists()) {
                    wanted.add(photo.id);
                }
            }
            if (!mRestoreDirectory.mkdirs()) throw new IOException("Cannot make a directory");
            Map<UUID, File> photos = reader.readPhotos(wanted, mRestoreDirectory);
            RestorePlan plan = add(data, photos, now);
            return new BackupResult(plan.addedExpenses(),
                plan.newPhotos.size() + plan.returnedPhotos.size(), plan.newRules.size(),
                plan.alreadyPresent, plan.photosMissing, plan.photosTooMany)
                .withSettings(SettingsBackup.prepare(data.settings, plan.categoryIds(),
                    plan.groupIds(), Build.VERSION.SDK_INT));
        } finally {
            deleteLeftovers();
        }
    }

    private RestorePlan add(BackupContent.Data data, Map<UUID, File> photos, LocalDateTime now)
        throws Exception {
        synchronized (mPhotos.filesLock) {
            List<UUID> moved = new ArrayList<>();
            boolean done = false;
            try {
                RestorePlan plan = mDatabase.transact(() -> {
                    RestorePlan p = RestorePlan.create(data, readAll(), photos.keySet(), now);
                    carryOut(p);
                    for (ExpensePhoto photo : p.newPhotos) {
                        moved.add(photo.id);
                        mPhotos.moveIn(photos.get(photo.id), photo.id);
                    }
                    for (UUID id : p.returnedPhotos) {
                        moved.add(id);
                        mPhotos.moveIn(photos.get(id), id);
                    }
                    return p;
                });
                done = true;
                AppCurrency.remember(mContext, plan.rates.main);
                return plan;
            } finally {
                if (!done) for (UUID id : moved) mPhotos.file(id).delete();
            }
        }
    }

    private void carryOut(RestorePlan plan) {
        ExpenseDao dao = mDatabase.expenseDao();
        mDatabase.currencyDao().save(plan.rates);
        for (SpendType type : plan.changedTypes) dao.updateType(type);
        dao.insertTypes(plan.newTypes);
        for (Category category : plan.changedCategories) dao.updateCategory(category);
        dao.insertCategories(plan.newCategories);
        for (ExpenseGroup group : plan.restoredGroups) {
            dao.separateFromTrashedGroup(group.id);
            dao.updateGroup(group);
        }
        for (ExpenseGroup group : plan.newGroups) dao.insertGroup(group);
        dao.insertExpenses(plan.newExpenses);
        dao.updateExpenses(plan.restoredExpenses);
        mDatabase.photoDao().insert(plan.newPhotos);
        mDatabase.recurringDao().insertRules(plan.newRules);
        mDatabase.recurringDao().insertOccurrences(plan.occurrences);
        mDatabase.tagDao().insert(plan.newTags);
        mDatabase.tagDao().insertOfExpenses(plan.newExpenseTags);
        mDatabase.tagDao().insertOfRules(plan.newRuleTags);
        mDatabase.savedSearchDao().insert(plan.newSearches);
        dao.deleteSettledImportRows();
    }

    /** Deletes what a restore has left behind, for example when the app was closed. */
    @WorkerThread
    public void deleteLeftovers() {
        File[] files = mRestoreDirectory.listFiles();
        if (files != null) for (File file : files) file.delete();
        mRestoreDirectory.delete();
    }
}
