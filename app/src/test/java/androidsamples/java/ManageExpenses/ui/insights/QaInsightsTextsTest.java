package androidsamples.java.ManageExpenses.ui.insights;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.view.View;
import android.widget.TextView;

import androidx.appcompat.widget.Toolbar;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.UUID;
import java.util.function.Consumer;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.database.BuiltInLabels;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.RecurringRule;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.data.repository.RecurringResult;
import androidsamples.java.ManageExpenses.logic.insights.InsightsChoice;
import androidsamples.java.ManageExpenses.logic.insights.InsightsLayout;
import androidsamples.java.ManageExpenses.logic.insights.InsightsSection;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.NoWork;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.testing.Taps;
import androidsamples.java.ManageExpenses.ui.common.Ui;

/**
 * QA of the sentences in the tab Insights: whether each is true in the situation in which it appears,
 * and what Customise leaves behind when the user returns from it.
 */
@RunWith(AndroidJUnit4.class)
public class QaInsightsTextsTest {
    private static final LocalDate TODAY = LocalDate.now();
    private static final YearMonth NOW = YearMonth.now();

    @Rule public final Screens screens = new Screens();

    private UUID mGroup;
    private MainActivity mActivity;

    @Before
    public void addGroup() {
        NoWork.start(ApplicationProvider.getApplicationContext());
        mGroup = Screens.addGroup("Home");
    }

    private void add(LocalDate date, long amount, int category) {
        Expense expense = new Expense(UUID.randomUUID(), mGroup, "Expense", date.atTime(0, 0),
            amount, BuiltInLabels.CATEGORIES.get(category).id, BuiltInLabels.NEED);
        assertTrue(Await.<Boolean>result(
            done -> ExpenseRepository.getInstance().addExpense(expense, done)));
    }

    private void addRent(LocalDate from) {
        RecurringRule rent = RecurringRule.create("Rent", 20_000_00,
            BuiltInLabels.CATEGORIES.get(3).id, BuiltInLabels.NEED, null, mGroup,
            RecurringRule.Unit.MONTH, 1, from, null);
        Await.<RecurringResult>result(done -> ExpenseRepository.getInstance().addRule(rent, done));
    }

    private void open(String layout, Consumer<InsightsChoice> change) {
        InsightsLayout.parse(layout).save(ApplicationProvider.getApplicationContext());
        new InsightsChoice().with(change).save(ApplicationProvider.getApplicationContext());
        mActivity = Screens.open();
        Ui.openTab(Screens.screen(mActivity), R.id.nav_insights, null);
        waitForTab();
    }

    private void waitForTab() {
        Screens.waitUntil(() -> mActivity.findViewById(R.id.charts) != null
            && (mActivity.findViewById(R.id.charts).isShown()
                || mActivity.findViewById(R.id.none_shown).isShown()));
        Screens.settle();
    }

    private static Consumer<InsightsChoice> dates(LocalDate from, LocalDate until) {
        return choice -> {
            choice.span = InsightsChoice.Span.DATES;
            choice.dates = new InsightsChoice.Days(from, until);
            choice.gridSpan = InsightsChoice.WeekSpan.DATES;
            choice.gridDates = choice.dates;
        };
    }

    /** What a section says in place of its numbers. */
    private String nothing(InsightsSection section) {
        TextView text = mActivity.findViewById(section.viewId).findViewById(R.id.nothing);
        return text.isShown() ? text.getText().toString() : null;
    }

    // True

    @Test
    public void withASingleExpenseOfToday_eachSectionSaysWhatIsMissing() {
        add(TODAY, 500, 1);
        open(QaInsightsTabTest.ALL, choice -> {});
        assertEquals("Needs expenses from more than a year ago.", nothing(InsightsSection.YEAR_AGO));
        assertEquals("Needs three full months of expenses.", nothing(InsightsSection.CHANGES));
        assertEquals("Needs at least 7 days since the first expense.",
            nothing(InsightsSection.CATEGORY_WEEKDAYS));
        assertEquals("Needs at least 7 days since the first expense.",
            nothing(InsightsSection.NO_SPEND));
        assertEquals("No recurring expenses in this time. You can set them up in the settings, "
            + "under Organise.", nothing(InsightsSection.FIXED));
        assertEquals("Everything in this time was in INR.", nothing(InsightsSection.CURRENCIES));
        assertEquals(null, nothing(InsightsSection.SHARES));
        assertEquals(null, nothing(InsightsSection.BIGGEST));
    }

    @Test
    public void withoutExpensesInTheChosenTime_eachSectionSaysSo() {
        add(TODAY.minusYears(3), 500, 1);
        open(QaInsightsTabTest.ALL, dates(TODAY.minusDays(60), TODAY.minusDays(30)));
        for (InsightsSection section : new InsightsSection[] {InsightsSection.YEAR_AGO,
            InsightsSection.SHARES, InsightsSection.BIGGEST, InsightsSection.CATEGORY_WEEKDAYS,
            InsightsSection.NO_SPEND, InsightsSection.CURRENCIES}) {
            assertEquals(section.key, "No expenses in this time.", nothing(section));
        }
    }

    @Test
    public void spentEveryDay_isSaid_andAShortTimeToo() {
        for (int day = 1; day <= 10; day++) add(TODAY.minusDays(day), 500, 1);
        open("no_spend", dates(TODAY.minusDays(10), TODAY.minusDays(1)));
        assertEquals("You spent something every day.", nothing(InsightsSection.NO_SPEND));
        Screens.close();
        open("no_spend", dates(TODAY.minusDays(3), TODAY.minusDays(1)));
        assertEquals("Choose a longer time.", nothing(InsightsSection.NO_SPEND));
    }

    // Not true

    @Test
    public void shares_asMuchCameBackAsWasSpent_isNotMore() {
        add(TODAY, 100_00, 1);
        add(TODAY, -100_00, 1);
        open("shares", choice -> {});
        assertEquals("Nothing to divide: at least as much came back as was spent.",
            nothing(InsightsSection.SHARES));
    }

    /** The switch is on at first, so everybody without recurring expenses reads this. */
    @Test
    public void grid_withoutAnyRecurringExpenses_doesNotSayThatTheListHasSome() {
        add(TODAY.minusDays(20), 100_00, 1);
        open("category_weekdays", choice -> {});
        assertFalse(mActivity.findViewById(R.id.list_has_recurring).isShown());
        Screens.close();
        addRent(TODAY.minusDays(15));
        open("category_weekdays", choice -> {});
        assertTrue(mActivity.findViewById(R.id.list_has_recurring).isShown());
    }

    @Test
    public void onlyRecurring_isNotSaid_ifThereIsAlsoARefund() {
        addRent(TODAY.minusDays(20));
        add(TODAY.minusDays(10), -50_00, 1);
        open("biggest,category_weekdays", choice -> {});
        String reason = "Without recurring expenses, nothing is above zero in this time.";
        assertEquals(reason, nothing(InsightsSection.BIGGEST));
        assertEquals(reason, nothing(InsightsSection.CATEGORY_WEEKDAYS));
    }

    /** Years of expenses, and the user has chosen a weekend. */
    @Test
    public void grid_aShortTime_isNotBlamedOnTheFirstExpense() {
        for (int day = 0; day < 400; day += 5) add(TODAY.minusDays(day), 100_00, 1);
        open("category_weekdays", dates(TODAY.minusDays(12), TODAY.minusDays(9)));
        assertEquals("Choose a longer time.", nothing(InsightsSection.CATEGORY_WEEKDAYS));
    }

    /** Expenses since three years, and the user looks at the first months. */
    @Test
    public void yearAgo_theFirstMonths_areNotBlamedOnMissingOldExpenses() {
        for (int month = 0; month < 36; month++) add(NOW.minusMonths(month).atDay(1), 100_00, 1);
        open("year_ago", dates(NOW.minusMonths(35).atDay(1), NOW.minusMonths(30).atDay(1)));
        assertEquals("No expenses a year before this time.", nothing(InsightsSection.YEAR_AGO));
    }

    // Back from Customise

    private RecyclerView customise() {
        ((Toolbar) mActivity.findViewById(R.id.toolbar)).getMenu()
            .performIdentifierAction(R.id.customise, 0);
        Screens.settle();
        return mActivity.findViewById(R.id.list);
    }

    private View row(RecyclerView list, InsightsSection section) {
        int position = ((SectionAdapter) list.getAdapter()).positionOf(section);
        list.scrollToPosition(position);
        Screens.settle();
        return list.findViewHolderForAdapterPosition(position).itemView;
    }

    private void back() {
        mActivity.getOnBackPressedDispatcher().onBackPressed();
        waitForTab();
    }

    /** UX 1: the place stays if the section at the top is still there, else the tab is at its top. */
    @Test
    public void afterCustomise_theSectionAtTheTopStays_orTheTabIsAtItsTop() {
        for (int day = 0; day < 400; day += 5) add(TODAY.minusDays(day), 100_00, day % 7);
        open(QaInsightsTabTest.ALL, choice -> {});
        View tab = mActivity.findViewById(R.id.charts);
        tab.scrollTo(0, mActivity.findViewById(InsightsSection.SHARES.viewId).getTop() + 11);
        Screens.settle();
        RecyclerView list = customise();
        row(list, InsightsSection.CURRENCIES).findViewById(R.id.hide).performClick();
        Screens.settle();
        mActivity = Screens.recreate();
        mActivity = Screens.restart();
        list = mActivity.findViewById(R.id.list);
        row(list, InsightsSection.BIGGEST).findViewById(R.id.hide).performClick();
        Screens.settle();
        back();
        assertEquals(mActivity.findViewById(InsightsSection.SHARES.viewId).getTop() + 11,
            mActivity.findViewById(R.id.charts).getScrollY());

        list = customise();
        row(list, InsightsSection.SHARES).findViewById(R.id.hide).performClick();
        Screens.settle();
        back();
        assertEquals(0, mActivity.findViewById(R.id.charts).getScrollY());
    }

    /** Another tab in between, then the tab again: Customise is still open, with what was changed. */
    @Test
    public void customise_isStillThere_afterAnotherTab() {
        add(TODAY, 100_00, 1);
        open("months,calendar", choice -> {});
        RecyclerView list = customise();
        row(list, InsightsSection.BIGGEST).performClick();
        Screens.settle();
        Ui.openTab(Screens.screen(mActivity), R.id.nav_search, null);
        Screens.settle();
        Ui.openTab(Screens.screen(mActivity), R.id.nav_insights, null);
        Screens.settle();
        assertTrue(Screens.screen(mActivity) instanceof CustomiseInsightsFragment);
        back();
        assertTrue(mActivity.findViewById(InsightsSection.BIGGEST.viewId).isShown());
    }

    @Test
    public void reset_twiceTapped_asksOnce_andNoChangesNothing() {
        add(TODAY, 100_00, 1);
        open("biggest,calendar", choice -> {});
        customise();
        android.view.Menu menu = ((Toolbar) mActivity.findViewById(R.id.toolbar)).getMenu();
        menu.performIdentifierAction(R.id.reset, 0);
        menu.performIdentifierAction(R.id.reset, 0);
        Screens.settle();
        assertEquals(1, Screens.screen(mActivity).getChildFragmentManager().getFragments().size());
        Taps.dialogOf(Screens.screen(mActivity)).dismiss();
        Screens.settle();
        assertFalse(Taps.hasDialog(Screens.screen(mActivity)));
        assertEquals(InsightsLayout.parse("biggest,calendar"),
            InsightsLayout.load(ApplicationProvider.getApplicationContext()));
    }
}
