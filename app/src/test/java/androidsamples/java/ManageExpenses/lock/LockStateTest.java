package androidsamples.java.ManageExpenses.lock;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Before;
import org.junit.Test;

import androidsamples.java.ManageExpenses.testing.FakeSecurityClock;

/** When the app locks again after the user has left it. */
public class LockStateTest {
    private final FakeSecurityClock mClock = new FakeSecurityClock();
    private LockState mState;

    @Before
    public void setUp() {
        mState = new LockState(mClock);
    }

    private void openAndUnlock() {
        mState.enter(true);
        mState.resumed();
        mState.unlock();
    }

    private void leave() {
        mState.paused();
        mState.leave(false);
    }

    private void comeBack() {
        mState.enter(true);
        mState.resumed();
    }

    @Test
    public void newProcess_isLocked() {
        assertTrue(mState.isLocked());
        mState.enter(true);
        assertTrue(mState.isLocked());
    }

    @Test
    public void leaving_locks() {
        openAndUnlock();
        leave();
        mClock.advance(LockState.GAP_MS + 1);
        assertTrue(mState.isLocked());
        comeBack();
        assertTrue(mState.isLocked());
    }

    @Test
    public void leaving_locksAlsoIfNobodyAskedInBetween() {
        openAndUnlock();
        leave();
        mClock.advance(LockState.GAP_MS + 1);
        comeBack();
        assertTrue(mState.isLocked());
    }

    @Test
    public void shortGapBetweenScreens_doesNotLock() {
        openAndUnlock();
        leave();
        mClock.advance(LockState.GAP_MS);
        comeBack();
        assertFalse(mState.isLocked());
    }

    @Test
    public void slowRotation_doesNotLock_butOnlyForAMoment() {
        openAndUnlock();
        mState.leave(true);
        mClock.advance(3_000);
        comeBack();
        assertFalse(mState.isLocked());

        mState.leave(true);
        mClock.advance(LockState.RECREATE_MS + 1);
        assertTrue(mState.isLocked());
    }

    @Test
    public void picker_doesNotLock() {
        openAndUnlock();
        mState.expectExternal();
        leave();
        mClock.advance(LockState.EXTERNAL_MAX_MS);
        assertFalse(mState.isLocked());
        comeBack();
        assertFalse(mState.isLocked());
    }

    @Test
    public void picker_locksAfterTheLimit() {
        openAndUnlock();
        mState.expectExternal();
        leave();
        mClock.advance(LockState.EXTERNAL_MAX_MS + 1);
        comeBack();
        assertTrue(mState.isLocked());
    }

    @Test
    public void picker_countsForOneLeavingOnly() {
        openAndUnlock();
        mState.expectExternal();
        leave();
        mClock.advance(1_000);
        comeBack();
        leave();
        mClock.advance(1_000);
        assertTrue(mState.isLocked());
    }

    @Test
    public void picker_thatClosedAtOnce_doesNotCountForTheNextLeaving() {
        openAndUnlock();
        mState.expectExternal();
        mState.paused();
        mState.resumed(); // the app was never out of sight
        leave();
        mClock.advance(1_000);
        assertTrue(mState.isLocked());
    }

    @Test
    public void picker_thatNeverOpened_doesNotCountLater() {
        openAndUnlock();
        mState.expectExternal();
        mClock.advance(LockState.EXTERNAL_START_MS + 1);
        leave();
        mClock.advance(1_000);
        assertTrue(mState.isLocked());
    }

    @Test
    public void picker_openedFromAResult_beforeTheScreenResumes() {
        openAndUnlock();
        mState.paused();
        mState.expectExternal(); // for example the camera, right after its permission was given
        mState.resumed();
        leave();
        mClock.advance(5_000);
        comeBack();
        assertFalse(mState.isLocked());
    }

    @Test
    public void picker_doesNotUnlock() {
        mState.enter(true);
        mState.expectExternal();
        leave();
        comeBack();
        assertTrue(mState.isLocked());
    }

    @Test
    public void lockNow_locksAndEndsTheExemption() {
        openAndUnlock();
        mState.expectExternal();
        mState.lock();
        assertTrue(mState.isLocked());
        mState.unlock();
        leave();
        mClock.advance(1_000);
        assertTrue(mState.isLocked());
    }

    @Test
    public void turningOnWhileTheAppIsOpen_doesNotLockItAtOnce() {
        mState.enter(false);
        assertFalse(mState.isLocked()); // from now on, the lock is on
        leave();
        mClock.advance(1_000);
        assertTrue(mState.isLocked());
    }
}
