package androidsamples.java.ManageExpenses;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.Observer;

import androidsamples.java.ManageExpenses.lock.AppLock;
import androidsamples.java.ManageExpenses.lock.ShowsWhileLocked;
import androidsamples.java.ManageExpenses.ui.editor.QuickAddFragment;
import androidsamples.java.ManageExpenses.ui.theme.ThemePrefs;

/**
 * Adds an expense from the widget or the launcher shortcut, in a sheet over the launcher. It never
 * asks for the PIN, so it shows nothing that is in the app already while the app lock is on; see
 * {@link #hidesData}. It opens no other screen of the app, and runs in a task of its own, from which
 * "back" leads to the launcher.
 */
public class QuickAddActivity extends AppCompatActivity implements ShowsWhileLocked {
    private static final String SHEET = "quick_add";
    private static final String HID_DATA = "hid_data";

    private final Observer<Boolean> mOnLockSwitched = this::onLockSwitched;
    private boolean mHidesData;

    /**
     * Whether views that are also used by other screens must not show anything that is in the app
     * already, such as names of groups, because no PIN was asked for.
     */
    public static boolean hidesData(@NonNull Activity activity) {
        return activity instanceof ShowsWhileLocked && AppLock.isEnabled();
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        ThemePrefs.applyColourTheme(this);
        mHidesData = hidesData(this);
        // What was open before the lock was turned on may show data.
        boolean restore = savedInstanceState != null
            && (!mHidesData || savedInstanceState.getBoolean(HID_DATA));
        super.onCreate(restore ? savedInstanceState : null);
        if (!restore) new QuickAddFragment().showNow(getSupportFragmentManager(), SHEET);
        // Also while another app is in front: the sheet must be gone when it would appear again.
        AppLock.enabled().observeForever(mOnLockSwitched);
    }

    private void onLockSwitched(boolean enabled) {
        if (enabled && !mHidesData) finishAndRemoveTask();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putBoolean(HID_DATA, mHidesData);
    }

    /** Tapped again while the sheet is open: what is typed stays. */
    @Override
    protected void onNewIntent(@NonNull Intent intent) {
        super.onNewIntent(intent);
        QuickAddFragment sheet =
            (QuickAddFragment) getSupportFragmentManager().findFragmentByTag(SHEET);
        if (sheet != null) sheet.onOpenedAgain();
    }

    @Override
    protected void onDestroy() {
        AppLock.enabled().removeObserver(mOnLockSwitched);
        super.onDestroy();
    }
}
