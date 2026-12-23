package androidsamples.java.ManageExpenses;

import android.app.Activity;
import android.app.Application;
import android.app.Dialog;
import android.os.Build;
import android.os.Bundle;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;
import androidx.fragment.app.FragmentManager;
import androidx.lifecycle.Lifecycle;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Watches all activities of the app. While the app is locked, it makes their content invisible
 * before the first frame is drawn and puts the lock screen on top. Being registered for the whole
 * app, it cannot be forgotten in a new activity.
 *
 * <p>Dialogs and sheets have windows of their own, above the activity. Android opens them again
 * together with the activity after the process was killed, so they are covered separately. This
 * works for {@link DialogFragment}s, which all dialogs of the app should be.
 *
 * <p>While the lock is off, the guard only counts activities and changes nothing.
 */
final class AppLockGuard implements Application.ActivityLifecycleCallbacks {
    private final LockState mState;
    /** All activities that exist, oldest first. */
    private final List<Activity> mCreated = new ArrayList<>();
    private final Set<Activity> mStarted = new HashSet<>();
    private final Set<Activity> mCovered = new HashSet<>();
    /** The activities whose window this class has protected, and may therefore unprotect. */
    private final Set<Activity> mProtected = new HashSet<>();

    private final FragmentManager.FragmentLifecycleCallbacks mDialogs =
        new FragmentManager.FragmentLifecycleCallbacks() {
            @Override
            public void onFragmentStarted(@NonNull FragmentManager manager,
                                          @NonNull Fragment fragment) {
                // The dialog has just been shown, but is drawn only with the next frame.
                Dialog dialog = dialogOf(fragment);
                if (dialog == null || !AppLock.isEnabled()) return;
                SecureWindows.protect(dialog.getWindow());
                if (mCovered.contains(fragment.requireActivity())) setVisible(dialog, false);
            }
        };

    AppLockGuard(@NonNull LockState state) {
        mState = state;
    }

    /** The lock screen itself, and activities that are marked, are never covered. */
    private static boolean needsUnlocking(Activity activity) {
        return isInside(activity) && !(activity instanceof LockScreenActivity);
    }

    /** Whether being in this activity counts as being in the app. */
    private static boolean isInside(Activity activity) {
        return !(activity instanceof ShowsWhileLocked);
    }

    private boolean isAnyInsideStarted() {
        for (Activity activity : mStarted) {
            if (isInside(activity)) return true;
        }
        return false;
    }

    @Override
    public void onActivityCreated(@NonNull Activity activity, @Nullable Bundle savedState) {
        mCreated.add(activity);
        updateProtection(activity);
        if (activity instanceof FragmentActivity) {
            ((FragmentActivity) activity).getSupportFragmentManager()
                .registerFragmentLifecycleCallbacks(mDialogs, true);
        }
    }

    @Override
    public void onActivityStarted(@NonNull Activity activity) {
        boolean entering = isInside(activity) && !isAnyInsideStarted();
        mStarted.add(activity);
        if (entering) mState.enter(AppLock.isEnabled());
        updateProtection(activity);
        if (!needsUnlocking(activity)) return;
        if (AppLock.isLocked()) {
            cover(activity);
            showLockScreen(activity);
        } else {
            uncover(activity);
        }
    }

    @Override
    public void onActivityResumed(@NonNull Activity activity) {
        if (isInside(activity)) mState.resumed();
    }

    @Override
    public void onActivityPaused(@NonNull Activity activity) {
        if (isInside(activity)) mState.paused();
    }

    @Override
    public void onActivityStopped(@NonNull Activity activity) {
        mStarted.remove(activity);
        boolean recreating = activity.isChangingConfigurations();
        // Covered already when leaving: Android may show the old picture for a moment on return.
        if (needsUnlocking(activity) && AppLock.isEnabled() && !recreating) cover(activity);
        if (isInside(activity) && !isAnyInsideStarted()) mState.leave(recreating);
    }

    @Override
    public void onActivitySaveInstanceState(@NonNull Activity activity, @NonNull Bundle state) {}

    @Override
    public void onActivityDestroyed(@NonNull Activity activity) {
        mCreated.remove(activity);
        mStarted.remove(activity);
        mCovered.remove(activity);
        mProtected.remove(activity);
    }

    /** The lock was turned on or off. */
    void onSwitched() {
        for (Activity activity : mCreated) updateProtection(activity);
        if (!AppLock.isEnabled()) uncoverStarted();
    }

    void onLocked() {
        Activity top = null;
        for (Activity activity : mCreated) {
            if (!mStarted.contains(activity) || !needsUnlocking(activity)) continue;
            cover(activity);
            top = activity;
        }
        if (top != null) showLockScreen(top);
    }

    void onUnlocked() {
        uncoverStarted();
    }

    private void uncoverStarted() {
        for (Activity activity : mStarted) uncover(activity);
    }

    private void showLockScreen(Activity over) {
        for (Activity activity : mStarted) {
            if (activity instanceof LockScreenActivity && !activity.isFinishing()
                && activity.getTaskId() == over.getTaskId()) {
                return;
            }
        }
        over.startActivity(AppLock.lockScreen(over));
    }

    private void updateProtection(Activity activity) {
        boolean on = AppLock.isEnabled();
        if (on == mProtected.contains(activity)) return;
        if (on) {
            mProtected.add(activity);
            SecureWindows.protect(activity.getWindow());
        } else {
            mProtected.remove(activity);
            SecureWindows.unprotect(activity.getWindow());
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            // Keeps no picture at all, not even the blank one of a protected window.
            activity.setRecentsScreenshotEnabled(!on);
        }
    }

    private void cover(Activity activity) {
        mCovered.add(activity);
        setVisible(activity, false);
    }

    private void uncover(Activity activity) {
        if (mCovered.remove(activity)) setVisible(activity, true);
    }

    private static void setVisible(Activity activity, boolean visible) {
        int visibility = visible ? View.VISIBLE : View.INVISIBLE;
        View content = activity.findViewById(android.R.id.content);
        content.setVisibility(visibility);
        // The bar for selected rows is beside the content, inside the same outermost view.
        View decor = activity.getWindow().getDecorView();
        View outermost = content;
        while (outermost.getParent() instanceof View && outermost.getParent() != decor) {
            outermost = (View) outermost.getParent();
        }
        outermost.setVisibility(visibility);
        if (activity instanceof FragmentActivity) {
            setDialogsVisible(((FragmentActivity) activity).getSupportFragmentManager(), visible);
        }
    }

    private static void setDialogsVisible(FragmentManager fragments, boolean visible) {
        for (Fragment fragment : fragments.getFragments()) {
            Dialog dialog = dialogOf(fragment);
            // A stopped fragment has hidden its dialog and shows it again when it starts.
            if (dialog != null
                && fragment.getLifecycle().getCurrentState().isAtLeast(Lifecycle.State.STARTED)) {
                setVisible(dialog, visible);
            }
            if (fragment.getHost() != null) {
                setDialogsVisible(fragment.getChildFragmentManager(), visible);
            }
        }
    }

    private static void setVisible(Dialog dialog, boolean visible) {
        if (dialog.getWindow() == null) return;
        dialog.getWindow().getDecorView().setVisibility(visible ? View.VISIBLE : View.INVISIBLE);
    }

    @Nullable
    private static Dialog dialogOf(Fragment fragment) {
        return fragment instanceof DialogFragment ? ((DialogFragment) fragment).getDialog() : null;
    }
}
