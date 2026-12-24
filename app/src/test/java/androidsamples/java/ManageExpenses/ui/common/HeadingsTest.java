package androidsamples.java.ManageExpenses.ui.common;

import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.appcompat.widget.Toolbar;
import androidx.core.view.ViewCompat;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.time.LocalDate;
import java.util.UUID;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.logic.insights.InsightsLayout;
import androidsamples.java.ManageExpenses.logic.insights.InsightsSection;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.testing.Taps;

/** A screen reader can jump from heading to heading, so every sheet needs one. */
@RunWith(AndroidJUnit4.class)
public class HeadingsTest {
    @Rule public final Screens screens = new Screens();

    @Test
    public void everySheet_editor_andEmptyState_hasAHeading() {
        Activity activity = Screens.open();
        for (int layout : new int[] {
            R.layout.sheet_amount_range, R.layout.sheet_backup_password, R.layout.sheet_bill,
            R.layout.sheet_colour_theme, R.layout.sheet_group_menu, R.layout.sheet_labels,
            R.layout.sheet_parts, R.layout.sheet_photo_choice, R.layout.sheet_picker,
            R.layout.sheet_pin, R.layout.sheet_rate, R.layout.sheet_save_search,
            R.layout.sheet_saved_searches,
            R.layout.sheet_security_question, R.layout.sheet_tags,
            R.layout.fragment_expense_editor, R.layout.fragment_expense_rows,
            R.layout.fragment_group_editor,
            R.layout.fragment_import_row_editor, R.layout.fragment_label_editor,
            R.layout.fragment_recurring_editor, R.layout.activity_pin_setup,
            R.layout.view_empty_state}) {
            assertTrue(activity.getResources().getResourceName(layout),
                hasHeading(activity.getLayoutInflater().inflate(layout, null)));
        }
    }

    @Test
    public void everySectionOfInsights_andBothPartsOfCustomise_haveAHeading() {
        UUID group = Screens.addGroup("Home");
        Screens.addExpense(group, "Lunch", LocalDate.now().atTime(12, 0), 1_000);
        InsightsLayout all = InsightsLayout.DEFAULT;
        for (InsightsSection section : InsightsSection.values()) all = all.show(section);
        all.save(ApplicationProvider.getApplicationContext());
        MainActivity activity = Screens.open();
        Ui.openTab(Screens.screen(activity), R.id.nav_insights, null);
        Screens.waitUntil(() -> activity.findViewById(R.id.charts) != null
            && activity.findViewById(R.id.charts).isShown());
        for (InsightsSection section : InsightsSection.values()) {
            assertTrue(section.key, isHeading(
                activity.findViewById(section.viewId), activity.getString(section.title)));
        }

        InsightsLayout.parse("months").save(activity); // so that some are hidden
        activity.<Toolbar>findViewById(R.id.toolbar).getMenu()
            .performIdentifierAction(R.id.customise, 0);
        Screens.settle();
        View rows = Screens.screen(activity).requireView();
        assertTrue(isHeading(rows, activity.getString(R.string.customise_shown, 1)));
        assertTrue(isHeading(rows, activity.getString(R.string.customise_hidden,
            InsightsSection.values().length - 1)));
    }

    /** Whether this text is there and is a heading. */
    private static boolean isHeading(View root, String text) {
        TextView view = Taps.find(root, text);
        return view != null && ViewCompat.isAccessibilityHeading(view);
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
