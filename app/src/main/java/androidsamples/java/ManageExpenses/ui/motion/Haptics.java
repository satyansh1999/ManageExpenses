package androidsamples.java.ManageExpenses.ui.motion;

import android.os.Build;
import android.view.HapticFeedbackConstants;
import android.view.View;

import androidx.annotation.NonNull;

/**
 * The few moments in which the phone may vibrate. Uses the effects of Android, which do nothing if
 * the user has turned touch vibration off, and need no permission. Nothing else in the app vibrates,
 * apart from the keys of the PIN.
 */
public final class Haptics {
    private Haptics() {}

    /** Something was saved. */
    public static void saved(@NonNull View view) {
        view.performHapticFeedback(Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
            ? HapticFeedbackConstants.CONFIRM : HapticFeedbackConstants.CONTEXT_CLICK);
    }

    /** A finger moves to the next of a few places, such as the months of a chart. */
    public static void step(@NonNull View view) {
        view.performHapticFeedback(Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE
            ? HapticFeedbackConstants.SEGMENT_TICK : HapticFeedbackConstants.CLOCK_TICK);
    }

    /** The same where the places are close together, such as days. */
    public static void smallStep(@NonNull View view) {
        view.performHapticFeedback(Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE
            ? HapticFeedbackConstants.SEGMENT_FREQUENT_TICK : HapticFeedbackConstants.CLOCK_TICK);
    }

    /**
     * A swipe has come to the point from which letting go does something, or back from there.
     *
     * @param passed false on the way back
     */
    public static void threshold(@NonNull View view, boolean passed) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            view.performHapticFeedback(passed ? HapticFeedbackConstants.GESTURE_THRESHOLD_ACTIVATE
                : HapticFeedbackConstants.GESTURE_THRESHOLD_DEACTIVATE);
        } else if (passed) {
            view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK);
        }
    }

    /** Something was picked up to be moved. */
    public static void pickedUp(@NonNull View view) {
        view.performHapticFeedback(Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE
            ? HapticFeedbackConstants.DRAG_START : HapticFeedbackConstants.LONG_PRESS);
    }
}
