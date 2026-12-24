package androidsamples.java.ManageExpenses.lock;

import android.content.Context;
import android.content.res.Resources;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.StringRes;

import androidsamples.java.ManageExpenses.R;

/** Texts that several screens of the lock need. */
final class SecurityText {
    private static Toast sLastToast;

    private SecurityText() {}

    /** For example "30 seconds" or "5 minutes", rounded up. */
    @NonNull
    static String duration(@NonNull Resources resources, long millis) {
        int seconds = (int) Math.max(1, (millis + 999) / 1000);
        if (seconds < 60) {
            return resources.getQuantityString(
                R.plurals.security_duration_seconds, seconds, seconds);
        }
        int minutes = (seconds + 59) / 60;
        if (minutes <= 120) {
            return resources.getQuantityString(
                R.plurals.security_duration_minutes, minutes, minutes);
        }
        int hours = (minutes + 59) / 60;
        return resources.getQuantityString(R.plurals.security_duration_hours, hours, hours);
    }

    @StringRes
    static int pinProblem(@NonNull PinRules.Problem problem) {
        switch (problem) {
            case TOO_SHORT:
                return R.string.security_pin_too_short;
            case TOO_LONG:
                return R.string.security_pin_too_long;
            case INVALID_DIGIT:
                return R.string.security_pin_invalid_digit;
            case ALL_SAME:
                return R.string.security_pin_all_same;
            default:
                return R.string.security_pin_sequence;
        }
    }

    /** Replaces the last message, so that several wrong PINs do not queue up. */
    static void toast(@NonNull Context context, @NonNull CharSequence text) {
        if (sLastToast != null) sLastToast.cancel();
        // The application, because the message outlives the activity.
        sLastToast = Toast.makeText(context.getApplicationContext(), text, Toast.LENGTH_LONG);
        sLastToast.show();
    }

    static void toast(@NonNull Context context, @StringRes int text) {
        toast(context, context.getString(text));
    }
}
