package androidsamples.java.ManageExpenses.logic.money;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import androidsamples.java.ManageExpenses.data.model.RecurringItem;
import androidsamples.java.ManageExpenses.data.model.RecurringRule;
import androidsamples.java.ManageExpenses.data.model.RecurringRule.Unit;

/** What recurring expenses cost in an average month. */
public class RecurringCostTest {
    private static final LocalDate TODAY = LocalDate.of(2026, 3, 10);

    private final List<RecurringItem> mItems = new ArrayList<>();
    private Rates mRates = Rates.NEW_APP;

    private void add(RecurringRule rule) {
        mItems.add(new RecurringItem(rule, null, false, null, null, null, null));
    }

    private static RecurringRule rule(long minor, Unit unit, int every) {
        return RecurringRule.create("Rent", minor, null, null, null, null, unit, every,
            TODAY.minusYears(1), null);
    }

    private void assertCost(long minor, int counted, int leftOut) {
        RecurringCost cost = RecurringCost.of(mItems, mRates, TODAY);
        assertEquals(minor, cost.monthlyMinor);
        assertEquals(counted, cost.counted);
        assertEquals(leftOut, cost.leftOut);
    }

    @Test
    public void nothing() {
        assertCost(0, 0, 0);
    }

    @Test
    public void everyUnit() {
        add(rule(1200, Unit.DAY, 1));
        assertCost(36_500, 1, 0); // 365 / 12
        mItems.clear();
        add(rule(1200, Unit.WEEK, 1));
        assertCost(5200, 1, 0); // 52 / 12
        mItems.clear();
        add(rule(1200, Unit.MONTH, 1));
        assertCost(1200, 1, 0);
        mItems.clear();
        add(rule(1200, Unit.YEAR, 1));
        assertCost(100, 1, 0);
    }

    @Test
    public void everyFewUnits_costsLess() {
        add(rule(1200, Unit.DAY, 10));
        add(rule(1200, Unit.WEEK, 2));
        add(rule(1200, Unit.MONTH, 3));
        add(rule(1200, Unit.YEAR, 2));
        assertCost(3650 + 2600 + 400 + 50, 4, 0);
    }

    @Test
    public void isRoundedOnlyAtTheEnd() {
        for (int i = 0; i < 3; i++) add(rule(100, Unit.MONTH, 3));
        assertCost(100, 3, 0); // and not 3 * 33
        mItems.clear();
        add(rule(6, Unit.YEAR, 1));
        assertCost(1, 1, 0); // half up
    }

    @Test
    public void onlyRulesThatGoOn() {
        RecurringRule rule = rule(1200, Unit.MONTH, 1);
        add(rule.with(TODAY, true, rule.createdAt));
        add(RecurringRule.create("Gym", 1200, null, null, null, null, Unit.MONTH, 1,
            TODAY.minusYears(1), TODAY));
        assertCost(0, 0, 0);
        add(RecurringRule.create("Course", 1200, null, null, null, null, Unit.MONTH, 1,
            TODAY.plusDays(5), null)); // starts soon
        assertCost(1200, 1, 0);
    }

    @Test
    public void moneyThatComesBack_isTakenOff() {
        add(rule(1200, Unit.MONTH, 1));
        add(rule(-2000, Unit.MONTH, 1));
        assertCost(-800, 2, 0);
    }

    @Test
    public void otherCurrencies_areConverted_orLeftOut() {
        add(rule(1200, Unit.MONTH, 1));
        add(rule(1000, Unit.MONTH, 1).withCurrency("USD"));
        add(rule(1000, Unit.MONTH, 1).withCurrency("EUR"));
        assertCost(1200, 1, 2);
        mRates = mRates.with("USD", "84.5");
        assertCost(1200 + 84_500, 2, 1);
        RecurringRule paused = rule(1000, Unit.MONTH, 1).withCurrency("EUR");
        add(paused.with(TODAY, true, paused.createdAt));
        assertCost(1200 + 84_500, 2, 1);
    }

    @Test
    public void staysWithinWhatTheAppCanShow() {
        mRates = mRates.with("USD", Rates.MAX.toPlainString());
        add(rule(Money.MAX_MINOR, Unit.DAY, 1).withCurrency("USD"));
        assertCost(Money.MAX_STORED_MINOR, 1, 0);
        mItems.clear();
        add(rule(-Money.MAX_MINOR, Unit.DAY, 1).withCurrency("USD"));
        assertCost(-Money.MAX_STORED_MINOR, 1, 0);
    }
}
