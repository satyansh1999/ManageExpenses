package androidsamples.java.ManageExpenses.ui.insights.cards;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Rect;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.CompoundButton;
import android.widget.TextView;

import androidx.core.graphics.ColorUtils;
import androidx.core.widget.NestedScrollView;
import androidx.lifecycle.ViewModelProvider;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.work.testing.WorkManagerTestInitHelper;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.GraphicsMode;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.UUID;
import java.util.function.Consumer;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.database.BuiltInLabels;
import androidsamples.java.ManageExpenses.data.model.Category;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.RecurringRule;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.data.repository.LabelResult;
import androidsamples.java.ManageExpenses.data.repository.RecurringResult;
import androidsamples.java.ManageExpenses.logic.insights.Insights;
import androidsamples.java.ManageExpenses.logic.insights.InsightsChoice;
import androidsamples.java.ManageExpenses.logic.insights.InsightsLayout;
import androidsamples.java.ManageExpenses.logic.money.Currencies;
import androidsamples.java.ManageExpenses.logic.search.SearchFilter;
import androidsamples.java.ManageExpenses.logic.time.Week;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.ScreenScan;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.testing.Taps;
import androidsamples.java.ManageExpenses.ui.charts.HeatmapView;
import androidsamples.java.ManageExpenses.ui.charts.WeekdayGridView;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.insights.InsightsFragment;
import androidsamples.java.ManageExpenses.ui.search.FoundExpensesFragment;
import androidsamples.java.ManageExpenses.ui.search.SearchViewModel;
import androidsamples.java.ManageExpenses.ui.theme.ColourTheme;
import androidsamples.java.ManageExpenses.ui.theme.ThemePrefs;

/** The sections Categories by weekday and No-spend days on the screen. */
@RunWith(AndroidJUnit4.class)
public class DaySectionsScreenTest {
    private static final UUID FOOD = BuiltInLabels.CATEGORIES.get(0).id;
    private static final UUID GROCERIES = BuiltInLabels.CATEGORIES.get(1).id;
    private static final UUID RENT = BuiltInLabels.CATEGORIES.get(3).id;
    /** Four weeks from a Monday on, which are over, so that the tests do not depend on today. */
    private static final InsightsChoice.Days WEEKS =
        new InsightsChoice.Days(LocalDate.of(2025, 2, 3), LocalDate.of(2025, 3, 2));
    private static final InsightsChoice.Days MARCH =
        new InsightsChoice.Days(LocalDate.of(2025, 3, 1), LocalDate.of(2025, 3, 31));
    private static final int GRID = R.id.insights_category_weekdays;
    private static final int NO_SPEND = R.id.insights_no_spend;

    @Rule public final Screens screens = new Screens();

    private UUID mGroup;
    private MainActivity mActivity;

    @Before
    public void addExpenses() {
        WorkManagerTestInitHelper.initializeTestWorkManager(app()); // for recurring expenses
        mGroup = Screens.addGroup("Home");
        add(LocalDate.of(2025, 1, 6), 100, FOOD, false); // before all of these times
        for (int week = 0; week < 4; week++) {
            add(LocalDate.of(2025, 2, 8).plusWeeks(week), 200_000, GROCERIES, false);
            add(LocalDate.of(2025, 2, 5).plusWeeks(week), 20_000, GROCERIES, false);
        }
        add(LocalDate.of(2025, 2, 7), 240_000, FOOD, false);
        add(LocalDate.of(2025, 2, 10), 8_000_000, RENT, true);
        for (int day : new int[] {2, 5, 6, 14, 15, 20, 31}) {
            add(LocalDate.of(2025, 3, day), 100, null, false);
        }
    }

    // Categories by weekday

    @Test
    public void grid_saysTheChosenCell_untilTheNumbersChange() {
        open(choice -> {});
        assertEquals("Average per day, Feb 3, 2025 – Mar 2, 2025", text(GRID, R.id.range));
        assertEquals("Tap a square to read its amount.", text(GRID, R.id.cell));
        assertFalse(view(GRID, R.id.amount).isShown());
        assertEquals("Groceries", name(0).getText().toString());
        assertEquals("Food", name(1).getText().toString());

        tap(cells(0), column(DayOfWeek.SATURDAY));
        assertEquals("Groceries, Saturday", text(GRID, R.id.cell));
        assertEquals("₹2,000.00", text(GRID, R.id.amount));
        assertEquals("Groceries, Saturday: ₹2,000.00",
            view(GRID, R.id.chosen).getContentDescription().toString());
        assertTrue("still here", Screens.screen(mActivity) instanceof InsightsFragment);
        tap(cells(0), column(DayOfWeek.SATURDAY));
        assertEquals("taken back", "Tap a square to read its amount.", text(GRID, R.id.cell));
        assertFalse(view(GRID, R.id.amount).isShown());
        tap(cells(0), column(DayOfWeek.SATURDAY));

        mActivity = Screens.recreate();
        waitForCharts();
        assertEquals("after a rotation", "Groceries, Saturday", text(GRID, R.id.cell));
        change(NO_SPEND, false);
        assertEquals("other numbers", "Groceries, Saturday", text(GRID, R.id.cell));
        add(LocalDate.of(2025, 2, 11), 400, FOOD, false);
        waitForText(GRID, R.id.cell, "Tap a square to read its amount.");
        tap(cells(1), column(DayOfWeek.TUESDAY));
        assertEquals("₹1.00", text(GRID, R.id.amount));
    }

    @Test
    public void grid_movingTheFingerToTheSide_goesFromCellToCell() {
        open(choice -> {});
        View cells = cells(0);
        float cell = cells.getWidth() / 7f;
        touch(cells, MotionEvent.ACTION_DOWN, cell / 2);
        assertEquals("nothing yet", "Tap a square to read its amount.", text(GRID, R.id.cell));
        for (int column = 1; column < 7; column++) {
            touch(cells, MotionEvent.ACTION_MOVE, cell * (column + 0.5f));
            DayOfWeek day = firstDay().plus(column);
            assertTrue(text(GRID, R.id.cell).toUpperCase().endsWith(day.name()));
        }
        String last = text(GRID, R.id.cell);
        touch(cells, MotionEvent.ACTION_MOVE, cells.getWidth() + 500);
        touch(cells, MotionEvent.ACTION_UP, cells.getWidth() + 500);
        assertEquals("it stays", last, text(GRID, R.id.cell));
    }

    @Test
    public void grid_nameOpensTheCategory_andSaysThatTheListHasMore() {
        open(choice -> {});
        assertTrue(view(GRID, R.id.list_has_recurring).isShown());
        AccessibilityNodeInfo node = name(0).createAccessibilityNodeInfo();
        assertEquals("android.widget.Button", node.getClassName().toString());
        assertTrue(node.getActionList().stream().anyMatch(action ->
            mActivity.getString(R.string.show_expenses).contentEquals(
                String.valueOf(action.getLabel()))));
        tap(cells(0), 0);
        String chosen = text(GRID, R.id.cell);
        name(0).performClick();
        assertFilter(SearchFilter.ALL.withDates(WEEKS.from, WEEKS.until)
            .withCategories(Collections.singleton(GROCERIES)));
        back();
        assertEquals("as it was", chosen, text(GRID, R.id.cell));
        change(GRID, false);
        waitForName(0, "Rent");
        assertFalse(view(GRID, R.id.list_has_recurring).isShown());
    }

    @Test
    public void grid_allOthers_opensAllOfThem() {
        for (int i = 4; i < 11; i++) {
            add(LocalDate.of(2025, 2, 4), 100 * (20 - i), BuiltInLabels.CATEGORIES.get(i).id, false);
        }
        open(choice -> {});
        assertEquals("All others (3)", name(7).getText().toString());
        name(7).performClick();
        assertFilter(SearchFilter.ALL.withDates(WEEKS.from, WEEKS.until).withCategories(
            new HashSet<>(Arrays.asList(
                BuiltInLabels.CATEGORIES.get(9).id, BuiltInLabels.CATEGORIES.get(10).id,
                SearchFilter.NOT_SET))));
    }

    @Test
    public void grid_everyCell_isAnElementForTalkBack() {
        open(choice -> {});
        for (int row = 0; row < 2; row++) {
            View cells = cells(row);
            Rect before = new Rect();
            for (int column = 0; column < 7; column++) {
                AccessibilityNodeInfo node =
                    cells.getAccessibilityNodeProvider().createAccessibilityNodeInfo(column);
                assertNotNull(node);
                String said = node.getContentDescription().toString();
                assertTrue(said, said.startsWith(name(row).getText() + ", "));
                assertTrue(said, said.contains(": ₹"));
                assertFalse("a tap has nothing to open", node.isClickable());
                Rect bounds = new Rect();
                node.getBoundsInParent(bounds);
                assertTrue(bounds.width() > 0 && bounds.left >= before.right);
                before = bounds;
            }
        }
        assertEquals("Groceries, Saturday: ₹2,000.00", cells(0).getAccessibilityNodeProvider()
            .createAccessibilityNodeInfo(column(DayOfWeek.SATURDAY))
            .getContentDescription().toString());
    }

    @Test
    public void grid_arrowKeys_goThroughTheCells() {
        open(choice -> {});
        View first = cells(0);
        first.requestFocus(View.FOCUS_RIGHT);
        press(first, KeyEvent.KEYCODE_DPAD_RIGHT);
        press(first, KeyEvent.KEYCODE_DPAD_RIGHT);
        String third = text(GRID, R.id.cell);
        assertTrue(third, third.startsWith("Groceries, "));
        press(first, KeyEvent.KEYCODE_DPAD_LEFT);
        String second = text(GRID, R.id.cell);
        assertFalse(second.equals(third));
        // Down is for the screen, which finds the row below. The same day has to be chosen there.
        View below = first.focusSearch(View.FOCUS_DOWN);
        assertEquals("the cells of the next row", cells(1), below);
        Rect from = new Rect();
        first.getFocusedRect(from);
        ViewGroup grid = view(GRID, R.id.cells);
        grid.offsetDescendantRectToMyCoords(first, from);
        grid.offsetRectIntoDescendantCoords(below, from);
        below.requestFocus(View.FOCUS_DOWN, from);
        assertEquals(second.replace("Groceries", "Food"), text(GRID, R.id.cell));
    }

    @Test
    public void grid_withoutRows_saysWhy() {
        open(choice -> choice.gridDates =
            new InsightsChoice.Days(LocalDate.of(2025, 2, 9), LocalDate.of(2025, 2, 11)));
        assertEquals("Choose a longer time.", text(GRID, R.id.nothing));
        assertFalse(view(GRID, R.id.grid).isShown() || view(GRID, R.id.range).isShown());
        Screens.close();
        open(choice -> choice.gridDates =
            new InsightsChoice.Days(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 5, 1)));
        assertEquals("before the first expense",
            "No expenses in this time.", text(GRID, R.id.nothing));
        Screens.close();
        open(choice -> choice.gridDates =
            new InsightsChoice.Days(LocalDate.of(2025, 5, 1), LocalDate.of(2025, 5, 31)));
        assertEquals("No expenses in this time.", text(GRID, R.id.nothing));
        assertTrue(view(GRID, R.id.without_recurring).isShown());
        add(LocalDate.of(2025, 5, 5), 700, RENT, true);
        waitForText(GRID, R.id.nothing, 
            "Without recurring expenses, nothing is above zero in this time.");
        change(GRID, false);
        waitForName(0, "Rent");
    }

    // No-spend days

    @Test
    public void noSpend_saysTheExampleOfTheSpecification() {
        add(LocalDate.of(2025, 3, 1), 2_000_000, RENT, true);
        add(LocalDate.of(2025, 3, 25), -500, FOOD, false);
        // Groceries of Mar 1 are not in the example.
        open(choice -> {});
        assertEquals(range(MARCH.from, MARCH.until), text(NO_SPEND, R.id.range));
        assertEquals("Days without spending · 74%", text(NO_SPEND, R.id.share));
        assertEquals("23 of 31", text(NO_SPEND, R.id.count));
        assertEquals("Days without spending · 74%: 23 of 31",
            view(NO_SPEND, R.id.free).getContentDescription().toString());
        ViewGroup run = view(NO_SPEND, R.id.run);
        assertEquals("Longest run: 10 days, "
                + range(LocalDate.of(2025, 3, 21), LocalDate.of(2025, 3, 30)),
            run.getChildAt(0).getContentDescription().toString());
        assertFalse("no tap", run.getChildAt(0).isClickable());
        assertFalse(view(NO_SPEND, R.id.free).isClickable());
    }

    @Test
    public void noSpend_untilYesterday_isGoingOn() {
        LocalDate today = LocalDate.now();
        add(today.minusDays(20), 100, FOOD, false);
        add(today, 100, FOOD, false);
        open(choice -> choice.dates = new InsightsChoice.Days(today.minusDays(20), today));
        assertEquals("19 of 20", text(NO_SPEND, R.id.count));
        assertTrue(view(NO_SPEND, R.id.run).findViewById(R.id.detail).isShown());
        assertTrue(((TextView) view(NO_SPEND, R.id.run).findViewById(R.id.detail)).getText()
            .toString().endsWith(", still going on"));
    }

    @Test
    public void noSpend_withoutNumbers_saysWhy() {
        open(choice -> choice.dates =
            new InsightsChoice.Days(LocalDate.of(2025, 3, 1), LocalDate.of(2025, 3, 6)));
        assertEquals("Choose a longer time.", text(NO_SPEND, R.id.nothing));
        assertFalse(view(NO_SPEND, R.id.numbers).isShown() || view(NO_SPEND, R.id.range).isShown());
        Screens.close();
        open(choice -> choice.dates =
            new InsightsChoice.Days(LocalDate.of(2025, 5, 1), LocalDate.of(2025, 5, 31)));
        assertEquals("No expenses in this time.", text(NO_SPEND, R.id.nothing));
        Screens.close();
        open(choice -> choice.dates =
            new InsightsChoice.Days(LocalDate.of(2025, 1, 1), LocalDate.of(2025, 1, 10)));
        assertEquals("most of it is before the first expense, which is long ago",
            "Choose a longer time.", text(NO_SPEND, R.id.nothing));
        assertTrue(view(NO_SPEND, R.id.without_recurring).isShown());
        Screens.close();
        for (int day = 5; day <= 11; day++) add(LocalDate.of(2025, 5, day), 100, FOOD, false);
        open(choice -> choice.dates =
            new InsightsChoice.Days(LocalDate.of(2025, 5, 5), LocalDate.of(2025, 5, 11)));
        assertEquals("You spent something every day.", text(NO_SPEND, R.id.nothing));
        assertEquals(range(LocalDate.of(2025, 5, 5), LocalDate.of(2025, 5, 11)),
            text(NO_SPEND, R.id.range));
    }

    // Both

    /** INS-31. */
    @Test
    public void leavingOutRecurring_isOnAtFirst_andRememberedForEach() {
        open(choice -> {});
        assertTrue(isOn(GRID) && isOn(NO_SPEND));
        assertFalse("Days of the week", isOn(R.id.weekdays));
        change(GRID, false);
        waitForName(0, "Rent");
        assertTrue(isOn(NO_SPEND));
        assertFalse(isOn(R.id.weekdays));
        Screens.close();
        openTab();
        assertFalse(isOn(GRID));
        assertTrue(isOn(NO_SPEND));
        change(GRID, true);
        change(NO_SPEND, false);
        mActivity = Screens.restart();
        waitForCharts();
        assertTrue(isOn(GRID));
        assertFalse(isOn(NO_SPEND) || isOn(R.id.weekdays));
        InsightsChoice stored = InsightsChoice.load(app());
        assertTrue(stored.gridWithoutRecurring && stored.biggestWithoutRecurring);
        assertFalse(stored.noSpendWithoutRecurring || stored.withoutRecurring);
    }

    /** INS-6 for both: one follows the chips, the other has its own time. */
    @Test
    public void times_areThoseOfEachSection() {
        open(choice -> {});
        mActivity.findViewById(R.id.span_twelve_months).performClick();
        Screens.waitUntil(() -> !text(NO_SPEND, R.id.nothing).isEmpty());
        assertEquals("Groceries", name(0).getText().toString());
        Taps.choose(Screens.screen(mActivity), view(GRID, R.id.duration),
            InsightsChoice.WeekSpan.ALL.ordinal());
        waitForText(GRID, R.id.duration, "All time");
        Screens.waitUntil(() -> text(GRID, R.id.range).startsWith("Average per day, Jan 6, 2025"));
        assertEquals("that of Days of the week is another", InsightsChoice.WeekSpan.THREE_MONTHS,
            InsightsChoice.load(app()).weekSpan);
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE) // else the texts have no real width
    public void names_areAboveTheirCells_ifThereIsNoRoomBeside() {
        open(choice -> {});
        assertEquals(name(0).getTop(), cells(0).getTop());
        assertTrue(cells(0).getLeft() >= name(0).getRight());
        float dp = mActivity.getResources().getDisplayMetrics().density;
        assertTrue(cells(0).getWidth() / 7f >= 28 * dp);
        Screens.close();
        RuntimeEnvironment.setFontScale(2);
        openTab();
        assertTrue(cells(0).getTop() >= name(0).getBottom());
        assertEquals(name(0).getLeft(), cells(0).getLeft());
        assertTrue(cells(0).getWidth() / 7f >= 40 * dp);
        for (int row = 0; row < 2; row++) {
            assertTrue(name(row).getHeight() >= 48 * dp && cells(row).getHeight() >= 48 * dp);
        }
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    public void longWord_isNeverDivided() {
        ExpenseRepository repository = ExpenseRepository.getInstance();
        String name = "Krankenversicherungen";
        Await.<LabelResult>result(done -> repository.addCategory(name, "star", "red", null, done));
        for (Category each : Await.value(repository.getCategories(),
            all -> all.stream().anyMatch(category -> category.name.equals(name)))) {
            if (each.name.equals(name)) add(LocalDate.of(2025, 2, 4), 100, each.id, false);
        }
        open(choice -> {});
        assertEquals(name, name(2).getText().toString());
        assertEquals("above its cells", 1, name(2).getLineCount());
        assertTrue(cells(2).getTop() >= name(2).getBottom());
        Screens.close();
        RuntimeEnvironment.setQualifiers(Screens.LANDSCAPE);
        openTab();
        assertEquals("beside them, where there is more room", 1, name(2).getLineCount());
        assertEquals(name(2).getTop(), cells(2).getTop());
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    public void nothing_isCutOff_tooSmall_orHardToRead() {
        ScreenScan scan = new ScreenScan();
        for (ColourTheme theme : ColourTheme.values()) {
            if (theme == ColourTheme.WALLPAPER) continue;
            for (ThemePrefs.Mode mode : new ThemePrefs.Mode[] {
                ThemePrefs.Mode.LIGHT, ThemePrefs.Mode.DARK}) {
                Screens.use(theme, mode);
                scan.setTheme(theme + " " + mode);
                scanBoth(scan);
            }
        }
        RuntimeEnvironment.setFontScale(2);
        scan.setTheme("font 2");
        scanBoth(scan);
        RuntimeEnvironment.setQualifiers(Screens.LANDSCAPE);
        for (ThemePrefs.Mode mode : new ThemePrefs.Mode[] {
            ThemePrefs.Mode.LIGHT, ThemePrefs.Mode.DARK}) {
            Screens.use(ColourTheme.NAVY, mode); // the qualifiers above have forgotten the mode
            scan.setTheme("font 2 landscape " + mode);
            scanBoth(scan);
        }
        scan.assertNoProblems();
    }

    private void scanBoth(ScreenScan scan) {
        open(choice -> {});
        tap(cells(0), 3);
        NestedScrollView charts = mActivity.findViewById(R.id.charts);
        int height = charts.getChildAt(0).getHeight();
        for (int y = 0; y < height; y += charts.getHeight() / 2) {
            charts.scrollTo(0, y);
            scan.scan(mActivity, "days at " + y);
        }
        Screens.close();
    }

    @Test
    public void amounts_canBeReadOnEveryShade_inEveryTheme() {
        for (int night : new int[] {
            Configuration.UI_MODE_NIGHT_NO, Configuration.UI_MODE_NIGHT_YES}) {
            Configuration configuration =
                new Configuration(app().getResources().getConfiguration());
            configuration.uiMode =
                night | (configuration.uiMode & ~Configuration.UI_MODE_NIGHT_MASK);
            Context context = app().createConfigurationContext(configuration);
            for (ColourTheme theme : ColourTheme.values()) {
                View view = new View(ThemePrefs.themed(context, theme));
                for (int level = 0; level <= Insights.LEVELS; level++) {
                    int shade = HeatmapView.colourOf(view, level);
                    double contrast = ColorUtils.calculateContrast(
                        WeekdayGridView.textOn(view, shade), shade);
                    assertTrue(theme + " " + level + ": " + contrast, contrast >= 4.5);
                }
            }
        }
    }

    // Helpers

    private static Context app() {
        return ApplicationProvider.getApplicationContext();
    }

    private void add(LocalDate date, long amount, UUID category, boolean isRecurring) {
        ExpenseRepository repository = ExpenseRepository.getInstance();
        if (isRecurring) {
            RecurringRule rule = RecurringRule.create("Expense", amount, category, null, null, mGroup,
                RecurringRule.Unit.MONTH, 1, date, date);
            assertEquals(1, Await.<RecurringResult>result(done -> repository.addRule(rule, done)).added);
            return;
        }
        Boolean saved = Await.result(done -> repository.addExpense(new Expense(UUID.randomUUID(),
            mGroup, "Expense", date.atTime(12, 0), amount, category, null), done));
        assertTrue(saved);
    }

    /** @param change of what is shown; at first {@link #WEEKS} and {@link #MARCH} */
    private void open(Consumer<InsightsChoice> change) {
        new InsightsChoice().with(choice -> {
            choice.span = InsightsChoice.Span.DATES;
            choice.dates = MARCH;
            choice.gridSpan = InsightsChoice.WeekSpan.DATES;
            choice.gridDates = WEEKS;
            change.accept(choice);
        }).save(app());
        openTab();
    }

    private void openTab() {
        InsightsLayout.parse("category_weekdays,no_spend,weekdays").save(app());
        mActivity = Screens.open();
        Ui.openTab(Screens.screen(mActivity), R.id.nav_insights, null);
        waitForCharts();
    }

    private void back() {
        mActivity.getOnBackPressedDispatcher().onBackPressed();
        waitForCharts();
    }

    private void waitForCharts() {
        Screens.waitUntil(() -> mActivity.findViewById(R.id.charts) != null
            && mActivity.findViewById(R.id.charts).isShown());
    }

    private <T extends View> T view(int card, int id) {
        return mActivity.findViewById(card).findViewById(id);
    }

    private String text(int card, int id) {
        Screens.settle();
        return ((TextView) view(card, id)).getText().toString();
    }

    private void waitForText(int card, int id, String text) {
        Screens.waitUntil(() -> text(card, id).equals(text) && view(card, id).isShown());
    }

    private String range(LocalDate from, LocalDate until) {
        return Ui.formatDateRange(mActivity, from, until);
    }

    private TextView name(int row) {
        return (TextView) ((ViewGroup) view(GRID, R.id.cells)).getChildAt(2 * row);
    }

    private View cells(int row) {
        return ((ViewGroup) view(GRID, R.id.cells)).getChildAt(2 * row + 1);
    }

    private void waitForName(int row, String name) {
        Screens.waitUntil(() -> view(GRID, R.id.grid).isShown() && name(row) != null
            && name(row).getText().toString().equals(name));
    }

    private boolean isOn(int card) {
        return ((CompoundButton) view(card, R.id.without_recurring)).isChecked();
    }

    private void change(int card, boolean on) {
        assertEquals(!on, isOn(card));
        view(card, R.id.without_recurring).performClick();
        Screens.settle();
        assertEquals(on, isOn(card));
    }

    private DayOfWeek firstDay() {
        return Week.firstDay(Currencies.locale(mActivity));
    }

    private int column(DayOfWeek day) {
        return Math.floorMod(day.getValue() - firstDay().getValue(), 7);
    }

    private static void tap(View cells, int column) {
        float x = cells.getWidth() / 7f * (column + 0.5f);
        touch(cells, MotionEvent.ACTION_DOWN, x);
        touch(cells, MotionEvent.ACTION_UP, x);
    }

    private static void touch(View view, int action, float x) {
        MotionEvent event = MotionEvent.obtain(0, 0, action, x, view.getHeight() / 2f, 0);
        view.dispatchTouchEvent(event);
        event.recycle();
        Screens.settle();
    }

    private static void press(View view, int key) {
        view.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, key));
        view.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, key));
        Screens.settle();
    }

    private void assertFilter(SearchFilter expected) {
        Screens.settle();
        assertTrue(Screens.screen(mActivity) instanceof FoundExpensesFragment);
        assertEquals(expected, new ViewModelProvider(Screens.screen(mActivity))
            .get(SearchViewModel.class).getFilter());
    }
}
