package androidsamples.java.ManageExpenses.ui.insights;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityNodeProvider;
import android.widget.TextView;

import androidx.appcompat.widget.Toolbar;
import androidx.core.util.Pair;
import androidx.core.view.ViewCompat;
import androidx.lifecycle.ViewModelProvider;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.google.android.material.chip.Chip;
import com.google.android.material.datepicker.DateSelector;
import com.google.android.material.datepicker.MaterialDatePicker;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.util.ReflectionHelpers;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Locale;
import java.util.TimeZone;
import java.util.UUID;
import java.util.function.Consumer;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.database.BuiltInLabels;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.data.repository.UndoToken;
import androidsamples.java.ManageExpenses.logic.insights.Insights;
import androidsamples.java.ManageExpenses.logic.insights.InsightsChoice;
import androidsamples.java.ManageExpenses.logic.insights.InsightsLayout;
import androidsamples.java.ManageExpenses.logic.insights.InsightsSection;
import androidsamples.java.ManageExpenses.logic.search.SearchFilter;
import androidsamples.java.ManageExpenses.logic.time.Week;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.testing.Taps;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.search.FoundExpensesFragment;
import androidsamples.java.ManageExpenses.ui.search.SearchViewModel;
import androidsamples.java.ManageExpenses.ui.theme.ThemePrefs;

/** The tab Insights: what the cards say, what is remembered, and the ways to the expenses. */
@RunWith(AndroidJUnit4.class)
public class InsightsScreenTest {
    private static final UUID FOOD = BuiltInLabels.CATEGORIES.get(0).id;
    private static final UUID TRAVEL = BuiltInLabels.CATEGORIES.get(2).id;
    /** November 2024 to February 2025; over, so that the tests do not depend on today. */
    private static final InsightsChoice.Days WINTER =
        new InsightsChoice.Days(LocalDate.of(2024, 11, 1), LocalDate.of(2025, 2, 28));

    @Rule public final Screens screens = new Screens();

    private ExpenseRepository mRepository;
    private UUID mGroup;
    private MainActivity mActivity;

    @Before
    public void addExpenses() {
        mRepository = ExpenseRepository.getInstance();
        mGroup = Screens.addGroup("Home");
        add(LocalDate.of(2024, 11, 30), 10_000, FOOD, BuiltInLabels.NEED);
        add(LocalDate.of(2024, 12, 3), 5_000, FOOD, BuiltInLabels.WANT);
        add(LocalDate.of(2024, 12, 4), 15_000, TRAVEL, BuiltInLabels.NEED);
        add(LocalDate.of(2025, 2, 1), 2_000, null, null);
    }

    @Test
    public void monthThatTheTimeCuts_saysWhichDaysCount() {
        LocalDate from = LocalDate.of(2024, 12, 4);
        open(choice -> choice.dates = new InsightsChoice.Days(from, WINTER.until));
        View chart = view(R.id.months, R.id.chart);
        touch(chart, MotionEvent.ACTION_DOWN, chart.getWidth() * 0.9f);
        touch(chart, MotionEvent.ACTION_MOVE, chart.getWidth() * 0.25f);
        assertEquals("₹150.00", text(R.id.months, R.id.amount));
        assertEquals(Ui.formatDateRange(mActivity, from, LocalDate.of(2024, 12, 31)),
            text(R.id.months, R.id.time));
        touch(chart, MotionEvent.ACTION_MOVE, chart.getWidth() * 0.9f);
        assertEquals("February 2025", text(R.id.months, R.id.time));
    }

    @Test
    public void saysTheTotal_theAverage_andTheMonthBelowTheFinger() {
        open(choice -> {});
        assertEquals("Total of 4 months", text(R.id.months, R.id.time));
        assertEquals("₹320.00", text(R.id.months, R.id.amount));
        assertEquals("Dashed line: average of 4 full months, ₹80.00",
            text(R.id.months, R.id.average));
        View chart = view(R.id.months, R.id.chart);
        float december = chart.getWidth() * 0.45f;
        touch(chart, MotionEvent.ACTION_DOWN, chart.getWidth() * 0.9f);
        touch(chart, MotionEvent.ACTION_MOVE, december);
        assertEquals("December 2024", text(R.id.months, R.id.time));
        assertEquals("₹200.00", text(R.id.months, R.id.amount));
        touch(chart, MotionEvent.ACTION_UP, december);
        assertEquals("Total of 4 months", text(R.id.months, R.id.time));
        assertTrue("still here", Screens.screen(mActivity) instanceof InsightsFragment);
    }

    @Test
    public void talkBack_readsMonthByMonth_andOpensThem() {
        open(choice -> {});
        View chart = view(R.id.types, R.id.chart);
        assertEquals("Total of 4 months: ₹320.00, Need · 78%: ₹250.00, Want · 16%: ₹50.00, "
            + "Not set · 6%: ₹20.00", state(chart));
        chart.performAccessibilityAction(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD, null);
        chart.performAccessibilityAction(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD, null);
        chart.performAccessibilityAction(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD, null);
        assertEquals("December 2024: ₹200.00, Need · 75%: ₹150.00, Want · 25%: ₹50.00, "
            + "Not set · 0%: ₹0.00", state(chart));
        assertEquals("See expenses: December 2024",
            view(R.id.types, R.id.see_expenses).getContentDescription().toString());
        view(R.id.types, R.id.see_expenses).performClick();
        assertFilter(dates(LocalDate.of(2024, 12, 1), LocalDate.of(2024, 12, 31)));
        back();
        assertTrue("the month is still chosen",
            state(view(R.id.types, R.id.chart)).startsWith("December 2024: ₹200.00"));
        assertTrue("only in this chart",
            state(view(R.id.months, R.id.chart)).startsWith("Total of 4 months"));
        // Enter, or a double tap with TalkBack
        view(R.id.types, R.id.chart).performClick();
        assertTrue(state(view(R.id.types, R.id.chart)).startsWith("Total of 4 months"));
        view(R.id.types, R.id.chart).performClick();
        assertTrue(state(view(R.id.types, R.id.chart)).startsWith("February 2025"));
    }

    @Test
    public void selectedMonth_opensWithinTheChosenDays() {
        open(choice -> choice.dates =
            new InsightsChoice.Days(LocalDate.of(2024, 11, 15), LocalDate.of(2025, 2, 10)));
        tap(view(R.id.months, R.id.chart), 0.99f, 0.5f);
        assertTrue("a tap only selects", Screens.screen(mActivity) instanceof InsightsFragment);
        view(R.id.months, R.id.see_expenses).performClick();
        assertFilter(dates(LocalDate.of(2025, 2, 1), LocalDate.of(2025, 2, 10)));
        back();
        tap(view(R.id.months, R.id.chart), 0.01f, 0.5f);
        view(R.id.months, R.id.see_expenses).performClick();
        assertFilter(dates(LocalDate.of(2024, 11, 15), LocalDate.of(2024, 11, 30)));
        back();
        tap(view(R.id.months, R.id.chart), 0.01f, 0.5f); // takes it back
        assertFalse(view(R.id.months, R.id.see_expenses).isShown());
    }

    @Test
    public void tapOnARow_followsThatType_andTheButtonOpensIt() {
        open(choice -> choice.shares = true);
        tap(view(R.id.types, R.id.chart), 0.45f, 0.5f);
        View row = ((ViewGroup) view(R.id.types, R.id.rows)).getChildAt(1);
        row.performClick();
        assertTrue(row.isSelected());
        assertEquals("Want · December 2024", text(R.id.types, R.id.time));
        assertEquals("₹50.00", text(R.id.types, R.id.amount));
        assertTrue(state(view(R.id.types, R.id.chart)).startsWith("Want · December 2024: ₹50.00, "));
        view(R.id.types, R.id.see_expenses).performClick();
        assertFilter(dates(LocalDate.of(2024, 12, 1), LocalDate.of(2024, 12, 31))
            .withTypes(Collections.singleton(BuiltInLabels.WANT)));
        back();
        assertEquals("still both", "Want · December 2024", text(R.id.types, R.id.time));
        ((ViewGroup) view(R.id.types, R.id.rows)).getChildAt(1).performClick();
        assertEquals("only the month", "December 2024", text(R.id.types, R.id.time));
        tap(view(R.id.types, R.id.chart), 0.45f, 0.5f);
        ((ViewGroup) view(R.id.types, R.id.rows)).getChildAt(2).performClick();
        view(R.id.types, R.id.see_expenses).performClick();
        assertFilter(dates(WINTER.from, WINTER.until)
            .withTypes(Collections.singleton(SearchFilter.NOT_SET)));
    }

    @Test
    public void whatIsChosen_staysWhileItIsInTheChart() {
        open(choice -> choice.categories = Arrays.asList(FOOD, TRAVEL));
        tap(view(R.id.categories, R.id.chart), 0.4f, 0.5f);
        ((ViewGroup) view(R.id.categories, R.id.rows)).getChildAt(1).performClick();
        assertEquals("Travel · December 2024", text(R.id.categories, R.id.time));
        view(R.id.categories, R.id.second_way).performClick(); // combined
        Screens.waitUntil(() -> view(R.id.categories, R.id.average).isShown());
        assertEquals("Travel · December 2024", text(R.id.categories, R.id.time));
        mActivity = Screens.recreate();
        waitForCharts();
        assertEquals("Travel · December 2024", text(R.id.categories, R.id.time));
        assertEquals("₹150.00", text(R.id.categories, R.id.amount));

        InsightsViewModel model =
            new ViewModelProvider(Screens.screen(mActivity)).get(InsightsViewModel.class);
        model.change(choice -> choice.dates =
            new InsightsChoice.Days(LocalDate.of(2024, 12, 1), LocalDate.of(2025, 3, 31)));
        waitForText(R.id.months, R.id.amount, "₹220.00");
        assertEquals("at another place", "Travel · December 2024",
            text(R.id.categories, R.id.time));
        model.change(choice -> choice.dates =
            new InsightsChoice.Days(LocalDate.of(2025, 1, 1), LocalDate.of(2025, 3, 31)));
        waitForText(R.id.months, R.id.amount, "₹20.00");
        assertEquals("the month is gone", "Travel · Total of 3 months",
            text(R.id.categories, R.id.time));
        model.change(choice -> {
            choice.dates = WINTER;
            choice.categories = Arrays.asList(FOOD, SearchFilter.NOT_SET);
        });
        waitForText(R.id.categories, R.id.time, "Total of 4 months");
    }

    @Test
    public void aSingleCategory_isNotFollowed() {
        open(choice -> {});
        View row = ((ViewGroup) view(R.id.categories, R.id.rows)).getChildAt(0);
        assertFalse(row.isClickable());
        assertTrue("read as one", row.isFocusable());
    }

    @Test
    public void categories_oneSeveralAndCombined() {
        open(choice -> {});
        assertEquals("Food", text(R.id.categories, R.id.choose)); // the same as Travel, and first
        assertFalse(view(R.id.categories, R.id.first_way).isShown());

        view(R.id.categories, R.id.choose).performClick();
        View sheet = Taps.dialogOf(Screens.screen(mActivity)).requireView();
        for (String name : new String[] {"Travel", "Not set"}) {
            Taps.rowIn(sheet, R.id.choices, name).performClick();
            Screens.settle();
        }
        sheet.findViewById(R.id.done).performClick();
        waitForText(R.id.categories, R.id.choose, "3 categories");
        assertEquals("Total of 4 months: ₹320.00, Food: ₹150.00, Travel: ₹150.00, "
            + "Not set: ₹20.00", state(view(R.id.categories, R.id.chart)));
        assertFalse(view(R.id.categories, R.id.average).isShown());

        view(R.id.categories, R.id.second_way).performClick();
        Screens.waitUntil(() -> view(R.id.categories, R.id.average).isShown());
        assertEquals("Dashed line: average of 4 full months, ₹80.00",
            text(R.id.categories, R.id.average));
        tap(view(R.id.categories, R.id.chart), 0.45f, 0.5f);
        view(R.id.categories, R.id.see_expenses).performClick();
        assertFilter(dates(LocalDate.of(2024, 12, 1), LocalDate.of(2024, 12, 31)).withCategories(
            new HashSet<>(Arrays.asList(FOOD, TRAVEL, SearchFilter.NOT_SET))));
    }

    @Test
    public void deletedCategory_isLeftOut() {
        open(choice -> choice.categories = Arrays.asList(FOOD, TRAVEL));
        assertEquals("2 categories", text(R.id.categories, R.id.choose));
        Await.<Integer>result(done -> mRepository.deleteCategory(TRAVEL, done));
        waitForText(R.id.categories, R.id.choose, "Food");
        Await.<Integer>result(done -> mRepository.deleteCategory(FOOD, done));
        waitForText(R.id.categories, R.id.choose, "Not set");
    }

    @Test
    public void trash_isLeftOut() {
        open(choice -> {});
        Await.<UndoToken>result(done -> mRepository.deleteGroup(mGroup, done));
        Screens.waitUntil(() -> mActivity.findViewById(R.id.empty).isShown());
        assertFalse(mActivity.findViewById(R.id.charts).isShown());
    }

    @Test
    public void choices_areRememberedByTheNextStartOfTheApp() {
        open(choice -> {});
        mActivity.findViewById(R.id.span_twelve_months).performClick();
        waitForText(R.id.months, R.id.nothing, "No expenses in this time.");
        view(R.id.types, R.id.second_way).performClick();
        view(R.id.weekdays, R.id.without_recurring).performClick();
        Taps.choose(Screens.screen(mActivity), view(R.id.weekdays, R.id.duration),
            InsightsChoice.WeekSpan.ALL.ordinal());
        Screens.close();
        openTab();
        assertTrue(((Chip) mActivity.findViewById(R.id.span_twelve_months)).isChecked());
        assertTrue(((Chip) view(R.id.types, R.id.second_way)).isChecked());
        assertFalse(((Chip) view(R.id.types, R.id.first_way)).isChecked());
        assertEquals("All time", text(R.id.weekdays, R.id.duration));
        assertTrue(InsightsChoice.load(app()).withoutRecurring);
    }

    @Test
    public void tapOnTheChosenWay_keepsIt() {
        open(choice -> {});
        view(R.id.types, R.id.first_way).performClick();
        Screens.settle();
        assertTrue(((Chip) view(R.id.types, R.id.first_way)).isChecked());
        assertFalse(((Chip) view(R.id.types, R.id.second_way)).isChecked());
    }

    @Test
    public void dates_areChosenInTheCalendar_alsoAfterARotation() {
        open(choice -> choice.span = InsightsChoice.Span.SIX_MONTHS);
        mActivity.findViewById(R.id.span_dates).performClick();
        Screens.settle();
        assertTrue("until there are dates",
            ((Chip) mActivity.findViewById(R.id.span_six_months)).isChecked());
        mActivity = Screens.recreate();
        pickDates(LocalDate.of(2024, 12, 1), LocalDate.of(2024, 12, 31));
        Screens.waitUntil(() -> "Total of 1 month".equals(text(R.id.months, R.id.time)));
        assertEquals(
            Ui.formatDateRange(mActivity, LocalDate.of(2024, 12, 1), LocalDate.of(2024, 12, 31)),
            ((TextView) mActivity.findViewById(R.id.span_dates)).getText().toString());
        assertTrue(((Chip) mActivity.findViewById(R.id.span_dates)).isChecked());
        assertFalse("no average of one month", view(R.id.months, R.id.average).isShown());

        Taps.choose(Screens.screen(mActivity), view(R.id.weekdays, R.id.duration),
            InsightsChoice.WeekSpan.DATES.ordinal());
        pickDates(LocalDate.of(2024, 12, 2), LocalDate.of(2024, 12, 8));
        waitForText(R.id.weekdays, R.id.duration,
            Ui.formatDateRange(mActivity, LocalDate.of(2024, 12, 2), LocalDate.of(2024, 12, 8)));
        assertEquals("On average ₹40.00 on a weekday and ₹0.00 on a day of the weekend.",
            text(R.id.weekdays, R.id.summary));
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE) // else the texts have no real width
    public void periods_areInOneRow_scrolledToTheChosenOne() {
        RuntimeEnvironment.setFontScale(1.5f);
        open(choice -> choice.span = InsightsChoice.Span.SIX_MONTHS);
        assertEquals(0, scrolled());
        Screens.close();
        open(choice -> {}); // the dates are the last chip
        assertTrue("the chosen one can be seen", isInView(R.id.span_dates));
        assertTrue(scrolled() > 0);
        int row = mActivity.findViewById(R.id.span_six_months).getTop();
        for (InsightsChoice.Span span : InsightsChoice.Span.values()) {
            assertEquals(row, mActivity.findViewById(span.chip).getTop());
        }
        // The user looks at the others. Only another choice moves the row.
        mActivity.findViewById(R.id.spans_scroll).scrollTo(0, 0);
        add(LocalDate.of(2025, 1, 5), 100_000, FOOD, null);
        waitForText(R.id.months, R.id.amount, "₹1,320.00");
        assertEquals(0, scrolled());
        mActivity.findViewById(R.id.span_this_year).performClick();
        Screens.waitUntil(() -> isInView(R.id.span_this_year));
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    public void chipsOfTheCategories_fitIntoOneRow() {
        open(choice -> {
            choice.categories = new ArrayList<>(Collections.singleton(SearchFilter.NOT_SET));
            for (int i = 1; i < Insights.MAX_CATEGORIES; i++) {
                choice.categories.add(BuiltInLabels.CATEGORIES.get(i).id);
            }
        });
        assertEquals(mActivity.getResources().getQuantityString(R.plurals.filter_categories,
            Insights.MAX_CATEGORIES, Insights.MAX_CATEGORIES), text(R.id.categories, R.id.choose));
        View last = view(R.id.categories, R.id.second_way);
        assertTrue(last.isShown());
        assertEquals(view(R.id.categories, R.id.choose).getTop(), last.getTop());
    }

    private int scrolled() {
        Screens.settle();
        return mActivity.findViewById(R.id.spans_scroll).getScrollX();
    }

    private boolean isInView(int chip) {
        View view = mActivity.findViewById(chip);
        int width = mActivity.findViewById(R.id.spans_scroll).getWidth();
        return view.getLeft() >= scrolled() && view.getRight() <= scrolled() + width;
    }

    @Test
    public void calendar_movesByMonth_andShowsTheDayThatIsTapped() {
        mGroup = Screens.addGroup("Now");
        LocalDate first = YearMonth.now().minusMonths(1).atDay(1);
        add(first, 12_345, null, null);
        open(choice -> {});
        view(R.id.calendar, R.id.previous).performClick();
        waitForText(R.id.calendar, R.id.month, Ui.formatMonth(YearMonth.from(first)));
        assertEquals("₹123.45", text(R.id.calendar, R.id.total));
        assertEquals("Most on " + Ui.formatDate(mActivity, first.atTime(12, 0)) + ": ₹123.45",
            text(R.id.calendar, R.id.highest));

        mActivity = Screens.restart();
        waitForText(R.id.calendar, R.id.month, Ui.formatMonth(YearMonth.from(first)));
        View days = view(R.id.calendar, R.id.days);
        AccessibilityNodeProvider nodes = days.getAccessibilityNodeProvider();
        AccessibilityNodeInfo day = nodes.createAccessibilityNodeInfo(1);
        assertNotNull(day);
        assertEquals(Ui.formatDate(mActivity, first.atTime(12, 0)) + ": ₹123.45",
            day.getContentDescription().toString());
        assertEquals("android.widget.Button", day.getClassName().toString());
        assertTrue(day.isClickable());
        nodes.performAction(2, AccessibilityNodeInfo.ACTION_CLICK, null);
        assertEquals("₹0.00", text(R.id.calendar, R.id.total));
        nodes.performAction(1, AccessibilityNodeInfo.ACTION_CLICK, null);
        String date = Ui.formatDate(mActivity, first.atTime(12, 0));
        assertEquals(date, text(R.id.calendar, R.id.month));
        assertEquals("₹123.45", text(R.id.calendar, R.id.total));
        assertTrue(nodes.createAccessibilityNodeInfo(1).isSelected());
        View button = view(R.id.calendar, R.id.see_expenses);
        assertEquals("See expenses: " + date, button.getContentDescription().toString());
        Taps.twice(button);
        assertFilter(dates(first, first));
        back();
        waitForText(R.id.calendar, R.id.month, date);
        // A screen reader can also open them from the day itself.
        nodes = view(R.id.calendar, R.id.days).getAccessibilityNodeProvider();
        nodes.performAction(3, R.id.see_expenses, null);
        assertFilter(dates(first.plusDays(2), first.plusDays(2)));
        back();
        waitForText(R.id.calendar, R.id.month, date);
        nodes = view(R.id.calendar, R.id.days).getAccessibilityNodeProvider();
        nodes.performAction(1, AccessibilityNodeInfo.ACTION_CLICK, null);
        assertEquals("a second tap takes it back", Ui.formatMonth(YearMonth.from(first)),
            text(R.id.calendar, R.id.month));
        assertFalse(view(R.id.calendar, R.id.see_expenses).isShown());
        nodes.performAction(1, AccessibilityNodeInfo.ACTION_CLICK, null);
        view(R.id.calendar, R.id.next).performClick();
        waitForText(R.id.calendar, R.id.month, Ui.formatMonth(YearMonth.now()));
        assertFalse("nothing in the future", view(R.id.calendar, R.id.next).isEnabled());
    }

    @Test
    public void newExpense_andAnotherCurrency_areSeenAtOnce() {
        open(choice -> {});
        add(LocalDate.of(2025, 1, 5), 100_000, FOOD, null);
        waitForText(R.id.months, R.id.amount, "₹1,320.00");
        Await.<Boolean>result(done -> mRepository.changeCurrency("USD", "100", done));
        waitForText(R.id.months, R.id.amount, "$13.20");
    }

    @Test
    public void week_ofDifferentCountries() {
        assertEquals(DayOfWeek.SUNDAY, Week.firstDay(Locale.US));
        assertEquals(DayOfWeek.MONDAY, Week.firstDay(Locale.GERMANY));
        EnumSet<DayOfWeek> usual = EnumSet.of(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY);
        assertEquals(usual, Week.weekend(Locale.US));
        assertEquals("Android says only Sunday", usual, Week.weekend(new Locale("en", "IN")));
        assertEquals(EnumSet.of(DayOfWeek.FRIDAY, DayOfWeek.SATURDAY),
            Week.weekend(new Locale("ar", "EG")));
    }

    @Test
    public void damagedSettings_areIgnored() {
        app().getSharedPreferences(ThemePrefs.FILE, Context.MODE_PRIVATE).edit()
            .putString("insights_span", "dates").putString("insights_from", "2025-02-30")
            .putString("insights_until", "x").putString("insights_week_span", "??").commit();
        InsightsChoice choice = InsightsChoice.load(app());
        assertEquals(InsightsChoice.Span.SIX_MONTHS, choice.span);
        assertEquals(InsightsChoice.WeekSpan.THREE_MONTHS, choice.weekSpan);
    }

    // The frame, and what Customise changes in it

    @Test
    public void afterTheUpdate_theTabIsAsBefore_andSaysThatThereIsMore() {
        open(choice -> {}); // as version 10 has stored them, and no sections
        int last = -1;
        for (int card : new int[] {
            R.id.months, R.id.categories, R.id.types, R.id.calendar, R.id.weekdays}) {
            assertTrue(mActivity.findViewById(card).getTop() > last);
            last = mActivity.findViewById(card).getTop();
        }
        assertEquals("₹320.00", text(R.id.months, R.id.amount));
        View more = mActivity.findViewById(R.id.more_sections);
        assertTrue("at the end", more.getTop() > mActivity.findViewById(R.id.insights_note).getTop());
        assertEquals("9 more sections", text(R.id.more_sections, R.id.title));
        assertNotNull(Taps.find(more, "Choose what this tab shows"));
        assertEquals("android.widget.Button",
            more.createAccessibilityNodeInfo().getClassName().toString());
        Taps.twice(more);
        assertTrue(Screens.screen(mActivity) instanceof CustomiseInsightsFragment);
        back();
        assertTrue("opened once", Screens.screen(mActivity) instanceof InsightsFragment);
    }

    @Test
    public void nothingHidden_noRowAtTheEnd() {
        InsightsLayout all = InsightsLayout.DEFAULT;
        for (InsightsSection section : all.hidden()) all = all.show(section);
        all.save(app());
        open(choice -> {});
        assertEquals(null, mActivity.findViewById(R.id.more_sections));
        assertTrue("the way stays", customise().isVisible());
        arrange("months,types,calendar,weekdays,estimate,year_ago,shares,changes,biggest,"
            + "category_weekdays,no_spend,fixed,currencies");
        assertEquals("1 more section", text(R.id.more_sections, R.id.title));
    }

    @Test
    public void everythingHidden_saysSo_andLeadsToCustomise() {
        InsightsLayout.parse("").save(app());
        new InsightsChoice().save(app());
        mActivity = Screens.open();
        Ui.openTab(Screens.screen(mActivity), R.id.nav_insights, null);
        Screens.settle();
        View none = mActivity.findViewById(R.id.none_shown);
        Screens.waitUntil(none::isShown);
        assertFalse(mActivity.findViewById(R.id.charts).isShown());
        assertFalse(mActivity.findViewById(R.id.spans).isShown());
        assertFalse(mActivity.findViewById(R.id.empty).isShown());
        assertNotNull(Taps.find(none, "No sections are shown"));
        assertTrue(customise().isVisible());
        Taps.find(none, "Customise").performClick();
        assertTrue(Screens.screen(mActivity) instanceof CustomiseInsightsFragment);
        InsightsLayout.DEFAULT.save(app());
        back();
        assertTrue(mActivity.findViewById(R.id.months).isShown());
    }

    @Test
    public void chips_areThereOnlyForSectionsThatFollowThem() {
        InsightsLayout.parse("calendar,weekdays").save(app());
        open(choice -> choice.dates =
            new InsightsChoice.Days(LocalDate.of(2015, 1, 1), LocalDate.of(2025, 2, 28)));
        assertFalse(mActivity.findViewById(R.id.spans).isShown());
        assertFalse("nor the note about 36 months", mActivity.findViewById(R.id.shortened).isShown());
        arrange("calendar,weekdays,shares");
        assertTrue(mActivity.findViewById(R.id.spans).isShown());
        assertTrue(mActivity.findViewById(R.id.shortened).isShown());
        assertTrue("the time from before",
            ((Chip) mActivity.findViewById(R.id.span_dates)).isChecked());
        assertEquals(Ui.formatDateRange(mActivity, LocalDate.of(2015, 1, 1),
            LocalDate.of(2025, 2, 28)),
            ((TextView) mActivity.findViewById(R.id.span_dates)).getText().toString());
    }

    @Test
    public void hidingAndShowing_keepsWhatWasChosenInside() {
        open(choice -> {
            choice.shares = true;
            choice.categories = Arrays.asList(TRAVEL);
        });
        arrange("months,calendar");
        assertEquals(null, mActivity.findViewById(R.id.types));
        arrange("months,calendar,types,categories");
        assertTrue(((Chip) view(R.id.types, R.id.second_way)).isChecked());
        assertEquals("Travel", text(R.id.categories, R.id.choose));
        assertEquals("₹320.00", text(R.id.types, R.id.amount));
    }

    @Test
    public void noExpenses_onlyTheEmptyScreen_whateverIsShown() {
        Await.<UndoToken>result(done -> mRepository.deleteGroup(mGroup, done));
        for (String layout : new String[] {"", "calendar", "months,calendar,biggest"}) {
            InsightsLayout.parse(layout).save(app());
            mActivity = Screens.open();
            Ui.openTab(Screens.screen(mActivity), R.id.nav_insights, null);
            Screens.waitUntil(() -> mActivity.findViewById(R.id.empty).isShown());
            assertFalse(mActivity.findViewById(R.id.charts).isShown());
            assertFalse(mActivity.findViewById(R.id.none_shown).isShown());
            assertFalse("nothing to choose from", customise().isVisible());
            Screens.close();
        }
        // The first expense brings it, without leaving the tab.
        mActivity = Screens.open();
        Ui.openTab(Screens.screen(mActivity), R.id.nav_insights, null);
        Screens.waitUntil(() -> mActivity.findViewById(R.id.empty).isShown());
        mGroup = Screens.addGroup("New");
        add(LocalDate.now(), 500, FOOD, null);
        waitForCharts();
        assertTrue(customise().isVisible());
    }

    @Test
    public void afterCustomise_theSectionAtTheTopIsStillThere() {
        open(choice -> {});
        scrollTo(R.id.calendar, 30);
        arrange("weekdays,calendar,months,categories,types");
        assertEquals(mActivity.findViewById(R.id.calendar).getTop() + 30, scrolledTab());
        // Unchanged, it stays to the pixel, and also after Android has closed the app.
        arrange("weekdays,calendar,months,categories,types");
        assertEquals(mActivity.findViewById(R.id.calendar).getTop() + 30, scrolledTab());
        scrollTo(R.id.months, 10);
        int place = scrolledTab();
        mActivity = Screens.restart();
        waitForCharts();
        assertEquals(place, scrolledTab());
    }

    @Test
    public void afterCustomise_withoutTheSectionAtTheTop_theTabIsAtItsTop() {
        open(choice -> {});
        scrollTo(R.id.categories, 30);
        arrange("months,types,calendar,weekdays");
        assertEquals(0, scrolledTab());
    }

    @Test
    public void processDeathInCustomise_theTabStillFindsItsPlace() {
        open(choice -> {});
        scrollTo(R.id.calendar, 0);
        openCustomise();
        InsightsLayout.parse("calendar,months,categories,types,weekdays").save(app());
        mActivity = Screens.restart();
        back();
        assertEquals(mActivity.findViewById(R.id.calendar).getTop(), scrolledTab());
    }

    @Test
    public void anotherDay_afterTheAppWasInTheBackground() {
        TimeZone zone = TimeZone.getDefault();
        try {
            // The day in these two is never the same.
            TimeZone.setDefault(TimeZone.getTimeZone("Pacific/Pago_Pago"));
            LocalDate before = LocalDate.now();
            mGroup = Screens.addGroup("Now");
            add(before, 1_000, FOOD, null);
            add(before.plusDays(1), 2_000, FOOD, null);
            open(choice -> {
                choice.span = InsightsChoice.Span.SIX_MONTHS;
                choice.weekSpan = InsightsChoice.WeekSpan.FOUR_WEEKS;
            });
            InsightsViewModel model =
                new ViewModelProvider(Screens.screen(mActivity)).get(InsightsViewModel.class);
            assertEquals(before, model.time.getValue().today);
            String range = text(R.id.weekdays, R.id.range);
            Screens.leaveAndReturn(
                () -> TimeZone.setDefault(TimeZone.getTimeZone("Pacific/Kiritimati")));
            assertTrue(LocalDate.now().isAfter(before));
            Screens.waitUntil(() -> !text(R.id.weekdays, R.id.range).equals(range));
            assertEquals(LocalDate.now(), model.time.getValue().today);
        } finally {
            TimeZone.setDefault(zone);
        }
    }

    private MenuItem customise() {
        Screens.settle();
        return ((Toolbar) mActivity.findViewById(R.id.toolbar)).getMenu().findItem(R.id.customise);
    }

    private void openCustomise() {
        ((Toolbar) mActivity.findViewById(R.id.toolbar)).getMenu()
            .performIdentifierAction(R.id.customise, 0);
        Screens.settle();
        assertTrue(Screens.screen(mActivity) instanceof CustomiseInsightsFragment);
    }

    /** Goes to Customise, where the sections get this order, and back. */
    private void arrange(String layout) {
        openCustomise();
        InsightsLayout.parse(layout).save(app());
        back();
    }

    private void scrollTo(int card, int beyond) {
        mActivity.findViewById(R.id.charts)
            .scrollTo(0, mActivity.findViewById(card).getTop() + beyond);
        Screens.settle();
        assertEquals(mActivity.findViewById(card).getTop() + beyond, scrolledTab());
    }

    private int scrolledTab() {
        Screens.settle();
        return mActivity.findViewById(R.id.charts).getScrollY();
    }

    // Helpers

    private static Context app() {
        return ApplicationProvider.getApplicationContext();
    }

    private void add(LocalDate date, long amount, UUID category, UUID type) {
        Boolean saved = Await.result(done -> mRepository.addExpense(new Expense(UUID.randomUUID(),
            mGroup, "Expense", date.atTime(12, 0), amount, category, type), done));
        assertTrue(saved);
    }

    /** @param change of what is shown; at first the winter */
    private void open(Consumer<InsightsChoice> change) {
        new InsightsChoice().with(choice -> {
            choice.span = InsightsChoice.Span.DATES;
            choice.dates = WINTER;
            change.accept(choice);
        }).save(app());
        openTab();
    }

    private void openTab() {
        mActivity = Screens.open();
        Ui.openTab(Screens.screen(mActivity), R.id.nav_insights, null);
        waitForCharts();
    }

    /** From the expenses of a chart. */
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
        Screens.waitUntil(() -> mActivity.findViewById(card) != null
            && ((TextView) view(card, id)).getText().toString().equals(text)
            && view(card, id).isShown());
    }

    private static String state(View chart) {
        Screens.settle();
        return String.valueOf(ViewCompat.getStateDescription(chart));
    }

    private static void touch(View view, int action, float x) {
        touch(view, action, x, view.getHeight() / 2f);
    }

    private static void touch(View view, int action, float x, float y) {
        MotionEvent event = MotionEvent.obtain(0, 0, action, x, y, 0);
        view.dispatchTouchEvent(event);
        event.recycle();
        Screens.settle();
    }

    /** At a part of the width and the height. */
    private static void tap(View view, float x, float y) {
        touch(view, MotionEvent.ACTION_DOWN, view.getWidth() * x, view.getHeight() * y);
        touch(view, MotionEvent.ACTION_UP, view.getWidth() * x, view.getHeight() * y);
    }

    private void pickDates(LocalDate from, LocalDate until) {
        MaterialDatePicker<?> calendar =
            (MaterialDatePicker<?>) Taps.dialogOf(Screens.screen(mActivity));
        DateSelector<Pair<Long, Long>> selector =
            ReflectionHelpers.callInstanceMethod(calendar, "getDateSelector");
        selector.setSelection(new Pair<>(millis(from), millis(until)));
        Taps.confirmDate(Screens.screen(mActivity));
    }

    private static long millis(LocalDate date) {
        return date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli();
    }

    private static SearchFilter dates(LocalDate from, LocalDate until) {
        return SearchFilter.ALL.withDates(from, until);
    }

    private void assertFilter(SearchFilter expected) {
        Screens.settle();
        assertTrue(Screens.screen(mActivity) instanceof FoundExpensesFragment);
        assertEquals(expected, new ViewModelProvider(Screens.screen(mActivity))
            .get(SearchViewModel.class).getFilter());
    }
}
