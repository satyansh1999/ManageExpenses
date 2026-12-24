package androidsamples.java.ManageExpenses.ui.insights.cards;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.widget.NestedScrollView;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.logic.insights.ChartMath;
import androidsamples.java.ManageExpenses.logic.insights.Comparison;
import androidsamples.java.ManageExpenses.logic.insights.InsightsLayout;
import androidsamples.java.ManageExpenses.logic.insights.InsightsSection;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.ui.common.Ui;

/** How the tab Insights is put together from its cards, whatever is in them. */
@RunWith(AndroidJUnit4.class)
public class InsightsCardsTest {
    @Rule public final Screens screens = new Screens();

    private MainActivity mActivity;

    @Before
    public void addExpense() {
        Screens.addExpense(Screens.addGroup("Home"), "Tea", LocalDate.now().atTime(0, 0), 500);
    }

    private void open(String layout) {
        InsightsLayout.parse(layout).save(ApplicationProvider.getApplicationContext());
        mActivity = Screens.open();
        Ui.openTab(Screens.screen(mActivity), R.id.nav_insights, null);
        waitForCharts();
    }

    private void waitForCharts() {
        Screens.waitUntil(() -> mActivity.findViewById(R.id.charts) != null
            && mActivity.findViewById(R.id.charts).isShown());
    }

    /** The cards from top to bottom. */
    private List<InsightsSection> cards() {
        List<InsightsSection> cards = new ArrayList<>();
        ViewGroup column = mActivity.findViewById(R.id.column);
        for (int i = 0; i < column.getChildCount(); i++) {
            for (InsightsSection section : InsightsSection.values()) {
                if (column.getChildAt(i).getId() == section.viewId) cards.add(section);
            }
        }
        return cards;
    }

    private boolean hasHint(InsightsSection section) {
        View hint = mActivity.findViewById(section.viewId).findViewById(R.id.hint);
        return hint != null && hint.isShown();
    }

    @Test
    public void allSections_inTheOrderOfTheUser() {
        List<InsightsSection> order = new ArrayList<>(Arrays.asList(InsightsSection.values()));
        Collections.reverse(order);
        InsightsLayout layout = InsightsLayout.parse("");
        for (InsightsSection section : order) layout = layout.show(section);
        open(layout.write());
        assertEquals(order, cards());
        for (InsightsSection section : order) {
            ArrayList<View> titles = new ArrayList<>();
            View card = mActivity.findViewById(section.viewId);
            card.findViewsWithText(titles, mActivity.getString(section.title),
                View.FIND_VIEWS_WITH_TEXT);
            assertFalse(section.key, titles.isEmpty());
            assertTrue(section.key, card.isShown() && card.getHeight() > 0);
        }
        ViewGroup column = mActivity.findViewById(R.id.column);
        assertEquals("the note comes last", R.id.insights_note,
            column.getChildAt(column.getChildCount() - 1).getId());
    }

    @Test
    public void hint_isInTheFirstChartByMonth() {
        open("calendar,types,months");
        assertTrue(hasHint(InsightsSection.TYPES));
        assertFalse(hasHint(InsightsSection.MONTHS));
        Screens.close();
        open("months,categories,types,calendar,weekdays");
        assertTrue(hasHint(InsightsSection.MONTHS));
        assertFalse(hasHint(InsightsSection.CATEGORIES) || hasHint(InsightsSection.TYPES));
    }

    @Test
    public void onlySomeSections_haveTheirNumbers() {
        open("weekdays,calendar");
        assertEquals(Arrays.asList(InsightsSection.WEEKDAYS, InsightsSection.CALENDAR), cards());
        assertEquals("₹5.00", ((TextView) mActivity.findViewById(R.id.calendar)
            .findViewById(R.id.total)).getText().toString());
    }

    @Test
    public void orderAndPlace_stayAfterRotationAndAfterTheAppWasClosed() {
        open("weekdays,types,calendar,months");
        NestedScrollView charts = mActivity.findViewById(R.id.charts);
        charts.scrollTo(0, mActivity.findViewById(R.id.calendar).getTop());
        Screens.settle();
        int place = charts.getScrollY();
        assertTrue(place > 0);
        mActivity = Screens.recreate();
        waitForCharts();
        assertEquals(4, cards().size());
        assertEquals(place, mActivity.findViewById(R.id.charts).getScrollY());
        mActivity = Screens.restart();
        waitForCharts();
        assertEquals(InsightsSection.WEEKDAYS, cards().get(0));
        Screens.settle();
        assertEquals(place, mActivity.findViewById(R.id.charts).getScrollY());
    }

    // The line that several sections use

    @Test
    public void line_showsWhatItIsGiven() {
        mActivity = Screens.open();
        LinearLayout parent = new LinearLayout(mActivity);
        List<InsightsLine> lines = new ArrayList<>();
        InsightsLine.setCount(parent, lines, 3);
        InsightsLine line = lines.get(0);
        View view = line.view();
        line.showTexts("Rent · 60%", "₹120,000.00", null);
        assertEquals("Rent · 60%", ((TextView) view.findViewById(R.id.name)).getText().toString());
        for (int part : new int[] {R.id.detail, R.id.bar, R.id.icon, R.id.swatch}) {
            assertEquals(View.GONE, view.findViewById(part).getVisibility());
        }
        assertTrue("so that it is read as one", view.isFocusable());
        assertFalse(view.isClickable());
        assertNull(view.getBackground());

        AtomicInteger opened = new AtomicInteger();
        line.setOnOpen(opened::incrementAndGet);
        Drawable background = view.getBackground();
        assertTrue(view.isClickable() && background != null);
        view.performClick();
        assertEquals(1, opened.get());
        line.setOnOpen(null);
        assertFalse(view.isClickable());
        assertTrue(view.isFocusable());
        assertNull(view.getBackground());

        line.showTexts("USD", "$400.00", "4 expenses");
        line.showBar(5, new ChartMath.Range(0, 9), 0xff000000);
        line.showSwatch(0xff000000);
        assertEquals(View.VISIBLE, view.findViewById(R.id.detail).getVisibility());
        assertEquals(View.VISIBLE, view.findViewById(R.id.bar).getVisibility());
        assertEquals(View.VISIBLE, view.findViewById(R.id.swatch).getVisibility());
        line.showIcon(new Comparison.Part(null, null, null, null, new long[1]));
        assertEquals(View.VISIBLE, view.findViewById(R.id.icon).getVisibility());
        assertEquals("one or the other", View.GONE,
            view.findViewById(R.id.swatch).getVisibility());

        InsightsLine.setCount(parent, lines, 1);
        assertEquals(1, parent.getChildCount());
        assertEquals("the first ones stay", view, parent.getChildAt(0));
    }
}
