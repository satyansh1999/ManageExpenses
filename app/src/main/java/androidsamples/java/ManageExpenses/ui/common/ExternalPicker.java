package androidsamples.java.ManageExpenses.ui.common;

import androidx.annotation.NonNull;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.lock.AppLock;

/**
 * Opens the pickers of a screen for files, folders and photos, which belong to other apps: without
 * the app lock asking for the PIN afterwards, only once on a double tap, and with a message if the
 * phone has no such app. Create it together with the fragment.
 */
public final class ExternalPicker implements DefaultLifecycleObserver {
    private final Fragment mScreen;
    private boolean mOpen;

    public ExternalPicker(@NonNull Fragment screen) {
        mScreen = screen;
        screen.getLifecycle().addObserver(this);
    }

    /** @param open for example {@code () -> mPickFile.launch(types)} */
    public void open(@NonNull Runnable open) {
        if (mOpen) return;
        mOpen = AppLock.openExternal(open);
        if (!mOpen) {
            Ui.showLastingMessage(
                mScreen.requireActivity(), mScreen.getString(R.string.no_picker), () -> {});
        }
    }

    /** The picker has closed. */
    @Override
    public void onResume(@NonNull LifecycleOwner screen) {
        mOpen = false;
    }
}
