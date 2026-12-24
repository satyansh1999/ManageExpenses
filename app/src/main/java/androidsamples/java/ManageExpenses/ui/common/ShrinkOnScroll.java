package androidsamples.java.ManageExpenses.ui.common;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton;

/**
 * Makes a floating button with a text as small as its icon while the list below it scrolls down, so
 * that it covers less, and wide again when the list scrolls up or is at its start. A screen reader
 * still says the text. For the + button, see {@link HideOnScrollBehavior}.
 */
public final class ShrinkOnScroll extends RecyclerView.OnScrollListener {
    private final ExtendedFloatingActionButton mButton;

    public ShrinkOnScroll(@NonNull ExtendedFloatingActionButton button) {
        mButton = button;
    }

    /** Also after a layout, with 0: a filter may have left so little that nothing scrolls. */
    @Override
    public void onScrolled(@NonNull RecyclerView list, int dx, int dy) {
        if (dy < 0 || !list.canScrollVertically(-1)) mButton.extend();
        else if (dy > 0) mButton.shrink();
    }
}
