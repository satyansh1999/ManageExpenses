package androidsamples.java.ManageExpenses.ui.common;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.graphics.Rect;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.view.ActionMode;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipDrawable;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.color.MaterialColors;

import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.GraphicsMode;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.databinding.ItemExpenseBinding;
import androidsamples.java.ManageExpenses.databinding.ItemSectionHeaderBinding;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.ui.theme.ColourTheme;
import androidsamples.java.ManageExpenses.ui.theme.ThemePrefs;

/** Draws the shared components together, to app/build/screens/components_*.png. */
@RunWith(AndroidJUnit4.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ComponentPicturesTest {
    @Rule public final Screens screens = new Screens();

    @Test
    public void components() {
        draw(ColourTheme.NAVY, ThemePrefs.Mode.LIGHT, 1);
        draw(ColourTheme.NAVY, ThemePrefs.Mode.DARK, 1);
        draw(ColourTheme.NORD, ThemePrefs.Mode.DARK, 1);
        draw(ColourTheme.SOLARIZED, ThemePrefs.Mode.LIGHT, 1);
        draw(ColourTheme.NAVY, ThemePrefs.Mode.LIGHT, 2);
    }

    @Test
    public void largeAmount_goesBelowTheTexts_smallOneBeside() {
        Activity activity = Screens.open();
        ItemExpenseBinding row = ItemExpenseBinding.inflate(LayoutInflater.from(activity));
        row.title.setText("Lunch");
        row.date.setText("Feb 14, 2026");
        row.amount.setText("12.50");
        Screens.picture(row.getRoot(), 328, "components_row");
        assertTrue(place(row, row.amount).top < place(row, row.date).top);
        int besideWidth = row.title.getWidth();
        row.amount.setText("99999999999999999.99");
        Screens.picture(row.getRoot(), 328, "components_row_large_amount");
        assertTrue(place(row, row.amount).top >= place(row, row.date).bottom);
        assertTrue(row.title.getWidth() > besideWidth);
    }

    private static Rect place(ItemExpenseBinding row, View view) {
        Rect place = new Rect(0, 0, view.getWidth(), view.getHeight());
        row.getRoot().offsetDescendantRectToMyCoords(view, place);
        return place;
    }

    @Test
    public void largestTotal_fitsOnOneLine_inTheLargestFont() {
        RuntimeEnvironment.setFontScale(2);
        TotalHeaderView total = new TotalHeaderView(Screens.open(), null);
        total.setAmount(Long.MIN_VALUE);
        Screens.picture(total, 360, "components_largest_total");
        TextView text = total.findViewById(R.id.total);
        assertEquals(1, text.getLineCount());
        assertTrue(text.getLayout().getLineWidth(0) <= text.getWidth());
        total.setAmount(100);
        float small = text.getTextSize();
        Screens.picture(total, 360, "components_small_total");
        assertTrue(text.getTextSize() > small);
    }

    @Test
    public void chips_growWithTheFont() {
        for (int style : new int[] {
            R.style.Widget_ManageExpenses_Chip_Choice, R.style.Widget_ManageExpenses_Chip_Filter}) {
            RuntimeEnvironment.setFontScale(1);
            float normal = chipHeight(style);
            assertEquals(32, normal, 0.5f);
            RuntimeEnvironment.setFontScale(2);
            // Not twice: since Android 14, large sizes grow less than small ones.
            assertTrue(chipHeight(style) >= 1.2f * normal);
        }
    }

    /** What is drawn, in dp, without the room around it that belongs to the touch target. */
    private static float chipHeight(int style) {
        Activity activity = Screens.open();
        float height = ChipDrawable.createFromAttributes(activity, null, 0, style).getIntrinsicHeight()
            / activity.getResources().getDisplayMetrics().density;
        Screens.close();
        return height;
    }

    @Test
    public void switchInTheSettings_movesOnlyWhenTold() {
        Activity activity = Screens.open();
        SettingRow row = new SettingRow(activity, Robolectric.buildAttributeSet()
            .addAttribute(R.attr.hasSwitch, "true").build());
        List<Boolean> wanted = new ArrayList<>();
        row.setOnSwitched(wanted::add);
        row.performClick();
        row.performClick();
        row.setChecked(true);
        row.performClick();
        assertEquals(Arrays.asList(true, true, false), wanted);
        AccessibilityNodeInfo info = row.createAccessibilityNodeInfo();
        assertTrue(info.isCheckable() && info.isChecked());
    }

    @Test
    public void barForSelectedRows() {
        MainActivity activity = Screens.open();
        activity.startSupportActionMode(new ActionMode.Callback() {
            @Override
            public boolean onCreateActionMode(ActionMode mode, Menu menu) {
                mode.setTitle("3 selected");
                menu.add("Delete").setIcon(R.drawable.ic_delete)
                    .setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
                return true;
            }

            @Override
            public boolean onPrepareActionMode(ActionMode mode, Menu menu) {
                return false;
            }

            @Override
            public boolean onActionItemClicked(ActionMode mode, MenuItem item) {
                return false;
            }

            @Override
            public void onDestroyActionMode(ActionMode mode) {}
        });
        Screens.picture(activity, "components_selection_bar");
    }

    private void draw(ColourTheme theme, ThemePrefs.Mode mode, float fontScale) {
        Screens.use(theme, mode);
        RuntimeEnvironment.setFontScale(fontScale);
        Activity activity = Screens.open();
        LinearLayout all = new LinearLayout(activity);
        all.setOrientation(LinearLayout.VERTICAL);
        all.setBackgroundColor(MaterialColors.getColor(
            activity, com.google.android.material.R.attr.colorSurface, 0));

        TotalHeaderView total = new TotalHeaderView(activity, null);
        total.setLabel("Total of all groups");
        total.setAmount(123_456_789);
        total.setDetail("128 expenses");
        all.addView(total);

        LayoutInflater inflater = LayoutInflater.from(activity);
        ItemSectionHeaderBinding header = ItemSectionHeaderBinding.inflate(inflater, all, true);
        header.sectionTitle.setText("2026");
        header.sectionAmount.setText("45210.50");
        addRow(inflater, all, "Lunch", "Food · Need", "12.50",
            CategoryLook.Icon.FOOD, CategoryLook.Colour.ORANGE, false);
        addRow(inflater, all, "Train to the airport", "Travel · Want", "999999999.99",
            CategoryLook.Icon.TRAVEL, CategoryLook.Colour.CYAN, true);
        addRow(inflater, all, "Something", "Not set", "40.00", null, null, false);

        ChipGroup chips = new ChipGroup(activity);
        chips.setPadding(32, 16, 32, 16);
        addChip(chips, "Need", R.style.Widget_ManageExpenses_Chip_Choice, true);
        addChip(chips, "Want", R.style.Widget_ManageExpenses_Chip_Choice, false);
        addChip(chips, "Food", R.style.Widget_ManageExpenses_Chip_Filter, false);
        all.addView(chips);

        ChipGroup icons = new ChipGroup(activity);
        icons.setPadding(32, 16, 32, 32);
        int size = Math.round(40 * activity.getResources().getDisplayMetrics().density);
        CategoryLook.Colour[] colours = CategoryLook.Colour.values();
        for (CategoryLook.Icon icon : CategoryLook.Icon.values()) {
            CategoryIconView view = new CategoryIconView(activity, null);
            view.show(icon, colours[icon.ordinal() % colours.length]);
            icons.addView(view, new ViewGroup.LayoutParams(size, size));
        }
        all.addView(icons);
        Screens.picture(all, 360, "components_" + theme.key + "_" + mode.key
            + (fontScale == 1 ? "" : "_large_font"));
        Screens.close();
    }

    private static void addRow(LayoutInflater inflater, ViewGroup list, String title, String detail,
                               String amount, CategoryLook.Icon icon, CategoryLook.Colour colour,
                               boolean selected) {
        ItemExpenseBinding row = ItemExpenseBinding.inflate(inflater, list, true);
        row.title.setText(title);
        row.date.setText(detail);
        row.amount.setText(amount);
        row.labels.setVisibility(View.GONE);
        if (icon != null) row.icon.show(icon, colour);
        row.icon.setRowSelected(selected);
        row.getRoot().setChecked(selected);
    }

    private static void addChip(ChipGroup group, String text, int style, boolean checked) {
        Chip chip = new Chip(group.getContext());
        chip.setChipDrawable(ChipDrawable.createFromAttributes(group.getContext(), null, 0, style));
        chip.setText(text);
        chip.setCheckable(true);
        chip.setChecked(checked);
        group.addView(chip);
    }
}
