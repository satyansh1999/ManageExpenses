package io.github.satyanshs.kakei.lock;

import android.app.Activity;
import android.app.Application;
import android.app.Dialog;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;

import androidx.activity.ComponentActivity;
import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;
import androidx.fragment.app.FragmentManager;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Watches all activities of the app. While the app is locked, it makes their content invisible
 * before the first frame is drawn and puts the lock screen on top. Being registered for the whole
 * app, it cannot be forgotten in a new activity.
 *
 * <p>Dialogs and sheets have windows of their own, above the activity. Android opens them again
 * together with the activity after the process was killed, so they are covered separately. This
 * works for {@link DialogFragment}s, which all dialogs of the app should be. A covered dialog is
 * still open: only what is inside its window is invisible. If the window itself were, the
 * navigation would take the dialog for closed and forget it when the app is left.
 *
 * <p>While the lock is off, the guard only counts activities and changes nothing.
 */
public final class AppLockGuard implements Application.ActivityLifecycleCallbacks {
    private final LockState mState;
    /** All activities that exist, oldest first. */
    private final List<Activity> mCreated = new ArrayList<>();
    private final Set<Activity> mStarted = new HashSet<>();
    private final Set<Activity> mCovered = new HashSet<>();
    /** Keeps Back from closing what is covered. */
    private final Map<Activity, OnBackPressedCallback> mBackHolders = new HashMap<>();
    /** The covered dialogs, with the flags that their windows did not have before. */
    private final Map<Dialog, Integer> mCoveredDialogs = new WeakHashMap<>();
    /** The activities whose window this class has protected, and may therefore unprotect. */
    private final Set<Activity> mProtected = new HashSet<>();

    private final FragmentManager.FragmentLifecycleCallbacks mDialogs =
        new FragmentManager.FragmentLifecycleCallbacks() {
            @Override
            public void onFragmentStarted(@NonNull FragmentManager manager,
                                          @NonNull Fragment fragment) {
                // The dialog has just been shown, but is drawn only with the next frame.
                Dialog dialog = dialogOf(fragment);
                if (dialog == null) return;
                if (AppLock.isEnabled()) SecureWindows.protect(dialog.getWindow());
                if (mCovered.contains(fragment.requireActivity())) cover(dialog);
                else uncover(dialog);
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

    /** Whether the user is in the app, or was until just now. */
    boolean isAnyInsideStarted() {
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
        // Again, to be before those of the screens, which have been added when they started.
        if (mCovered.contains(activity)) holdBack(activity);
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
        letBackGo(activity);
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
        holdBack(activity);
        setVisible(activity, false);
    }

    private void uncover(Activity activity) {
        if (!mCovered.remove(activity)) return;
        letBackGo(activity);
        setVisible(activity, true);
    }

    /** Until the lock screen is there, Back would come here. It then does what it does there. */
    private void holdBack(Activity activity) {
        if (!(activity instanceof ComponentActivity)) return;
        letBackGo(activity);
        OnBackPressedCallback holder = new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                activity.moveTaskToBack(true);
            }
        };
        mBackHolders.put(activity, holder);
        ((ComponentActivity) activity).getOnBackPressedDispatcher().addCallback(holder);
    }

    private void letBackGo(Activity activity) {
        OnBackPressedCallback holder = mBackHolders.remove(activity);
        if (holder != null) holder.remove();
    }

    private void setVisible(Activity activity, boolean visible) {
        View content = activity.findViewById(android.R.id.content);
        content.setVisibility(visible ? View.VISIBLE : View.INVISIBLE);
        // The bar for selected rows is beside the content, inside the same outermost view.
        outermost(activity.getWindow().getDecorView(), content)
            .setVisibility(visible ? View.VISIBLE : View.INVISIBLE);
        if (activity instanceof FragmentActivity) {
            setDialogsVisible(((FragmentActivity) activity).getSupportFragmentManager(), visible);
        }
    }

    /** What is right below the decor and has everything in it that an app can show in a window. */
    private static View outermost(View decor, View content) {
        View outermost = content;
        while (outermost.getParent() instanceof View && outermost.getParent() != decor) {
            outermost = (View) outermost.getParent();
        }
        return outermost;
    }

    private void setDialogsVisible(FragmentManager fragments, boolean visible) {
        for (Fragment fragment : fragments.getFragments()) {
            Dialog dialog = dialogOf(fragment);
            if (dialog != null) {
                if (visible) uncover(dialog);
                else cover(dialog);
            }
            if (fragment.getHost() != null) {
                setDialogsVisible(fragment.getChildFragmentManager(), visible);
            }
        }
    }

    /**
     * Makes everything in the window invisible, and lets neither a tap nor a key reach it: a tap
     * beside a dialog, or Back, would close it. Such a window is also none for the screen reader.
     */
    private void cover(Dialog dialog) {
        Window window = dialog.getWindow();
        View decor = window == null ? null : window.peekDecorView();
        // One that has not been shown yet is covered as soon as it starts.
        if (decor == null || decor.findViewById(android.R.id.content) == null) return;
        if (!mCoveredDialogs.containsKey(dialog)) {
            int added = (WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                | WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE) & ~window.getAttributes().flags;
            mCoveredDialogs.put(dialog, added);
            window.addFlags(added);
        }
        // An invisible view cannot keep the cursor, but the field in it can have it back at once.
        View focused = decor.findFocus();
        EditText field = focused instanceof EditText ? (EditText) focused : null;
        int start = field == null ? 0 : field.getSelectionStart();
        int end = field == null ? 0 : field.getSelectionEnd();
        outermost(decor, decor.findViewById(android.R.id.content)).setVisibility(View.INVISIBLE);
        if (focused != null && !focused.hasFocus()) focused.requestFocus();
        if (field != null && start >= 0 && end >= 0) field.setSelection(start, end);
    }

    private void uncover(Dialog dialog) {
        Integer added = mCoveredDialogs.remove(dialog);
        if (added == null) return;
        Window window = dialog.getWindow();
        View decor = window.getDecorView();
        window.clearFlags(added);
        outermost(decor, decor.findViewById(android.R.id.content)).setVisibility(View.VISIBLE);
    }

    @Nullable
    private static Dialog dialogOf(Fragment fragment) {
        return fragment instanceof DialogFragment ? ((DialogFragment) fragment).getDialog() : null;
    }
}
