package androidsamples.java.ManageExpenses.ui.insights.cards;

import static org.junit.Assert.assertTrue;

import android.view.View;
import android.view.ViewGroup;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.google.android.material.color.MaterialColors;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.GraphicsMode;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.UUID;
import java.util.function.Consumer;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.database.BuiltInLabels;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.RecurringRule;
import androidsamples.java.ManageExpenses.data.model.RecurringRule.Unit;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.data.repository.RecurringResult;
import androidsamples.java.ManageExpenses.logic.insights.InsightsChoice;
import androidsamples.java.ManageExpenses.logic.insights.InsightsLayout;
import androidsamples.java.ManageExpenses.logic.money.Money;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.NoWork;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.theme.ColourTheme;
import androidsamples.java.ManageExpenses.ui.theme.ThemePrefs;

/**
 * Draws Category shares, What changed, Biggest expenses and Currencies to
 * app/build/screens/lists_*.png; see ScreenPicturesTest.
 */
@RunWith(AndroidJUnit4.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ListSectionsPicturesTest {
    private static final YearMonth MONTH = YearMonth.now().minusMonths(1);

    @Rule public final Screens screens = new Screens();

    private UUID mGroup;
    private MainActivity mActivity;

    @Before
    public void addGroup() {
        NoWork.start(RuntimeEnvironment.getApplication()); // a new recurring expense schedules some
        mGroup = Screens.addGroup("Home");
    }

    private Expense expense(String title, LocalDate date, long amount, int category, UUID type) {
        return new Expense(UUID.randomUUID(), mGroup, title, date.atTime(12, 0), amount * 100,
            category < 0 ? null : BuiltInLabels.CATEGORIES.get(category).id, type);
    }

    private void add(Expense expense) {
        assertTrue(Await.<Boolean>result(
            c -> ExpenseRepository.getInstance().addExpense(expense, c)));
    }

    private void add(int monthsBefore, long amount, int category) {
        add(expense("Expense", MONTH.minusMonths(monthsBefore).atDay(5), amount, category,
            BuiltInLabels.NEED));
    }

    /** All categories, foreign currencies, refunds, and a rent every month. */
    private void addMuch() {
        for (int category = 0; category < 11; category++) {
            add(4, 1_000 + category * 700, category);
            add(2, 9_000 - category * 650, category);
            add(0, (category * 7 % 5) * 1_900, category);
        }
        add(0, 700, -1);
        add(1, -2_000, 5);
        add(expense("Television for the living room, with a stand and cables",
            MONTH.minusMonths(1).atDay(24), 45_000, 5, BuiltInLabels.WANT));
        add(expense("Flight", MONTH.atDay(10), 300, 2, BuiltInLabels.WANT)
            .withCurrency("USD", "84.5", "INR").withNote("Window seat"));
        add(expense("Museum", MONTH.atDay(12), 5_000, 7, null).withCurrency("JPY", "0.56", "INR"));
        add(expense("Deposit back", MONTH.atDay(13), -50, 2, null)
            .withCurrency("EUR", "90", "INR"));
        RecurringRule rent = RecurringRule.create("Rent", 20_000_00,
            BuiltInLabels.CATEGORIES.get(3).id, BuiltInLabels.NEED, null, mGroup, Unit.MONTH, 1,
            MONTH.minusMonths(4).atDay(1), null);
        Await.<RecurringResult>result(c -> ExpenseRepository.getInstance().addRule(rent, c));
    }

    @Test
    public void light() {
        addMuch();
        whole("light", choice -> choice.biggestWithoutRecurring = false);
        mActivity.findViewById(R.id.insights_shares).findViewById(R.id.more).performClick();
        save("light_all");
    }

    @Test
    public void dark() {
        addMuch();
        Screens.use(ColourTheme.DRACULA, ThemePrefs.Mode.DARK);
        whole("dark", choice -> {});
    }

    @Test
    public void largestFont() {
        addMuch();
        RuntimeEnvironment.setFontScale(2);
        whole("large_font", choice -> choice.biggestWithoutRecurring = false);
    }

    @Test
    public void landscape() {
        addMuch();
        RuntimeEnvironment.setQualifiers(Screens.LANDSCAPE);
        whole("landscape", choice -> {});
    }

    @Test
    public void tooLittle_onlyOneCurrency_andBelowZero() {
        add(expense("Rice", LocalDate.now().withDayOfMonth(1), 120, 1, null));
        whole("little", choice -> {});
        Screens.close();
        add(1, -500, 1);
        add(2, -300, -1);
        whole("below_zero", choice -> {});
        Screens.close();
        whole("no_expenses", choice -> {
            choice.span = InsightsChoice.Span.DATES;
            choice.dates = new InsightsChoice.Days(
                LocalDate.of(2020, 1, 1), LocalDate.of(2020, 4, 4));
        });
    }

    @Test
    public void difficultAmounts() {
        add(3, Money.MAX_STORED_MINOR / 400, 0);
        add(0, 1, 0);
        add(0, 9_000_000_000L, 5);
        add(1, -9_000_000_000L, 2);
        add(expense("Dinar", MONTH.atDay(5), 123_456_789, 2, null)
            .withCurrency("KWD", "275.5", "INR"));
        whole("difficult", choice -> {});
        Screens.close();
        RuntimeEnvironment.setFontScale(2);
        whole("difficult_large_font", choice -> {});
    }

    private void whole(String name, Consumer<InsightsChoice> change) {
        InsightsLayout.parse("shares,changes,biggest,currencies")
            .save(RuntimeEnvironment.getApplication());
        new InsightsChoice().with(change).save(RuntimeEnvironment.getApplication());
        mActivity = Screens.open();
        Ui.openTab(Screens.screen(mActivity), R.id.nav_insights, null);
        Screens.waitUntil(() -> mActivity.findViewById(R.id.charts).isShown());
        save(name);
    }

    private void save(String name) {
        Screens.settle();
        View all = ((ViewGroup) mActivity.findViewById(R.id.charts)).getChildAt(0);
        all.setBackgroundColor(
            MaterialColors.getColor(all, com.google.android.material.R.attr.colorSurface));
        Screens.picture(all, Math.round(all.getWidth()
            / all.getResources().getDisplayMetrics().density), "lists_" + name);
    }
}
