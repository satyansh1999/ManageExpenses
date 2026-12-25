package io.github.satyanshs.kakei.lock;

import static io.github.satyanshs.kakei.testing.LockTests.idle;
import static io.github.satyanshs.kakei.testing.LockTests.isCovered;
import static io.github.satyanshs.kakei.testing.LockTests.isSecure;
import static io.github.satyanshs.kakei.testing.LockTests.opensLockScreen;
import static io.github.satyanshs.kakei.testing.LockTests.turnOn;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.Dialog;
import android.content.ActivityNotFoundException;
import android.os.Bundle;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.android.controller.ActivityController;

import io.github.satyanshs.kakei.MainActivity;
import io.github.satyanshs.kakei.testing.FakeSecurityClock;
import io.github.satyanshs.kakei.testing.LockTests;
import io.github.satyanshs.kakei.testing.LockTests.AmountDialog;
import io.github.satyanshs.kakei.testing.LockTests.PlainActivity;
import io.github.satyanshs.kakei.testing.LockTests.QuickAddActivity;

/** {@link AppLock} and {@link AppLockGuard} with real activities. */
@RunWith(AndroidJUnit4.class)
public class AppLockTest {
    private final FakeSecurityClock mClock = new FakeSecurityClock();

    @Before
    public void setUp() {
        LockTests.startProcess(mClock);
    }

    private static ActivityController<PlainActivity> open() {
        return Robolectric.buildActivity(PlainActivity.class).setup();
    }

    /** The lock is on, and the PIN has just been entered. */
    private static ActivityController<PlainActivity> openUnlocked() {
        turnOn();
        ActivityController<PlainActivity> screen = open();
        assertTrue(opensLockScreen(screen.get()));
        AppLock.unlock();
        assertFalse(isCovered(screen.get()));
        return screen;
    }

    private void leaveFor(ActivityController<?> screen, long millis) {
        screen.pause().stop();
        mClock.advance(millis);
        screen.restart().start().resume();
    }

    @Test
    public void offByDefault_andThenNothingIsDifferent() {
        assertFalse(AppLock.isEnabled());
        assertFalse(AppLock.isLocked());
        assertEquals(Boolean.FALSE, AppLock.enabled().getValue());

        ActivityController<PlainActivity> screen = open();
        AppLock.lockNow();
        leaveFor(screen, 60_000);
        assertFalse(isCovered(screen.get()));
        assertFalse(isSecure(screen.get().getWindow()));
        assertNull(shadowOf(screen.get()).getNextStartedActivity());
        assertEquals(0, LockTests.storedValues());
    }

    @Test
    public void realFirstStart_showsNoSetup() {
        MainActivity main = Robolectric.buildActivity(MainActivity.class).setup().get();
        assertNull(shadowOf(main).getNextStartedActivity());
        assertFalse(isSecure(main.getWindow()));
    }

    @Test
    public void locked_theActivityIsCoveredBeforeItIsDrawn() {
        turnOn();
        ActivityController<PlainActivity> screen =
            Robolectric.buildActivity(PlainActivity.class).create().start();
        assertTrue(isCovered(screen.get()));
        assertTrue(isSecure(screen.get().getWindow()));
        assertTrue(opensLockScreen(screen.get()));
    }

    @Test
    public void mainActivity_isProtectedWithoutKnowingIt() {
        turnOn();
        MainActivity main = Robolectric.buildActivity(MainActivity.class).setup().get();
        assertTrue(isCovered(main));
        assertTrue(isSecure(main.getWindow()));
        assertTrue(opensLockScreen(main));
    }

    @Test
    public void turningOnAndOff_changesOpenActivities() {
        ActivityController<PlainActivity> below = open();
        ActivityController<PlainActivity> screen = open();
        below.pause().stop();

        turnOn();
        assertTrue(isSecure(screen.get().getWindow()));
        assertTrue(isSecure(below.get().getWindow()));
        assertEquals(Boolean.TRUE, AppLock.enabled().getValue());
        // Whoever has just chosen the PIN need not enter it.
        assertFalse(AppLock.isLocked());
        assertFalse(isCovered(screen.get()));
        assertNull(shadowOf(screen.get()).getNextStartedActivity());

        assertTrue(AppLock.pins().turnOff(LockTests.PIN.toCharArray()).isOk());
        idle();
        assertFalse(isSecure(screen.get().getWindow()));
        assertFalse(isSecure(below.get().getWindow()));
        assertEquals(Boolean.FALSE, AppLock.enabled().getValue());
        assertEquals(0, LockTests.storedValues());
        screen.pause();
        below.restart().start().resume();
        assertFalse(isCovered(below.get()));
        leaveFor(below, 60_000);
        assertFalse(isCovered(below.get()));
    }

    @Test
    public void leaving_locks() {
        ActivityController<PlainActivity> screen = openUnlocked();
        leaveFor(screen, 5_000);
        assertTrue(isCovered(screen.get()));
        assertTrue(opensLockScreen(screen.get()));
    }

    @Test
    public void leaving_coversAtOnce() {
        ActivityController<PlainActivity> screen = openUnlocked();
        screen.pause().stop();
        assertTrue(isCovered(screen.get()));
        screen.restart().start(); // at once, so it is not locked
        assertFalse(isCovered(screen.get()));
    }

    @Test
    public void goingToAnotherActivityOfTheApp_doesNotLock() {
        ActivityController<PlainActivity> first = openUnlocked();
        first.pause();
        ActivityController<PlainActivity> second = open();
        first.stop();
        mClock.advance(600_000);
        assertFalse(isCovered(second.get()));
        second.pause();
        first.restart().start().resume();
        second.stop().destroy();
        assertFalse(isCovered(first.get()));
        assertNull(shadowOf(first.get()).getNextStartedActivity());
    }

    @Test
    public void rotation_doesNotLock() {
        ActivityController<PlainActivity> screen = openUnlocked();
        mClock.advance(600_000);
        screen.recreate();
        assertFalse(isCovered(screen.get()));
        assertTrue(isSecure(screen.get().getWindow()));
    }

    @Test
    public void lockNow() {
        ActivityController<PlainActivity> screen = openUnlocked();
        AppLock.lockNow();
        assertTrue(isCovered(screen.get()));
        assertTrue(opensLockScreen(screen.get()));
    }

    @Test
    public void picker_doesNotLock_butOnlyOnceAndForALimitedTime() {
        ActivityController<PlainActivity> screen = openUnlocked();
        assertTrue(AppLock.openExternal(() -> {}));
        leaveFor(screen, 60_000);
        assertFalse(isCovered(screen.get()));

        leaveFor(screen, 5_000); // without a picker
        assertTrue(isCovered(screen.get()));
        AppLock.unlock();

        AppLock.expectExternalScreen();
        leaveFor(screen, LockState.EXTERNAL_MAX_MS + 1);
        assertTrue(isCovered(screen.get()));
    }

    @Test
    public void openingPickersAgainAndAgain_doesNotKeepTheAppOpenWhileItIsAway() {
        ActivityController<PlainActivity> screen = openUnlocked();
        for (int i = 0; i < 20; i++) AppLock.expectExternalScreen();
        leaveFor(screen, LockState.EXTERNAL_MAX_MS + 1);
        assertTrue(isCovered(screen.get()));
    }

    @Test
    public void missingPicker_isReported_andGivesNoExemption() {
        ActivityController<PlainActivity> screen = openUnlocked();
        assertFalse(AppLock.openExternal(() -> {
            throw new ActivityNotFoundException();
        }));
        leaveFor(screen, 1_000);
        assertTrue(isCovered(screen.get()));
    }

    @Test
    public void processDeathWhileLocked_staysLocked() {
        ActivityController<PlainActivity> screen = openUnlocked();
        new AmountDialog().showNow(screen.get().getSupportFragmentManager(), "dialog");
        screen.pause().stop();
        Bundle saved = new Bundle();
        screen.saveInstanceState(saved);

        LockTests.startProcess(mClock); // at once: no time has passed
        ActivityController<PlainActivity> restored =
            Robolectric.buildActivity(PlainActivity.class).create(saved).start();
        assertTrue(isCovered(restored.get()));
        assertTrue(isSecure(restored.get().getWindow()));
        assertTrue(opensLockScreen(restored.get()));
        Dialog dialog = dialog(restored);
        LockTests.assertCovered(dialog);

        restored.resume();
        AppLock.unlock();
        assertFalse(isCovered(restored.get()));
        LockTests.assertUncovered(dialog);
    }

    @Test
    public void processDeathWhileAPickerIsOpen_locks() {
        ActivityController<PlainActivity> screen = openUnlocked();
        AppLock.expectExternalScreen();
        screen.pause().stop();
        LockTests.startProcess(mClock);
        assertTrue(isCovered(open().get()));
    }

    @Test
    public void openDialogs_areCoveredToo() {
        ActivityController<PlainActivity> screen = openUnlocked();
        new AmountDialog().showNow(screen.get().getSupportFragmentManager(), "dialog");
        Dialog dialog = dialog(screen);
        assertTrue(isSecure(dialog.getWindow()));
        LockTests.assertUncovered(dialog);
        AppLock.lockNow();
        LockTests.assertCovered(dialog);
        AppLock.unlock();
        LockTests.assertUncovered(dialog);
    }

    private static Dialog dialog(ActivityController<PlainActivity> screen) {
        AmountDialog dialog = (AmountDialog)
            screen.get().getSupportFragmentManager().findFragmentByTag("dialog");
        return dialog.requireDialog();
    }

    @Test
    public void quickAdd_showsWithoutThePin_andUnlocksNothing() {
        turnOn();
        ActivityController<QuickAddActivity> quickAdd =
            Robolectric.buildActivity(QuickAddActivity.class).setup();
        assertFalse(isCovered(quickAdd.get()));
        assertTrue(isSecure(quickAdd.get().getWindow()));
        assertNull(shadowOf(quickAdd.get()).getNextStartedActivity());
        assertTrue(AppLock.isLocked());
        assertTrue(isCovered(open().get()));
    }

    @Test
    public void quickAdd_countsAsHavingLeftTheApp() {
        ActivityController<PlainActivity> screen = openUnlocked();
        screen.pause();
        Robolectric.buildActivity(QuickAddActivity.class).setup();
        screen.stop();
        mClock.advance(5_000);
        assertTrue(AppLock.isLocked());
    }

    /** The picker belongs to the sheet over the launcher, not to the app that is used right after. */
    @Test
    public void aPickerOfQuickAdd_doesNotKeepTheAppOpen() {
        turnOn();
        ActivityController<QuickAddActivity> quickAdd =
            Robolectric.buildActivity(QuickAddActivity.class).setup();
        assertTrue(AppLock.openExternal(() -> {}));
        quickAdd.pause().stop();
        ActivityController<PlainActivity> screen = open();
        AppLock.unlock();
        screen.pause().stop();
        mClock.advance(5_000);
        assertTrue(AppLock.isLocked());
    }
}
