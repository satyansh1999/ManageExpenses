package io.github.satyanshs.kakei.testing;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Application;
import android.content.DialogInterface;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ListView;
import android.widget.PopupWindow;
import android.widget.TextView;

import androidx.annotation.IdRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.core.app.ApplicationProvider;

import com.google.android.material.datepicker.DateSelector;
import com.google.android.material.datepicker.MaterialDatePicker;

import org.robolectric.Shadows;
import org.robolectric.util.ReflectionHelpers;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

import io.github.satyanshs.kakei.MainActivity;
import io.github.satyanshs.kakei.R;
import io.github.satyanshs.kakei.ui.common.ChoiceDialog;
import io.github.satyanshs.kakei.ui.common.PickerSheet;
import io.github.satyanshs.kakei.ui.search.FilterBar;
import io.github.satyanshs.kakei.ui.search.SavedSearchesFragment;

/** Finds and taps things on the screens that {@link Screens} opens. */
public final class Taps {
    private Taps() {}

    /** The sheet or dialog that a screen, or another sheet, has opened. */
    @NonNull
    public static DialogFragment dialogOf(@NonNull Fragment screen) {
        Screens.settle();
        List<Fragment> children = screen.getChildFragmentManager().getFragments();
        assertTrue("No dialog", !children.isEmpty());
        return (DialogFragment) children.get(children.size() - 1);
    }

    public static boolean hasDialog(@NonNull Fragment screen) {
        Screens.settle();
        return !screen.getChildFragmentManager().getFragments().isEmpty();
    }

    /** Presses the button that agrees in a question. */
    public static void confirm(@NonNull Fragment screen) {
        ((AlertDialog) dialogOf(screen).requireDialog())
            .getButton(DialogInterface.BUTTON_POSITIVE).performClick();
        Screens.settle();
    }

    /** Taps a chip of the {@link FilterBar}, which does nothing until all names have been read. */
    public static void filter(@NonNull MainActivity activity, @IdRes int chip) {
        Screens.waitUntil(() -> activity.findViewById(chip) != null
            && activity.findViewById(chip).hasOnClickListeners());
        activity.findViewById(chip).performClick();
    }

    /** Taps the row with this text in a {@link PickerSheet}, once it is there. */
    public static void pick(@NonNull Fragment screen, @NonNull String text) {
        rowIn(dialogOf(screen).requireView(), R.id.choices, text).performClick();
        Screens.settle();
    }

    /** The options of the {@link ChoiceDialog} that is open. */
    @NonNull
    public static ListView options(@NonNull Fragment screen) {
        return ((AlertDialog) dialogOf(screen).requireDialog()).getListView();
    }

    /** Chooses from the {@link ChoiceDialog} that is open. */
    public static void choose(@NonNull Fragment screen, int index) {
        ListView options = options(screen);
        options.performItemClick(options.getChildAt(index), index, index);
        Screens.settle();
    }

    /** Chooses from the {@link ChoiceDialog} that a tap on this field opens. */
    public static void choose(@NonNull Fragment screen, @NonNull View field, int index) {
        field.performClick();
        choose(screen, index);
    }

    /** Picks a day in the calendar that a tap on this field opens. */
    public static void pickDate(@NonNull Fragment screen, @NonNull View field, @NonNull LocalDate date) {
        field.performClick();
        MaterialDatePicker<?> calendar = (MaterialDatePicker<?>) dialogOf(screen);
        // The day may be in a month that is far away in the calendar.
        DateSelector<Long> selector =
            ReflectionHelpers.callInstanceMethod(calendar, "getDateSelector");
        selector.setSelection(date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli());
        confirmDate(screen);
    }

    /** Opens the small menu of a button and chooses from it. */
    public static void inMenu(@NonNull View button, @NonNull String action) {
        button.performClick();
        Screens.settle();
        ListView items = (ListView) menu().getContentView();
        for (int i = 0; i < items.getAdapter().getCount(); i++) {
            MenuItem item = (MenuItem) items.getAdapter().getItem(i);
            if (!action.contentEquals(item.getTitle())) continue;
            items.performItemClick(items.getChildAt(i), i, i);
            Screens.settle();
            return;
        }
        throw new AssertionError(action);
    }

    /** The small menu that was opened last. */
    @NonNull
    public static PopupWindow menu() {
        return Shadows.shadowOf((Application) ApplicationProvider.getApplicationContext())
            .getLatestPopupWindow();
    }

    /** Agrees to the day that the open calendar has selected. */
    public static void confirmDate(@NonNull Fragment screen) {
        dialogOf(screen).requireDialog()
            .findViewById(com.google.android.material.R.id.confirm_button).performClick();
        Screens.waitUntil(() -> !hasDialog(screen));
    }

    /** Taps the button with three dots of a group that is open, then an action of its menu. */
    public static void inGroupMenu(@NonNull MainActivity activity, @IdRes int action) {
        ((androidx.appcompat.widget.Toolbar) activity.findViewById(R.id.toolbar)).getMenu()
            .performIdentifierAction(R.id.more, 0);
        dialogOf(Screens.screen(activity)).requireView().findViewById(action).performClick();
        Screens.settle();
    }

    /** Opens the sheet with the saved searches from the top bar of the tab Search. */
    @NonNull
    public static View openSavedSearches(@NonNull MainActivity activity) {
        androidx.appcompat.widget.Toolbar bar = activity.findViewById(R.id.toolbar);
        Screens.waitUntil(() -> bar.getMenu().findItem(R.id.open_saved) != null);
        bar.getMenu().performIdentifierAction(R.id.open_saved, 0);
        return dialogOf(Screens.screen(activity)).requireView();
    }

    /** The same, and then opens the one with this name. */
    public static void openSavedSearch(@NonNull MainActivity activity, @NonNull String name) {
        rowIn(openSavedSearches(activity), R.id.searches, name).performClick();
        Screens.waitUntil(() -> !hasDialog(Screens.screen(activity)));
    }

    /** The same, and then opens the screen that orders, renames and deletes them. */
    public static void editSavedSearches(@NonNull MainActivity activity) {
        View edit = openSavedSearches(activity).findViewById(R.id.edit);
        Screens.waitUntil(edit::isShown);
        edit.performClick();
        Screens.waitUntil(() -> Screens.screen(activity) instanceof SavedSearchesFragment);
    }

    /** The row of a list with this text, once it is there. */
    @NonNull
    public static View rowIn(@NonNull View root, @IdRes int list, @NonNull String text) {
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
    public static TextView find(@NonNull View root, @NonNull String text) {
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
    public static void twice(@NonNull View view) {
        view.performClick();
        view.performClick();
        Screens.settle();
    }

    /** The text of the message at the bottom, once there is one. */
    @NonNull
    public static String message(@NonNull MainActivity activity) {
        Screens.waitUntil(() -> snackbar(activity) != null);
        return snackbar(activity).getText().toString();
    }

    /** On the screen, or in the sheet that covers it. */
    @Nullable
    public static TextView snackbar(@NonNull MainActivity activity) {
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
    public static View messageButton(@NonNull MainActivity activity) {
        message(activity);
        View button = inMessage(activity, com.google.android.material.R.id.snackbar_action);
        assertNotNull(button);
        return button;
    }
}
