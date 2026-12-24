package androidsamples.java.ManageExpenses.ui.motion;

import android.view.View;
import android.view.ViewTreeObserver;

import androidx.annotation.NonNull;
import androidx.annotation.VisibleForTesting;

import java.util.HashSet;
import java.util.Set;

/**
 * The first time after the start of the app that something comes into view, for example a chart whose
 * bars grow then. Going back and forth between the screens never repeats it.
 */
public final class Entrance {
    private static final Set<String> sSeen = new HashSet<>();

    private Entrance() {}

    /**
     * Calls the action when some of the view is on the screen, right before that is drawn; not at all
     * if that was so before with the same key, or if animations are off.
     *
     * @param key names what is seen, and stays the same when the view is made anew
     */
    public static void onFirstSight(@NonNull View view, @NonNull String key, @NonNull Runnable action) {
        if (sSeen.contains(key)) return;
        ViewTreeObserver.OnPreDrawListener look = new ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                if (!Motion.isInSight(view)) return true;
                view.getViewTreeObserver().removeOnPreDrawListener(this);
                if (sSeen.add(key) && Motion.isOn(view.getContext())) action.run();
                return true;
            }
        };
        view.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(@NonNull View v) {
                if (!sSeen.contains(key)) v.getViewTreeObserver().addOnPreDrawListener(look);
            }

            @Override
            public void onViewDetachedFromWindow(@NonNull View v) {
                v.getViewTreeObserver().removeOnPreDrawListener(look);
            }
        });
        if (view.isAttachedToWindow()) view.getViewTreeObserver().addOnPreDrawListener(look);
    }

    /** Content that had to be read first fades in, once for each key; see {@link #onFirstSight}. */
    public static void fadeIn(@NonNull View content, @NonNull String key) {
        onFirstSight(content, key, () -> {
            content.setAlpha(0);
            content.animate().alpha(1).setDuration(Motion.CHANGE).setInterpolator(Motion.GLIDE);
        });
    }

    /** As after the start of the app. */
    @VisibleForTesting
    public static void forgetAll() {
        sSeen.clear();
    }
}
