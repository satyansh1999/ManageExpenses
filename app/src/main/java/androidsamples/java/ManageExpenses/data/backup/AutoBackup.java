package androidsamples.java.ManageExpenses.data.backup;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.MainThread;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.annotation.VisibleForTesting;
import androidx.annotation.WorkerThread;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.GeneralSecurityException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutionException;
import java.util.function.Supplier;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.Upkeep;
import androidsamples.java.ManageExpenses.data.database.Converters;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;

/**
 * The automatic backup to a folder on the phone, off until the user turns it on. {@link Upkeep} calls
 * {@link #runIfDue} when the app is opened and in the background.
 *
 * <p>The app deletes only files that it remembers having created, and only if they still have the
 * same name and size. It never looks at what else is in the folder. After installing the app again it
 * remembers none, so the files from before stay for good.
 *
 * <p>Everything slow runs on the backup thread of the repository, so an automatic backup never
 * overlaps with one that the user makes.
 */
@SuppressLint("ApplySharedPref") // on the backup thread, and it must be stored before going on
public final class AutoBackup {
    /** The keys are stored: never change them. */
    public enum Frequency {
        DAILY("daily", R.string.auto_backup_daily),
        WEEKLY("weekly", R.string.auto_backup_weekly),
        MONTHLY("monthly", R.string.auto_backup_monthly);

        final String key;
        @StringRes public final int label;

        Frequency(String key, @StringRes int label) {
            this.key = key;
            this.label = label;
        }

        /**
         * Counts in days, not hours. Otherwise a daily backup would be left out whenever the
         * background work runs a minute earlier than the day before.
         *
         * @param last the last successful backup, or null
         */
        boolean isDue(@Nullable LocalDateTime last, @NonNull LocalDateTime now) {
            if (last == null) return true;
            LocalDate day = last.toLocalDate();
            LocalDate today = now.toLocalDate();
            // In the future: the clock was changed, and waiting for that day could take years.
            if (day.isAfter(today)) return true;
            LocalDate next = this == DAILY ? day.plusDays(1)
                : this == WEEKLY ? day.plusWeeks(1) : day.plusMonths(1);
            return !today.isBefore(next);
        }
    }

    /** Why the last backup failed. The names are stored: never change them. */
    public enum Problem {
        /** The folder is gone, or the app may no longer use it. The user has to choose one again. */
        FOLDER_LOST(R.string.auto_backup_folder_lost),
        /** The stored password cannot be read. The user has to enter one again. */
        PASSWORD_LOST(R.string.auto_backup_password_lost),
        STORAGE_FULL(R.string.auto_backup_storage_full),
        /** The file could not be read again, or is not what was written. */
        CHECK_FAILED(R.string.auto_backup_check_failed),
        FAILED(R.string.auto_backup_failed);

        /** A sentence for the user. */
        @StringRes public final int text;

        Problem(@StringRes int text) {
            this.text = text;
        }
    }

    public static final int DEFAULT_KEEP = 5;
    public static final int MAX_KEEP = 100;

    /** Everything that the settings show. */
    public static final class State {
        public final boolean enabled;
        /** Null if none has been chosen. */
        @Nullable public final Uri folder;
        /** The name of the folder, or "" . */
        @NonNull public final String folderName;
        @NonNull public final Frequency frequency;
        /** How many of its files are kept. */
        public final int keep;
        /** False if the files are plain CSV files, which everyone can read. */
        public final boolean encrypted;
        /** The last backup that was complete, or null. */
        @Nullable public final LocalDateTime lastSuccess;
        /** What went wrong with the last one; null if it was complete. */
        @Nullable public final Problem problem;
        /** When {@link #problem} came up last. */
        @Nullable public final LocalDateTime problemSince;
        public final boolean running;

        private State(SharedPreferences prefs, boolean running) {
            enabled = prefs.getBoolean(ENABLED, false);
            String uri = prefs.getString(FOLDER, null);
            folder = uri == null ? null : Uri.parse(uri);
            folderName = prefs.getString(FOLDER_NAME, "");
            Frequency found = Frequency.WEEKLY;
            for (Frequency f : Frequency.values()) {
                if (f.key.equals(prefs.getString(FREQUENCY, null))) found = f;
            }
            frequency = found;
            keep = prefs.getInt(KEEP, DEFAULT_KEEP);
            encrypted = prefs.getBoolean(ENCRYPTED, true);
            lastSuccess = Converters.toDateTime(prefs.getString(LAST_SUCCESS, null));
            Problem current = null;
            for (Problem p : Problem.values()) {
                if (p.name().equals(prefs.getString(PROBLEM, null))) current = p;
            }
            problem = current;
            problemSince = Converters.toDateTime(prefs.getString(PROBLEM_AT, null));
            this.running = running;
        }
    }

    /** Also named in res/xml/backup_descriptor.xml. */
    public static final String PREFS_NAME = "auto_backup";
    private static final String ENABLED = "enabled";
    private static final String FOLDER = "folder";
    private static final String FOLDER_NAME = "folder_name";
    static final String FREQUENCY = "frequency";
    static final String KEEP = "keep";
    private static final String ENCRYPTED = "encrypted";
    private static final String PASSWORD = "password";
    private static final String LAST_SUCCESS = "last_success";
    private static final String PROBLEM = "problem";
    private static final String PROBLEM_AT = "problem_at";
    private static final String FILES = "files";

    private static final DateTimeFormatter FILE_DATE =
        DateTimeFormatter.ofPattern("uuuu-MM-dd HHmmss", Locale.US);

    private static AutoBackup sInstance;

    private final Context mContext;
    private final ExpenseRepository mRepository;
    private final PasswordBox mPasswordBox;
    private final Supplier<LocalDateTime> mClock;
    private final SharedPreferences mPrefs;
    private final Handler mMainThread = new Handler(Looper.getMainLooper());
    private final MutableLiveData<State> mState;

    @VisibleForTesting
    public AutoBackup(@NonNull Context context, @NonNull ExpenseRepository repository,
                      @NonNull PasswordBox passwordBox, @NonNull Supplier<LocalDateTime> clock) {
        mContext = context;
        mRepository = repository;
        mPasswordBox = passwordBox;
        mClock = clock;
        mPrefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        mState = new MutableLiveData<>(new State(mPrefs, false));
    }

    /** Called once, when the app starts, after {@link ExpenseRepository#init}. */
    public static void init(@NonNull Context context) {
        sInstance = new AutoBackup(context.getApplicationContext(), ExpenseRepository.getInstance(),
            new PasswordBox.Keystore(), LocalDateTime::now);
    }

    /** For tests of screens. */
    @VisibleForTesting
    public static void setInstance(@NonNull AutoBackup backup) {
        sInstance = backup;
    }

    @NonNull
    public static AutoBackup getInstance() {
        if (sInstance == null) throw new IllegalStateException("Call init first");
        return sInstance;
    }

    // For the settings

    /** The settings, the last success and the last problem, again whenever something changes. */
    @NonNull
    public LiveData<State> getState() {
        return mState;
    }

    /**
     * Turns the automatic backup on and makes the first one.
     *
     * @param folder from {@code ActivityResultContracts.OpenDocumentTree}
     * @param keep 1 to {@link #MAX_KEEP}
     * @param password for encrypted files, not empty; or null for plain CSV files, after a warning.
     *     It is copied, so the caller can wipe it at once
     * @param callback receives the state after the first backup, whose {@link State#problem} tells
     *     whether it worked. It stays turned on even if it did not
     */
    @MainThread
    public void turnOn(@NonNull Uri folder, @NonNull Frequency frequency, int keep,
                       @Nullable char[] password, @NonNull ExpenseRepository.Callback<State> callback) {
        char[] copy = password == null ? null : password.clone();
        change(callback, () -> {
            SharedPreferences.Editor edit = mPrefs.edit();
            if (copy != null) edit.putString(PASSWORD, mPasswordBox.seal(copy));
            else edit.remove(PASSWORD);
            useFolder(folder, edit);
            edit.putBoolean(ENABLED, true)
                .putString(FREQUENCY, frequency.key)
                .putInt(KEEP, checkedKeep(keep))
                .putBoolean(ENCRYPTED, copy != null)
                .commit();
            Upkeep.schedule(mContext);
            run();
        }, copy);
    }

    /**
     * Turns the automatic backup off and forgets the password and the permission for the folder. The
     * files stay.
     */
    @MainThread
    public void turnOff(@NonNull ExpenseRepository.Callback<State> callback) {
        change(callback, () -> {
            Uri folder = state().folder;
            mPrefs.edit().putBoolean(ENABLED, false).remove(PASSWORD).remove(PROBLEM)
                .remove(PROBLEM_AT).commit();
            mPasswordBox.destroy();
            if (folder != null) new BackupFolder(mContext, folder).releasePermission();
        }, null);
    }

    /**
     * Uses another folder, or the same one after its permission was lost, and makes a backup there.
     * The files in the old folder stay.
     */
    @MainThread
    public void setFolder(@NonNull Uri folder, @NonNull ExpenseRepository.Callback<State> callback) {
        change(callback, () -> {
            SharedPreferences.Editor edit = mPrefs.edit();
            useFolder(folder, edit);
            edit.commit();
            run();
        }, null);
    }

    @MainThread
    public void setFrequency(@NonNull Frequency frequency,
                             @NonNull ExpenseRepository.Callback<State> callback) {
        change(callback, () -> mPrefs.edit().putString(FREQUENCY, frequency.key).commit(), null);
    }

    /** Takes effect with the next backup, which deletes the files that are too many. */
    @MainThread
    public void setKeep(int keep, @NonNull ExpenseRepository.Callback<State> callback) {
        change(callback, () -> mPrefs.edit().putInt(KEEP, checkedKeep(keep)).commit(), null);
    }

    /**
     * Takes over from a backup how often and how many files, each only if the user has never chosen
     * it here. Changes nothing else, and nothing at all while the automatic backup is turned on.
     *
     * @return whether anything was taken over
     */
    @WorkerThread
    boolean takeOver(@Nullable Frequency frequency, @Nullable Integer keep) {
        if (isEnabled()) return false;
        SharedPreferences.Editor edit = mPrefs.edit();
        boolean changed = false;
        if (frequency != null && !mPrefs.contains(FREQUENCY)) {
            edit.putString(FREQUENCY, frequency.key);
            changed = true;
        }
        if (keep != null && !mPrefs.contains(KEEP)) {
            edit.putInt(KEEP, checkedKeep(keep));
            changed = true;
        }
        if (!changed || !edit.commit()) return false;
        publish(false);
        return true;
    }

    /**
     * Encrypts all further files with this password. Earlier ones keep theirs.
     *
     * @param password not empty. It is copied, so the caller can wipe it at once
     */
    @MainThread
    public void setPassword(@NonNull char[] password,
                            @NonNull ExpenseRepository.Callback<State> callback) {
        char[] copy = password.clone();
        change(callback, () -> {
            SharedPreferences.Editor edit = mPrefs.edit()
                .putString(PASSWORD, mPasswordBox.seal(copy)).putBoolean(ENCRYPTED, true);
            if (state().problem == Problem.PASSWORD_LOST) edit.remove(PROBLEM).remove(PROBLEM_AT);
            edit.commit();
        }, copy);
    }

    /** Writes plain CSV files from now on, without photos and recurring rules. Warn the user first. */
    @MainThread
    public void setPlainCsv(@NonNull ExpenseRepository.Callback<State> callback) {
        change(callback, () -> {
            mPrefs.edit().putBoolean(ENCRYPTED, false).remove(PASSWORD).commit();
            mPasswordBox.destroy();
        }, null);
    }

    /**
     * Goes back to encrypted files while the automatic backup is turned off, so without a password:
     * {@link #turnOn} needs one then. While it is turned on, use {@link #setPassword}.
     */
    @MainThread
    public void setEncryptedWhileOff(@NonNull ExpenseRepository.Callback<State> callback) {
        change(callback, () -> {
            if (state().enabled) throw new IllegalStateException("needs a password");
            mPrefs.edit().putBoolean(ENCRYPTED, true).commit();
        }, null);
    }

    /** Makes a backup now, whether or not one is due. Does nothing if it is turned off. */
    @MainThread
    public void backUpNow(@NonNull ExpenseRepository.Callback<State> callback) {
        change(callback, this::run, null);
    }

    private interface Work {
        void run() throws Exception;
    }

    /** @param secret wiped afterwards */
    private void change(ExpenseRepository.Callback<State> callback, Work work,
                        @Nullable char[] secret) {
        if (secret != null && secret.length == 0) throw new IllegalArgumentException("no password");
        mRepository.backupExecutor().execute(() -> {
            Exception error = null;
            try {
                work.run();
            } catch (Exception e) {
                error = e;
            }
            if (secret != null) Arrays.fill(secret, '\0');
            Exception failure = error;
            State state = publish(false);
            mMainThread.post(() -> {
                if (failure == null) callback.onResult(state);
                else callback.onError(failure);
            });
        });
    }

    /** What to tell the user when {@code onError} is called: the settings were not changed. */
    @StringRes
    public static int describeFailure(@NonNull Exception error) {
        return error instanceof BackupFolder.LostException ? R.string.auto_backup_folder_unusable
            : error instanceof GeneralSecurityException ? R.string.auto_backup_password_not_stored
            : R.string.auto_backup_failed;
    }

    private static int checkedKeep(int keep) {
        return Math.max(1, Math.min(MAX_KEEP, keep));
    }

    private void useFolder(Uri uri, SharedPreferences.Editor edit) throws IOException {
        BackupFolder folder = new BackupFolder(mContext, uri);
        folder.keepPermission();
        Uri old = state().folder;
        edit.putString(FOLDER_NAME, folder.check()).putString(FOLDER, uri.toString())
            .remove(PROBLEM).remove(PROBLEM_AT);
        if (old != null && !old.equals(uri)) {
            new BackupFolder(mContext, old).releasePermission();
            edit.remove(FILES);
        }
    }

    private State state() {
        return new State(mPrefs, false);
    }

    private State publish(boolean running) {
        State state = new State(mPrefs, running);
        mState.postValue(state);
        return state;
    }

    // For the background work

    public boolean isEnabled() {
        return state().enabled;
    }

    /**
     * Makes a backup if one is due. If none is due, still notices when the folder is lost, so that
     * the user learns of it before a backup is missing.
     */
    public void runIfDue() {
        if (!isEnabled()) return; // without waking the backup thread
        mRepository.backupExecutor().execute(this::runIfDueNow);
    }

    /** As {@link #runIfDue}, and waits until it is done. */
    @WorkerThread
    public void runIfDueAndWait() throws InterruptedException {
        if (!isEnabled()) return;
        try {
            mRepository.backupExecutor().submit(this::runIfDueNow).get();
        } catch (ExecutionException e) {
            throw new IllegalStateException(e.getCause());
        }
    }

    private void runIfDueNow() {
        State state = state();
        if (!state.enabled) return;
        if (state.frequency.isDue(state.lastSuccess, now())) {
            run();
        } else {
            try {
                openFolder(state);
                if (state.problem != Problem.FOLDER_LOST) return;
                // It is back, for example because the memory card was put in again.
                mPrefs.edit().remove(PROBLEM).remove(PROBLEM_AT).commit();
            } catch (IOException e) {
                recordProblem(Problem.FOLDER_LOST);
            }
        }
        publish(false);
    }

    private LocalDateTime now() {
        return mClock.get();
    }

    private void recordProblem(Problem problem) {
        mPrefs.edit().putString(PROBLEM, problem.name())
            .putString(PROBLEM_AT, Converters.fromDateTime(now())).commit();
    }

    private BackupFolder openFolder(State state) throws IOException {
        if (state.folder == null) throw new BackupFolder.LostException(null);
        BackupFolder folder = new BackupFolder(mContext, state.folder);
        folder.check();
        return folder;
    }

    /** Makes a backup and records how it went. */
    private void run() {
        State state = state();
        if (!state.enabled) return;
        publish(true);
        char[] password = null;
        try {
            if (state.encrypted) password = readPassword();
            BackupFolder folder = openFolder(state);
            List<OwnFile> files = readFiles();
            deleteIncomplete(folder, files);
            write(folder, files, password);
            mPrefs.edit().putString(LAST_SUCCESS, Converters.fromDateTime(now()))
                .remove(PROBLEM).remove(PROBLEM_AT).commit();
            deleteOld(folder, files, state.keep);
        } catch (Exception e) {
            recordProblem(describe(e));
        } finally {
            if (password != null) Arrays.fill(password, '\0');
        }
    }

    private static Problem describe(Exception e) {
        if (e instanceof BackupFolder.LostException) return Problem.FOLDER_LOST;
        if (e instanceof GeneralSecurityException) return Problem.PASSWORD_LOST;
        if (e instanceof BackupException) return Problem.CHECK_FAILED;
        return ExpenseRepository.isStorageFull(e) ? Problem.STORAGE_FULL : Problem.FAILED;
    }

    private char[] readPassword() throws GeneralSecurityException {
        String sealed = mPrefs.getString(PASSWORD, null);
        if (sealed == null) throw new GeneralSecurityException("No password");
        return mPasswordBox.open(sealed);
    }

    private void write(BackupFolder folder, List<OwnFile> files, @Nullable char[] password)
        throws Exception {
        String name = "ManageExpenses " + FILE_DATE.format(now());
        BackupFolder.Document created = password != null
            ? folder.create(name + BackupJob.EXTENSION, BackupJob.MIME_TYPE)
            : folder.create(name + ".csv", "text/csv");
        // Remembered before anything is written: if the app is closed now, the next run deletes it.
        OwnFile file = new OwnFile(created.id, created.name, -1, false);
        files.add(file);
        storeFiles(files);
        BackupTarget target = folder.file(created.id);
        try {
            if (password != null) mRepository.backupJob().write(target, password, now());
            else writeCsv(target);
        } catch (Exception e) {
            target.delete();
            throw e;
        }
        BackupFolder.Document written = folder.find(created.id);
        file.size = written == null ? -1 : written.size;
        file.complete = true;
        storeFiles(files);
    }

    private void writeCsv(BackupTarget target) throws Exception {
        byte[] csv = mRepository.csv();
        try (OutputStream out = target.openOutput()) {
            out.write(csv);
            out.flush();
            BackupJob.sync(out);
        }
        try (InputStream in = target.openInput()) {
            byte[] buffer = new byte[64 * 1024];
            int position = 0;
            for (int n; (n = in.read(buffer)) != -1; position += n) {
                boolean same = position + n <= csv.length && Arrays.equals(
                    Arrays.copyOf(buffer, n), Arrays.copyOfRange(csv, position, position + n));
                if (!same) throw new BackupException(BackupException.Reason.DAMAGED);
            }
            if (position != csv.length) throw new BackupException(BackupException.Reason.DAMAGED);
        }
    }

    // The files of this app in the folder

    private static final class OwnFile {
        final String id;
        final String name;
        /** -1 if unknown. */
        long size;
        boolean complete;

        OwnFile(String id, String name, long size, boolean complete) {
            this.id = id;
            this.name = name;
            this.size = size;
            this.complete = complete;
        }

        /** Whether the user has left it as it was. If not, it is no longer the app's to delete. */
        boolean isUnchanged(@Nullable BackupFolder.Document document) {
            return document != null && document.name.equals(name)
                && (!complete || size < 0 || document.size < 0 || document.size == size);
        }
    }

    /** In the order in which they were written, which stays right when the clock is changed. */
    private List<OwnFile> readFiles() {
        List<OwnFile> files = new ArrayList<>();
        try {
            JSONArray array = new JSONArray(mPrefs.getString(FILES, "[]"));
            for (int i = 0; i < array.length(); i++) {
                JSONObject file = array.getJSONObject(i);
                files.add(new OwnFile(file.getString("id"), file.getString("name"),
                    file.getLong("size"), file.getBoolean("complete")));
            }
        } catch (JSONException e) {
            files.clear(); // then no file is deleted
        }
        return files;
    }

    private void storeFiles(List<OwnFile> files) throws IOException {
        JSONArray array = new JSONArray();
        try {
            for (OwnFile file : files) {
                array.put(new JSONObject().put("id", file.id).put("name", file.name)
                    .put("size", file.size).put("complete", file.complete));
            }
        } catch (JSONException e) {
            throw new IllegalStateException(e); // cannot happen with texts and whole numbers
        }
        if (!mPrefs.edit().putString(FILES, array.toString()).commit()) {
            throw new IOException("Cannot store the settings");
        }
    }

    private void deleteIncomplete(BackupFolder folder, List<OwnFile> files) throws IOException {
        for (OwnFile file : new ArrayList<>(files)) {
            if (file.complete) continue;
            if (file.isUnchanged(folder.find(file.id))) folder.file(file.id).delete();
            files.remove(file);
        }
        storeFiles(files);
    }

    /** Only after a new backup is complete, so that there is always one. */
    private void deleteOld(BackupFolder folder, List<OwnFile> files, int keep) throws IOException {
        for (OwnFile file : new ArrayList<>(files)) {
            if (!file.isUnchanged(folder.find(file.id))) files.remove(file);
        }
        while (files.size() > keep) {
            OwnFile oldest = files.get(0);
            folder.file(oldest.id).delete();
            files.remove(oldest);
        }
        storeFiles(files);
    }
}
