package androidsamples.java.ManageExpenses.lock;

import android.view.Window;
import android.view.WindowManager;

import androidx.annotation.Nullable;

/** Keeps a window out of screenshots, screen recordings and the list of recent apps. */
final class SecureWindows {
    private SecureWindows() {}

    static void protect(@Nullable Window window) {
        if (window != null) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE);
    }

    static void unprotect(@Nullable Window window) {
        if (window != null) window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
    }
}
