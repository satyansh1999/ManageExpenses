package androidsamples.java.ManageExpenses;

import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;

import androidx.core.view.ViewCompat;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

/** A screen reader can jump from heading to heading, so every sheet needs one. */
@RunWith(AndroidJUnit4.class)
public class HeadingsTest {
    @Rule public final Screens screens = new Screens();

    @Test
    public void everySheet_editor_andEmptyState_hasAHeading() {
        Activity activity = Screens.open();
        for (int layout : new int[] {
            R.layout.sheet_amount_range, R.layout.sheet_backup_password, R.layout.sheet_colour_theme,
            R.layout.sheet_group_menu, R.layout.sheet_labels, R.layout.sheet_picker,
            R.layout.sheet_pin, R.layout.sheet_rate, R.layout.sheet_security_question,
            R.layout.fragment_expense_editor, R.layout.fragment_group_editor,
            R.layout.fragment_import_row_editor, R.layout.fragment_label_editor,
            R.layout.fragment_recurring_editor, R.layout.activity_pin_setup,
            R.layout.view_empty_state}) {
            assertTrue(activity.getResources().getResourceName(layout),
                hasHeading(activity.getLayoutInflater().inflate(layout, null)));
        }
    }

    private static boolean hasHeading(View view) {
        if (ViewCompat.isAccessibilityHeading(view)) return true;
        if (!(view instanceof ViewGroup)) return false;
        ViewGroup group = (ViewGroup) view;
        for (int i = 0; i < group.getChildCount(); i++) {
            if (hasHeading(group.getChildAt(i))) return true;
        }
        return false;
    }
}
