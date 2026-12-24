package androidsamples.java.ManageExpenses.ui.backup;

import static androidsamples.java.ManageExpenses.testing.LockTests.isCovered;
import static androidsamples.java.ManageExpenses.testing.LockTests.isSecure;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Dialog;
import android.content.Intent;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.text.InputType;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;

import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.google.android.material.textfield.TextInputLayout;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDateTime;
import java.util.UUID;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.NavGraphDirections;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.backup.BackupCrypto;
import androidsamples.java.ManageExpenses.data.backup.BackupResult;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.data.repository.UndoToken;
import androidsamples.java.ManageExpenses.lock.AppLock;
import androidsamples.java.ManageExpenses.lock.LockState;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.FakeFolder;
import androidsamples.java.ManageExpenses.testing.FakeSecurityClock;
import androidsamples.java.ManageExpenses.testing.LockTests;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.testing.Taps;
import androidsamples.java.ManageExpenses.ui.common.Ui;

/** Encrypted backup and import in the settings, used as a user would. */
@RunWith(AndroidJUnit4.class)
public class BackupScreensTest {
    private static final String PASSWORD = "correct horse";

    @Rule public final Screens screens = new Screens();

    private FakeFolder mFolder;
    private MainActivity mActivity;

    @Before
    public void openSettings() {
        mFolder = FakeFolder.create();
        UUID trip = Screens.addGroup("Goa trip");
        Screens.addExpense(trip, "Taxi", LocalDateTime.of(2026, 3, 1, 9, 0), 100);
        Screens.addExpense(trip, "Hotel", LocalDateTime.of(2026, 3, 2, 9, 0), 200);
        mActivity = Screens.open();
        Ui.navigate(Screens.screen(mActivity), NavGraphDirections.openSettings());
        Screens.settle();
    }

    /** A file as the file picker returns it. */
    private Uri file(String name) {
        return DocumentsContract.buildDocumentUriUsingTree(FakeFolder.uri(), name);
    }

    private byte[] read(String name) throws IOException {
        return Files.readAllBytes(new File(mFolder.directory, name).toPath());
    }

    private void tap(int row) {
        mActivity.findViewById(row).performClick();
        Screens.settle();
    }

    private Fragment settings() {
        return Screens.screen(mActivity);
    }

    private View sheet() {
        return Taps.dialogOf(settings()).requireView();
    }

    private EditText password() {
        return sheet().findViewById(R.id.password);
    }

    private EditText repeat() {
        return sheet().findViewById(R.id.repeat);
    }

    private String error(int field) {
        CharSequence error = ((TextInputLayout) sheet().findViewById(field)).getError();
        return error == null ? null : error.toString();
    }

    private void press(int button) {
        sheet().findViewById(button).performClick();
        Screens.settle();
    }

    private boolean isBusy() {
        return Boolean.TRUE.equals(
            new ViewModelProvider(mActivity).get(TransferViewModel.class).busy.getValue());
    }

    /** Opens the sheet for a new backup, with a file that the picker has just created. */
    private void chooseNewFile(String name) throws IOException {
        tap(R.id.encrypted_backup);
        mFolder.put(name, "");
        Screens.choose(file(name));
    }

    private void saveBackup(String name) throws IOException {
        chooseNewFile(name);
        password().setText(PASSWORD);
        repeat().setText(PASSWORD);
        press(R.id.save);
        assertTrue(Taps.message(mActivity).startsWith("Backup saved and checked: "));
        Screens.waitUntil(() -> !isBusy());
        Ui.dismissMessage(mActivity);
        Screens.waitUntil(() -> Taps.snackbar(mActivity) == null);
    }

    private void chooseImport(String name) {
        tap(R.id.import_csv);
        Taps.confirm(settings());
        Screens.choose(file(name));
        Screens.waitUntil(() -> !isBusy());
    }

    private void deleteEverything() {
        Await.<UndoToken>result(c -> ExpenseRepository.getInstance().deleteAll(c));
        Await.<Boolean>result(c -> ExpenseRepository.getInstance().emptyTrash(c));
    }

    // Saving

    @Test
    public void backup_asksForThePasswordTwice_andSavesEncrypted() throws IOException {
        tap(R.id.encrypted_backup);
        mFolder.put("a.mebackup", "");
        Intent picker = Screens.choose(file("a.mebackup"));
        assertEquals(Intent.ACTION_CREATE_DOCUMENT, picker.getAction());
        assertTrue(picker.getStringExtra(Intent.EXTRA_TITLE)
            .matches("expenses_\\d{8}_\\d{6}\\.mebackup"));

        password().setText("1234567");
        press(R.id.save);
        assertEquals("Use at least 8 characters", error(R.id.password_layout));
        password().setText(PASSWORD);
        assertNull(error(R.id.password_layout));
        repeat().setText("correct house");
        press(R.id.save);
        assertEquals("The passwords are different", error(R.id.repeat_layout));
        assertEquals("nothing is written before", 0, read("a.mebackup").length);

        repeat().setText(PASSWORD);
        Taps.twice(sheet().findViewById(R.id.save));
        assertFalse(Taps.hasDialog(settings()));
        assertEquals("Backup saved and checked: 2 expenses.", Taps.message(mActivity));
        assertTrue(BackupCrypto.isEncryptedBackup(read("a.mebackup")));
        assertTrue(mActivity.findViewById(R.id.encrypted_backup).isEnabled());
    }

    @Test
    public void noFile_noQuestion() {
        tap(R.id.encrypted_backup);
        Screens.choose(null);
        assertFalse(Taps.hasDialog(settings()));
    }

    @Test
    public void cancelling_deletesTheEmptyFile_butNoOther() throws IOException {
        chooseNewFile("new.mebackup");
        press(R.id.cancel);
        Screens.waitUntil(() -> mFolder.names().length == 0);

        // The user has chosen to replace a file.
        tap(R.id.encrypted_backup);
        mFolder.put("old.mebackup", "precious");
        Screens.choose(file("old.mebackup"));
        Taps.dialogOf(settings()).requireDialog().cancel();
        Screens.settle();
        assertFalse(Taps.hasDialog(settings()));
        waitForBackupThread();
        assertArrayEquals(new String[] {"old.mebackup"}, mFolder.names());
    }

    private static void waitForBackupThread() {
        try {
            ExpenseRepository.getInstance().backupExecutor().submit(() -> {}).get();
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    @Test
    public void failedBackup_isReported() throws IOException {
        mFolder.broken = true;
        chooseNewFile("a.mebackup");
        password().setText(PASSWORD);
        repeat().setText(PASSWORD);
        press(R.id.save);
        assertEquals(mActivity.getString(R.string.backup_failed), Taps.message(mActivity));
        waitForBackupThread();
        assertEquals("the empty file is gone", 0, mFolder.names().length);
    }

    // The password itself

    @Test
    public void passwords_surviveARotation_butAreInNoSavedState() throws IOException {
        chooseNewFile("a.mebackup");
        password().setText(PASSWORD);
        repeat().setText("correct");
        repeat().requestFocus();

        String written = Screens.savedState();
        assertTrue("the state is readable", written.contains("a.mebackup"));
        assertFalse(written.contains("correct"));

        mActivity = Screens.recreate();
        assertEquals(PASSWORD, password().getText().toString());
        assertEquals("correct", repeat().getText().toString());
        assertTrue(repeat().isFocused());
        repeat().setText(PASSWORD);
        press(R.id.save);
        assertEquals("Backup saved and checked: 2 expenses.", Taps.message(mActivity));
    }

    @Test
    public void errors_stayThroughARotation_untilTheTextIsChanged() throws IOException {
        chooseNewFile("a.mebackup");
        password().setText(PASSWORD);
        repeat().setText("correct house");
        press(R.id.save);
        mActivity = Screens.recreate();
        assertEquals("correct house", repeat().getText().toString());
        assertEquals("The passwords are different", error(R.id.repeat_layout));
        repeat().setText(PASSWORD);
        assertNull(error(R.id.repeat_layout));
        mActivity = Screens.recreate();
        assertNull(error(R.id.repeat_layout));
    }

    /** When the passwords differ, looking at them is what helps. */
    @Test
    public void passwords_canBeMadeVisible_whenTheyAreWrong() throws IOException {
        chooseNewFile("a.mebackup");
        password().setText(PASSWORD);
        repeat().setText("correct house");
        press(R.id.save);
        password().setText("short");
        press(R.id.save);
        for (int field : new int[] {R.id.password_layout, R.id.repeat_layout}) {
            View eye = sheet().findViewById(field)
                .findViewById(com.google.android.material.R.id.text_input_end_icon);
            assertTrue(eye.isShown());
        }
    }

    @Test
    public void passwords_areKeptFromAutofillKeyboardsAndScreenshots() throws IOException {
        chooseNewFile("a.mebackup");
        for (EditText field : new EditText[] {password(), repeat()}) {
            assertEquals(View.IMPORTANT_FOR_AUTOFILL_NO, field.getImportantForAutofill());
            assertNotEquals(
                0, field.getImeOptions() & EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
            assertEquals(InputType.TYPE_TEXT_VARIATION_PASSWORD,
                field.getInputType() & InputType.TYPE_MASK_VARIATION);
        }
        assertTrue(isSecure(Taps.dialogOf(settings()).requireDialog().getWindow()));
    }

    // Import

    @Test
    public void import_takesBothKindsOfFile_andAsksOnlyForABackup() throws IOException {
        saveBackup("a.mebackup");
        Files.write(new File(mFolder.directory, "old.csv").toPath(),
            "Group,Date,Amount,Description\nFood,\"Mon, Mar 02, 2026 13:45:00\",12.50,Tea\n"
                .getBytes(StandardCharsets.UTF_8));
        chooseImport("old.csv");
        assertFalse(Taps.hasDialog(settings()));
        assertEquals("Added 1 expense.", Taps.message(mActivity));

        deleteEverything();
        chooseImport("a.mebackup");
        assertNotNull(Taps.find(sheet(), mActivity.getString(R.string.password_restore_title)));
        assertFalse(repeat().isShown());
        press(R.id.save);
        assertEquals("Enter the password", error(R.id.password_layout));
        password().setText(PASSWORD);
        Taps.twice(sheet().findViewById(R.id.save));
        Screens.waitUntil(() -> !Taps.hasDialog(settings()));
        Screens.waitUntil(() ->
            Taps.message(mActivity).equals("Added 2 expenses."));
    }

    @Test
    public void wrongPassword_canBeTriedAgain_alsoAfterARotation() throws IOException {
        saveBackup("a.mebackup");
        chooseImport("a.mebackup");
        password().setText("correct house");
        press(R.id.save);
        // Neither button nor Back while it runs.
        assertFalse(sheet().findViewById(R.id.cancel).isEnabled());
        assertFalse(Taps.dialogOf(settings()).isCancelable());
        Screens.waitUntil(() -> error(R.id.password_layout) != null);
        assertEquals("Wrong password.", error(R.id.password_layout));
        assertTrue(Taps.dialogOf(settings()).isCancelable());
        assertNull(Taps.snackbar(mActivity));

        password().setText("wrong again");
        press(R.id.save);
        mActivity = Screens.recreate(); // while it runs
        Screens.waitUntil(() -> error(R.id.password_layout) != null);
        assertEquals("Wrong password.", error(R.id.password_layout));

        password().setText(PASSWORD);
        press(R.id.save);
        Screens.waitUntil(() -> !Taps.hasDialog(settings()));
        assertEquals("Added 0 expenses. 2 were already in the app.",
            Taps.message(mActivity));
    }

    @Test
    public void damagedBackup_changesNothing_andSaysSo() throws IOException {
        saveBackup("a.mebackup");
        deleteEverything();
        try (RandomAccessFile file =
                 new RandomAccessFile(new File(mFolder.directory, "a.mebackup"), "rw")) {
            file.setLength(file.length() - 1);
        }
        chooseImport("a.mebackup");
        password().setText(PASSWORD);
        press(R.id.save);
        Screens.waitUntil(() -> !Taps.hasDialog(settings()));
        assertEquals("This backup is damaged or incomplete. Nothing was changed.",
            Taps.message(mActivity));
        assertTrue(Await.value(ExpenseRepository.getInstance().getGroups()).isEmpty());
    }

    @Test
    public void otherFiles_areRefused() throws IOException {
        mFolder.put("photo.jpg", "ÿØÿ");
        chooseImport("photo.jpg");
        assertFalse(Taps.hasDialog(settings()));
        assertEquals(mActivity.getString(R.string.import_failed), Taps.message(mActivity));
        Ui.dismissMessage(mActivity);
        Screens.waitUntil(() -> Taps.snackbar(mActivity) == null);
        chooseImport("missing.mebackup");
        assertEquals(mActivity.getString(R.string.import_failed), Taps.message(mActivity));
    }

    @Test
    public void results_nameWhatIsMissing() {
        TransferViewModel transfers =
            new ViewModelProvider(mActivity).get(TransferViewModel.class);
        transfers.saved.setValue(new BackupResult(3, 1, 1, 0, 2, 0));
        assertEquals("Backup saved and checked: 3 expenses, 1 photo, 1 recurring expense. 2 photos "
            + "are not in the backup, because their files are missing in the app.",
            Taps.message(mActivity));
        Ui.dismissMessage(mActivity);
        Screens.waitUntil(() -> Taps.snackbar(mActivity) == null);

        transfers.restored.setValue(new BackupResult(1, 4, 0, 12, 1, 3));
        assertEquals("Added 1 expense, 4 photos. 12 were already in the app. 1 photo could not "
            + "be added, because it is missing in the backup. 3 photos were left out, because "
            + "their expenses already have as many as possible.", Taps.message(mActivity));
    }

    @Test
    public void lockedWhileAskingForThePassword_theSheetIsInvisible() throws IOException {
        FakeSecurityClock clock = new FakeSecurityClock();
        Screens.close();
        LockTests.startProcess(clock);
        LockTests.turnOn();
        mActivity = Screens.open();
        AppLock.unlock();
        Ui.navigate(Screens.screen(mActivity), NavGraphDirections.openSettings());
        Screens.settle();

        // The user stays in the picker for longer than the lock allows.
        tap(R.id.encrypted_backup);
        mFolder.put("a.mebackup", "");
        clock.advance(1);
        Screens.leaveAndReturn(() -> clock.advance(LockState.EXTERNAL_MAX_MS + 1));
        assertTrue(isCovered(mActivity));
        BackupPasswordSheet.show(settings(), BackupPasswordSheet.Purpose.SAVE, file("a.mebackup"));
        Dialog sheet = Taps.dialogOf(settings()).requireDialog();
        LockTests.assertCovered(sheet);
        AppLock.unlock();
        LockTests.assertUncovered(sheet);
    }
}
