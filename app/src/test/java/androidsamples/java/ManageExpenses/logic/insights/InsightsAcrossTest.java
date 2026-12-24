package androidsamples.java.ManageExpenses.logic.insights;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityNodeProvider;
import android.widget.TextView;

import androidx.appcompat.widget.Toolbar;
import androidx.core.view.ViewCompat;
import androidx.core.widget.NestedScrollView;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.GraphicsMode;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.database.BuiltInLabels;
import androidsamples.java.ManageExpenses.data.model.Category;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.RecurringRule;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.data.repository.RecurringResult;
import androidsamples.java.ManageExpenses.lock.AppLock;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.FakeSecurityClock;
import androidsamples.java.ManageExpenses.testing.LockTests;
import androidsamples.java.ManageExpenses.testing.NoWork;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.editor.ExpenseEditorFragment;
import androidsamples.java.ManageExpenses.ui.insights.CustomiseInsightsFragment;
import androidsamples.java.ManageExpenses.ui.insights.InsightsFragment;
import androidsamples.java.ManageExpenses.ui.search.FoundExpensesFragment;

/**
 * What holds for all sections of the tab Insights, with all of them shown. They go through {@link
 * InsightsSection}, so a new section has to follow the same rules.
 */
@RunWith(AndroidJUnit4.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE) // else the sections have no real height
public class InsightsAcrossTest {
    private static final UUID FOOD = BuiltInLabels.CATEGORIES.get(0).id;
    private static final UUID GROCERIES = BuiltInLabels.CATEGORIES.get(1).id;
    private static final UUID TRAVEL = BuiltInLabels.CATEGORIES.get(2).id;
    private static final UUID RENT = BuiltInLabels.CATEGORIES.get(3).id;
    private static final YearMonth NOW = YearMonth.now();

    @Rule public final Screens screens = new Screens();

    private UUID mGroup;
    private MainActivity mActivity;

    @Before
    public void addExpenses() {
        NoWork.start(app()); // a new recurring expense schedules some
        mGroup = Screens.addGroup("Home");
        for (int month = 0; month <= 5; month++) {
            add("Lunch", NOW.minusMonths(month).atDay(1), 30_000 + 700 * month, FOOD);
            add("Rice", NOW.minusMonths(month).atDay(1), 20_000 - 900 * month, GROCERIES);
        }
        add("Train", NOW.minusMonths(1).atDay(5), 80_000, TRAVEL);
        for (int month = 8; month <= 17; month++) { // a year before, and more than six months ago
            add("Hotel", NOW.minusMonths(month).atDay(10), 45_000 + 1_100 * month, TRAVEL);
        }
        if (LocalDate.now().isBefore(NOW.atEndOfMonth())) {
            add("Gift", NOW.atEndOfMonth(), 6_000, GROCERIES); // entered for later
        }
        save(new Expense(UUID.randomUUID(), mGroup, "Hosting", NOW.minusMonths(1).atDay(7)
            .atTime(12, 0), 1_200, FOOD, null).withCurrency("USD", "84.5", "INR"));
        RecurringRule rent = RecurringRule.create("Rent", 90_000, RENT, null, null, mGroup,
            RecurringRule.Unit.MONTH, 1, NOW.minusMonths(3).atDay(1), null);
        Await.<RecurringResult>result(done -> ExpenseRepository.getInstance().addRule(rent, done));
    }

    // INS-6

    @Test
    public void sectionsThatDoNotFollowTheChips_nameTheirTime() {
        open();
        for (InsightsSection section : InsightsSection.values()) {
            if (section.sharedTime) continue;
            TextView time = card(section).findViewById(R.id.range);
            if (time == null) time = card(section).findViewById(R.id.month);
            assertNotNull(section.key, time);
            assertTrue(section.key, time.isShown());
            assertTrue(section.key + ": " + time.getText(),
                time.getText().toString().matches("(?s).*\\d.*"));
        }
        assertEquals(Ui.formatMonth(NOW), text(InsightsSection.ESTIMATE, R.id.month));
        assertEquals(Ui.formatMonth(NOW), text(InsightsSection.CALENDAR, R.id.month));
        assertTrue(text(InsightsSection.CHANGES, R.id.range)
            .contains(Ui.formatMonth(NOW.minusMonths(1))));
    }

    @Test
    public void chips_changeExactlyTheSectionsThatFollowThem() {
        open();
        Map<InsightsSection, String> before = texts();
        mActivity.findViewById(R.id.span_twelve_months).performClick();
        for (InsightsSection section : InsightsSection.values()) {
            if (!section.sharedTime) continue;
            Screens.waitUntil(() -> !textsOf(card(section)).equals(before.get(section)));
        }
        Map<InsightsSection, String> after = texts();
        for (InsightsSection section : InsightsSection.values()) {
            if (section.sharedTime) {
                assertNotEquals(section.key, before.get(section), after.get(section));
            } else {
                assertEquals(section.key, before.get(section), after.get(section));
            }
        }
    }

    // INS-8

    @Test
    public void whatATapOpens_hasTheTotalThatWasTapped_andBackReturnsToTheSamePlace() {
        open();
        Set<InsightsSection> opened = EnumSet.noneOf(InsightsSection.class);
        for (InsightsSection section : InsightsSection.values()) {
            for (int list : new int[] {R.id.lines, R.id.rows, R.id.up, R.id.down}) {
                ViewGroup lines = card(section).findViewById(list);
                for (int i = 0; lines != null && i < lines.getChildCount(); i++) {
                    int index = i;
                    View line = lines.getChildAt(i);
                    if (!line.isShown() || !line.isClickable()) continue;
                    if (section.monthChart && list == R.id.rows) {
                        line.performClick(); // follows it; the button opens what is followed
                        assertEquals(amountOf(section, line), text(section, R.id.amount));
                        if (section != InsightsSection.FIXED) openWithButton(section);
                        line.performClick();
                        lines = card(section).findViewById(list);
                        continue;
                    }
                    assertOpens(section, amountOf(section, line), () ->
                        card(section).<ViewGroup>findViewById(list).getChildAt(index).performClick());
                    lines = card(section).findViewById(list); // the tab has been made anew
                    opened.add(section);
                }
            }
            View total = card(section).findViewById(R.id.total);
            if (total != null && total.isClickable()) {
                assertOpens(section, text(section, R.id.amount),
                    () -> card(section).findViewById(R.id.total).performClick());
                opened.add(section);
            }
            if (section.monthChart && section != InsightsSection.YEAR_AGO) { // that one asks
                chart(section).performAccessibilityAction(
                    AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD, null);
                Screens.settle();
                openWithButton(section);
                opened.add(section);
            }
        }
        opened.add(openFirstDay());
        opened.add(openCategoriesByWeekday());
        opened.add(openBiggest());
        // The search has no filter for days of the week, nor for days without expenses.
        assertEquals(EnumSet.complementOf(
            EnumSet.of(InsightsSection.WEEKDAYS, InsightsSection.NO_SPEND)), opened);
    }

    private void openWithButton(InsightsSection section) {
        assertOpens(section, text(section, R.id.amount),
            () -> card(section).findViewById(R.id.see_expenses).performClick());
    }

    /** What the list behind this line has to add up to. */
    private String amountOf(InsightsSection section, View line) {
        String amount = line.<TextView>findViewById(R.id.amount).getText().toString();
        TextView detail = line.findViewById(R.id.detail);
        String more = detail == null || !detail.isShown() ? "" : detail.getText().toString();
        if (section == InsightsSection.CHANGES) { // the amount is the difference
            return more.substring(0, more.indexOf(" instead of"));
        }
        if (section == InsightsSection.CURRENCIES && more.startsWith("Worth ")) {
            return more.substring("Worth ".length(), more.indexOf(" ·"));
        }
        return amount;
    }

    private InsightsSection openFirstDay() {
        InsightsSection calendar = InsightsSection.CALENDAR;
        AccessibilityNodeInfo day = days().createAccessibilityNodeInfo(1);
        String spoken = day.getContentDescription().toString();
        assertOpens(calendar, spoken.substring(spoken.lastIndexOf(": ") + 2),
            () -> {
                days().performAction(1, AccessibilityNodeInfo.ACTION_CLICK, null);
                card(calendar).findViewById(R.id.see_expenses).performClick();
            });
        return calendar;
    }

    private AccessibilityNodeProvider days() {
        return card(InsightsSection.CALENDAR).findViewById(R.id.days).getAccessibilityNodeProvider();
    }

    /** Its squares are averages, so what its names open is compared with the expenses themselves. */
    private InsightsSection openCategoriesByWeekday() {
        InsightsSection grid = InsightsSection.CATEGORY_WEEKDAYS;
        InsightsChoice.Days time = InsightsChoice.daysOf(
            InsightsChoice.WeekSpan.THREE_MONTHS, null, LocalDate.now());
        Map<String, Long> expected = new java.util.HashMap<>();
        for (Expense expense : Await.value(ExpenseRepository.getInstance().getExpenses(mGroup))) {
            LocalDate date = expense.date.toLocalDate();
            if (date.isBefore(time.from) || date.isAfter(time.until)) continue;
            for (Category category : BuiltInLabels.CATEGORIES) {
                if (category.id.equals(expense.categoryId)) {
                    expected.merge(category.name, expense.mainMinor, Long::sum);
                }
            }
        }
        int rows = card(grid).<ViewGroup>findViewById(R.id.cells).getChildCount() / 2;
        assertEquals(expected.size(), rows);
        for (int i = 0; i < rows; i++) {
            int index = 2 * i;
            String name = ((TextView) card(grid).<ViewGroup>findViewById(R.id.cells)
                .getChildAt(index)).getText().toString();
            assertOpens(grid, Ui.formatAmount(mActivity, expected.get(name)), () -> card(grid)
                .<ViewGroup>findViewById(R.id.cells).getChildAt(index).performClick());
        }
        return grid;
    }

    /** Here a tap opens the expense itself. */
    private InsightsSection openBiggest() {
        InsightsSection biggest = InsightsSection.BIGGEST;
        int place = scrollTo(biggest);
        View row = card(biggest).<ViewGroup>findViewById(R.id.expenses).getChildAt(0);
        String title = row.<TextView>findViewById(R.id.title).getText().toString();
        row.performClick();
        Screens.waitUntil(() -> Screens.screen(mActivity) instanceof ExpenseEditorFragment);
        View editor = Screens.screen(mActivity).requireView();
        Screens.waitUntil(() ->
            title.equals(Screens.textOf(editor.findViewById(R.id.title))));
        Screens.navigation(mActivity).popBackStack();
        assertPlace(place);
        return biggest;
    }

    private void assertOpens(InsightsSection section, String total, Runnable tap) {
        int place = scrollTo(section);
        tap.run();
        Screens.settle();
        assertTrue(section.key, Screens.screen(mActivity) instanceof FoundExpensesFragment);
        TextView found = Screens.screen(mActivity).requireView().findViewById(R.id.result_total);
        try {
            Screens.waitUntil(() -> found.isShown() && found.getText().toString().equals(total));
        } catch (AssertionError e) {
            assertEquals(section.key, total, found.getText().toString());
        }
        mActivity.getOnBackPressedDispatcher().onBackPressed();
        assertPlace(place);
    }

    private int scrollTo(InsightsSection section) {
        NestedScrollView charts = mActivity.findViewById(R.id.charts);
        charts.scrollTo(0, card(section).getTop() + 20);
        Screens.settle();
        return charts.getScrollY();
    }

    private void assertPlace(int place) {
        waitForCharts();
        assertTrue(Screens.screen(mActivity) instanceof InsightsFragment);
        assertEquals(place, mActivity.findViewById(R.id.charts).getScrollY());
    }

    // INS-12

    @Test
    public void whileLocked_nothingOfAnySectionIsVisible() {
        LockTests.startProcess(new FakeSecurityClock());
        LockTests.turnOn();
        mActivity = Screens.open();
        AppLock.unlock();
        openTab();
        assertTrue("there is something to hide", showsAmounts());
        assertTrue("also for the recent apps", LockTests.isSecure(mActivity.getWindow()));
        AppLock.lockNow();
        assertHidden();

        mActivity = Screens.restart(); // Android has closed the app
        AppLock.lockNow();
        assertHidden();
        AppLock.unlock();
        waitForCharts();
        assertTrue(showsAmounts());

        mActivity.<Toolbar>findViewById(R.id.toolbar).getMenu()
            .performIdentifierAction(R.id.customise, 0);
        Screens.settle();
        assertTrue(Screens.screen(mActivity) instanceof CustomiseInsightsFragment);
        AppLock.lockNow();
        assertHidden();
    }

    private void assertHidden() {
        Screens.settle();
        assertTrue(LockTests.isCovered(mActivity));
        assertTrue(LockTests.isSecure(mActivity.getWindow()));
        assertFalse(showsAmounts());
        for (InsightsSection section : InsightsSection.values()) {
            View card = mActivity.findViewById(section.viewId);
            assertFalse(section.key, card != null && card.isShown());
        }
    }

    private boolean showsAmounts() {
        List<TextView> texts = new ArrayList<>();
        collect(mActivity.getWindow().getDecorView(), texts);
        return texts.stream().anyMatch(
            text -> text.isShown() && text.getText().toString().contains("₹"));
    }

    // Helpers

    private static Context app() {
        return ApplicationProvider.getApplicationContext();
    }

    private void add(String title, LocalDate date, long amount, UUID category) {
        save(new Expense(UUID.randomUUID(), mGroup, title, date.atTime(12, 0), amount, category,
            null));
    }

    private static void save(Expense expense) {
        assertTrue(Await.<Boolean>result(
            done -> ExpenseRepository.getInstance().addExpense(expense, done)));
    }

    private void open() {
        mActivity = Screens.open();
        openTab();
    }

    /** With all sections. Categories by weekday counts all, as the lists that it opens do. */
    private void openTab() {
        InsightsLayout all = InsightsLayout.DEFAULT;
        for (InsightsSection section : InsightsSection.values()) all = all.show(section);
        all.save(app());
        new InsightsChoice().with(choice -> {
            choice.span = InsightsChoice.Span.SIX_MONTHS;
            choice.gridSpan = InsightsChoice.WeekSpan.THREE_MONTHS;
            choice.gridWithoutRecurring = false;
        }).save(app());
        Ui.openTab(Screens.screen(mActivity), R.id.nav_insights, null);
        waitForCharts();
    }

    private void waitForCharts() {
        Screens.waitUntil(() -> mActivity.findViewById(R.id.charts) != null
            && mActivity.findViewById(R.id.charts).isShown());
        Screens.settle();
    }

    private View card(InsightsSection section) {
        return mActivity.findViewById(section.viewId);
    }

    private View chart(InsightsSection section) {
        return card(section).findViewById(R.id.chart);
    }

    private String text(InsightsSection section, int id) {
        return card(section).<TextView>findViewById(id).getText().toString();
    }

    private Map<InsightsSection, String> texts() {
        Screens.settle();
        Map<InsightsSection, String> texts = new EnumMap<>(InsightsSection.class);
        for (InsightsSection section : InsightsSection.values()) {
            texts.put(section, textsOf(card(section)));
        }
        return texts;
    }

    /** All that a section says, also to a screen reader. */
    private static String textsOf(View view) {
        StringBuilder all = new StringBuilder();
        if (view.getVisibility() != View.VISIBLE) return "";
        if (view instanceof TextView) all.append(((TextView) view).getText()).append('|');
        CharSequence state = ViewCompat.getStateDescription(view);
        if (state != null) all.append(state).append('|');
        if (view instanceof ViewGroup) {
            for (int i = 0; i < ((ViewGroup) view).getChildCount(); i++) {
                all.append(textsOf(((ViewGroup) view).getChildAt(i)));
            }
        }
        return all.toString();
    }

    private static void collect(View view, List<TextView> texts) {
        if (view instanceof TextView) texts.add((TextView) view);
        if (!(view instanceof ViewGroup)) return;
        for (int i = 0; i < ((ViewGroup) view).getChildCount(); i++) {
            collect(((ViewGroup) view).getChildAt(i), texts);
        }
    }
}
