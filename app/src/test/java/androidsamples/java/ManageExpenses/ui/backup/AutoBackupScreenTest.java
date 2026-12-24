package androidsamples.java.ManageExpenses.ui.backup;

import static androidsamples.java.ManageExpenses.testing.LockTests.isSecure;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;

import androidx.fragment.app.Fragment;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.google.android.material.materialswitch.MaterialSwitch;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.time.LocalDateTime;
import java.util.UUID;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.NavGraphDirections;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.backup.AutoBackup;
import androidsamples.java.ManageExpenses.data.backup.AutoBackup.State;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.lock.AppLock;
import androidsamples.java.ManageExpenses.testing.FakeFolder;
import androidsamples.java.ManageExpenses.testing.FakePasswordBox;
import androidsamples.java.ManageExpenses.testing.FakeSecurityClock;
import androidsamples.java.ManageExpenses.testing.LockTests;
import androidsamples.java.ManageExpenses.testing.NoWork;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.testing.Taps;
import androidsamples.java.ManageExpenses.ui.common.Ui;

/** The screen of the automatic backup, its row in the settings and the message about a problem. */
@RunWith(AndroidJUnit4.class)
public class AutoBackupScreenTest {
    private static final String PASSWORD = "correct horse";

    @Rule public final Screens screens = new Screens();

    private final Context mContext = ApplicationProvider.getApplicationContext();
    private final FakePasswordBox mBox = new FakePasswordBox();
    private LocalDateTime mNow = LocalDateTime.of(2026, 3, 1, 8, 0);
    private FakeFolder mFolder;
    private MainActivity mActivity;

    @Before
    public void startApp() {
        NoWork.start(mContext);
        mFolder = FakeFolder.create();
        UUID trip = Screens.addGroup("Goa trip");
        Screens.addExpense(trip, "Taxi", LocalDateTime.of(2026, 3, 1, 9, 0), 100);
        startProcess();
        mActivity = Screens.open();
        openScreen();
    }

    /** Everything that the automatic backup had in memory is gone. */
    private void startProcess() {
        AutoBackup.setInstance(new AutoBackup(
            mContext, ExpenseRepository.getInstance(), mBox, () -> mNow));
    }

    private void openScreen() {
        Ui.navigate(Screens.screen(mActivity), NavGraphDirections.openSettings());
        Screens.settle();
        tap(R.id.auto_backup);
    }

    private void tap(int view) {
        mActivity.findViewById(view).performClick();
        Screens.settle();
    }

    private Fragment screen() {
        return Screens.screen(mActivity);
    }

    private State state() {
        return AutoBackup.getInstance().getState().getValue();
    }

    private String summary(int row) {
        return ((TextView) mActivity.findViewById(row).findViewById(R.id.setting_summary))
            .getText().toString();
    }

    private boolean isChecked(int row) {
        return ((MaterialSwitch)
            mActivity.findViewById(row).findViewById(R.id.setting_switch)).isChecked();
    }

    private boolean isShown(int view) {
        return mActivity.findViewById(view).isShown();
    }

    private void waitUntilIdle() {
        Screens.waitUntil(() -> !isShown(R.id.progress));
    }

    private void typePassword(String password) {
        View sheet = Taps.dialogOf(screen()).requireView();
        ((EditText) sheet.findViewById(R.id.password)).setText(password);
        ((EditText) sheet.findViewById(R.id.repeat)).setText(password);
        Taps.twice(sheet.findViewById(R.id.save));
    }

    private void expectMessage(int text) {
        Screens.waitUntil(() -> Taps.message(mActivity).equals(mActivity.getString(text)));
        waitUntilIdle();
    }

    private void turnOn() {
        tap(R.id.enabled);
        Screens.choose(FakeFolder.uri());
        typePassword(PASSWORD);
        expectMessage(R.string.auto_backup_turned_on);
    }

    private void choose(int row, int option) {
        Taps.choose(screen(), mActivity.findViewById(row), option);
        Screens.waitUntil(() -> !Taps.hasDialog(screen()));
        waitUntilIdle();
    }

    @Test
    public void off_showsOnlyWhatCanBeSetBefore() {
        assertFalse(isChecked(R.id.enabled));
        assertFalse(isShown(R.id.status));
        assertFalse(isShown(R.id.folder));
        assertFalse(isShown(R.id.change_password));
        assertFalse(isShown(R.id.problem));
        assertEquals("Weekly", summary(R.id.frequency));
        assertTrue(summary(R.id.keep).startsWith("The newest 5."));
        assertTrue(isChecked(R.id.encrypted));
    }

    @Test
    public void turningOn_asksForFolderAndPassword_andMakesABackup() {
        choose(R.id.frequency, 0);
        choose(R.id.keep, 2);
        assertFalse("changing settings does not turn it on", state().enabled);

        tap(R.id.enabled);
        assertFalse("not before all is chosen", isChecked(R.id.enabled));
        assertEquals(Intent.ACTION_OPEN_DOCUMENT_TREE, Screens.choose(FakeFolder.uri()).getAction());
        assertTrue(isSecure(Taps.dialogOf(screen()).requireDialog().getWindow()));
        mActivity = Screens.recreate();
        typePassword(PASSWORD);
        expectMessage(R.string.auto_backup_turned_on);

        assertTrue(isChecked(R.id.enabled));
        assertEquals("chosen folder", summary(R.id.folder));
        assertEquals("Daily", summary(R.id.frequency));
        assertTrue(summary(R.id.keep).startsWith("The newest 3."));
        assertEquals(Ui.formatDateTime(mActivity, mNow), summary(R.id.last_success));
        assertEquals(1, mFolder.names().length);
        assertTrue(mFolder.names()[0].endsWith(".mebackup"));

        Screens.navigation(mActivity).popBackStack();
        Screens.settle();
        assertEquals("Daily, last on " + Ui.formatShortDate(mActivity, mNow),
            summary(R.id.auto_backup));
    }

    @Test
    public void givingUp_leavesItOff() {
        tap(R.id.enabled);
        Screens.choose(null);
        assertFalse(Taps.hasDialog(screen()));
        tap(R.id.enabled);
        Screens.choose(FakeFolder.uri());
        Taps.dialogOf(screen()).requireDialog().cancel();
        Screens.settle();
        assertFalse(isChecked(R.id.enabled));
        assertFalse(state().enabled);
        assertEquals("the folder is not touched", 0, mFolder.names().length);
    }

    @Test
    public void folderThatCannotBeUsed_isRefused() {
        mFolder.gone = true;
        tap(R.id.enabled);
        Screens.choose(FakeFolder.uri());
        typePassword(PASSWORD);
        expectMessage(R.string.auto_backup_folder_unusable);
        assertFalse(isChecked(R.id.enabled));
        assertFalse(isShown(R.id.problem));
    }

    @Test
    public void csv_needsAWarning_andNoPassword() {
        tap(R.id.encrypted);
        assertTrue("not before the warning", isChecked(R.id.encrypted));
        Taps.confirm(screen());
        Screens.waitUntil(() -> !isChecked(R.id.encrypted));
        waitUntilIdle();
        assertTrue(summary(R.id.encrypted).startsWith("Not encrypted"));

        tap(R.id.enabled);
        Screens.choose(FakeFolder.uri());
        assertFalse(Taps.hasDialog(screen()));
        expectMessage(R.string.auto_backup_turned_on);
        assertTrue(mFolder.names()[0].endsWith(".csv"));
        assertFalse(isShown(R.id.change_password));

        // Back to encrypted files, for which it needs a password.
        tap(R.id.encrypted);
        assertFalse(isChecked(R.id.encrypted));
        typePassword(PASSWORD);
        expectMessage(R.string.auto_backup_now_encrypted);
        assertTrue(isChecked(R.id.encrypted));
        mNow = mNow.plusMinutes(1);
        tap(R.id.back_up_now);
        expectMessage(R.string.auto_backup_made);
        assertTrue(mFolder.names()[1].endsWith(".mebackup"));
    }

    @Test
    public void csv_canBeTakenBackWhileOff() {
        tap(R.id.encrypted);
        Taps.confirm(screen());
        Screens.waitUntil(() -> !isChecked(R.id.encrypted));
        waitUntilIdle();
        tap(R.id.encrypted);
        Screens.waitUntil(() -> isChecked(R.id.encrypted));
        waitUntilIdle();
        turnOn();
        assertTrue(mFolder.names()[0].endsWith(".mebackup"));
    }

    @Test
    public void changingThePassword() {
        turnOn();
        tap(R.id.change_password);
        typePassword("another horse");
        expectMessage(R.string.auto_backup_password_changed);
        mNow = mNow.plusMinutes(1);
        Taps.twice(mActivity.findViewById(R.id.back_up_now));
        expectMessage(R.string.auto_backup_made);
        assertEquals("one backup on a double tap", 2, mFolder.names().length);
    }

    @Test
    public void turningOff_asksFirst_andKeepsTheFiles() {
        turnOn();
        tap(R.id.enabled);
        assertTrue(isChecked(R.id.enabled));
        Taps.confirm(screen());
        expectMessage(R.string.auto_backup_turned_off);
        assertFalse(isChecked(R.id.enabled));
        assertFalse(isShown(R.id.status));
        assertEquals(1, mFolder.names().length);
        assertTrue(mBox.lost);
        mNow = mNow.plusMinutes(1);
        turnOn();
    }

    @Test
    public void failedBackup_canBeTriedAgain() {
        turnOn();
        mFolder.broken = true;
        mNow = mNow.plusMinutes(1);
        tap(R.id.back_up_now);
        expectMessage(R.string.auto_backup_failed);
        assertTrue(isShown(R.id.problem));
        assertEquals("Noticed on " + Ui.formatDateTime(mActivity, mNow),
            ((TextView) mActivity.findViewById(R.id.problem_since)).getText().toString());

        // Changing something else is not a new failure.
        Ui.dismissMessage(mActivity);
        Screens.waitUntil(() -> Taps.snackbar(mActivity) == null);
        choose(R.id.frequency, 2);
        assertNull(Taps.snackbar(mActivity));

        mFolder.broken = false;
        tap(R.id.solve);
        expectMessage(R.string.auto_backup_made);
        assertFalse(isShown(R.id.problem));
    }

    @Test
    public void lostPassword_isAskedForAgain_andABackupIsMade() {
        turnOn();
        mBox.lost = true;
        mNow = mNow.plusMinutes(1);
        tap(R.id.back_up_now);
        expectMessage(R.string.auto_backup_password_lost);
        tap(R.id.solve);
        typePassword(PASSWORD);
        expectMessage(R.string.auto_backup_made);
        assertFalse(isShown(R.id.problem));
        assertEquals(2, mFolder.names().length);
    }

    @Test
    public void lostPassword_csvInstead_endsTheProblem() {
        turnOn();
        mBox.lost = true;
        tap(R.id.back_up_now);
        expectMessage(R.string.auto_backup_password_lost);
        tap(R.id.encrypted);
        Taps.confirm(screen());
        expectMessage(R.string.auto_backup_made);
        assertFalse(isShown(R.id.problem));
    }

    /** The user opens the app after the background work has failed. */
    private void reopenWithProblem() {
        Screens.close();
        startProcess();
        mActivity = Screens.open();
    }

    @Test
    public void aProblem_isToldWheneverTheAppIsOpened_untilItIsSolved() {
        turnOn();
        FakeFolder.takeBackPermission();
        AutoBackup.getInstance().runIfDue();
        Screens.waitUntil(() -> state().problem != null);
        assertTrue(isShown(R.id.problem));

        for (int i = 0; i < 2; i++) {
            reopenWithProblem();
            assertEquals(mActivity.getString(R.string.auto_backup_folder_lost),
                Taps.message(mActivity));
        }
        Ui.dismissMessage(mActivity);
        Screens.waitUntil(() -> Taps.snackbar(mActivity) == null);
        mActivity = Screens.recreate();
        assertNull("not again after a rotation", Taps.snackbar(mActivity));

        Ui.navigate(Screens.screen(mActivity), NavGraphDirections.openSettings());
        Screens.settle();
        assertEquals(mActivity.getString(R.string.auto_backup_folder_lost),
            summary(R.id.auto_backup));

        reopenWithProblem();
        Taps.messageButton(mActivity).performClick();
        Screens.settle();
        assertTrue(isShown(R.id.problem));
        mNow = mNow.plusMinutes(1);
        tap(R.id.solve);
        Screens.choose(FakeFolder.uri());
        expectMessage(R.string.auto_backup_made);
        assertFalse(isShown(R.id.problem));

        reopenWithProblem();
        assertNull(Taps.snackbar(mActivity));
    }

    @Test
    public void theMessage_staysThroughARotation_untilItIsClosed() {
        turnOn();
        FakeFolder.takeBackPermission();
        AutoBackup.getInstance().runIfDue();
        Screens.waitUntil(() -> state().problem != null);
        reopenWithProblem();
        for (int i = 0; i < 2; i++) {
            assertEquals(mActivity.getString(R.string.auto_backup_folder_lost),
                Taps.message(mActivity));
            mActivity = Screens.recreate();
        }
        assertEquals(mActivity.getString(R.string.auto_backup_folder_lost),
            Taps.message(mActivity));
        Taps.messageButton(mActivity).performClick();
        Screens.waitUntil(() -> Taps.snackbar(mActivity) == null);
        assertTrue(isShown(R.id.problem));
        mActivity = Screens.recreate();
        assertNull(Taps.snackbar(mActivity));
    }

    @Test
    public void theMessage_goesAway_whenTheProblemIsOver() {
        turnOn();
        mFolder.gone = true;
        AutoBackup.getInstance().runIfDue();
        Screens.waitUntil(() -> state().problem != null);
        reopenWithProblem();
        Taps.message(mActivity);
        mFolder.gone = false; // the memory card is back
        AutoBackup.getInstance().runIfDue();
        Screens.waitUntil(() -> Taps.snackbar(mActivity) == null);
    }

    @Test
    public void behindTheLock_theMessageWaits() {
        turnOn();
        mFolder.gone = true;
        AutoBackup.getInstance().runIfDue();
        Screens.waitUntil(() -> state().problem != null);
        Screens.close();
        LockTests.startProcess(new FakeSecurityClock());
        LockTests.turnOn();
        startProcess();
        mActivity = Screens.open();
        assertNull(Taps.snackbar(mActivity));
        AppLock.unlock();
        assertEquals(mActivity.getString(R.string.auto_backup_folder_lost),
            Taps.message(mActivity));
    }
}
