package androidsamples.java.ManageExpenses.data.backup;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.work.Worker;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.backup.AutoBackup.Frequency;
import androidsamples.java.ManageExpenses.data.backup.AutoBackup.Problem;
import androidsamples.java.ManageExpenses.data.backup.AutoBackup.State;
import androidsamples.java.ManageExpenses.data.database.ExpenseDatabase;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.ExpenseGroup;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.FakeFolder;
import androidsamples.java.ManageExpenses.testing.FakePasswordBox;
import androidsamples.java.ManageExpenses.testing.NoWork;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.ui.theme.ColourTheme;
import androidsamples.java.ManageExpenses.ui.theme.ThemePrefs;

/** The automatic backup, with a folder and a password store that can fail. */
@RunWith(AndroidJUnit4.class)
public class AutoBackupTest {
    private static final char[] PASSWORD = "correct horse".toCharArray();

    private final Context mContext = ApplicationProvider.getApplicationContext();
    private final Uri mUri = FakeFolder.uri();
    private LocalDateTime mNow = LocalDateTime.of(2026, 3, 1, 8, 0);
    private FakeFolder mFolder;
    private FakePasswordBox mBox;
    private ExpenseDatabase mDatabase;
    private ExpenseRepository mRepository;
    private AutoBackup mBackup;

    @Before
    public void open() {
        NoWork.start(mContext);
        mFolder = FakeFolder.create();
        mBox = new FakePasswordBox();
        mDatabase = ExpenseDatabase.builder(mContext, null).allowMainThreadQueries().build();
        mRepository = new ExpenseRepository(mContext, mDatabase, () -> mNow);
        ExpenseGroup food = new ExpenseGroup(UUID.randomUUID(), "Food", mNow);
        mDatabase.expenseDao().insertGroup(food);
        mDatabase.expenseDao().insertExpenses(Collections.singletonList(
            new Expense(UUID.randomUUID(), food.id, "Tea", mNow, 5)));
        startApp();
    }

    private void startApp() {
        mBackup = new AutoBackup(mContext, mRepository, mBox, () -> mNow);
    }

    @After
    public void close() {
        mDatabase.close();
    }

    private State turnOn(Frequency frequency, int keep, char[] password) {
        return Await.result(c -> mBackup.turnOn(mUri, frequency, keep, password, c));
    }

    private State backUpNow() {
        mNow = mNow.plusMinutes(1);
        return Await.result(mBackup::backUpNow);
    }

    private State runIfDue() throws Exception {
        mBackup.runIfDueAndWait();
        Screens.settle(); // lets the last state through
        return Await.value(mBackup.getState());
    }

    private static String name(String time, String extension) {
        return "ManageExpenses " + time + extension;
    }

    // Making backups

    @Test
    public void frequencies() {
        LocalDateTime last = LocalDateTime.of(2026, 1, 31, 23, 59);
        for (Frequency f : Frequency.values()) {
            assertTrue(f.isDue(null, last));
            assertFalse(f.isDue(last, last.plusSeconds(30)));
            assertTrue("the clock was set back", f.isDue(last, last.minusDays(2)));
        }
        assertTrue("another day, not 24 hours", Frequency.DAILY.isDue(last, last.plusMinutes(2)));
        assertFalse(Frequency.WEEKLY.isDue(last, last.plusDays(6)));
        assertTrue(Frequency.WEEKLY.isDue(last, last.plusDays(7).withHour(0)));
        assertFalse(Frequency.MONTHLY.isDue(last, LocalDateTime.of(2026, 2, 27, 23, 0)));
        assertTrue(Frequency.MONTHLY.isDue(last, LocalDateTime.of(2026, 2, 28, 0, 0)));
    }

    @Test
    public void turningOn_makesTheFirstBackup_whichCanBeRestored() throws Exception {
        assertFalse(Await.value(mBackup.getState()).enabled);
        mBackup.runIfDueAndWait();
        assertEquals("off until the user turns it on", 0, mFolder.names().length);

        State state = turnOn(Frequency.DAILY, 3, PASSWORD);
        assertTrue(state.enabled && state.encrypted && !state.running);
        assertEquals(mUri, state.folder);
        assertEquals("chosen folder", state.folderName);
        assertEquals(mNow, state.lastSuccess);
        assertNull(state.problem);
        assertEquals("correct horse", new String(PASSWORD)); // not wiped for the caller
        String name = name("2026-03-01 080000", ".mebackup");
        assertArrayEquals(new String[] {name}, mFolder.names());

        String prefs = mContext.getSharedPreferences(AutoBackup.PREFS_NAME, 0).getAll().toString();
        assertFalse("only sealed", prefs.contains("correct horse"));

        mDatabase.clearAllTables();
        BackupResult result = Await.result(c -> mRepository.restoreBackup(
            Uri.fromFile(new File(mFolder.directory, name)), PASSWORD, c));
        assertEquals(1, result.expenses);
    }

    @Test
    public void runsOnlyWhenDue_andOnceIfStartedTwice() throws Exception {
        turnOn(Frequency.DAILY, 10, PASSWORD);
        runIfDue();
        assertEquals(1, mFolder.names().length);
        mNow = mNow.plusDays(1).withHour(0);
        mBackup.runIfDue(); // the app is opened while the background work runs
        runIfDue();
        assertEquals(2, mFolder.names().length);

        startApp(); // the settings are kept
        mNow = mNow.plusDays(1);
        State state = runIfDue();
        assertEquals(3, mFolder.names().length);
        assertEquals(mNow, state.lastSuccess);
    }

    @Test
    public void plainCsv() throws Exception {
        State state = turnOn(Frequency.DAILY, 3, null);
        assertFalse(state.encrypted);
        assertNull(state.problem);
        File file = new File(mFolder.directory, name("2026-03-01 080000", ".csv"));
        assertArrayEquals(mRepository.csv(), Files.readAllBytes(file.toPath()));
        assertTrue(new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8)
            .contains("Tea"));

        // Changing over keeps counting the files of both kinds.
        state = Await.result(c -> mBackup.setPassword(PASSWORD, c));
        assertTrue(state.encrypted);
        assertNull(backUpNow().problem);
        assertTrue(mFolder.names()[1].endsWith(".mebackup"));
        state = Await.result(mBackup::setPlainCsv);
        assertFalse(state.encrypted);
        assertTrue(mBox.lost);
        assertNull(backUpNow().problem);
        assertEquals(3, mFolder.names().length);
    }

    // Keeping the newest

    @Test
    public void onlyTheNewestAreKept() {
        turnOn(Frequency.DAILY, 2, PASSWORD);
        backUpNow();
        backUpNow();
        backUpNow();
        assertArrayEquals(new String[] {name("2026-03-01 080200", ".mebackup"),
            name("2026-03-01 080300", ".mebackup")}, mFolder.names());
        assertEquals(1, Await.<State>result(c -> mBackup.setKeep(0, c)).keep);
        assertEquals(AutoBackup.MAX_KEEP, Await.<State>result(c -> mBackup.setKeep(999, c)).keep);
        Await.<State>result(c -> mBackup.setKeep(1, c));
        assertEquals(2, mFolder.names().length);
        backUpNow();
        assertArrayEquals(new String[] {name("2026-03-01 080400", ".mebackup")}, mFolder.names());
    }

    @Test
    public void theOldestIsTheOneWrittenFirst_whateverTheClockSays() {
        turnOn(Frequency.DAILY, 2, PASSWORD);
        mNow = mNow.minusYears(1);
        backUpNow();
        backUpNow();
        assertArrayEquals(new String[] {name("2025-03-01 080100", ".mebackup"),
            name("2025-03-01 080200", ".mebackup")}, mFolder.names());
    }

    @Test
    public void otherFiles_areNeverTouched() throws Exception {
        // Exactly as the app names its files, but from another phone or an earlier installation.
        String foreign = name("2020-01-01 080000", ".mebackup");
        mFolder.put(foreign, "x");
        mFolder.put("holiday.jpg", "x");
        turnOn(Frequency.DAILY, 1, PASSWORD);
        String first = name("2026-03-01 080000", ".mebackup");
        mFolder.put(first, "the user has put something else here");
        backUpNow();
        String second = name("2026-03-01 080100", ".mebackup");
        assertTrue(new File(mFolder.directory, second)
            .renameTo(new File(mFolder.directory, "keep this one.mebackup")));
        backUpNow();
        backUpNow();
        assertArrayEquals(new String[] {foreign, first, name("2026-03-01 080300", ".mebackup"),
            "holiday.jpg", "keep this one.mebackup"}, mFolder.names());
        assertFalse("not even looked at", mFolder.wasListed);
    }

    @Test
    public void aFailedBackup_deletesNoOlderOne() {
        turnOn(Frequency.DAILY, 1, PASSWORD);
        mFolder.broken = true;
        State state = backUpNow();
        assertEquals(Problem.FAILED, state.problem);
        assertEquals(mNow, state.problemSince);
        assertEquals(mNow.minusMinutes(1), state.lastSuccess);
        assertArrayEquals(new String[] {name("2026-03-01 080000", ".mebackup")}, mFolder.names());

        mFolder.broken = false;
        assertNull(backUpNow().problem);
        assertEquals(1, mFolder.names().length);
    }

    @Test
    public void incompleteFile_isDeletedByTheNextBackup() throws Exception {
        turnOn(Frequency.DAILY, 5, PASSWORD);
        // The app was closed while it wrote: the file was remembered as not complete.
        String half = name("2026-03-01 080030", ".mebackup");
        mFolder.put(half, "half");
        SharedPreferences prefs = mContext.getSharedPreferences(AutoBackup.PREFS_NAME, 0);
        String files = prefs.getString("files", "");
        prefs.edit().putString("files", files.substring(0, files.length() - 1) + ",{\"id\":\"" + half
            + "\",\"name\":\"" + half + "\",\"size\":-1,\"complete\":false}]").commit();
        backUpNow();
        assertArrayEquals(new String[] {name("2026-03-01 080000", ".mebackup"),
            name("2026-03-01 080100", ".mebackup")}, mFolder.names());
    }

    // Problems

    @Test
    public void lostFolder_isNoticedAndCanBeChosenAgain() throws Exception {
        turnOn(Frequency.MONTHLY, 5, PASSWORD);
        mFolder.gone = true;
        assertEquals("although none is due", Problem.FOLDER_LOST, runIfDue().problem);
        mFolder.gone = false;
        assertNull("the memory card is back", runIfDue().problem);

        FakeFolder.takeBackPermission();
        State state = runIfDue();
        assertEquals(Problem.FOLDER_LOST, state.problem);
        assertTrue(state.enabled);
        mNow = mNow.plusMinutes(1);
        state = Await.result(c -> mBackup.setFolder(mUri, c));
        assertNull(state.problem);
        assertEquals("a backup is made at once", mNow, state.lastSuccess);
    }

    @Test
    public void unusableFolder_isRefused() {
        mFolder.gone = true;
        Exception error = Await.error(c -> mBackup.turnOn(
            mUri, Frequency.DAILY, 5, PASSWORD, cast(c)));
        assertEquals(R.string.auto_backup_folder_unusable, AutoBackup.describeFailure(error));
        assertFalse(Await.value(mBackup.getState()).enabled);
    }

    @SuppressWarnings("unchecked")
    private static ExpenseRepository.Callback<State> cast(ExpenseRepository.Callback<?> callback) {
        return (ExpenseRepository.Callback<State>) callback;
    }

    @Test
    public void readOnlyFolder_staysOnWithAProblem() {
        mFolder.readOnly = true;
        State state = turnOn(Frequency.DAILY, 5, PASSWORD);
        assertTrue(state.enabled);
        assertEquals(Problem.FAILED, state.problem);
        assertNull(state.lastSuccess);
    }

    @Test
    public void lostPassword() {
        turnOn(Frequency.DAILY, 5, PASSWORD);
        mBox.lost = true;
        assertEquals(Problem.PASSWORD_LOST, backUpNow().problem);
        assertEquals("never written without encryption", 1, mFolder.names().length);
        assertNull(Await.<State>result(c -> mBackup.setPassword(PASSWORD, c)).problem);
        assertNull(backUpNow().problem);

        mBox.refuses = true;
        Exception error = Await.error(c -> mBackup.setPassword(PASSWORD, cast(c)));
        assertEquals(R.string.auto_backup_password_not_stored, AutoBackup.describeFailure(error));
        assertNull("the old one is still there", backUpNow().problem);
    }

    @Test
    public void turningOff_keepsTheFiles_andForgetsThePassword() throws Exception {
        turnOn(Frequency.DAILY, 1, PASSWORD);
        State state = Await.result(mBackup::turnOff);
        assertFalse(state.enabled);
        assertTrue(mBox.lost);
        assertNull(mContext.getSharedPreferences(AutoBackup.PREFS_NAME, 0)
            .getString("password", null));
        assertTrue(mContext.getContentResolver().getPersistedUriPermissions().isEmpty());
        mNow = mNow.plusDays(5);
        mBackup.runIfDueAndWait();
        backUpNow();
        assertEquals(1, mFolder.names().length);

        // Turned on again, it still knows its own files.
        assertNull(turnOn(Frequency.DAILY, 1, PASSWORD).problem);
        assertEquals(1, mFolder.names().length);
    }

    // Settings in the backup

    private SharedPreferences prefs(String file) {
        return mContext.getSharedPreferences(file, Context.MODE_PRIVATE);
    }

    private BackupResult restore(String name) {
        BackupResult result = Await.result(c -> mRepository.restoreBackup(
            Uri.fromFile(new File(mFolder.directory, name)), PASSWORD, c));
        assertNull(result.error);
        return result;
    }

    @Test
    public void automaticBackup_hasTheSettings_butDoesNotTurnItselfOn() {
        ThemePrefs.setColourTheme(mContext, ColourTheme.DRACULA);
        turnOn(Frequency.MONTHLY, 10, PASSWORD);
        String name = mFolder.names()[0];

        // A new phone, on which the folder can be seen.
        for (String file : SettingsBackup.LEFT_OUT.keySet()) prefs(file).edit().clear().commit();
        mDatabase.clearAllTables();
        startApp();
        AutoBackup.setInstance(mBackup);
        assertTrue(restore(name).settingsTakenOver);
        assertEquals(ColourTheme.DRACULA, ThemePrefs.colourTheme(mContext));
        State state = Await.value(mBackup.getState());
        assertEquals("the screen shows them at once", Frequency.MONTHLY, state.frequency);
        assertEquals(10, state.keep);
        assertFalse(state.enabled);
        assertTrue(state.encrypted);
        assertNull(state.folder);
        assertEquals(Set.of("frequency", "keep"),
            prefs(AutoBackup.PREFS_NAME).getAll().keySet());
        assertFalse(restore(name).settingsTakenOver);
        assertEquals(1, mFolder.names().length);
    }

    @Test
    public void restoreWhileItIsOn_changesNothingAboutIt_andDeletesNoFile() {
        turnOn(Frequency.DAILY, 1, PASSWORD);
        String old = mFolder.names()[0];
        // The backup is from a time when only one file was kept.
        Await.<State>result(c -> mBackup.setKeep(5, c));
        backUpNow();
        backUpNow();
        AutoBackup.setInstance(mBackup);
        Map<String, ?> before = prefs(AutoBackup.PREFS_NAME).getAll();
        restore(old);
        assertEquals(before, prefs(AutoBackup.PREFS_NAME).getAll());
        assertEquals(3, mFolder.names().length);

        // Even if something is missing there, nothing is changed while it runs.
        prefs(AutoBackup.PREFS_NAME).edit().remove("keep").commit();
        restore(old);
        assertFalse(prefs(AutoBackup.PREFS_NAME).contains("keep"));
        backUpNow();
        assertEquals(4, mFolder.names().length);
    }

    @Test
    public void eachOfTheTwo_isTakenOverOnlyIfItWasNeverSet() {
        assertFalse(mBackup.takeOver(null, null));
        Await.<State>result(c -> mBackup.setKeep(3, c));
        assertTrue(mBackup.takeOver(Frequency.DAILY, 9));
        assertFalse(mBackup.takeOver(Frequency.MONTHLY, 9));
        Screens.settle();
        State state = Await.value(mBackup.getState());
        assertEquals(Frequency.DAILY, state.frequency);
        assertEquals(3, state.keep);
    }
}
