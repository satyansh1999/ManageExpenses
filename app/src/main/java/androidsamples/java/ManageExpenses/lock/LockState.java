package androidsamples.java.ManageExpenses.lock;

import androidx.annotation.NonNull;

/**
 * Whether the app is locked right now, worked out from the user leaving and coming back. It knows
 * nothing about activities or the PIN; {@link AppLockGuard} reports to it. Main thread only.
 *
 * <p>Nothing here is stored: a new process starts locked.
 */
public final class LockState {
    /** Screens of the app that follow each other can leave a short gap with none visible. */
    static final long GAP_MS = 700;
    /** Android builds a turned screen again. Then the gap may be longer on a slow phone. */
    static final long RECREATE_MS = 10_000;
    /** The file picker or camera must open within this time, or it is taken as not opened. */
    static final long EXTERNAL_START_MS = 10_000;
    /**
     * How long the user may stay in the file picker or camera without having to unlock. There must
     * be a limit: a phone left in the picker would otherwise stay open for anyone.
     */
    public static final long EXTERNAL_MAX_MS = 2 * 60 * 1000;

    private static final long NEVER = -1;

    private final SecurityClock mClock;
    private boolean mLocked = true;
    private long mLeftAt = NEVER;
    private long mAllowedAwayMs;
    private long mExternalExpectedAt = NEVER;
    private boolean mPausedSinceExpected;

    LockState(@NonNull SecurityClock clock) {
        mClock = clock;
    }

    boolean isLocked() {
        if (mLeftAt != NEVER && mClock.elapsedRealtime() - mLeftAt > mAllowedAwayMs) mLocked = true;
        return mLocked;
    }

    /**
     * The first screen of the app becomes visible.
     *
     * @param lockIsOn if not, the app counts as unlocked, so that turning the lock on does not at
     *     once lock out the user who is doing it
     */
    void enter(boolean lockIsOn) {
        isLocked();
        mLeftAt = NEVER;
        if (!lockIsOn) mLocked = false;
    }

    /**
     * No screen of the app is visible any more.
     *
     * @param recreating the screen is only being built again
     */
    void leave(boolean recreating) {
        mLeftAt = mClock.elapsedRealtime();
        if (recreating) {
            mAllowedAwayMs = RECREATE_MS;
            return;
        }
        boolean external = mExternalExpectedAt != NEVER
            && mLeftAt - mExternalExpectedAt <= EXTERNAL_START_MS;
        mAllowedAwayMs = external ? EXTERNAL_MAX_MS : GAP_MS;
        cancelExternal(); // once only
    }

    void lock() {
        mLocked = true;
        cancelExternal();
    }

    void unlock() {
        mLocked = false;
        mLeftAt = NEVER;
    }

    /** The app is about to open a file picker or the camera. */
    void expectExternal() {
        mExternalExpectedAt = mClock.elapsedRealtime();
        mPausedSinceExpected = false;
    }

    void cancelExternal() {
        mExternalExpectedAt = NEVER;
    }

    void paused() {
        mPausedSinceExpected = true;
    }

    /**
     * Back in the app. A picker that closed before the app was out of sight has not used up the
     * exemption, and the next real leaving must not get it. Without a pause in between, this is
     * only the screen that is about to open the picker.
     */
    void resumed() {
        if (mPausedSinceExpected) cancelExternal();
    }
}
