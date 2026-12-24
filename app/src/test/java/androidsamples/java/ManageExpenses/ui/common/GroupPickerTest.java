package androidsamples.java.ManageExpenses.ui.common;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.view.View;
import android.view.WindowManager;
import android.widget.CheckBox;
import android.widget.TextView;

import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.google.android.material.textfield.TextInputLayout;

import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.GraphicsMode;

import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.data.repository.GroupResult;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.ScreenScan;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.testing.Taps;
import androidsamples.java.ManageExpenses.ui.theme.ColourTheme;
import androidsamples.java.ManageExpenses.ui.theme.ThemePrefs;

/** A {@link PickerSheet} for groups: with many of them it has a search and headings. */
@RunWith(AndroidJUnit4.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class GroupPickerTest {
    @Rule public final Screens screens = new Screens();

    private MainActivity mActivity;

    /** @param months up to February 2026 */
    private void add(int months, String... names) {
        for (int i = months - 1; i >= 0; i--) {
            YearMonth month = YearMonth.of(2026, 2).minusMonths(i);
            Await.<GroupResult>result(
                done -> ExpenseRepository.getInstance().addMonthGroup(month, done));
        }
        for (String name : names) Screens.addGroup(name);
    }

    private void openCompare() {
        mActivity = Screens.open();
        Ui.openTab(screen(), R.id.nav_compare, null);
        Screens.waitUntil(() -> mActivity.findViewById(R.id.groups).isShown());
        openPicker();
    }

    private void openPicker() {
        mActivity.findViewById(R.id.groups).performClick();
        Taps.rowIn(sheet(), R.id.choices, "Feb 2026");
    }

    @Test
    public void tenGroups_needNoSearch() {
        add(9, "Goa trip");
        openCompare();
        assertFalse(sheet().findViewById(R.id.search_layout).isShown());
        assertNull(Taps.find(sheet(), "2026"));
        assertNull(Taps.find(sheet(), text(R.string.kind_custom)));
    }

    @Test
    public void moreThanTen_haveASearch_andHeadings() {
        add(8, "Goa trip", "Flat", "Café tour");
        openCompare();
        TextInputLayout search = sheet().findViewById(R.id.search_layout);
        assertTrue(search.isShown());
        assertEquals(text(R.string.search_groups), String.valueOf(search.getHint()));
        int mode = ((DialogFragment) Taps.dialogOf(screen())).requireDialog().getWindow()
            .getAttributes().softInputMode;
        assertEquals("the keyboard waits for a tap",
            WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN,
            mode & WindowManager.LayoutParams.SOFT_INPUT_MASK_STATE);
        assertEquals("2026", shown().get(0));
        assertEquals("Feb 2026", shown().get(1));
        assertEquals("2025", shown().get(3));

        type("CAFE");
        assertEquals(List.of(text(R.string.kind_custom), "Café tour"), shown());
        assertFalse("not while searching", sheet().findViewById(R.id.shortcuts) != null
            && sheet().findViewById(R.id.shortcuts).isShown());
        Taps.pick(screen(), "Café tour");
        mActivity = Screens.recreate();
        assertEquals("what is typed stays", List.of(text(R.string.kind_custom), "Café tour"), shown());
        type("2026");
        assertEquals(List.of("2026", "Feb 2026", "Jan 2026"), shown());
        // The ids of groups are made of these letters, but nobody sees them.
        type("-4");
        assertEquals(List.of(), shown());
        assertTrue(Taps.find(sheet(), text(R.string.search_nothing)) != null);
        type("");
        assertTrue(sheet().findViewById(R.id.shortcuts).isShown());
        type("caf");
        assertTrue("still ticked", Taps.rowIn(sheet(), R.id.choices, "Café tour")
            .<CheckBox>findViewById(R.id.check).isChecked());
        sheet().findViewById(R.id.done).performClick();
        Screens.waitUntil(() -> mActivity.findViewById(R.id.groups).getContentDescription()
            .toString().contains("Café tour"));
    }

    // Pictures

    @Test
    public void light() {
        pictures("light");
    }

    @Test
    public void dark() {
        Screens.use(ColourTheme.NAVY, ThemePrefs.Mode.DARK);
        pictures("dark");
    }

    @Test
    public void largeFont() {
        RuntimeEnvironment.setFontScale(2);
        pictures("large_font");
    }

    @Test
    public void landscape() {
        RuntimeEnvironment.setQualifiers(Screens.LANDSCAPE);
        pictures("landscape");
    }

    @Test
    public void largeFont_inLandscape() {
        RuntimeEnvironment.setQualifiers(Screens.LANDSCAPE);
        RuntimeEnvironment.setFontScale(2);
        pictures("landscape_large_font");
    }

    private void pictures(String name) {
        YearMonth now = YearMonth.now();
        for (YearMonth month : new YearMonth[] {now, now.minusYears(1)}) {
            Await.<GroupResult>result(
                done -> ExpenseRepository.getInstance().addMonthGroup(month, done));
        }
        add(6, "Goa trip with everyone from the office", "Flat", "Tour", "Garden", "Car");
        mActivity = Screens.open();
        Ui.openTab(screen(), R.id.nav_compare, null);
        Screens.waitUntil(() -> mActivity.findViewById(R.id.groups).isShown());
        mActivity.findViewById(R.id.groups).performClick();
        Taps.rowIn(sheet(), R.id.choices, text(R.string.compare_year_ago));
        Screens.picture(mActivity, "group_picker_" + name);
        ScreenScan scan = new ScreenScan();
        scan.setTheme(name);
        scan.scan(mActivity, "group picker");
        scan.assertNoProblems();
    }

    // Helpers

    private Fragment screen() {
        return Screens.screen(mActivity);
    }

    private View sheet() {
        return Taps.dialogOf(screen()).requireView();
    }

    private String text(int id) {
        return mActivity.getString(id);
    }

    private void type(String text) {
        ((TextView) sheet().findViewById(R.id.search)).setText(text);
        Screens.settle();
    }

    /** The headings and names that can be seen, from top to bottom. */
    private List<String> shown() {
        Screens.settle();
        RecyclerView list = sheet().findViewById(R.id.choices);
        List<String> texts = new ArrayList<>();
        for (int i = 0; i < list.getChildCount(); i++) {
            View row = list.getChildAt(i);
            TextView name = row instanceof TextView ? (TextView) row : row.findViewById(R.id.name);
            if (name != null) texts.add(name.getText().toString());
        }
        return texts;
    }
}
