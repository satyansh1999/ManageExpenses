package androidsamples.java.ManageExpenses.ui.search;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.appcompat.view.menu.MenuItemImpl;
import androidx.appcompat.widget.ActionBarContextView;
import androidx.appcompat.widget.ActionMenuView;
import androidx.appcompat.widget.Toolbar;
import androidx.core.widget.NestedScrollView;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.google.android.material.appbar.AppBarLayout;
import com.google.android.material.navigation.NavigationBarView;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.GraphicsMode;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.database.BuiltInLabels;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.data.repository.GroupResult;
import androidsamples.java.ManageExpenses.data.repository.UndoToken;
import androidsamples.java.ManageExpenses.lock.AppLock;
import androidsamples.java.ManageExpenses.logic.insights.CompareChoice;
import androidsamples.java.ManageExpenses.logic.insights.InsightsChoice;
import androidsamples.java.ManageExpenses.logic.search.SearchFilter;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.FakeSecurityClock;
import androidsamples.java.ManageExpenses.testing.LockTests;
import androidsamples.java.ManageExpenses.testing.ScreenScan;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.testing.Taps;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.compare.CompareFragment;
import androidsamples.java.ManageExpenses.ui.compare.CompareViewModel;
import androidsamples.java.ManageExpenses.ui.editor.ExpenseEditorFragment;
import androidsamples.java.ManageExpenses.ui.groups.GroupsFragment;
import androidsamples.java.ManageExpenses.ui.insights.InsightsFragment;
import androidsamples.java.ManageExpenses.ui.insights.InsightsViewModel;
import androidsamples.java.ManageExpenses.ui.theme.ColourTheme;
import androidsamples.java.ManageExpenses.ui.theme.ThemePrefs;

/** The expenses behind a chart: the way there and back, and what can be done with them. */
@RunWith(AndroidJUnit4.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class FoundExpensesTest {
    private static final LocalDate FIRST = LocalDate.of(2024, 12, 1);
    private static final LocalDate LAST = LocalDate.of(2024, 12, 31);

    @Rule public final Screens screens = new Screens();

    private ExpenseRepository mRepository;
    private MainActivity mActivity;
    private UUID mDecember;

    @Before
    public void addExpenses() {
        mRepository = ExpenseRepository.getInstance();
        for (int month = 11; month <= 14; month++) {
            YearMonth ym = YearMonth.of(2024, 1).plusMonths(month - 1);
            UUID group = Await.<GroupResult>result(
                done -> mRepository.addMonthGroup(ym, done)).group.id;
            if (month == 12) mDecember = group;
            for (int i = 0; i < 6; i++) {
                Expense expense = new Expense(UUID.randomUUID(), group, ym + " " + i,
                    ym.atDay(i + 1).atTime(12, 0), 1_000L * (i + month),
                    BuiltInLabels.CATEGORIES.get(i).id, BuiltInLabels.TYPES.get(i % 3).id);
                assertTrue(Await.<Boolean>result(done -> mRepository.addExpense(expense, done)));
            }
        }
        new InsightsChoice().with(choice -> {
            choice.span = InsightsChoice.Span.DATES;
            choice.dates = new InsightsChoice.Days(LocalDate.of(2024, 11, 1),
                LocalDate.of(2025, 2, 28));
        }).save(ApplicationProvider.getApplicationContext());
    }

    // There and back

    @Test
    public void fromInsights_backLeadsToTheSamePlace() {
        openInsights();
        int place = openDecember();
        assertFound(R.id.nav_insights);
        back();
        assertAtChart(place);
        openDecember();
        assertFound(R.id.nav_insights);
        mActivity.onSupportNavigateUp();
        assertAtChart(place);
        assertEquals("the chart stays as it was", InsightsChoice.Span.DATES,
            new ViewModelProvider(screen()).get(InsightsViewModel.class).getChoice().span);
    }

    @Test
    public void fromCompare_backLeadsToTheSamePlace() {
        mActivity = Screens.open();
        openCompare();
        mActivity.findViewById(R.id.view_categories).performClick();
        Screens.settle();
        ((AppBarLayout) mActivity.findViewById(R.id.header)).setExpanded(false, false);
        Screens.settle();
        RecyclerView list = root().findViewById(R.id.list);
        list.scrollBy(0, 700);
        Screens.settle();
        View card = list.getChildAt(1);
        ((ViewGroup) card.findViewById(R.id.rows)).getChildAt(0).performClick();
        Screens.settle();
        int place = list.computeVerticalScrollOffset();
        int header = mActivity.findViewById(R.id.header).getTop();
        assertTrue(place > 0 && header < 0);
        card.findViewById(R.id.see_expenses).performClick();
        assertFound(R.id.nav_compare);
        back();
        Screens.waitUntil(() -> screen() instanceof CompareFragment
            && ((RecyclerView) root().findViewById(R.id.list)).getChildCount() > 0);
        Screens.settle();
        assertEquals(place,
            ((RecyclerView) root().findViewById(R.id.list)).computeVerticalScrollOffset(), 2);
        assertEquals(header, mActivity.findViewById(R.id.header).getTop());
        assertEquals(CompareChoice.View.CATEGORIES,
            new ViewModelProvider(screen()).get(CompareViewModel.class).getView());
    }

    @Test
    public void theSearchOfTheUser_staysAsItIs_andSoDoesEachTab() {
        mActivity = Screens.open();
        tapTab(R.id.nav_search);
        ((TextView) mActivity.findViewById(R.id.text)).setText("2025-01 3");
        Screens.settle();
        tapTab(R.id.nav_insights);
        waitForCharts();
        openDecember();
        assertFound(R.id.nav_insights);
        tapTab(R.id.nav_search);
        assertFalse(screen() instanceof FoundExpensesFragment);
        assertEquals("2025-01 3", ((TextView) mActivity.findViewById(R.id.text)).getText().toString());
        assertEquals(SearchFilter.ALL.withText("2025-01 3"), filter());
        Taps.rowIn(root(), R.id.list, "2025-01 3");

        tapTab(R.id.nav_compare);
        openCompare();
        ((ViewGroup) ((RecyclerView) root().findViewById(R.id.list)).getChildAt(0)
            .findViewById(R.id.rows)).getChildAt(0).performClick();
        root().findViewById(R.id.see_expenses).performClick();
        assertFound(R.id.nav_compare);
        assertEquals(SearchFilter.ALL.withGroups(List.of(mDecember)), filter());
        tapTab(R.id.nav_insights);
        assertFound(R.id.nav_insights);
        assertEquals("not that of Compare", dates(), filter());
        tapTab(R.id.nav_insights);
        waitForCharts();
        tapTab(R.id.nav_compare);
        assertFound(R.id.nav_compare);
        back();
        Screens.waitUntil(() -> screen() instanceof CompareFragment);
        back();
        Screens.waitUntil(() -> screen() instanceof GroupsFragment);
    }

    @Test
    public void rotation_andTheEndOfTheProcess_keepTheWayBack() {
        openInsights();
        int place = openDecember();
        mActivity = Screens.recreate();
        assertFound(R.id.nav_insights);
        mActivity.findViewById(R.id.filter_type).performClick();
        Taps.pick(screen(), BuiltInLabels.TYPES.get(0).name);
        Taps.dialogOf(screen()).requireView().findViewById(R.id.done).performClick();
        SearchFilter changed = dates().withTypes(List.of(BuiltInLabels.TYPES.get(0).id));
        assertEquals(changed, filter());
        mActivity = Screens.closeInBackgroundAndReturn();
        assertFound(R.id.nav_insights);
        assertEquals(changed, filter());
        Taps.rowIn(root(), R.id.list, "2024-12 3");
        back();
        assertAtChart(place);
    }

    @Test
    public void theLock_doesNotLoseThePlace() {
        FakeSecurityClock clock = new FakeSecurityClock();
        LockTests.startProcess(clock);
        LockTests.turnOn();
        mActivity = Screens.open();
        AppLock.unlock();
        tapTab(R.id.nav_insights);
        waitForCharts();
        int place = openDecember();
        assertFound(R.id.nav_insights);
        Screens.leaveAndReturn(() -> clock.advance(5_000));
        assertTrue(LockTests.isCovered(mActivity));
        AppLock.unlock();
        assertFalse(LockTests.isCovered(mActivity));
        assertFound(R.id.nav_insights);

        mActivity = Screens.restart();
        AppLock.lockNow();
        assertTrue(LockTests.isCovered(mActivity));
        AppLock.unlock();
        assertFound(R.id.nav_insights);
        back();
        assertAtChart(place);
    }

    @Test
    public void aTapOnTheButtonOfABar_twice_opensThemOnce() {
        mActivity = Screens.open();
        openCompare();
        View bar = ((ViewGroup) ((RecyclerView) root().findViewById(R.id.list)).getChildAt(0)
            .findViewById(R.id.rows)).getChildAt(0);
        bar.performClick();
        Taps.twice(root().findViewById(R.id.see_expenses));
        assertFound(R.id.nav_compare);
        back();
        assertTrue(screen() instanceof CompareFragment);
    }

    // What can be done there

    @Test
    public void editing_selecting_andUndo_workAsInTheSearch() {
        openInsights();
        openDecember();
        Taps.twice(Taps.rowIn(root(), R.id.list, "2024-12 3"));
        assertTrue(screen() instanceof ExpenseEditorFragment);
        TextView title = root().findViewById(R.id.title);
        Screens.waitUntil(() -> title.getText().toString().equals("2024-12 3"));
        title.setText("Changed");
        root().findViewById(R.id.save).performClick();
        Screens.waitUntil(() -> screen() instanceof FoundExpensesFragment);
        assertFound(R.id.nav_insights);
        Taps.rowIn(root(), R.id.list, "Changed").performLongClick();
        Screens.settle();
        mActivity = Screens.recreate();
        Taps.rowIn(root(), R.id.list, "2024-12 2").performClick();
        assertEquals("2", String.valueOf(bar().getTitle()));
        action(R.id.selection_delete);
        Taps.confirm(screen());
        Screens.waitUntil(() -> count() == 4);
        assertNull(Taps.find(root(), "Changed"));
        Taps.messageButton(mActivity).performClick();
        Screens.waitUntil(() -> count() == 6);
        back();
        waitForCharts();
    }

    @Test
    public void filters_canBeChanged_andWithoutAnyAllAreThere() {
        openInsights();
        openDecember();
        Screens.waitUntil(() -> mActivity.findViewById(R.id.result_line).isShown());
        assertEquals("6 expenses", text(R.id.result_count));
        assertTrue(mActivity.findViewById(R.id.shares).isShown());
        mActivity.findViewById(R.id.filter_date).performClick();
        Taps.choose(screen(), 0);
        Screens.waitUntil(() -> count() == 24);
        assertEquals("24 expenses", text(R.id.result_count));
        assertFalse(mActivity.findViewById(R.id.latest).isShown());
        Await.<UndoToken>result(done -> mRepository.deleteGroup(mDecember, done));
        Screens.waitUntil(() -> count() == 18);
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

    private void pictures(String name) {
        openInsights();
        openDecember();
        Screens.waitUntil(() -> count() == 6);
        Screens.picture(mActivity, "found_" + name);
        ScreenScan scan = new ScreenScan();
        scan.setTheme(name);
        scan.scan(mActivity, "found expenses");
        scan.assertNoProblems();
    }

    // Helpers

    private void openInsights() {
        mActivity = Screens.open();
        tapTab(R.id.nav_insights);
        waitForCharts();
    }

    private void openCompare() {
        Ui.openTab(screen(), R.id.nav_compare, null);
        Screens.waitUntil(() -> mActivity.findViewById(R.id.groups) != null
            && mActivity.findViewById(R.id.groups).isShown()
            && ((RecyclerView) root().findViewById(R.id.list)).getChildCount() > 0);
    }

    private void waitForCharts() {
        Screens.waitUntil(() -> screen() instanceof InsightsFragment
            && mActivity.findViewById(R.id.charts).isShown());
    }

    /**
     * Scrolls to the chart with the types and taps the second of its four months.
     *
     * @return how far the screen is scrolled
     */
    private int openDecember() {
        NestedScrollView charts = mActivity.findViewById(R.id.charts);
        charts.scrollTo(0, mActivity.findViewById(R.id.types).getTop());
        Screens.settle();
        int place = charts.getScrollY();
        assertTrue(place > 0);
        View chart = mActivity.findViewById(R.id.types).findViewById(R.id.chart);
        for (int action : new int[] {MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP}) {
            MotionEvent event = MotionEvent.obtain(0, 0, action, chart.getWidth() * 0.45f,
                chart.getHeight() * 0.5f, 0);
            chart.dispatchTouchEvent(event);
            event.recycle();
        }
        mActivity.findViewById(R.id.types).findViewById(R.id.see_expenses).performClick();
        Screens.waitUntil(() -> screen() instanceof FoundExpensesFragment);
        return place;
    }

    private void assertFound(int tab) {
        Screens.settle();
        assertTrue(screen() instanceof FoundExpensesFragment);
        assertEquals(tab, ((NavigationBarView) mActivity.findViewById(R.id.tabs)).getSelectedItemId());
        Toolbar toolbar = mActivity.findViewById(R.id.toolbar);
        assertEquals(mActivity.getString(R.string.found_expenses), String.valueOf(toolbar.getTitle()));
        assertNotNull("Up arrow", toolbar.getNavigationIcon());
        assertFalse(mActivity.findViewById(R.id.text).isShown());
        Screens.waitUntil(() -> mActivity.findViewById(R.id.filter_group).isShown());
    }

    private void assertAtChart(int place) {
        waitForCharts();
        NestedScrollView charts = mActivity.findViewById(R.id.charts);
        Screens.waitUntil(() -> charts.getScrollY() == place);
    }

    private void back() {
        mActivity.getOnBackPressedDispatcher().onBackPressed();
        Screens.settle();
    }

    private void tapTab(int tab) {
        mActivity.findViewById(R.id.tabs).findViewById(tab).performClick();
        Screens.settle();
    }

    private static SearchFilter dates() {
        return SearchFilter.ALL.withDates(FIRST, LAST);
    }

    private SearchFilter filter() {
        Screens.settle();
        return new ViewModelProvider(screen()).get(SearchViewModel.class).getFilter();
    }

    private Fragment screen() {
        return Screens.screen(mActivity);
    }

    private View root() {
        return screen().requireView();
    }

    private int count() {
        return ((RecyclerView) root().findViewById(R.id.list)).getAdapter().getItemCount();
    }

    private String text(int id) {
        return ((TextView) mActivity.findViewById(id)).getText().toString();
    }

    private ActionBarContextView bar() {
        Screens.settle();
        return mActivity.findViewById(androidx.appcompat.R.id.action_mode_bar);
    }

    private void action(int id) {
        ActionBarContextView bar = bar();
        for (int i = 0; i < bar.getChildCount(); i++) {
            if (!(bar.getChildAt(i) instanceof ActionMenuView)) continue;
            ((MenuItemImpl) ((ActionMenuView) bar.getChildAt(i)).getMenu().findItem(id)).invoke();
        }
        Screens.settle();
    }
}
