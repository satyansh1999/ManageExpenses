package androidsamples.java.ManageExpenses.ui.search;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.content.Context;
import android.os.Looper;
import android.view.View;
import android.widget.ListView;
import android.widget.TextView;

import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.google.android.material.chip.Chip;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.GraphicsMode;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.database.ExpenseDatabase;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.ExpenseItem;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.logic.money.AppCurrency;
import androidsamples.java.ManageExpenses.logic.search.SearchFilter;
import androidsamples.java.ManageExpenses.logic.time.Period;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.testing.Taps;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.expenses.ExpenseAdapter;
import androidsamples.java.ManageExpenses.ui.groups.GroupsFragmentDirections;
import androidsamples.java.ManageExpenses.ui.groups.HomeTotal;
import androidsamples.java.ManageExpenses.ui.theme.ColourTheme;
import androidsamples.java.ManageExpenses.ui.theme.ThemePrefs;

/**
 * What the chips for the date and the amount say, in the tab Search, in a group and behind a total,
 * when the calendar moves on or the app gets another currency. Its clock is set by the tests.
 */
@RunWith(AndroidJUnit4.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class FilterBarTest {
    private static final SearchFilter DECEMBER = SearchFilter.ALL.withDates(
        LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31));

    @Rule public final Screens screens = new Screens();

    private LocalDateTime mNow = LocalDateTime.of(2026, 12, 31, 23, 59, 50);
    private ExpenseRepository mRepository;
    private MainActivity mActivity;
    private UUID mTrip;

    @Before
    public void openApp() {
        Context context = ApplicationProvider.getApplicationContext();
        mRepository = new ExpenseRepository(context,
            ExpenseDatabase.builder(context, null).allowMainThreadQueries().build(), () -> mNow);
        ExpenseRepository.setInstance(mRepository);
        mTrip = Screens.addGroup("Goa trip");
        mActivity = Screens.open();
    }

    // Dates

    @Test
    public void inTheTabSearch_fixedDays_areNeverCalledThisMonth() {
        addExpenses();
        openSearch(DECEMBER);
        waitForTitles("Dinner", "Lunch");
        assertEquals("Dec 1 – 31, 2026", dateChip());
        assertEquals("Between two dates…", chosenDate());
        chooseDate("This month");
        assertEquals("This month", dateChip());
        assertEquals("This month", chosenDate());
        waitForTitles("Dinner", "Lunch");
        // The calendar starts with the days that were shown.
        chooseDate("Between two dates…");
        Taps.confirmDate(screen());
        assertEquals(DECEMBER, filter());
        assertEquals("Dec 1 – 31, 2026", dateChip());
        passMidnight();
        waitForTitles("Dinner", "Lunch");
        assertEquals("Dec 1 – 31, 2026", dateChip());
    }

    @Test
    public void inAGroup_thisMonth_movesOnAtMidnight_withTheTotal() {
        addExpenses();
        openGroup();
        waitForTitles("New year", "Dinner", "Lunch");
        chooseDate("This month");
        waitForTitles("Dinner", "Lunch");
        waitFor("₹1,150.00");
        passMidnight();
        waitForTitles("New year");
        waitFor("₹700.00");
        waitFor("1 of 3 expenses");
        assertEquals("This month", dateChip());
        mActivity = Screens.restart();
        waitForTitles("New year");
        assertEquals("This month", dateChip());
        Screens.leaveAndReturn(() -> mNow = LocalDateTime.of(2027, 2, 1, 8, 0));
        Screens.waitUntil(() -> Taps.find(root(), "Nothing found") != null);
        assertEquals("This month", dateChip());
    }

    /** As before v13: what Home and the charts open has fixed days. */
    @Test
    public void behindATotal_fixedDays_haveTheirNameOfToday() {
        addExpenses();
        Ui.navigate(screen(), GroupsFragmentDirections.openFound(
            HomeTotal.of(HomeTotal.Kind.THIS_MONTH).filter(mNow.toLocalDate())));
        waitForTitles("Dinner", "Lunch");
        assertEquals("This month", dateChip());
        assertEquals("This month", chosenDate());
        passMidnight();
        waitForTitles("Dinner", "Lunch");
        assertEquals("the days stay, and so their name changes", "Last month", dateChip());
        chooseDate("This month");
        waitForTitles("New year");
    }

    // Amounts

    /** Example H. */
    @Test
    public void anAmount_followsTheCurrencyOfTheApp_andComesBack() {
        addExpenses();
        Await.<Boolean>result(done -> mRepository.saveRate("USD", "80", done));
        openSearch(SearchFilter.ALL.withText("n"));
        typeAmounts("800", "1000");
        SearchFilter typed = filter();
        assertEquals("INR", typed.amountCurrency());
        assertEquals("₹800.00 – ₹1,000.00", amountChip());
        waitForTitles("Dinner");

        Await.<Boolean>result(done -> mRepository.changeCurrency("USD", "80", done));
        Screens.waitUntil(() -> amountChip().equals("$10.00 – $12.50"));
        waitForTitles("Dinner");
        // Looking at them, without a change, does not make other amounts of them.
        view(R.id.filter_amount).performClick();
        assertEquals("10.00", sheet(R.id.min).getText().toString());
        assertEquals("12.50", sheet(R.id.max).getText().toString());
        saveSheet();
        assertEquals(typed, filter());

        Await.<Boolean>result(done -> mRepository.changeCurrency("INR", "0.0125", done));
        Screens.waitUntil(() -> amountChip().equals("₹800.00 – ₹1,000.00"));
        assertEquals(typed, filter());

        Await.<Boolean>result(done -> mRepository.changeCurrency("USD", "80", done));
        Screens.waitUntil(() -> amountChip().equals("$10.00 – $12.50"));
        typeAmounts("10", "");
        assertEquals("a new amount is in the new currency",
            SearchFilter.ALL.withText("n").withAmounts(10_00L, null, "USD"), filter());
    }

    @Test
    public void withoutARate_theChipSaysSo_andNothingIsFound() {
        withoutARate("");
        assertEquals("Amount: No rate for INR",
            view(R.id.filter_amount).getContentDescription().toString());
        view(R.id.filter_amount).performClick();
        assertEquals("nobody knows what they are now", "", sheet(R.id.min).getText().toString());
        Taps.dialogOf(screen()).dismiss();
        Screens.settle();
        // With a rate it works at once.
        Await.<Boolean>result(done -> mRepository.saveRate("INR", "0.0125", done));
        waitForTitles("Dinner");
        assertEquals("At least €10.00", amountChip());
    }

    @Test
    public void withoutARate_dark() {
        Screens.close();
        Screens.use(ColourTheme.NAVY, ThemePrefs.Mode.DARK);
        mActivity = Screens.open();
        withoutARate("dark_");
    }

    @Test
    public void withoutARate_inTheLargestFont() {
        Screens.close();
        RuntimeEnvironment.setFontScale(2);
        mActivity = Screens.open();
        withoutARate("large_font_");
    }

    @Test
    public void withoutARate_onItsSide() {
        Screens.close();
        RuntimeEnvironment.setQualifiers(Screens.LANDSCAPE);
        mActivity = Screens.open();
        withoutARate("landscape_");
    }

    /** The app was empty when it got another currency, so nobody had to enter a rate. */
    private void withoutARate(String prefix) {
        openSearch(SearchFilter.ALL.withPeriod(Period.THIS_MONTH));
        typeAmounts("800", "");
        Await.<Boolean>result(done -> mRepository.changeCurrency("EUR", null, done));
        add("Dinner", LocalDate.of(2026, 12, 11), 12_00);
        Screens.waitUntil(() -> amountChip().equals("No rate for INR"));
        waitFor("Nothing found");
        waitFor("There is no rate for INR. Enter it under Settings › Exchange rates, "
            + "or remove the filter.");
        Screens.picture(mActivity, "filter_" + prefix + "no_rate");
    }

    // Helpers

    private void addExpenses() {
        add("Lunch", LocalDate.of(2026, 12, 10), 250_00);
        add("Dinner", LocalDate.of(2026, 12, 11), 900_00);
        add("New year", LocalDate.of(2027, 1, 1), 700_00);
    }

    /** In the currency of the app. */
    private void add(String title, LocalDate day, long amount) {
        Expense expense = new Expense(UUID.randomUUID(), mTrip, title, day.atTime(12, 0), amount)
            .withCurrency(AppCurrency.get(mActivity), null, null);
        assertTrue(Await.<Boolean>result(done -> mRepository.addExpense(expense, done)));
    }

    private void passMidnight() {
        mNow = LocalDateTime.of(2027, 1, 1, 0, 0, 1);
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(11));
    }

    private void openSearch(SearchFilter filter) {
        Ui.openTab(screen(), R.id.nav_search,
            new SearchFragmentArgs.Builder().setFilter(filter).build().toBundle());
        Screens.waitUntil(() -> mActivity.findViewById(R.id.filter_group).isShown());
    }

    private void openGroup() {
        Ui.navigate(screen(), GroupsFragmentDirections.openGroup(mTrip, "Goa trip"));
        Screens.settle();
    }

    private Fragment screen() {
        return Screens.screen(mActivity);
    }

    private View root() {
        return screen().requireView();
    }

    private View view(int id) {
        Screens.settle();
        return root().findViewById(id);
    }

    private SearchFilter filter() {
        return new ViewModelProvider(screen()).get(SearchViewModel.class).getFilter();
    }

    /** Newer phones put thin spaces around the dash. */
    private String dateChip() {
        return ((Chip) view(R.id.filter_date)).getText().toString()
            .replaceAll("[\\u2009\\u202f\\u00a0]", " ");
    }

    private String amountChip() {
        return ((Chip) view(R.id.filter_amount)).getText().toString();
    }

    /** The option that is marked in the question for the date. */
    private String chosenDate() {
        view(R.id.filter_date).performClick();
        ListView options = Taps.options(screen());
        String chosen = (String) options.getItemAtPosition(options.getCheckedItemPosition());
        Taps.dialogOf(screen()).dismiss();
        Screens.settle();
        return chosen;
    }

    private void chooseDate(String choice) {
        view(R.id.filter_date).performClick();
        ListView options = Taps.options(screen());
        for (int i = 0; i < options.getCount(); i++) {
            if (!options.getItemAtPosition(i).equals(choice)) continue;
            Taps.choose(screen(), i);
            return;
        }
        throw new AssertionError(choice);
    }

    private void typeAmounts(String min, String max) {
        view(R.id.filter_amount).performClick();
        sheet(R.id.min).setText(min);
        sheet(R.id.max).setText(max);
        saveSheet();
    }

    private TextView sheet(int id) {
        return Taps.dialogOf(screen()).requireView().findViewById(id);
    }

    private void saveSheet() {
        Taps.dialogOf(screen()).requireView().findViewById(R.id.save).performClick();
        Screens.settle();
    }

    private void waitFor(String text) {
        Screens.waitUntil(() -> Taps.find(root(), text) != null);
    }

    private void waitForTitles(String... titles) {
        RecyclerView list = root().findViewById(R.id.list);
        Screens.waitUntil(() -> {
            List<String> shown = new ArrayList<>();
            if (list.isShown() && list.getAdapter() != null) {
                for (ExpenseItem item : ((ExpenseAdapter) list.getAdapter()).getCurrentList()) {
                    shown.add(item.expense.title);
                }
            }
            return shown.equals(List.of(titles));
        });
    }
}
