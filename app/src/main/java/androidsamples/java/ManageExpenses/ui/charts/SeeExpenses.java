package androidsamples.java.ManageExpenses.ui.charts;

import android.graphics.Rect;
import android.view.View;
import android.widget.Button;

import androidx.annotation.NonNull;

import androidsamples.java.ManageExpenses.R;

/**
 * The button below a chart that opens the expenses of what the user has chosen in it. A tap on the
 * chart itself only chooses, so that one can look at a few amounts without leaving the screen.
 */
public final class SeeExpenses {
    private SeeExpenses() {}

    /**
     * @param of what is chosen, for a screen reader
     * @param isTapped whether the user has just chosen it. Then the button comes into view
     */
    public static void show(@NonNull Button button, @NonNull CharSequence of, boolean isTapped,
                            @NonNull Runnable open) {
        button.setVisibility(View.VISIBLE);
        button.setContentDescription(button.getContext().getString(R.string.see_expenses_of, of));
        button.setOnClickListener(v -> open.run());
        // It has its place after the next layout.
        if (isTapped) {
            button.post(() -> button.requestRectangleOnScreen(
                new Rect(0, 0, button.getWidth(), button.getHeight())));
        }
    }

    public static void hide(@NonNull Button button) {
        button.setVisibility(View.GONE);
    }
}
