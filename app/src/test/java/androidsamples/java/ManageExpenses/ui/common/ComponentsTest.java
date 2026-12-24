package androidsamples.java.ManageExpenses.ui.common;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.graphics.Rect;
import android.view.LayoutInflater;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.TextView;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.google.android.material.chip.ChipDrawable;

import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.GraphicsMode;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.databinding.ItemExpenseBinding;
import androidsamples.java.ManageExpenses.testing.Screens;

/** The parts that several screens share: a row, a total, chips and a switch. */
@RunWith(AndroidJUnit4.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ComponentsTest {
    @Rule public final Screens screens = new Screens();

    @Test
    public void largeAmount_goesBelowTheTexts_smallOneBeside() {
        Activity activity = Screens.open();
        ItemExpenseBinding row = ItemExpenseBinding.inflate(LayoutInflater.from(activity));
        row.title.setText("Lunch");
        row.date.setText("Feb 14, 2026");
        row.amount.setText("12.50");
        Screens.layOut(row.getRoot(), 328);
        assertTrue(place(row, row.amount).top < place(row, row.date).top);
        int besideWidth = row.title.getWidth();
        row.amount.setText("99999999999999999.99");
        Screens.layOut(row.getRoot(), 328);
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
        Screens.layOut(total, 360);
        TextView text = total.findViewById(R.id.total);
        assertEquals(1, text.getLineCount());
        assertTrue(text.getLayout().getLineWidth(0) <= text.getWidth());
        total.setAmount(100);
        float small = text.getTextSize();
        Screens.layOut(total, 360);
        assertTrue(text.getTextSize() > small);
    }

    @Test
    public void chips_growWithTheFont() {
        for (int style : new int[] {
            R.style.Widget_ManageExpenses_Chip_Choice, R.style.Widget_ManageExpenses_Chip_Filter}) {
            RuntimeEnvironment.setFontScale(1);
            float normal = chipHeight(style);
            assertEquals(36, normal, 0.5f);
            RuntimeEnvironment.setFontScale(2);
            // Not twice: since Android 14, large sizes grow less than small ones.
            assertTrue(chipHeight(style) >= 1.15f * normal);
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
}
