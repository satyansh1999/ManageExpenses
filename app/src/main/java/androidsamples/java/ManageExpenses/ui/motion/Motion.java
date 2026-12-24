package androidsamples.java.ManageExpenses.ui.motion;

import android.animation.TimeInterpolator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Rect;
import android.os.Build;
import android.provider.Settings;
import android.view.View;
import android.view.animation.PathInterpolator;

import androidx.annotation.NonNull;

/**
 * How things move in this app: how long, and in which way. Every movement asks {@link #isOn} first,
 * can be interrupted, and leaves the same state as if there had been none. Texts and what a screen
 * reader says are right from the start; only what is drawn takes its time.
 */
public final class Motion {
    /** The answer to a finger, such as a button that gives way. */
    public static final int TAP = 100;
    /** Something changes on the screen: digits, a row, a chip. */
    public static final int CHANGE = 250;
    /** Digits roll. Longer than other changes, or they would look as if they were just replaced. */
    public static final int ROLL = 700;
    /** A whole screen or sheet comes or goes. */
    public static final int SCREEN = 350;
    /** The bars and lines of a chart. */
    public static final int CHART = 400;

    /** Fast at first, then slower until it stops. For charts and whatever leaves. */
    public static final TimeInterpolator GLIDE = new PathInterpolator(0.2f, 0.8f, 0.2f, 1);
    /**
     * Goes a little too far and comes back, like a soft spring. For rows, buttons and sheets, never
     * for amounts or charts: a bar that is too long for a moment shows a wrong amount.
     */
    public static final TimeInterpolator SPRING = new PathInterpolator(0.3f, 1.45f, 0.5f, 1);

    /**
     * For digits, and for a screen that is left. It starts slowly: GLIDE would be most of the way
     * after a few frames, or when the finger of a back gesture has just begun.
     */
    static final TimeInterpolator FOLLOW = new PathInterpolator(0.4f, 0, 0.2f, 1);

    /** For a card that becomes a screen: gentle at both ends. */
    static final TimeInterpolator GROW = new PathInterpolator(0.3f, 0, 0.1f, 1);

    private Motion() {}

    /** False if the user has turned animations off in the settings of the phone. */
    public static boolean isOn(@NonNull Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) return ValueAnimator.areAnimatorsEnabled();
        return Settings.Global.getFloat(
            context.getContentResolver(), Settings.Global.ANIMATOR_DURATION_SCALE, 1) != 0;
    }

    /** Whether a movement of this view would be seen: it is on, and some of the view is on the screen. */
    public static boolean canBeSeen(@NonNull View view) {
        return isOn(view.getContext()) && isInSight(view);
    }

    static boolean isInSight(View view) {
        return view.isAttachedToWindow() && view.isShown() && view.getWidth() > 0
            && view.getGlobalVisibleRect(new Rect());
    }
}
