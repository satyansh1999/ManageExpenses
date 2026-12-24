package androidsamples.java.ManageExpenses;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.DialogInterface;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.IdRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.RecyclerView;

import java.util.List;

/** Finds and taps things on the screens that {@link Screens} opens. */
final class Taps {
    private Taps() {}

    /** The sheet or dialog that a screen, or another sheet, has opened. */
    @NonNull
    static DialogFragment dialogOf(@NonNull Fragment screen) {
        Screens.settle();
        List<Fragment> children = screen.getChildFragmentManager().getFragments();
        assertTrue("No dialog", !children.isEmpty());
        return (DialogFragment) children.get(children.size() - 1);
    }

    static boolean hasDialog(@NonNull Fragment screen) {
        Screens.settle();
        return !screen.getChildFragmentManager().getFragments().isEmpty();
    }

    /** Presses the button that agrees in a question. */
    static void confirm(@NonNull Fragment screen) {
        ((AlertDialog) dialogOf(screen).requireDialog())
            .getButton(DialogInterface.BUTTON_POSITIVE).performClick();
        Screens.settle();
    }

    /** Taps the row with this text in a {@link PickerSheet}, once it is there. */
    static void pick(@NonNull Fragment screen, @NonNull String text) {
        rowIn(dialogOf(screen).requireView(), R.id.choices, text).performClick();
        Screens.settle();
    }

    /** The row of a list with this text, once it is there. */
    @NonNull
    static View rowIn(@NonNull View root, @IdRes int list, @NonNull String text) {
        RecyclerView rows = root.findViewById(list);
        View[] found = new View[1];
        Screens.waitUntil(() -> {
            for (int i = 0; i < rows.getChildCount() && found[0] == null; i++) {
                if (find(rows.getChildAt(i), text) != null) found[0] = rows.getChildAt(i);
            }
            return found[0] != null;
        });
        return found[0];
    }

    /** A visible view with exactly this text, or null. */
    @Nullable
    static TextView find(@NonNull View root, @NonNull String text) {
        if (root.getVisibility() != View.VISIBLE) return null;
        if (root instanceof TextView && ((TextView) root).getText().toString().equals(text)) {
            return (TextView) root;
        }
        if (!(root instanceof ViewGroup)) return null;
        for (int i = 0; i < ((ViewGroup) root).getChildCount(); i++) {
            TextView found = find(((ViewGroup) root).getChildAt(i), text);
            if (found != null) return found;
        }
        return null;
    }

    /** Taps twice before anything else can happen. */
    static void twice(@NonNull View view) {
        view.performClick();
        view.performClick();
        Screens.settle();
    }

    /** The text of the message at the bottom, once there is one. */
    @NonNull
    static String message(@NonNull MainActivity activity) {
        Screens.waitUntil(() -> snackbar(activity) != null);
        return snackbar(activity).getText().toString();
    }

    /** On the screen, or in the sheet that covers it. */
    @Nullable
    static TextView snackbar(@NonNull MainActivity activity) {
        return inMessage(activity, com.google.android.material.R.id.snackbar_text);
    }

    private static <T extends View> T inMessage(MainActivity activity, @IdRes int id) {
        T view = activity.findViewById(id);
        Fragment screen = Screens.screen(activity);
        return view == null && screen instanceof DialogFragment
            && ((DialogFragment) screen).getDialog() != null
            ? ((DialogFragment) screen).requireDialog().findViewById(id) : view;
    }

    /** The button of the message at the bottom. */
    @NonNull
    static View messageButton(@NonNull MainActivity activity) {
        message(activity);
        View button = inMessage(activity, com.google.android.material.R.id.snackbar_action);
        assertNotNull(button);
        return button;
    }
}
