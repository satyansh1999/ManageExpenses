package androidsamples.java.ManageExpenses.logic.insights;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.core.view.ViewCompat;
import androidx.lifecycle.ViewModelProvider;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.util.ReflectionHelpers;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;
import java.util.UUID;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.database.ExpenseDatabase;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.RecurringRule;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.data.repository.RecurringResult;
import androidsamples.java.ManageExpenses.data.repository.UndoToken;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.NoWork;
import androidsamples.java.ManageExpenses.testing.QaSlowNumbers;
import androidsamples.java.ManageExpenses.testing.QaWorld;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.insights.InsightsFragment;
import androidsamples.java.ManageExpenses.ui.insights.InsightsFragmentDirections;
import androidsamples.java.ManageExpenses.ui.search.FoundExpensesFragment;
import androidsamples.java.ManageExpenses.ui.search.SearchViewModel;

/** The real tab with all 14 sections and random expenses: taps, and changes while it is open. */
@RunWith(AndroidJUnit4.class)
public class QaInsightsNumbersTest {
    @Rule public final Screens screens = new Screens();

    private final TimeZone mZone = TimeZone.getDefault();
    private ExpenseRepository mRepository;
    private QaWorld mWorld;
    private MainActivity mActivity;

    @Before
    public void start() {
        NoWork.start(app());
        mRepository = ExpenseRepository.getInstance();
    }

    @After
    public void restoreZone() {
        TimeZone.setDefault(mZone);
    }

    private static Context app() {
        return ApplicationProvider.getApplicationContext();
    }

    /** The database must not be used on the main thread, which is that of the test. */
    private static void inBackground(Runnable work) {
        Throwable[] error = new Throwable[1];
        Thread thread = new Thread(work);
        thread.setUncaughtExceptionHandler((t, e) -> error[0] = e);
        thread.start();
        try {
            thread.join();
        } catch (InterruptedException e) {
            throw new AssertionError(e);
        }
        if (error[0] != null) throw new AssertionError(error[0]);
    }

    private void fill(long seed) {
        ExpenseDatabase database = ReflectionHelpers.getField(mRepository, "mDatabase");
        mWorld = new QaWorld(seed, database);
        inBackground(() -> mWorld.fill(LocalDate.now()));
    }

    /** The app adds what is due when it opens, which the slow calculation does not know. */
    private void withoutRules() {
        inBackground(() -> {
            for (RecurringRule rule : mWorld.slow.rules) mWorld.database.recurringDao().deleteRule(rule.id);
        });
        mWorld.slow.rules.clear();
    }

    private void openAll(InsightsChoice choice) {
        InsightsLayout layout = InsightsLayout.parse("");
        for (InsightsSection section : InsightsSection.values()) layout = layout.show(section);
        layout.save(app());
        choice.save(app());
        mActivity = Screens.open();
        Ui.openTab(Screens.screen(mActivity), R.id.nav_insights, null);
        waitForTab();
    }

    private void waitForTab() {
        Screens.waitUntil(() -> mActivity.findViewById(R.id.charts) != null
            && mActivity.findViewById(R.id.charts).isShown());
        Screens.settle();
    }

    private View card(InsightsSection section) {
        return mActivity.findViewById(R.id.column).findViewById(section.viewId);
    }

    /** All that can be read in each section. */
    private Map<String, String> texts() {
        Map<String, String> texts = new LinkedHashMap<>();
        for (InsightsSection section : InsightsSection.values()) {
            StringBuilder text = new StringBuilder();
            read(card(section), text);
            texts.put(section.key, text.toString());
        }
        return texts;
    }

    private static void read(View view, StringBuilder text) {
        if (view.getVisibility() != View.VISIBLE) return;
        if (view instanceof TextView) text.append(((TextView) view).getText()).append("\n");
        CharSequence state = ViewCompat.getStateDescription(view);
        if (state != null) text.append(state).append("\n");
        if (view instanceof ViewGroup) {
            for (int i = 0; i < ((ViewGroup) view).getChildCount(); i++) {
                read(((ViewGroup) view).getChildAt(i), text);
            }
        }
    }

    // INS-8

    private String openedTotal() {
        Screens.settle();
        assertTrue(Screens.screen(mActivity) instanceof FoundExpensesFragment);
        View root = Screens.screen(mActivity).requireView();
        SearchViewModel model = new ViewModelProvider(Screens.screen(mActivity)).get(SearchViewModel.class);
        Screens.waitUntil(() -> model.result.getValue() != null);
        if (model.result.getValue().items.isEmpty()) return NONE;
        Screens.waitUntil(() -> root.findViewById(R.id.result_total) != null
            && root.findViewById(R.id.result_total).isShown()
            && ((TextView) root.findViewById(R.id.result_total)).length() > 0);
        return ((TextView) root.findViewById(R.id.result_total)).getText().toString();
    }

    private void tap(String what, View view, String expected) {
        int scrolled = mActivity.findViewById(R.id.charts).getScrollY();
        assertTrue(what, view.performClick());
        String opened = openedTotal();
        // A month without expenses opens a list that says so. Nothing else may be empty.
        if (opened.equals(NONE)) assertEquals(what, "₹0.00", expected);
        else if (expected != null) assertEquals(what, expected, opened);
        mActivity.getOnBackPressedDispatcher().onBackPressed();
        waitForTab();
        assertEquals(what, scrolled, mActivity.findViewById(R.id.charts).getScrollY());
        mTaps++;
    }

    private static final String NONE = "no expenses";
    private int mTaps;

    private static String text(View parent, int id) {
        return ((TextView) parent.findViewById(id)).getText().toString();
    }

    private ViewGroup lines(InsightsSection section, int id) {
        return card(section).findViewById(id);
    }

    private void tapAllLines(InsightsSection section, int list) {
        for (int i = 0; i < lines(section, list).getChildCount(); i++) {
            View line = lines(section, list).getChildAt(i);
            if (!line.isClickable()) continue;
            String expected = text(line, R.id.amount);
            String detail = text(line, R.id.detail);
            if (section == InsightsSection.CHANGES) {
                expected = detail.startsWith("Nothing instead") ? null : detail.split(" instead of")[0];
            } else if (section == InsightsSection.CURRENCIES && detail.startsWith("Worth ")) {
                expected = detail.substring(6).split(" · ")[0];
            }
            tap(section.key + " " + text(line, R.id.name) + " " + detail, line, expected);
        }
    }

    @Test
    public void whatATapOpens_hasTheSameTotal() {
        for (long seed = 1; seed <= 2; seed++) {
            if (seed > 1) {
                Screens.close();
                ExpenseRepository.setInstance(null);
                app().deleteDatabase(ExpenseDatabase.FILE_NAME);
                ExpenseRepository.init(app());
                mRepository = ExpenseRepository.getInstance();
            }
            fill(3_000 + seed);
            withoutRules();
            InsightsChoice choice = mWorld.choose().with(c -> c.gridWithoutRecurring = false);
            mWorld.slow.without = false;
            if (mWorld.slow.first() == null) continue;
            openAll(choice);
            mActivity.findViewById(R.id.charts).scrollTo(0, 700);

            tapAllLines(InsightsSection.ESTIMATE, R.id.lines);
            if (card(InsightsSection.SHARES).findViewById(R.id.more).isShown()) {
                card(InsightsSection.SHARES).findViewById(R.id.more).performClick();
                Screens.settle();
            }
            tapAllLines(InsightsSection.SHARES, R.id.lines);
            View total = card(InsightsSection.SHARES).findViewById(R.id.total);
            if (total.isShown()) tap("shares", total, text(total, R.id.amount));
            tapAllLines(InsightsSection.CHANGES, R.id.up);
            tapAllLines(InsightsSection.CHANGES, R.id.down);
            tapAllLines(InsightsSection.CURRENCIES, R.id.lines);
            tapYearAgo();
            tapFixed();
            tapGrid();
        }
        System.out.println("QA taps: " + mTaps);
        assertTrue("" + mTaps, mTaps > 30);
    }

    private void tapYearAgo() {
        View numbers = card(InsightsSection.YEAR_AGO).findViewById(R.id.numbers);
        if (!numbers.isShown()) return;
        tapAllLines(InsightsSection.YEAR_AGO, R.id.lines);
        for (int month = 0; month < 12; month++) {
            View chart = card(InsightsSection.YEAR_AGO).findViewById(R.id.chart);
            if (!chart.onKeyDown(KeyEvent.KEYCODE_DPAD_LEFT, new KeyEvent(0, 0))) break;
            tapAllLines(InsightsSection.YEAR_AGO, R.id.lines);
        }
    }

    private void tapFixed() {
        if (!card(InsightsSection.FIXED).findViewById(R.id.numbers).isShown()) return;
        for (int month = 0; month < 40; month++) {
            View chart = card(InsightsSection.FIXED).findViewById(R.id.chart);
            tap("fixed", chart, text(card(InsightsSection.FIXED), R.id.amount));
            chart = card(InsightsSection.FIXED).findViewById(R.id.chart);
            if (!chart.onKeyDown(KeyEvent.KEYCODE_DPAD_LEFT, new KeyEvent(0, 0))) break;
        }
    }

    /** The name of a row says no amount, so the list is compared with the slow calculation. */
    private void tapGrid() {
        String[] rows = mWorld.slow.grid().split("\n");
        if (!card(InsightsSection.CATEGORY_WEEKDAYS).findViewById(R.id.grid).isShown()) return;
        LocalDate from = LocalDate.parse(rows[0].split(" ")[0]);
        LocalDate until = LocalDate.parse(rows[0].split(" ")[1]);
        for (int i = 1; i < rows.length; i++) {
            List<View> names = new ArrayList<>();
            clickableIn(card(InsightsSection.CATEGORY_WEEKDAYS).findViewById(R.id.cells), names);
            assertEquals(rows.length - 1, names.size());
            List<String> ids = Arrays.asList(
                rows[i].substring(1, rows[i].indexOf(']')).split(", "));
            long sum = 0;
            for (QaSlowNumbers.Row row : mWorld.slow.rows) {
                if (!row.inTrash && !row.day.isBefore(from) && !row.day.isAfter(until)
                    && ids.contains("" + row.category)) sum += row.worth;
            }
            tap("grid " + rows[i], names.get(i - 1), Ui.formatAmount(mActivity, sum));
        }
    }

    private static void clickableIn(View view, List<View> found) {
        if (view instanceof TextView && view.isClickable()) found.add(view);
        if (view instanceof ViewGroup) {
            for (int i = 0; i < ((ViewGroup) view).getChildCount(); i++) {
                clickableIn(((ViewGroup) view).getChildAt(i), found);
            }
        }
    }

    // Changes while the tab is open

    /** Waits until the open tab shows the same as one that is opened anew. */
    private Map<String, String> assertAsOpenedAnew() {
        // Two empty turns: a change can go through the database twice, for expenses and currencies.
        String[] last = {""};
        int[] same = {0};
        Screens.waitUntil(() -> {
            String now = mActivity.findViewById(R.id.charts).isShown() ? texts().toString() : "none";
            same[0] = now.equals(last[0]) ? same[0] + 1 : 0;
            last[0] = now;
            return same[0] > 40;
        });
        Map<String, String> live = texts();
        mActivity = Screens.restart();
        waitForTab();
        Map<String, String> anew = texts();
        for (String section : anew.keySet()) assertEquals(section, anew.get(section), live.get(section));
        return live;
    }

    private static final List<String> OWN_TIME =
        Arrays.asList("calendar", "weekdays", "estimate", "changes", "category_weekdays");

    /** INS-3 for one expense, several and a group. */
    @Test
    public void deletionAndUndo_whileTheTabIsOpen() {
        fill(4);
        openAll(new InsightsChoice().with(c -> c.span = InsightsChoice.Span.TWELVE_MONTHS));
        Map<String, String> before = texts();
        List<UUID> ids = new ArrayList<>();
        for (QaSlowNumbers.Row row : mWorld.slow.rows) if (!row.inTrash && ids.size() < 25) ids.add(row.id);
        UndoToken undo = Await.result(c -> mRepository.deleteExpenses(ids, c));
        Map<String, String> without = assertAsOpenedAnew();
        assertNotEquals(before, without);
        Await.<Boolean>result(c -> mRepository.undo(undo, c));
        assertEquals(before, assertAsOpenedAnew());

        ExpenseDatabase database = mWorld.database;
        UUID[] group = new UUID[1];
        inBackground(() -> group[0] = database.expenseDao().allGroups().get(0).id);
        UndoToken undoGroup = Await.result(c -> mRepository.deleteGroup(group[0], c));
        assertNotEquals(before, assertAsOpenedAnew());
        Await.<Boolean>result(c -> mRepository.undo(undoGroup, c));
        assertEquals(before, assertAsOpenedAnew());

        // Everything, and back.
        UndoToken all = Await.result(c -> mRepository.deleteAll(c));
        Screens.waitUntil(() -> mActivity.findViewById(R.id.empty).isShown());
        assertFalse("INS-7", mActivity.findViewById(R.id.charts).isShown());
        Await.<Boolean>result(c -> mRepository.undo(all, c));
        waitForTab();
        assertEquals(before, assertAsOpenedAnew());
    }

    /** INS-5 */
    @Test
    public void anotherMainCurrency_whileTheTabIsOpen() {
        fill(4);
        openAll(new InsightsChoice().with(c -> c.span = InsightsChoice.Span.TWELVE_MONTHS));
        Map<String, String> before = texts();
        Await.<Boolean>result(c -> mRepository.changeCurrency("USD", "84.5", c));
        Map<String, String> after = assertAsOpenedAnew();
        System.out.println("QA after: " + after.get("currencies").replace("\n", " | "));
        for (String section : after.keySet()) {
            if (section.equals("currencies") || section.equals("biggest")) continue;
            assertFalse(section + after.get(section), after.get(section).contains("₹"));
        }
        assertNotEquals(before.get("estimate"), after.get("estimate"));
        assertEquals("the amounts as they were entered", originals(before), originals(after));
        Await.<Boolean>result(c -> mRepository.changeCurrency("INR", "" + 1 / 84.5, c));
        assertAsOpenedAnew();
    }

    /** Each currency with its own sum, in any order. The worth and the share are others. */
    private static java.util.Set<String> originals(Map<String, String> texts) {
        java.util.Set<String> sums = new java.util.TreeSet<>();
        String[] lines = texts.get("currencies").split("\n");
        for (int i = 3; i + 1 < lines.length; i++) {
            if (lines[i].matches("[A-Z]{3}( · .*)?")) sums.add(lines[i].substring(0, 3) + lines[i + 1]);
        }
        assertTrue(sums.toString(), sums.size() > 2);
        return sums;
    }

    /** INS-21, INS-34 */
    @Test
    public void recurringExpenses_whileTheTabIsOpen() {
        fill(4);
        openAll(new InsightsChoice());
        LocalDate today = LocalDate.now();
        Expense later = new Expense(UUID.randomUUID(), group(), "Later", today.atTime(LocalTime.NOON), 12_345);
        assertTrue(Await.<Boolean>result(c -> mRepository.addExpense(later, c)));
        RecurringRule rule = RecurringRule.create("Rule", 12_345, null, null, null, null,
            RecurringRule.Unit.DAY, 1, today, null);
        Await.<RecurringResult>result(c -> mRepository.addRuleFrom(later.id, rule, c));
        Map<String, String> with = assertAsOpenedAnew();
        Await.<RecurringResult>result(c -> mRepository.setRulePaused(rule.id, true, c));
        Map<String, String> paused = assertAsOpenedAnew();
        if (today.lengthOfMonth() > today.getDayOfMonth()) {
            assertNotEquals(with.get("estimate"), paused.get("estimate"));
        }
        Await.<RecurringResult>result(c -> mRepository.setRulePaused(rule.id, false, c));
        assertEquals(with, assertAsOpenedAnew());
        Await.<Boolean>result(c -> mRepository.deleteRule(rule.id, c));
        Map<String, String> deleted = assertAsOpenedAnew();
        assertEquals("it stays fixed", with.get("fixed"), deleted.get("fixed"));
        assertEquals(paused.get("estimate"), deleted.get("estimate"));
        Await.<Boolean>result(c -> mRepository.saveRate("USD", "200", c));
        assertAsOpenedAnew();
    }

    private UUID group() {
        UUID[] group = new UUID[1];
        inBackground(() -> group[0] = mWorld.database.expenseDao().allGroups().get(0).id);
        return group[0];
    }

    @Test
    public void aCategoryIsDeleted_whileTheTabIsOpen() {
        fill(4);
        openAll(new InsightsChoice());
        UUID used = null;
        for (QaSlowNumbers.Row row : mWorld.slow.rows) if (!row.inTrash && row.category != null) used = row.category;
        UUID id = used;
        Await.<Integer>result(c -> mRepository.deleteCategory(id, c));
        assertAsOpenedAnew();
    }

    /** INS-9: at any time of the day it is another day in one of these zones. */
    @Test
    public void theDayChanges_inTheBackground() {
        TimeZone.setDefault(TimeZone.getTimeZone("Etc/GMT+12"));
        LocalDate day = LocalDate.now();
        fill(4);
        withoutRules();
        openAll(new InsightsChoice().with(c -> c.span = InsightsChoice.Span.TWELVE_MONTHS));
        Map<String, String> before = texts();
        Screens.leaveAndReturn(() -> TimeZone.setDefault(TimeZone.getTimeZone("Etc/GMT-14")));
        assertTrue(LocalDate.now().isAfter(day));
        Map<String, String> after = assertAsOpenedAnew();
        assertNotEquals(before.get("estimate"), after.get("estimate"));
        mWorld.slow.today = LocalDate.now();
        String slow = mWorld.slow.estimate();
        long spent = Long.parseLong(slow.split(" ")[1]);
        assertTrue(slow, after.get("estimate").contains(Ui.formatAmount(mActivity, spent)));
    }

    /** INS-6 */
    @Test
    public void theChips_changeOnlyTheSectionsWithTheirTime() {
        fill(4);
        openAll(new InsightsChoice().with(c -> c.span = InsightsChoice.Span.SIX_MONTHS));
        Map<String, String> six = assertAsOpenedAnew();
        mActivity.findViewById(R.id.span_twelve_months).performClick();
        Map<String, String> twelve = assertAsOpenedAnew();
        for (String section : six.keySet()) {
            if (OWN_TIME.contains(section)) assertEquals(section, six.get(section), twelve.get(section));
            else assertNotEquals(section, six.get(section), twelve.get(section));
        }
    }

    /** INS-31 */
    @Test
    public void theFourSwitches_areIndependent() {
        fill(4);
        openAll(new InsightsChoice());
        InsightsSection[] sections = {InsightsSection.WEEKDAYS, InsightsSection.BIGGEST,
            InsightsSection.CATEGORY_WEEKDAYS, InsightsSection.NO_SPEND};
        assertEquals("[false, true, true, true]", switches(sections));
        String[] expected = {"[true, true, true, true]", "[true, false, true, true]",
            "[true, false, false, true]", "[true, false, false, false]"};
        for (int i = 0; i < sections.length; i++) {
            Map<String, String> before = texts();
            card(sections[i]).findViewById(R.id.without_recurring).performClick();
            Map<String, String> after = assertAsOpenedAnew();
            assertEquals(expected[i], switches(sections));
            for (String section : before.keySet()) {
                if (!section.equals(sections[i].key)) {
                    assertEquals(section, before.get(section), after.get(section));
                }
            }
        }
    }

    private String switches(InsightsSection... sections) {
        List<Boolean> on = new ArrayList<>();
        for (InsightsSection section : sections) {
            on.add(((com.google.android.material.materialswitch.MaterialSwitch) card(section)
                .findViewById(R.id.without_recurring)).isChecked());
        }
        return on.toString();
    }

    /** INS-7 */
    @Test
    public void aTimeWithoutExpenses_hasASentenceInEachSection() {
        fill(4);
        openAll(new InsightsChoice().with(c -> {
            c.span = InsightsChoice.Span.DATES;
            c.dates = new InsightsChoice.Days(LocalDate.of(2001, 1, 1), LocalDate.of(2001, 12, 31));
        }));
        for (InsightsSection section : Arrays.asList(InsightsSection.YEAR_AGO, InsightsSection.SHARES,
            InsightsSection.BIGGEST, InsightsSection.NO_SPEND, InsightsSection.FIXED,
            InsightsSection.CURRENCIES)) {
            String text = texts().get(section.key);
            assertTrue(section + ": " + text, text.contains("No expenses in this time."));
            assertFalse(section + ": " + text, text.contains("₹"));
            View chart = card(section).findViewById(R.id.chart);
            assertTrue(section.key, chart == null || !chart.isShown());
        }
    }

    /** CUS-8 in the app itself: a section that was shown before is not read any more. */
    @Test
    public void afterHidingEverything_nothingIsRead() {
        fill(4);
        openAll(new InsightsChoice());
        InsightsData data = ((InsightsFragment) Screens.screen(mActivity)).model().data;
        assertTrue(data.history.hasActiveObservers() && data.rules.hasActiveObservers()
            && data.rates.hasActiveObservers() && data.categories.hasActiveObservers());
        Ui.navigate(Screens.screen(mActivity), InsightsFragmentDirections.openCustomise());
        Screens.settle();
        InsightsLayout.parse("").save(app());
        mActivity.getOnBackPressedDispatcher().onBackPressed();
        Screens.waitUntil(() -> mActivity.findViewById(R.id.none_shown) != null
            && mActivity.findViewById(R.id.none_shown).isShown());
        assertEquals(data, ((InsightsFragment) Screens.screen(mActivity)).model().data);
        assertFalse(data.history.hasActiveObservers());
        assertFalse(data.rules.hasActiveObservers());
        assertFalse(data.occurrencesAfterToday.hasActiveObservers());
        assertFalse(data.rates.hasActiveObservers());
        assertFalse(data.categories.hasActiveObservers());
        assertFalse(data.types.hasActiveObservers());
        assertTrue(data.hasExpenses.hasActiveObservers());
    }

    /** INS-10: the time until the opened tab shows its sections, with 20,000 expenses. */
    @Test
    public void theTabOpensInTime_with20000Expenses() {
        fill(4);
        ExpenseDatabase database = mWorld.database;
        inBackground(() -> {
            Expense like = database.expenseDao().allExpenses().get(0);
            List<Expense> many = new ArrayList<>();
            for (int i = 0; i < 20_000; i++) {
                many.add(new Expense(UUID.randomUUID(), like.groupId, "x",
                    LocalDate.now().minusDays(i % 3_650).atTime(LocalTime.NOON), 100 + i,
                    mWorld.slow.categories.get(i % 12).id, null));
            }
            database.expenseDao().insertExpenses(many);
        });
        openAll(new InsightsChoice()); // the classes of the tab are loaded now
        Screens.close();
        mActivity = Screens.open();
        long start = System.nanoTime();
        Ui.openTab(Screens.screen(mActivity), R.id.nav_insights, null);
        Screens.waitUntil(() -> {
            Screens.settle();
            View charts = mActivity.findViewById(R.id.charts);
            return charts != null && charts.isShown();
        });
        long all = (System.nanoTime() - start) / 1_000_000;
        System.out.println("QA tab with 20,000: shown after " + all + " ms");
        assertTrue(all + " ms", all < 5_000);
    }

    /** The section must say its time in words "or its dates" (design, section 1). */
    @Test
    public void chosenDatesInsideAMonth_areNotCalledAMonth() {
        fill(4);
        LocalDate day = LocalDate.now().minusMonths(1).withDayOfMonth(10);
        openAll(new InsightsChoice().with(c -> {
            c.span = InsightsChoice.Span.DATES;
            c.dates = new InsightsChoice.Days(day, day.plusDays(10));
        }));
        String dates = Ui.formatDateRange(
            ApplicationProvider.getApplicationContext(), day, day.plusDays(10));
        Map<String, String> texts = texts();
        for (String section : new String[] {"months", "categories", "types", "shares",
                "fixed"}) {
            assertFalse(section, texts.get(section).contains("Total of"));
            assertTrue(section + ": " + texts.get(section), texts.get(section).contains(dates));
        }
    }
}
