package androidsamples.java.ManageExpenses.ui.expenses;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.TextView;

import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.google.android.material.checkbox.MaterialCheckBox;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.GraphicsMode;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.testing.RowsScreen;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.testing.TagSheet;
import androidsamples.java.ManageExpenses.testing.TagsData;
import androidsamples.java.ManageExpenses.testing.Taps;
import androidsamples.java.ManageExpenses.ui.common.EditorSheet;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.groups.GroupsFragmentDirections;
import androidsamples.java.ManageExpenses.ui.theme.ColourTheme;
import androidsamples.java.ManageExpenses.ui.theme.ThemePrefs;

/** Changing the tags of several expenses, with example D of the specification. */
@RunWith(AndroidJUnit4.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class TagsSheetTest {
    private static final LocalDateTime DAY = LocalDateTime.of(2026, 2, 14, 12, 30);

    @Rule public final Screens screens = new Screens();

    private TagsData mData;
    private UUID mTrip;
    private UUID mA;
    private UUID mB;
    private UUID mC;
    private MainActivity mActivity;

    @Before
    public void addExpenses() {
        mData = new TagsData();
        mTrip = Screens.addGroup("Goa trip");
        mA = mData.expense(mTrip, "A", DAY, "Goa");
        mB = mData.expense(mTrip, "B", DAY.minusDays(1), "Goa", "Work");
        mC = mData.expense(mTrip, "C", DAY.minusDays(2));
    }

    private void open(UUID... selected) {
        mActivity = Screens.open();
        Ui.navigate(screen(), GroupsFragmentDirections.openGroup(mTrip, "Goa trip"));
        Screens.waitUntil(() -> {
            RecyclerView list = mActivity.findViewById(R.id.list);
            return list != null && list.getAdapter() instanceof ExpenseAdapter
                && list.getAdapter().getItemCount() > 0;
        });
        ExpenseAdapter adapter =
            (ExpenseAdapter) mActivity.<RecyclerView>findViewById(R.id.list).getAdapter();
        for (UUID id : selected) {
            for (int i = 0; i < adapter.getItemCount(); i++) {
                if (!adapter.getCurrentList().get(i).expense.id.equals(id)) continue;
                View row = mActivity.<RecyclerView>findViewById(R.id.list)
                    .findViewHolderForAdapterPosition(i).itemView;
                if (selected[0].equals(id)) row.performLongClick();
                else row.performClick();
                Screens.settle();
            }
        }
        openSheet();
    }

    private void openSheet() {
        TagsSheet.show(screen(), "selection_tags");
        TagsSheet.show(screen(), "selection_tags"); // double tap
        assertEquals(1, screen().getChildFragmentManager().getFragments().size());
        waitForSheet();
    }

    private void waitForSheet() {
        Screens.waitUntil(() -> Taps.hasDialog(screen())
            && root().findViewById(R.id.tags_layout).isEnabled());
        Screens.settle();
    }

    /** TAG-28, 29. */
    @Test
    public void exampleD() {
        open(mA, mB, mC);
        assertEquals("For 3 selected expenses", text(R.id.hint));
        assertRows("Goa: 2 of 3 -", "Work: 1 of 3 -");
        assertFalse(canSave());
        tap("Work");
        assertRows("Goa: 2 of 3 -", "Work: Will be added to 2 x");
        assertTrue(canSave());
        tap("Work");
        assertRows("Goa: 2 of 3 -", "Work: Will be removed from 1 o");
        tap("Work");
        assertRows("Goa: 2 of 3 -", "Work: 1 of 3 -");
        assertFalse(canSave());
        tap("Work");
        tap("Work");
        TagSheet.type(root(), "Trip,");
        assertRows("Trip: New for all 3 x", "Goa: 2 of 3 -", "Work: Will be removed from 1 o");

        mActivity = Screens.recreate();
        waitForSheet();
        assertRows("Trip: New for all 3 x", "Goa: 2 of 3 -", "Work: Will be removed from 1 o");
        mActivity = Screens.restart();
        waitForSheet();
        assertRows("Trip: New for all 3 x", "Goa: 2 of 3 -", "Work: Will be removed from 1 o");
        assertEquals("[Goa, Work]", mData.all());
        save();
        assertEquals("Tags changed for 3 expenses.", Taps.message(mActivity));
        assertTags("[Goa, Trip]", "[Goa, Trip]", "[Trip]");
        Taps.messageButton(mActivity).performClick();
        Screens.waitUntil(() -> mData.of(mC).equals("[]"));
        assertTags("[Goa]", "[Goa, Work]", "[]");
        assertEquals("[Goa, Trip, Work]", mData.all());
    }

    @Test
    public void whatHasTheTagAlready_isNotCounted() {
        open(mA, mB, mC);
        tap("Goa");
        save();
        assertEquals("Tags changed for 1 expense.", Taps.message(mActivity));
        assertTags("[Goa]", "[Goa, Work]", "[Goa]");
    }

    @Test
    public void aTagOnAll_isRemoved_orStays() {
        open(mA, mB);
        assertRows("Goa: All 2 x", "Work: 1 of 2 -");
        tap("Goa");
        assertRows("Goa: Will be removed from 2 o", "Work: 1 of 2 -");
        tap("Goa");
        assertRows("Goa: All 2 x", "Work: 1 of 2 -");
        assertFalse(canSave());
        tap("Goa");
        save();
        assertTags("[]", "[Work]", "[]");
    }

    /** Text in the field counts, and becomes a tag on Save. */
    @Test
    public void typing_aTagOfTheList_setsItsRow() {
        open(mA, mB, mC);
        TagSheet.type(root(), "wor");
        assertTrue(canSave());
        TagSheet.type(root(), "k");
        TagSheet.pressEnter(root());
        assertRows("Goa: 2 of 3 -", "Work: Will be added to 2 x");
        assertEquals("", text(R.id.tags_text));
        TagSheet.type(root(), "goa");
        save();
        assertTags("[Goa, Work]", "[Goa, Work]", "[Goa, Work]");
        assertEquals("[Goa, Work]", mData.all());
    }

    @Test
    public void suggestions_leaveOutWhatAllHave_andANewOneCanBeTakenBack() {
        mData.expense(mTrip, "D", DAY.minusDays(3), "Fun");
        open(mA, mB);
        Screens.waitUntil(() ->
            TagSheet.suggested(root()).equals(Arrays.asList("Work", "Fun")));
        TagSheet.tap(root(), R.id.tags_suggestions, "Fun");
        assertRows("Fun: New for all 2 x", "Goa: All 2 x", "Work: 1 of 2 -");
        Screens.waitUntil(() -> TagSheet.suggested(root()).equals(List.of("Work")));
        tap("Fun");
        assertRows("Goa: All 2 x", "Work: 1 of 2 -");
        Screens.waitUntil(() -> TagSheet.suggested(root()).contains("Fun"));
        assertFalse(canSave());
    }

    @Test
    public void withoutAnyTag_itSaysSo() {
        open(mC);
        assertTrue(root().findViewById(R.id.none).isShown());
        assertEquals("This expense has no tag.", text(R.id.none));
        TagSheet.type(root(), "Fun,");
        assertFalse(root().findViewById(R.id.none).isShown());
        assertRows("Fun: New for this expense x");
    }

    /** TAG-30 */
    @Test
    public void anExpenseWithTenTags_isLeftAsItIs_andTheMessageSaysSo() {
        String[] ten = new String[10];
        for (int i = 0; i < 10; i++) ten[i] = "t" + i;
        UUID full = mData.expense(mTrip, "Full", DAY.minusDays(3), ten);
        open(mA, full);
        TagSheet.type(root(), "Trip");
        save();
        assertEquals("Tags changed for 1 expense. 1 would have more than 10 tags and stays as before.",
            Taps.message(mActivity));
        assertEquals("[Goa, Trip]", mData.of(mA));
        assertEquals(Arrays.toString(ten), mData.of(full));
    }

    @Test
    public void leavingWithChanges_asks_andATooLongName_isNotSaved() {
        open(mA, mB);
        TagSheet.type(root(), "a name that is longer than thirty characters");
        root().findViewById(R.id.save).performClick();
        Screens.settle();
        assertTrue(Taps.hasDialog(screen()));
        assertEquals("[Goa]", mData.of(mA));
        ((TagsSheet) Taps.dialogOf(screen())).onBack();
        Screens.settle();
        assertTrue(Taps.hasDialog(Taps.dialogOf(screen())));
        Taps.confirm(Taps.dialogOf(screen()));
        Screens.waitUntil(() -> !Taps.hasDialog(screen()));
        assertTags("[Goa]", "[Goa, Work]", "[]");
    }

    /** All in the same words as on the screen, as one check box. */
    @Test
    public void screenReader_readsARowAsOneCheckBox() {
        open(mA, mB, mC);
        AccessibilityNodeInfo info = row("Work").createAccessibilityNodeInfo();
        assertEquals("Work, 1 of 3", info.getContentDescription().toString());
        assertEquals("android.widget.CheckBox", info.getClassName().toString());
        assertEquals(mActivity.getString(R.string.tags_partially_checked),
            info.getStateDescription().toString());
        tap("Work");
        info = row("Work").createAccessibilityNodeInfo();
        assertEquals("Work, Will be added to 2", info.getContentDescription().toString());
        assertTrue(info.isChecked());
        assertEquals(null, info.getStateDescription());
    }

    @Test
    public void pictures() {
        mData.give(mA, "Reimbursed by the insurance");
        mData.expense(mTrip, "x", DAY.minusDays(9), "Fun");
        for (String look : new String[] {"light", "dark", "font", "side"}) {
            Screens.close();
            RuntimeEnvironment.setFontScale(look.equals("font") ? 2 : 1);
            RuntimeEnvironment.setQualifiers(
                look.equals("side") ? Screens.LANDSCAPE : Screens.PHONE);
            Screens.use(ColourTheme.NAVY,
                look.equals("dark") ? ThemePrefs.Mode.DARK : ThemePrefs.Mode.LIGHT);
            open(mA, mB);
            picture("tags_sheet_" + look + "_opened");
            TagSheet.type(root(), "Trip,");
            tap("Work");
            tap("Reimbursed by the insurance");
            tap("Reimbursed by the insurance");
            picture("tags_sheet_" + look + "_changed");
            root().findViewById(R.id.tags_text).requestFocus();
            RowsScreen.showKeyboard((EditorSheet) Taps.dialogOf(screen()),
                look.equals("side") ? 190 : 300);
            picture("tags_sheet_" + look + "_keyboard");
            Screens.close();
            open(mC);
            picture("tags_sheet_" + look + "_none");
        }
    }

    /** With the boxes as they are after their animation, which a test does not play. */
    private void picture(String name) {
        root().jumpDrawablesToCurrentState();
        Screens.picture(mActivity, name);
    }

    // What the user sees and does

    private Fragment screen() {
        return Screens.screen(mActivity);
    }

    private View root() {
        return Taps.dialogOf(screen()).requireView();
    }

    private String text(int id) {
        return ((TextView) root().findViewById(id)).getText().toString();
    }

    private boolean canSave() {
        return root().findViewById(R.id.save).isEnabled();
    }

    private void save() {
        assertTrue(canSave());
        Taps.twice(root().findViewById(R.id.save));
        Screens.waitUntil(() -> !Taps.hasDialog(screen()));
    }

    private View row(String name) {
        ViewGroup rows = root().findViewById(R.id.tags);
        for (int i = 0; i < rows.getChildCount(); i++) {
            if (((TextView) rows.getChildAt(i).findViewById(R.id.name)).getText().toString()
                .equals(name)) return rows.getChildAt(i);
        }
        throw new AssertionError("no row " + name);
    }

    private void tap(String name) {
        row(name).performClick();
        Screens.settle();
    }

    /** With "x" for a checked box, "o" for an empty one and "-" for a dash. */
    private void assertRows(String... expected) {
        List<String> rows = new ArrayList<>();
        ViewGroup all = root().findViewById(R.id.tags);
        for (int i = 0; i < all.getChildCount(); i++) {
            View row = all.getChildAt(i);
            int state = ((MaterialCheckBox) row.findViewById(R.id.box)).getCheckedState();
            rows.add(((TextView) row.findViewById(R.id.name)).getText() + ": "
                + ((TextView) row.findViewById(R.id.detail)).getText()
                + (state == MaterialCheckBox.STATE_CHECKED ? " x"
                : state == MaterialCheckBox.STATE_UNCHECKED ? " o" : " -"));
        }
        assertEquals(Arrays.asList(expected), rows);
    }

    private void assertTags(String a, String b, String c) {
        assertEquals(Arrays.asList(a, b, c),
            Arrays.asList(mData.of(mA), mData.of(mB), mData.of(mC)));
    }
}
