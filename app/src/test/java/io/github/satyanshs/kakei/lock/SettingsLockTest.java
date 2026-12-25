package io.github.satyanshs.kakei.lock;

import static io.github.satyanshs.kakei.testing.LockTests.PIN;
import static io.github.satyanshs.kakei.testing.LockTests.await;
import static io.github.satyanshs.kakei.testing.LockTests.enter;
import static io.github.satyanshs.kakei.testing.LockTests.isCovered;
import static io.github.satyanshs.kakei.testing.LockTests.opensLockScreen;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.EditText;

import androidx.appcompat.view.ActionMode;
import androidx.appcompat.widget.Toolbar;
import androidx.fragment.app.DialogFragment;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.google.android.material.materialswitch.MaterialSwitch;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDateTime;
import java.util.UUID;
import java.util.regex.Pattern;

import io.github.satyanshs.kakei.MainActivity;
import io.github.satyanshs.kakei.NavGraphDirections;
import io.github.satyanshs.kakei.R;
import io.github.satyanshs.kakei.testing.FakeSecurityClock;
import io.github.satyanshs.kakei.testing.LockTests;
import io.github.satyanshs.kakei.testing.Screens;
import io.github.satyanshs.kakei.testing.SourceCode;
import io.github.satyanshs.kakei.testing.Taps;
import io.github.satyanshs.kakei.ui.common.ExternalPicker;
import io.github.satyanshs.kakei.ui.common.Ui;

/** The app lock in the settings and in the menu, and that nothing shows while the app is locked. */
@RunWith(AndroidJUnit4.class)
public class SettingsLockTest {
    @Rule public final Screens screens = new Screens();

    private final FakeSecurityClock mClock = new FakeSecurityClock();
    private MainActivity mActivity;

    @Before
    public void startApp() {
        LockTests.startProcess(mClock);
    }

    private void open() {
        mActivity = Screens.open();
    }

    private void openSettings() {
        Ui.navigate(Screens.screen(mActivity), NavGraphDirections.openSettings());
        Screens.settle();
    }

    private void openUnlocked() {
        LockTests.turnOn();
        open();
        assertTrue(opensLockScreen(mActivity));
        AppLock.unlock();
        Screens.settle();
    }

    private View row(int id) {
        return mActivity.findViewById(id);
    }

    private boolean isChecked(int row) {
        return ((MaterialSwitch)
            row(row).findViewById(R.id.setting_switch)).isChecked();
    }

    private PinSheet pinSheet() {
        return (PinSheet) mActivity.getSupportFragmentManager().findFragmentByTag(PinSheet.TAG);
    }

    private void enterPin(String pin) {
        PinSheet sheet = pinSheet();
        PinPadView pad = sheet.requireView().findViewById(R.id.pin_entry_pad);
        enter(pad, pin);
        await(() -> pinSheet() == null || pad.isEnabled());
    }

    @Test
    public void off_offersOnlyTheSwitch_whichStartsTheSetup() {
        open();
        openSettings();
        assertFalse(isChecked(R.id.app_lock));
        assertFalse(row(R.id.change_pin).isShown());
        assertFalse(row(R.id.change_question).isShown());

        row(R.id.app_lock).performClick();
        Intent started = shadowOf(mActivity).getNextStartedActivity();
        assertEquals(PinSetupActivity.class.getName(), started.getComponent().getClassName());
        assertFalse("only when it is really on", isChecked(R.id.app_lock));

        LockTests.turnOn(); // what the setup does at its end
        Screens.settle();
        assertTrue(isChecked(R.id.app_lock));
        assertTrue(row(R.id.change_pin).isShown());
        assertTrue(row(R.id.change_question).isShown());
    }

    @Test
    public void turningOff_needsThePin() {
        openUnlocked();
        openSettings();
        Taps.twice(row(R.id.app_lock));
        assertTrue(isChecked(R.id.app_lock));
        enterPin("11112");
        assertTrue(AppLock.isEnabled());
        assertTrue(isChecked(R.id.app_lock));
        mActivity = Screens.recreate();
        assertNotNull(pinSheet());
        enterPin(PIN);
        assertFalse(AppLock.isEnabled());
        assertFalse(isChecked(R.id.app_lock));
    }

    @Test
    public void changes_askForThePinFirst() {
        openUnlocked();
        openSettings();
        Taps.twice(row(R.id.change_pin));
        assertNotNull(pinSheet());
        pinSheet().dismiss();
        Screens.settle();
        Taps.twice(row(R.id.change_question));
        enterPin(PIN);
        assertNotNull(mActivity.getSupportFragmentManager()
            .findFragmentByTag(SecurityQuestionSheet.TAG_CHANGE));
    }

    @Test
    public void anAnswer_survivesARotation_butIsNotInSavedState() {
        openUnlocked();
        openSettings();
        row(R.id.change_question).performClick();
        enterPin(PIN);
        EditText answer = sheet().findViewById(R.id.question_answer);
        answer.setText("Mr. Tibbles");
        assertFalse(Screens.savedState().contains("Tibbles"));
        mActivity = Screens.recreate();
        answer = sheet().findViewById(R.id.question_answer);
        assertEquals("Mr. Tibbles", answer.getText().toString());
    }

    private View sheet() {
        return ((DialogFragment) mActivity.getSupportFragmentManager()
            .findFragmentByTag(SecurityQuestionSheet.TAG_CHANGE)).requireView();
    }

    @Test
    public void lockNow_isOnEveryTab() {
        openUnlocked();
        for (int tab : new int[] {
            R.id.nav_groups, R.id.nav_compare, R.id.nav_insights, R.id.nav_search}) {
            Ui.openTab(Screens.screen(mActivity), tab, null);
            Screens.settle();
            assertNotNull(menuItem());
        }
    }

    @Test
    public void lockNow_inTheMenu_onlyWhileTheLockIsOn() {
        open();
        assertNull(menuItem());
        LockTests.turnOn();
        Screens.settle();
        assertNotNull(menuItem());
        Toolbar toolbar = mActivity.findViewById(R.id.toolbar);
        toolbar.getMenu().performIdentifierAction(R.id.menu_lock_now, 0);
        assertTrue(isCovered(mActivity));
        assertTrue(opensLockScreen(mActivity));

        AppLock.unlock();
        AppLock.pins().turnOff(PIN.toCharArray());
        Screens.settle();
        assertNull(menuItem());
    }

    private MenuItem menuItem() {
        Toolbar toolbar = mActivity.findViewById(R.id.toolbar);
        MenuItem item = toolbar.getMenu().findItem(R.id.menu_lock_now);
        return item != null && item.isVisible() ? item : null;
    }

    // Pickers

    private void stayInPicker(Runnable open) {
        open.run();
        Screens.settle();
        assertNotNull(shadowOf(mActivity).getNextStartedActivity());
        Screens.leaveAndReturn(() -> mClock.advance(60_000));
        assertFalse(isCovered(mActivity));
        assertNull(shadowOf(mActivity).getNextStartedActivity());
    }

    @Test
    public void everyPicker_leavesTheAppUnlocked() {
        UUID trip = Screens.addGroup("Goa trip");
        Screens.addExpense(trip, "Taxi", LocalDateTime.now(), 100);
        openUnlocked();
        openSettings();
        Screens.waitUntil(() -> row(R.id.export_csv).isEnabled());
        stayInPicker(() -> row(R.id.export_csv).performClick());
        stayInPicker(() -> row(R.id.encrypted_backup).performClick());
        stayInPicker(() -> {
            row(R.id.import_csv).performClick();
            Taps.confirm(Screens.screen(mActivity));
        });
        row(R.id.auto_backup).performClick();
        Screens.settle();
        stayInPicker(() -> row(R.id.enabled).performClick());

        Screens.leaveAndReturn(() -> mClock.advance(5_000)); // without a picker
        assertTrue(isCovered(mActivity));
        assertTrue(opensLockScreen(mActivity));
    }

    @Test
    public void doubleTap_opensOnePicker() {
        open();
        openSettings();
        Taps.twice(row(R.id.encrypted_backup));
        assertNotNull(shadowOf(mActivity).getNextStartedActivityForResult());
        assertNull(shadowOf(mActivity).getNextStartedActivityForResult());
    }

    @Test
    public void phoneWithoutAPicker_getsAMessage() {
        open();
        openSettings();
        ExternalPicker picker = new ExternalPicker(Screens.screen(mActivity));
        picker.open(() -> {
            throw new ActivityNotFoundException();
        });
        assertEquals(mActivity.getString(R.string.no_picker), Taps.message(mActivity));
    }

    /** So that a picker or camera added later is not forgotten. */
    @Test
    public void allCode_opensOtherAppsThroughAppLock_andDialogsAreFragments() throws IOException {
        int launches = 0;
        for (File file : SourceCode.files()) {
            String code = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8)
                .replaceAll("(?s)/\\*.*?\\*/", "").replaceAll("//.*", "");
            int found = count(code, ".launch(");
            launches += found;
            // Either AppLock is told right there, or the launch is handed to a method that tells it.
            boolean hasLockedOpen = code.contains("openExternal(") || code.contains("ExternalPicker");
            int handedOver = !hasLockedOpen ? 0
                : code.split("\\bopen(External)?\\(\\s*\\(\\) -> [\\w.]+\\.launch\\(", -1).length - 1;
            assertTrue(file.getName() + " opens another app without AppLock",
                handedOver + count(code, "expectExternalScreen(") >= found);
            if (code.contains("DialogBuilder(") || code.contains("new Dialog(")
                || code.contains("new BottomSheetDialog(")) {
                assertTrue(file.getName() + " has a dialog that is not covered",
                    code.contains("extends DialogFragment")
                        || code.contains("extends BottomSheetDialogFragment"));
            }
            // Its window is not covered either.
            if (code.contains("new PopupMenu(")) {
                assertTrue(file.getName() + " leaves its menu open",
                    code.matches("(?s).*void onStop\\(\\) \\{\\s*super.onStop\\(\\);\\s*closeMenu\\(\\);.*"));
            }
        }
        assertTrue(launches >= 4);
    }

    private static int count(String text, String part) {
        return text.split(Pattern.quote(part), -1).length - 1;
    }

    // Nothing shows while the app is locked

    @Test
    public void theBarOfASelection_isCoveredToo() {
        openUnlocked();
        mActivity.startSupportActionMode(new ActionMode.Callback() {
            @Override
            public boolean onCreateActionMode(ActionMode bar,
                                              Menu menu) {
                bar.setTitle("3");
                return true;
            }

            @Override
            public boolean onPrepareActionMode(ActionMode bar,
                                               Menu menu) {
                return false;
            }

            @Override
            public boolean onActionItemClicked(ActionMode bar,
                                               MenuItem item) {
                return false;
            }

            @Override
            public void onDestroyActionMode(ActionMode bar) {}
        });
        Screens.settle();
        View bar = mActivity.findViewById(androidx.appcompat.R.id.action_mode_bar);
        assertTrue(bar.isShown());
        AppLock.lockNow();
        assertFalse(bar.isShown());
        AppLock.unlock();
        assertTrue(bar.isShown());
    }

    @Test
    public void questions_areInvisibleBehindTheLock_andBackAfterwards() {
        Screens.addGroup("Goa trip");
        openUnlocked();
        openSettings();
        Screens.waitUntil(() -> row(R.id.delete_all).isEnabled());
        row(R.id.delete_all).performClick();
        DialogFragment question = Taps.dialogOf(Screens.screen(mActivity));
        Screens.leaveAndReturn(() -> mClock.advance(5_000));
        LockTests.assertCovered(question.requireDialog());
        AppLock.unlock();
        LockTests.assertUncovered(question.requireDialog());
    }

    @Test
    public void messages_waitUntilTheAppIsUnlocked() {
        openUnlocked();
        AppLock.lockNow();
        Ui.showMessage(mActivity, "“Goa trip” deleted.");
        Screens.settle();
        assertNull(Taps.snackbar(mActivity));
        AppLock.unlock();
        assertEquals("“Goa trip” deleted.", Taps.message(mActivity));
    }
}
