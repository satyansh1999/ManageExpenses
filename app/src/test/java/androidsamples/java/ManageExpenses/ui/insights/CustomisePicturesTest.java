package androidsamples.java.ManageExpenses.ui.insights;

import static org.junit.Assert.assertFalse;
import static org.robolectric.Shadows.shadowOf;

import android.os.Looper;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;

import androidx.appcompat.widget.Toolbar;
import androidx.core.widget.NestedScrollView;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.GraphicsMode;

import java.time.Duration;
import java.time.LocalDate;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.logic.insights.InsightsLayout;
import androidsamples.java.ManageExpenses.logic.insights.InsightsSection;
import androidsamples.java.ManageExpenses.testing.ScreenScan;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.theme.ColourTheme;
import androidsamples.java.ManageExpenses.ui.theme.ThemePrefs;

/**
 * Draws the screen Customise, and what it changes in the tab Insights, to
 * app/build/screens/customise_*.png; see ScreenPicturesTest. The screens are also measured.
 */
@RunWith(AndroidJUnit4.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class CustomisePicturesTest {
    @Rule public final Screens screens = new Screens();

    private final ScreenScan mScan = new ScreenScan();
    private MainActivity mActivity;

    @Before
    public void addExpense() {
        Screens.addExpense(Screens.addGroup("Home"), "Tea", LocalDate.now().atTime(0, 0), 500);
    }

    @Test
    public void light() {
        mScan.setTheme("light");
        open(InsightsLayout.DEFAULT);
        picture("light");
        list().findViewHolderForAdapterPosition(3).itemView.performClick();
        picture("light_open_row");
        drag();
        picture("light_dragging");
        mScan.assertNoProblems();
    }

    @Test
    public void dark() {
        mScan.setTheme("dark");
        Screens.use(ColourTheme.DRACULA, ThemePrefs.Mode.DARK);
        open(InsightsLayout.DEFAULT);
        list().findViewHolderForAdapterPosition(2).itemView.performClick();
        picture("dark_open_row");
        drag();
        picture("dark_dragging");
        mScan.assertNoProblems();
    }

    @Test
    public void noneAndAllShown() {
        mScan.setTheme("light");
        open(InsightsLayout.parse(""));
        picture("none_shown");
        Screens.close();
        open(all());
        picture("all_shown");
        list().scrollToPosition(list().getAdapter().getItemCount() - 1);
        picture("all_shown_end");
        ((Toolbar) mActivity.findViewById(R.id.toolbar)).getMenu()
            .performIdentifierAction(R.id.reset, 0);
        picture("reset");
        mScan.assertNoProblems();
    }

    @Test
    public void largestFont_andLandscape() {
        for (String size : new String[] {Screens.PHONE, Screens.LANDSCAPE}) {
            String name = size.equals(Screens.PHONE) ? "large_font" : "large_font_landscape";
            mScan.setTheme("font 2 " + name);
            RuntimeEnvironment.setQualifiers(size);
            RuntimeEnvironment.setFontScale(2);
            open(InsightsLayout.DEFAULT);
            list().findViewHolderForAdapterPosition(2).itemView.performClick();
            picture(name);
            list().scrollToPosition(9);
            picture(name + "_hidden");
            Screens.close();
        }
        RuntimeEnvironment.setFontScale(1);
        mScan.setTheme("landscape");
        open(InsightsLayout.DEFAULT);
        picture("landscape");
        mScan.assertNoProblems();
    }

    @Test
    public void tab() {
        mScan.setTheme("light");
        openTab(InsightsLayout.DEFAULT);
        picture("tab");
        NestedScrollView charts = mActivity.findViewById(R.id.charts);
        charts.scrollTo(0, 100_000);
        picture("tab_end");
        assertFalse("The end is in sight", charts.canScrollVertically(1));
        Screens.close();
        openTab(InsightsLayout.parse("calendar,weekdays"));
        picture("tab_without_chips");
        Screens.close();
        openTab(InsightsLayout.parse(""));
        picture("tab_none_shown");
        Screens.close();
        RuntimeEnvironment.setFontScale(2);
        openTab(InsightsLayout.parse("weekdays"));
        // The system bars are only there from the first picture on, and make the tab lower.
        picture("tab_large_font");
        charts = mActivity.findViewById(R.id.charts);
        charts.scrollTo(0, 100_000);
        picture("tab_end_large_font");
        assertFalse("The end is in sight", charts.canScrollVertically(1));
        Screens.close();
        openTab(InsightsLayout.parse(""));
        picture("tab_none_shown_large_font");
        Screens.close();
        RuntimeEnvironment.setFontScale(1);
        RuntimeEnvironment.setQualifiers(Screens.LANDSCAPE);
        openTab(InsightsLayout.parse(""));
        picture("tab_none_shown_landscape");
        mScan.assertNoProblems();
    }

    private static InsightsLayout all() {
        InsightsLayout all = InsightsLayout.DEFAULT;
        for (InsightsSection section : all.hidden()) all = all.show(section);
        return all;
    }

    private void openTab(InsightsLayout layout) {
        layout.save(ApplicationProvider.getApplicationContext());
        mActivity = Screens.open();
        Ui.openTab(Screens.screen(mActivity), R.id.nav_insights, null);
        Screens.waitUntil(() -> mActivity.findViewById(R.id.charts).isShown()
            || mActivity.findViewById(R.id.none_shown).isShown());
    }

    private void open(InsightsLayout layout) {
        openTab(layout);
        ((Toolbar) mActivity.findViewById(R.id.toolbar)).getMenu()
            .performIdentifierAction(R.id.customise, 0);
        Screens.settle();
    }

    private RecyclerView list() {
        return (RecyclerView) Screens.screen(mActivity).requireView();
    }

    private void picture(String name) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1));
        Screens.picture(mActivity, "customise_" + name);
        mScan.scan(mActivity, "customise " + name);
    }

    /** Drags the third section up by its handle, a bit over the next place, and holds it there. */
    private void drag() {
        View row = list().findViewHolderForAdapterPosition(4).itemView;
        float x = row.getLeft() + 30;
        float y = row.getTop() + 40;
        long now = SystemClock.uptimeMillis();
        list().dispatchTouchEvent(MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, x, y, 0));
        for (int i = 1; i <= 10; i++) {
            list().dispatchTouchEvent(MotionEvent.obtain(
                now, now + 16 * i, MotionEvent.ACTION_MOVE, x, y - 7 * i, 0));
            Screens.settle();
        }
    }
}
