package io.github.satyanshs.kakei.lock;

import android.app.Activity;
import android.app.Application;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.MainThread;
import androidx.annotation.NonNull;
import androidx.annotation.VisibleForTesting;
import androidx.fragment.app.FragmentActivity;
import androidx.fragment.app.FragmentManager;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import java.util.ArrayList;
import java.util.List;

/**
 * The optional app lock, off until the user turns it on. This is all that the rest of the app needs
 * to know about it; docs/SECURITY.md explains how it works and what it cannot do.
 *
 * <p>Activities need no code: {@link AppLockGuard} covers each of them while the app is locked, even
 * one that was opened from a widget, shortcut or notification. The exception is an activity marked
 * with {@link ShowsWhileLocked}.
 *
 * <p>Main thread only, except {@link #isEnabled()}.
 */
public final class AppLock {
    private static PinManager sPins;
    private static LockState sState;
    private static AppLockGuard sGuard;
    private static MutableLiveData<Boolean> sEnabled;
    /** See {@link #whenUnlocked}. */
    private static final List<Runnable> sWaiting = new ArrayList<>();

    private AppLock() {}

    /** Call once, when the app starts. */
    public static void init(@NonNull Application app) {
        init(app, SecurityEnv.CLOCK, new CredentialHasher(CredentialHasher.DEFAULT_ITERATIONS));
    }

    @VisibleForTesting
    public static void init(@NonNull Application app, @NonNull SecurityClock clock,
                            @NonNull CredentialHasher hasher) {
        if (sGuard != null) app.unregisterActivityLifecycleCallbacks(sGuard);
        Handler mainThread = new Handler(Looper.getMainLooper());
        sPins = new PinManager(SecurityEnv.store(app, PinManager.PREFS_NAME), clock, hasher,
            () -> mainThread.post(AppLock::onSwitched));
        sState = new LockState(clock);
        sGuard = new AppLockGuard(sState);
        sEnabled = new MutableLiveData<>(sPins.isPinSet());
        sWaiting.clear();
        app.registerActivityLifecycleCallbacks(sGuard);
    }

    private static void onSwitched() {
        sGuard.onSwitched();
        sEnabled.setValue(isEnabled());
    }

    // For the whole app

    /** Whether the user has turned the lock on. */
    public static boolean isEnabled() {
        return sPins.isPinSet();
    }

    /** {@link #isEnabled()} to observe. */
    @NonNull
    public static LiveData<Boolean> enabled() {
        return sEnabled;
    }

    /** Whether the PIN must be entered before anything may be shown. False if the lock is off. */
    public static boolean isLocked() {
        return isEnabled() && sState.isLocked();
    }

    /**
     * Call directly before opening a file, folder or photo picker or the camera, so that returning
     * does not ask for the PIN. Holds for the next leaving only, and for at most
     * {@link LockState#EXTERNAL_MAX_MS}. If the picker might not exist, use {@link #openExternal}.
     */
    @MainThread
    static void expectExternalScreen() {
        sState.expectExternal();
    }

    /**
     * Like {@link #expectExternalScreen()}, and opens the picker too. If no screen of the app itself is
     * visible, as below an activity that {@link ShowsWhileLocked}, nothing is allowed: the next leaving
     * of the app has nothing to do with this picker.
     *
     * @param open for example {@code () -> mPickFile.launch(types)}
     * @return false if no app on the phone can do it
     */
    @MainThread
    public static boolean openExternal(@NonNull Runnable open) {
        if (sGuard.isAnyInsideStarted()) sState.expectExternal();
        try {
            open.run();
            return true;
        } catch (ActivityNotFoundException e) {
            sState.cancelExternal();
            return false;
        }
    }

    /**
     * Runs something at once, or as soon as the PIN has been entered. For messages that disappear by
     * themselves: nobody would see them behind the lock screen, and nobody may.
     */
    @MainThread
    public static void whenUnlocked(@NonNull Runnable work) {
        if (isLocked()) sWaiting.add(work);
        else work.run();
    }

    // For the settings screen

    /** Opens the screens that explain the lock and set the PIN and the question. */
    @MainThread
    public static void startSetup(@NonNull Activity from) {
        from.startActivity(new Intent(from, PinSetupActivity.class));
    }

    /** Asks for the PIN, then turns the lock off and forgets the PIN and the question. */
    @MainThread
    public static void startTurnOff(@NonNull FragmentActivity activity) {
        show(activity, PinSheet.Task.TURN_OFF);
    }

    @MainThread
    public static void startChangePin(@NonNull FragmentActivity activity) {
        show(activity, PinSheet.Task.CHANGE_PIN);
    }

    /** Asks for the PIN, then for the new question and answer. */
    @MainThread
    public static void startChangeQuestion(@NonNull FragmentActivity activity) {
        show(activity, PinSheet.Task.CHANGE_QUESTION);
    }

    /** Covers the app and shows the lock screen. Does nothing while the lock is off. */
    @MainThread
    public static void lockNow() {
        if (!isEnabled()) return;
        sState.lock();
        sGuard.onLocked();
    }

    private static void show(FragmentActivity activity, PinSheet.Task task) {
        FragmentManager fragments = activity.getSupportFragmentManager();
        if (!isEnabled() || fragments.isStateSaved()
            || fragments.findFragmentByTag(PinSheet.TAG) != null) { // double tap
            return;
        }
        PinSheet.create(task).showNow(fragments, PinSheet.TAG);
    }

    // For the screens of the lock itself

    @NonNull
    public static PinManager pins() {
        return sPins;
    }

    /** The PIN was correct, or was just reset. */
    @MainThread
    public static void unlock() {
        sState.unlock();
        sGuard.onUnlocked();
        List<Runnable> waiting = new ArrayList<>(sWaiting);
        sWaiting.clear();
        for (Runnable work : waiting) work.run();
    }

    @NonNull
    static Intent lockScreen(@NonNull Context context) {
        return new Intent(context, LockScreenActivity.class)
            .addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION);
    }
}
