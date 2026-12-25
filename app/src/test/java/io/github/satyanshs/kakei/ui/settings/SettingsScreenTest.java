package io.github.satyanshs.kakei.ui.settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.core.view.ViewCompat;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import io.github.satyanshs.kakei.MainActivity;
import io.github.satyanshs.kakei.NavGraphDirections;
import io.github.satyanshs.kakei.R;
import io.github.satyanshs.kakei.data.repository.ExpenseRepository;
import io.github.satyanshs.kakei.data.repository.UndoToken;
import io.github.satyanshs.kakei.testing.Await;
import io.github.satyanshs.kakei.testing.Screens;
import io.github.satyanshs.kakei.testing.Taps;
import io.github.satyanshs.kakei.ui.common.Ui;

/** The order of the settings, and what they say while they cannot be used. */
@RunWith(AndroidJUnit4.class)
public class SettingsScreenTest {
    @Rule public final Screens screens = new Screens();

    private MainActivity mActivity;

    private void open() {
        mActivity = Screens.open();
        Ui.navigate(Screens.screen(mActivity), NavGraphDirections.openSettings());
        Screens.settle();
    }

    @Test
    public void whatIsUsedMost_comesFirst() {
        open();
        List<String> titles = new ArrayList<>();
        addTitles(mActivity.findViewById(R.id.settings_scroll), titles);
        List<String> expected = new ArrayList<>();
        for (int title : new int[] {
            R.string.settings_organise, R.string.recurring, R.string.settings_categories,
            R.string.settings_types, R.string.tags,
            R.string.settings_backup, R.string.auto_backup, R.string.encrypted_backup,
            R.string.export_csv, R.string.import_file, R.string.import_rows,
            R.string.settings_money, R.string.settings_currency, R.string.settings_rates,
            // The second one is the switch.
            R.string.settings_app_lock, R.string.settings_app_lock, R.string.settings_change_pin,
            R.string.settings_change_question,
            R.string.settings_appearance, R.string.settings_mode, R.string.settings_colour_theme,
            R.string.home_total,
            R.string.settings_data, R.string.settings_trash, R.string.delete_all,
            R.string.settings_about}) {
            expected.add(mActivity.getString(title));
        }
        assertEquals(expected, titles.subList(0, expected.size()));
    }

    /** The headings and the titles of the rows, also of hidden ones, from top to bottom. */
    private static void addTitles(View view, List<String> titles) {
        if (view.getId() == R.id.setting_title || view instanceof TextView
            && ViewCompat.isAccessibilityHeading(view)) {
            titles.add(((TextView) view).getText().toString());
        } else if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) addTitles(group.getChildAt(i), titles);
        }
    }

    @Test
    public void withoutGroups_exportAndDeleteAllSayWhyTheyAreFaded() {
        open();
        String reason = mActivity.getString(R.string.settings_no_groups);
        Screens.waitUntil(() -> summary(R.id.export_csv).equals(reason));
        assertEquals(reason, summary(R.id.delete_all));
        assertFalse(mActivity.findViewById(R.id.export_csv).isEnabled());
        assertFalse(mActivity.findViewById(R.id.delete_all).isEnabled());
        View row = mActivity.findViewById(R.id.export_csv);
        assertTrue(row.findViewById(R.id.setting_title).getAlpha() < 1);
        assertEquals("easy to read", 1, row.findViewById(R.id.setting_summary).getAlpha(), 0);

        UUID group = Screens.addGroup("Food");
        Screens.waitUntil(() -> mActivity.findViewById(R.id.delete_all).isEnabled());
        assertTrue(mActivity.findViewById(R.id.export_csv).isEnabled());
        assertEquals(mActivity.getString(R.string.settings_export_hint), summary(R.id.export_csv));
        assertEquals(mActivity.getString(R.string.settings_delete_all_hint),
            summary(R.id.delete_all));

        Await.<UndoToken>result(done ->
            ExpenseRepository.getInstance().deleteGroup(group, done));
        Screens.waitUntil(() -> summary(R.id.export_csv).equals(reason));
        assertEquals(reason, summary(R.id.delete_all));
    }

    @Test
    public void theVersion_hidesASurprise() {
        open();
        List<String> notes = List.of(mActivity.getResources().getStringArray(R.array.lucky_notes));
        assertEquals("Developed by Satyansh Singh", mActivity.findViewById(R.id.credit)
            .<TextView>findViewById(R.id.setting_title).getText().toString());
        for (int i = 1; i < LuckyRain.TAPS; i++) mActivity.findViewById(R.id.about).performClick();
        assertNull(Taps.snackbar(mActivity));
        mActivity.findViewById(R.id.about).performClick();
        Screens.settle();
        assertTrue(notes.contains(Taps.snackbar(mActivity).getText().toString()));
    }

    private String summary(int row) {
        return mActivity.findViewById(row).<TextView>findViewById(R.id.setting_summary)
            .getText().toString();
    }
}
