package io.github.satyanshs.kakei.ui.insights.cards;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.graphics.Rect;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.TextView;

import androidx.annotation.StringRes;
import androidx.core.widget.NestedScrollView;
import androidx.lifecycle.ViewModelProvider;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.google.android.material.materialswitch.MaterialSwitch;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.function.BooleanSupplier;

import io.github.satyanshs.kakei.MainActivity;
import io.github.satyanshs.kakei.R;
import io.github.satyanshs.kakei.data.database.BuiltInLabels;
import io.github.satyanshs.kakei.data.model.Category;
import io.github.satyanshs.kakei.data.model.Expense;
import io.github.satyanshs.kakei.data.model.RecurringRule;
import io.github.satyanshs.kakei.data.model.RecurringRule.Unit;
import io.github.satyanshs.kakei.data.repository.ExpenseRepository;
import io.github.satyanshs.kakei.data.repository.RecurringResult;
import io.github.satyanshs.kakei.data.repository.UndoToken;
import io.github.satyanshs.kakei.logic.insights.InsightsChoice;
import io.github.satyanshs.kakei.logic.insights.InsightsLayout;
import io.github.satyanshs.kakei.logic.insights.InsightsSection;
import io.github.satyanshs.kakei.logic.search.SearchFilter;
import io.github.satyanshs.kakei.testing.Await;
import io.github.satyanshs.kakei.testing.NoWork;
import io.github.satyanshs.kakei.testing.Screens;
import io.github.satyanshs.kakei.testing.Taps;
import io.github.satyanshs.kakei.ui.common.Ui;
import io.github.satyanshs.kakei.ui.editor.ExpenseEditorFragment;
import io.github.satyanshs.kakei.ui.insights.InsightsFragment;
import io.github.satyanshs.kakei.ui.search.FoundExpensesFragment;
import io.github.satyanshs.kakei.ui.search.SearchViewModel;

/** Category shares, What changed, Biggest expenses and Currencies on the screen. */
@RunWith(AndroidJUnit4.class)
public class ListSectionsScreenTest {
    private static final UUID FOOD = BuiltInLabels.CATEGORIES.get(0).id;
    private static final UUID GROCERIES = BuiltInLabels.CATEGORIES.get(1).id;
    private static final UUID TRAVEL = BuiltInLabels.CATEGORIES.get(2).id;
    private static final UUID RENT = BuiltInLabels.CATEGORIES.get(3).id;
    private static final UUID SHOPPING = BuiltInLabels.CATEGORIES.get(5).id;
    /** That of the examples; over, so that the tests do not depend on today. */
    private static final InsightsChoice.Days TIME =
        new InsightsChoice.Days(LocalDate.of(2025, 11, 1), LocalDate.of(2026, 4, 30));

    @Rule public final Screens screens = new Screens();

    private ExpenseRepository mRepository;
    private UUID mGroup;
    private MainActivity mActivity;

    @Before
    public void addGroup() {
        NoWork.start(app()); // a new recurring expense schedules some
        mRepository = ExpenseRepository.getInstance();
        mGroup = Screens.addGroup("Home");
    }

    // Category shares

    @Test
    public void shares_example_andWhatATapOpens() {
        addShares();
        open("shares");
        assertEquals("Total of 6 months", text(R.id.time));
        assertEquals("₹198,000.00", text(R.id.amount));
        assertEquals("Rent · 60% ₹120,000.00|Groceries · 23% ₹45,000.00|Food · 15% ₹30,000.00|"
            + "Shopping -₹2,000.00|Not set · 2% ₹5,000.00", lines(R.id.lines));
        assertEquals("Amounts below zero have no share.", text(R.id.note));
        assertTrue(isShown(R.id.note));
        assertFalse(isShown(R.id.nothing) || isShown(R.id.more));
        assertEquals("no bar without a share", View.GONE,
            line(R.id.lines, 3).findViewById(R.id.bar).getVisibility());

        line(R.id.lines, 4).performClick();
        assertOpened(time().withCategories(Collections.singleton(SearchFilter.NOT_SET)),
            "₹5,000.00");
        back();
        line(R.id.lines, 0).performClick();
        assertOpened(time().withCategories(Collections.singleton(RENT)), "₹120,000.00");
        back();
        view(R.id.total).performClick();
        assertOpened(time(), "₹198,000.00");
    }

    private void addShares() {
        add("Rent", "2025-11-05", 120_000, RENT);
        add("Rice", "2025-12-05", 45_000, GROCERIES);
        add("Lunch", "2026-01-05", 30_000, FOOD);
        add("Shoes", "2026-02-05", -2_000, SHOPPING);
        add("Thing", "2026-04-30", 5_000, null);
        add("Later", "2026-05-01", 9_000, null);
    }

    @Test
    public void shares_longList_opensAndStaysOpen() {
        for (int i = 0; i < 9; i++) {
            add("x", "2026-01-05", 100 + i, BuiltInLabels.CATEGORIES.get(i).id);
        }
        open("shares");
        assertEquals("nine need no button", 9, count(R.id.lines));
        assertFalse(isShown(R.id.more));
        add("x", "2026-01-05", 5, null);
        waitUntil(() -> count(R.id.lines) == 8);
        assertEquals("Show all 10", text(R.id.more));
        view(R.id.more).performClick();
        assertEquals(10, count(R.id.lines));
        assertEquals("Show fewer", text(R.id.more));
        mActivity = Screens.recreate();
        waitForCharts();
        assertEquals(10, count(R.id.lines));
        line(R.id.lines, 9).performClick();
        back();
        assertEquals("also after its expenses", 10, count(R.id.lines));
        mActivity = Screens.restart();
        waitForCharts();
        assertEquals(10, count(R.id.lines));
        view(R.id.more).performClick();
        assertEquals(8, count(R.id.lines));
    }

    @Test
    public void shares_closingTheList_keepsTheButtonOnTheScreen() {
        for (Category category : BuiltInLabels.CATEGORIES) {
            add("x", "2026-01-05", 100, category.id);
        }
        open("shares,biggest");
        view(R.id.more).performClick();
        Screens.settle();
        NestedScrollView charts = mActivity.findViewById(R.id.charts);
        View more = view(R.id.more);
        Rect place = new Rect(0, 0, more.getWidth(), more.getHeight());
        charts.offsetDescendantRectToMyCoords(more, place);
        charts.scrollTo(0, place.top); // the button is at the top of the screen
        Screens.settle();
        assertEquals("far enough down", place.top, charts.getScrollY());
        more.performClick();
        Screens.settle();
        place.set(0, 0, more.getWidth(), more.getHeight());
        charts.offsetDescendantRectToMyCoords(more, place);
        assertTrue(place.top >= charts.getScrollY());
        assertTrue(place.bottom <= charts.getScrollY() + charts.getHeight());
    }

    @Test
    public void shares_nothingToDivide_andNothingAtAll() {
        add("Refund", "2026-01-05", -500, FOOD);
        open("shares");
        assertEquals("Nothing to divide: at least as much came back as was spent.", text(R.id.nothing));
        assertEquals("-₹500.00", text(R.id.amount));
        assertEquals("Food -₹500.00", lines(R.id.lines));
        assertFalse("said already", isShown(R.id.note));
        mActivity.findViewById(R.id.span_six_months).performClick();
        waitUntil(() -> string(R.string.insights_no_expenses).equals(text(R.id.nothing)));
        assertFalse(isShown(R.id.total));
        assertEquals("", lines(R.id.lines));
    }

    // What changed

    /** The month before this one, which is the month that is compared. */
    private static final YearMonth MONTH = YearMonth.now().minusMonths(1);

    private void addIn(int monthsBefore, double amount, UUID category) {
        add("x", MONTH.minusMonths(monthsBefore).atDay(3).toString(), amount, category);
    }

    @Test
    public void changes_namesBothTimes_andSaysWhichWay() {
        addIn(6, 3_000, TRAVEL);
        addIn(0, 8_000, TRAVEL);
        addIn(5, 24_000, SHOPPING);
        addIn(0, 500, SHOPPING);
        addIn(4, 1_500, RENT);
        addIn(0, 700, null);
        addIn(3, -300, FOOD);
        addIn(0, 100, FOOD);
        open("changes");
        assertEquals(string(R.string.insights_changes_range, Ui.formatMonth(MONTH),
            Ui.formatMonthRange(mActivity, MONTH.minusMonths(6), MONTH.minusMonths(1))),
            text(R.id.range));
        assertEquals("Travel +₹7,500.00 ₹8,000.00 instead of ₹500.00 (+1,500%)|"
            + "Not set +₹700.00 ₹700.00 instead of nothing (new)|"
            + "Food +₹150.00 ₹100.00 instead of -₹50.00", lines(R.id.up));
        assertEquals("Shopping -₹3,500.00 ₹500.00 instead of ₹4,000.00 (-88%)|"
            + "Rent -₹250.00 Nothing instead of ₹250.00 (-100%)", lines(R.id.down));
        assertTrue(isShown(R.id.went_up) && isShown(R.id.went_down));
        assertFalse(isShown(R.id.nothing));
        assertEquals("Travel: ₹7,500.00 more. ₹8,000.00 instead of ₹500.00 (+1,500%)",
            line(R.id.up, 0).getContentDescription().toString());
        assertEquals("Rent: ₹250.00 less. Nothing instead of ₹250.00 (-100%)",
            line(R.id.down, 1).getContentDescription().toString());

        line(R.id.up, 0).performClick();
        assertOpened(dates(MONTH.atDay(1), MONTH.atEndOfMonth())
            .withCategories(Collections.singleton(TRAVEL)), "₹8,000.00");
        back();
        // INS-29
        line(R.id.down, 1).performClick();
        assertOpened(dates(MONTH.minusMonths(6).atDay(1), MONTH.atEndOfMonth())
            .withCategories(Collections.singleton(RENT)), "₹1,500.00");
    }

    @Test
    public void changes_tooShort_thenNothingChanged_thenOnlyOneSide() {
        addIn(1, 100, FOOD);
        addIn(0, 100, FOOD);
        open("changes");
        assertEquals("Needs three full months of expenses.", text(R.id.nothing));
        assertFalse(isShown(R.id.range) || isShown(R.id.went_up) || isShown(R.id.went_down));
        addIn(2, 100, FOOD);
        waitUntil(() -> "Nothing changed.".equals(text(R.id.nothing)));
        assertTrue(isShown(R.id.range));
        addIn(0, 50, FOOD);
        waitUntil(() -> count(R.id.up) == 1);
        assertFalse(isShown(R.id.nothing) || isShown(R.id.went_down));
        assertEquals("Food +₹50.00 ₹150.00 instead of ₹100.00 (+50%)", lines(R.id.up));
    }

    // Biggest expenses

    /** The example of the specification, without the rent. */
    private UUID addBiggest() {
        UUID tv = add("TV", "2025-12-24", 45_000, SHOPPING);
        add(new Expense(UUID.randomUUID(), mGroup, "Flight", at("2026-01-10"), 300_00, TRAVEL, null)
            .withCurrency("USD", "84.5", "INR"));
        add("Phone", "2026-02-03", 25_350, SHOPPING);
        add("Dentist", "2026-04-20", 1_500, null);
        add("Refund", "2026-03-03", -10_000, null);
        return tv;
    }

    private void addRent() {
        RecurringRule rent = RecurringRule.create("Rent", 20_000_00, RENT, null, null, mGroup,
            Unit.MONTH, 1, TIME.from, null);
        assertTrue(Await.<RecurringResult>result(c -> mRepository.addRule(rent, c)).added >= 6);
    }

    /** INS-2 (2.5) and INS-31 */
    @Test
    public void biggest_example_withAndWithoutRecurringExpenses() {
        addBiggest();
        addRent();
        open("biggest,weekdays");
        assertEquals(Ui.formatDateRange(mActivity, TIME.from, TIME.until), text(R.id.range));
        assertTrue(switchOf(R.id.insights_biggest).isChecked());
        assertEquals("TV,Phone,Flight,Dentist", titles());
        assertFalse(isShown(R.id.nothing));

        switchOf(R.id.insights_biggest).performClick();
        waitUntil(() -> count(R.id.expenses) == 10);
        assertEquals("TV,Phone,Flight,Rent,Rent,Rent,Rent,Rent,Rent,Dentist", titles());
        assertEquals(Ui.formatDate(mActivity, at("2026-04-01")),
            ((TextView) line(R.id.expenses, 3).findViewById(R.id.date)).getText().toString());
        assertFalse("each section has its own", switchOf(R.id.weekdays).isChecked());

        mActivity = Screens.restart();
        waitForCharts();
        assertFalse("remembered", switchOf(R.id.insights_biggest).isChecked());
        assertEquals(10, count(R.id.expenses));
        assertFalse(InsightsChoice.load(app()).biggestWithoutRecurring);
        assertFalse(InsightsChoice.load(app()).withoutRecurring);
        switchOf(R.id.weekdays).performClick();
        switchOf(R.id.insights_biggest).performClick();
        waitUntil(() -> count(R.id.expenses) == 4);
        assertTrue(InsightsChoice.load(app()).withoutRecurring);
    }

    @Test
    public void biggest_theirNumberCanBeChosen_andIsRemembered() {
        for (int i = 1; i <= 12; i++) add("E" + i, "2026-02-03", i * 100, null);
        open("biggest");
        assertEquals("Top 10", text(R.id.biggest_count));
        assertEquals(10, count(R.id.expenses));
        Taps.choose(Screens.screen(mActivity), mActivity.findViewById(R.id.biggest_count), 0);
        waitUntil(() -> count(R.id.expenses) == 5);
        assertEquals("E12,E11,E10,E9,E8", titles());
        mActivity = Screens.restart();
        waitForCharts();
        assertEquals("Top 5", text(R.id.biggest_count));
        Taps.choose(Screens.screen(mActivity), mActivity.findViewById(R.id.biggest_count), 2);
        waitUntil(() -> count(R.id.expenses) == 12);
    }

    @Test
    public void biggest_rowsSayWhatTheySayInEveryList() {
        add(new Expense(UUID.randomUUID(), mGroup, "Flight", at("2026-01-10"), 300_00, TRAVEL,
            BuiltInLabels.WANT).withCurrency("USD", "84.5", "INR"));
        add("Phone", "2026-02-03", 100, null);
        open("biggest");
        View flight = line(R.id.expenses, 0);
        assertEquals("$300.00\n₹25,350.00", textIn(flight, R.id.amount));
        assertEquals(Ui.formatDate(mActivity, at("2026-01-10")), textIn(flight, R.id.date));
        assertEquals("Travel · ●\u00A0Want", textIn(flight, R.id.labels));
        assertEquals("Travel, Want",
            flight.findViewById(R.id.labels).getContentDescription().toString());
        assertEquals(View.GONE,
            line(R.id.expenses, 1).findViewById(R.id.labels).getVisibility());
        assertTrue("no card around it", !(flight instanceof
            com.google.android.material.card.MaterialCardView) && flight.getBackground() != null);
        AccessibilityNodeInfo node = flight.createAccessibilityNodeInfo();
        assertTrue(node.isClickable() && node.isFocusable());
        assertFalse(node.isLongClickable() || node.isCheckable());
        CharSequence action = null;
        for (AccessibilityNodeInfo.AccessibilityAction each : node.getActionList()) {
            if (each.getId() == AccessibilityNodeInfo.ACTION_CLICK) action = each.getLabel();
        }
        assertEquals(string(R.string.edit_expense), String.valueOf(action));
    }

    /** INS-30 */
    @Test
    public void biggest_tapEditsTheExpense_andTheListFollows() {
        UUID tv = addBiggest();
        open("biggest");
        line(R.id.expenses, 0).performClick();
        View editor = Screens.screen(mActivity).requireView();
        assertTrue(Screens.screen(mActivity) instanceof ExpenseEditorFragment);
        TextView amount = editor.findViewById(R.id.amount);
        waitUntil(() -> amount.getText().toString().startsWith("45000"));
        amount.setText("2000");
        editor.findViewById(R.id.save).performClick();
        waitUntil(() -> "Phone,Flight,TV,Dentist".equals(titles()));
        assertTrue(Screens.screen(mActivity) instanceof InsightsFragment);
        Await.<UndoToken>result(
            c -> mRepository.deleteExpenses(Collections.singletonList(tv), c));
        waitUntil(() -> "Phone,Flight,Dentist".equals(titles()));
    }

    @Test
    public void biggest_saysWhyThereAreNone() {
        add("Refund", "2026-03-03", -10_000, null);
        open("biggest");
        assertNothing(R.string.insights_none_above_zero);
        addRent();
        waitUntil(() -> string(R.string.insights_only_recurring).equals(text(R.id.nothing)));
        assertNothing(R.string.insights_only_recurring);
        switchOf(R.id.insights_biggest).performClick();
        waitUntil(() -> count(R.id.expenses) == 6);
        assertFalse(isShown(R.id.nothing));

        new InsightsChoice().with(choice -> {
            choice.span = InsightsChoice.Span.DATES;
            choice.dates = new InsightsChoice.Days(
                LocalDate.of(2020, 1, 1), LocalDate.of(2020, 2, 1));
        }).save(app());
        Screens.close();
        openTab();
        assertNothing(R.string.insights_no_expenses);
    }

    private void assertNothing(@StringRes int text) {
        assertEquals(string(text), text(R.id.nothing));
        assertTrue(isShown(R.id.nothing));
        assertEquals(0, count(R.id.expenses));
        assertTrue("it can be the reason", isShown(R.id.without_recurring));
    }

    // Currencies

    @Test
    public void currencies_example_andWhatATapOpens() {
        addCurrencies();
        open("currencies");
        assertEquals("Total of 6 months", text(R.id.time));
        assertEquals("₹181,950.00", text(R.id.amount));
        assertFalse(view(R.id.total).isClickable());
        assertEquals("INR · 80% ₹150,000.00 1 expense|"
            + "USD · 18% $400.00 Worth ₹33,650.00 · 2 expenses|"
            + "JPY · 2% ¥5,000 Worth ₹2,800.00 · 1 expense|"
            + "EUR -€50.00 Worth -₹4,500.00 · 1 expense", lines(R.id.lines));
        assertTrue(isShown(R.id.note));
        line(R.id.lines, 1).performClick();
        assertOpened(time().withCurrencies(Collections.singleton("USD")), "₹33,650.00");
    }

    private void addCurrencies() {
        add("Rice", "2026-01-05", 150_000, null);
        add(foreign(300, "USD", "84.5"));
        add(foreign(100, "USD", "83"));
        add(foreign(5_000, "JPY", "0.56"));
        add(foreign(-50, "EUR", "90"));
    }

    private Expense foreign(long amount, String currency, String rate) {
        return new Expense(UUID.randomUUID(), mGroup, "x", at("2026-02-05"), amount * 100)
            .withCurrency(currency, rate, "INR");
    }

    /** INS-35, and INS-5 for Biggest expenses and Currencies */
    @Test
    public void mainCurrency_isASentence_untilItIsAnother() {
        add("Rice", "2026-01-05", 1_000, null);
        open("currencies,biggest,shares,changes");
        waitUntil(() -> "Everything in this time was in INR.".equals(text(R.id.nothing)));
        assertFalse(isShown(R.id.total) || isShown(R.id.note));
        assertEquals(0, count(R.id.lines));
        Await.<Boolean>result(done -> mRepository.changeCurrency("USD", "100", done));
        waitUntil(() -> count(R.id.lines) == 1);
        assertEquals("INR · 100% ₹1,000.00 Worth $10.00 · 1 expense", lines(R.id.lines));
        assertEquals("$10.00", text(R.id.amount));
        View biggest = mActivity.findViewById(R.id.insights_biggest);
        Screens.waitUntil(() -> "₹1,000.00\n$10.00".equals(textIn(biggest, R.id.amount)));
        View shares = mActivity.findViewById(R.id.insights_shares);
        Screens.waitUntil(() -> "$10.00".equals(textIn(shares, R.id.amount)));
    }

    @Test
    public void currencies_nothingInThisTime() {
        add("Rice", "2020-01-05", 1_000, null);
        open("currencies");
        assertEquals(string(R.string.insights_no_expenses), text(R.id.nothing));
        assertFalse(isShown(R.id.total));
    }

    // Helpers

    private static Context app() {
        return ApplicationProvider.getApplicationContext();
    }

    private static LocalDateTime at(String date) {
        return LocalDate.parse(date).atTime(12, 0);
    }

    private UUID add(String title, String date, double amount, UUID category) {
        return add(new Expense(UUID.randomUUID(), mGroup, title, at(date), Math.round(amount * 100),
            category, null));
    }

    private UUID add(Expense expense) {
        assertTrue(Await.<Boolean>result(c -> mRepository.addExpense(expense, c)));
        return expense.id;
    }

    private String mCard;

    /** Opens the tab with these sections. The helpers below are about the first of them. */
    private void open(String sections) {
        InsightsLayout.parse(sections).save(app());
        mCard = sections.split(",")[0];
        new InsightsChoice().with(choice -> {
            choice.span = InsightsChoice.Span.DATES;
            choice.dates = TIME;
        }).save(app());
        openTab();
    }

    private void openTab() {
        mActivity = Screens.open();
        Ui.openTab(Screens.screen(mActivity), R.id.nav_insights, null);
        waitForCharts();
    }

    private void waitForCharts() {
        Screens.waitUntil(() -> mActivity.findViewById(R.id.charts) != null
            && mActivity.findViewById(R.id.charts).isShown());
        Screens.settle();
    }

    private void waitUntil(BooleanSupplier condition) {
        Screens.waitUntil(condition);
    }

    private void back() {
        mActivity.getOnBackPressedDispatcher().onBackPressed();
        waitForCharts();
    }

    private <T extends View> T view(int id) {
        return mActivity.findViewById(InsightsSection.of(mCard).viewId).findViewById(id);
    }

    private MaterialSwitch switchOf(int card) {
        return mActivity.findViewById(card).findViewById(R.id.without_recurring);
    }

    private boolean isShown(int id) {
        return view(id).isShown();
    }

    private String text(int id) {
        return ((TextView) view(id)).getText().toString();
    }

    private static String textIn(View parent, int id) {
        TextView view = parent.findViewById(id);
        return view == null ? null : view.getText().toString();
    }

    private String string(@StringRes int id, Object... arguments) {
        return mActivity.getString(id, arguments);
    }

    private int count(int list) {
        return ((ViewGroup) view(list)).getChildCount();
    }

    private View line(int list, int index) {
        return ((ViewGroup) view(list)).getChildAt(index);
    }

    /** Name, amount and detail of each line. */
    private String lines(int list) {
        List<String> lines = new ArrayList<>();
        for (int i = 0; i < count(list); i++) {
            String text = textIn(line(list, i), R.id.name) + " " + textIn(line(list, i), R.id.amount);
            View detail = line(list, i).findViewById(R.id.detail);
            lines.add(detail.getVisibility() == View.GONE ? text
                : text + " " + textIn(line(list, i), R.id.detail));
        }
        return TextUtils.join("|", lines);
    }

    private String titles() {
        List<String> titles = new ArrayList<>();
        for (int i = 0; i < count(R.id.expenses); i++) {
            titles.add(textIn(line(R.id.expenses, i), R.id.title));
        }
        return String.join(",", titles);
    }

    private static SearchFilter dates(LocalDate from, LocalDate until) {
        return SearchFilter.ALL.withDates(from, until);
    }

    private static SearchFilter time() {
        return dates(TIME.from, TIME.until);
    }

    /** INS-8: with the total that was tapped. */
    private void assertOpened(SearchFilter expected, String total) {
        Screens.settle();
        assertTrue(Screens.screen(mActivity) instanceof FoundExpensesFragment);
        SearchViewModel model =
            new ViewModelProvider(Screens.screen(mActivity)).get(SearchViewModel.class);
        assertEquals(expected, model.getFilter());
        View root = Screens.screen(mActivity).requireView();
        Screens.waitUntil(() -> Taps.find(root, total) != null);
    }
}
