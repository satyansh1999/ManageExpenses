package androidsamples.java.ManageExpenses.ui.common;

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;
import android.view.accessibility.AccessibilityManager;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.coordinatorlayout.widget.CoordinatorLayout;
import androidx.core.view.ViewCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.floatingactionbutton.FloatingActionButton;

/**
 * Takes the + button away while the list next to it scrolls down, so that it does not cover the
 * amounts, and brings it back when the list scrolls up or is at one of its ends. It always stays for
 * those who cannot see that it would come back, or who do not scroll with a finger. Set it in the
 * layout of the button.
 *
 * <p>The button is INVISIBLE meanwhile. A screen may still make it GONE, for example while rows are
 * selected: then it stays away until the screen makes it visible again.
 */
public class HideOnScrollBehavior extends FloatingActionButton.Behavior {
    private static final int MILLIS = 150;

    private final AccessibilityManager mAccessibility;
    @Nullable private FloatingActionButton mButton;
    private boolean mHiding;

    /** For the layout. */
    public HideOnScrollBehavior(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        mAccessibility = context.getSystemService(AccessibilityManager.class);
    }

    @Override
    public boolean onStartNestedScroll(@NonNull CoordinatorLayout parent,
                                       @NonNull FloatingActionButton button, @NonNull View child,
                                       @NonNull View list, int axes, int type) {
        return (axes & ViewCompat.SCROLL_AXIS_VERTICAL) != 0;
    }

    @Override
    public void onNestedScroll(@NonNull CoordinatorLayout parent,
                               @NonNull FloatingActionButton button, @NonNull View list, int dx,
                               int dy, int dxLeft, int dyLeft, int type, @NonNull int[] consumed) {
        if (dy < 0 || mustShow(button, list)) show(button);
        else if (dy > 0) hide(button);
    }

    private boolean mustShow(View button, View list) {
        return mAccessibility.isTouchExplorationEnabled() || !button.isInTouchMode()
            || !list.canScrollVertically(1) || !list.canScrollVertically(-1);
    }

    /** The button is laid out after the list, to see whether that can still scroll. */
    @Override
    public boolean layoutDependsOn(@NonNull CoordinatorLayout parent,
                                   @NonNull FloatingActionButton button, @NonNull View dependency) {
        return dependency instanceof RecyclerView
            || super.layoutDependsOn(parent, button, dependency);
    }

    /** Also when the list has changed: a filter may have left so little that nothing scrolls. */
    @Override
    public boolean onLayoutChild(@NonNull CoordinatorLayout parent,
                                 @NonNull FloatingActionButton button, int layoutDirection) {
        if (mButton == null) {
            mButton = button;
            watchScreenReader(button);
        }
        for (View view : parent.getDependencies(button)) {
            if (view instanceof RecyclerView && mustShow(button, view)) show(button);
        }
        return super.onLayoutChild(parent, button, layoutDirection);
    }

    /** It may be turned on while the button is away. */
    private void watchScreenReader(FloatingActionButton button) {
        AccessibilityManager.TouchExplorationStateChangeListener listener = on -> {
            if (on) show(button);
        };
        mAccessibility.addTouchExplorationStateChangeListener(listener);
        button.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(@NonNull View v) {}

            @Override
            public void onViewDetachedFromWindow(@NonNull View v) {
                mAccessibility.removeTouchExplorationStateChangeListener(listener);
            }
        });
    }

    private void hide(View button) {
        if (mHiding || button.getVisibility() != View.VISIBLE) return;
        mHiding = true;
        button.animate().scaleX(0).scaleY(0).alpha(0).setDuration(MILLIS).withEndAction(() -> {
            mHiding = false;
            // Unless the screen has taken it away itself in the meantime.
            if (button.getVisibility() == View.VISIBLE) button.setVisibility(View.INVISIBLE);
            setSize(button, 1);
        });
    }

    private void show(View button) {
        if (!mHiding && button.getVisibility() != View.INVISIBLE) return;
        if (!mHiding) {
            setSize(button, 0);
            button.setVisibility(View.VISIBLE);
        }
        mHiding = false;
        button.animate().cancel();
        button.animate().scaleX(1).scaleY(1).alpha(1).setDuration(MILLIS).withEndAction(null);
    }

    private static void setSize(View button, float size) {
        button.setScaleX(size);
        button.setScaleY(size);
        button.setAlpha(size);
    }
}
