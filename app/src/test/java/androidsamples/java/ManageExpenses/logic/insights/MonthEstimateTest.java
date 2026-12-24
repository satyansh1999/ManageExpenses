package androidsamples.java.ManageExpenses.logic.insights;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import androidsamples.java.ManageExpenses.data.model.RecurringOccurrence;
import androidsamples.java.ManageExpenses.data.model.RecurringRule;
import androidsamples.java.ManageExpenses.data.model.RecurringRule.Unit;
import androidsamples.java.ManageExpenses.logic.money.Rates;

/** What the current month will probably cost. Today is Friday, April 10, 2026. */
public class MonthEstimateTest {
    private final List<Spending> mSpending = new ArrayList<>();
    private final List<RecurringRule> mRules = new ArrayList<>();
    private final List<RecurringOccurrence> mRecorded = new ArrayList<>();
    private Rates mRates = Rates.NEW_APP.with("USD", "84.5");
    private LocalDate mToday = day("2026-04-10");

    private static LocalDate day(String date) {
        return LocalDate.parse(date);
    }

    private void add(String date, long amount, boolean recurring) {
        mSpending.add(new Spending(day(date).atTime(23, 59), amount, null, null, recurring));
    }

    private void add(String date, long amount) {
        add(date, amount, false);
    }

    private RecurringRule rule(long amount, Unit unit, String start, String end) {
        RecurringRule rule = RecurringRule.create("Rule", amount, null, null, null, null, unit, 1,
            day(start), end == null ? null : day(end));
        mRules.add(rule);
        return rule;
    }

    private RecurringRule monthly(long amount, String start) {
        return rule(amount, Unit.MONTH, start, null);
    }

    private void replaceLast(RecurringRule rule) {
        mRules.set(mRules.size() - 1, rule);
    }

    private static RecurringRule paused(RecurringRule rule) {
        return rule.with(rule.activeFrom, true, rule.createdAt);
    }

    private MonthEstimate estimate() {
        return MonthEstimate.of(new SpendingHistory(mSpending), mRules, mRecorded, mRates, mToday);
    }

    /** An app that has been in use for longer than this month. */
    private void addEarlierExpense() {
        add("2025-01-05", 100);
    }

    /** That of the specification: 6,000 of other spending, of which 1,500 on the 4th. */
    private void addExample() {
        addEarlierExpense();
        add("2026-04-01", 2_000_000, true); // rent
        add("2026-04-02", 145_000);
        add("2026-04-04", 100_000);
        add("2026-04-04", 50_000);
        add("2026-04-07", 145_000);
        add("2026-04-09", 140_000);
        add("2026-04-10", 20_000);
        add("2026-04-20", 150_000); // dentist
        monthly(2_000_000, "2025-11-01");
        monthly(64_900, "2026-01-15");
        replaceLast(monthly(1_000, "2026-01-25").withCurrency("USD"));
        replaceLast(paused(monthly(500_000, "2026-01-20")));
    }

    @Test
    public void example() {
        addExample();
        MonthEstimate estimate = estimate();
        assertEquals(2_600_000, estimate.spent);
        assertEquals(150_000, estimate.entered);
        assertEquals(149_400, estimate.due);
        assertEquals(50_000, estimate.perDay);
        assertEquals(20, estimate.daysLeft);
        assertEquals(1_000_000, estimate.pace);
        assertTrue(estimate.hasEstimate);
        assertEquals(3_899_400, estimate.total);
        assertEquals(0, estimate.leftOut);
        assertNull(estimate.startsOn);
    }

    // INS-20

    @Test
    public void startsOnTheFifthDay() {
        addEarlierExpense();
        add("2026-04-02", 40_000);
        add("2026-04-20", 7_000);
        monthly(64_900, "2026-01-15");
        mToday = day("2026-04-04");
        MonthEstimate early = estimate();
        assertFalse(early.hasEstimate);
        assertEquals(day("2026-04-05"), early.startsOn);
        assertEquals("the other parts are there", 40_000, early.spent);
        assertEquals(7_000, early.entered);
        assertEquals(64_900, early.due);
        assertEquals(0, early.pace);
        mToday = day("2026-04-05");
        assertTrue(estimate().hasEstimate);
        assertNull(estimate().startsOn);
    }

    @Test
    public void countsFromTheFirstExpenseOfTheApp() {
        add("2026-04-08", 1_000);
        add("2026-04-09", 5_000);
        mToday = day("2026-04-11");
        assertFalse(estimate().hasEstimate);
        assertEquals(day("2026-04-12"), estimate().startsOn);
        mToday = day("2026-04-12");
        MonthEstimate estimate = estimate();
        assertTrue(estimate.hasEstimate);
        assertEquals("1,000 in the four other days", 250, estimate.perDay);
        assertEquals(250 * 18, estimate.pace);
    }

    @Test
    public void neverStarts_ifTheFirstExpenseIsTooLate() {
        add("2026-04-26", 1_000);
        mToday = day("2026-04-28");
        assertEquals(day("2026-04-30"), estimate().startsOn);
        mSpending.clear();
        add("2026-04-27", 1_000);
        assertFalse(estimate().hasEstimate);
        assertNull(estimate().startsOn);
        mToday = day("2026-04-30");
        assertFalse(estimate().hasEstimate);
        assertNull(estimate().startsOn);
    }

    @Test
    public void firstExpenseAfterToday_orNone() {
        add("2026-04-20", 1_000);
        MonthEstimate estimate = estimate();
        assertFalse(estimate.hasEstimate);
        assertEquals(day("2026-04-24"), estimate.startsOn);
        assertEquals(1_000, estimate.entered);
        mSpending.clear();
        assertEquals("deleted a moment ago", 0, estimate().spent);
    }

    @Test
    public void lastDay_isWhatIsSpent() {
        addEarlierExpense();
        add("2026-04-01", 2_000_000, true);
        add("2026-04-30", 12_345);
        add("2026-05-01", 777);
        monthly(64_900, "2026-01-30");
        monthly(64_900, "2026-01-01");
        mToday = day("2026-04-30");
        MonthEstimate estimate = estimate();
        assertTrue(estimate.hasEstimate);
        assertEquals(2_012_345, estimate.total);
        assertEquals(estimate.spent, estimate.total);
        assertEquals(0, estimate.daysLeft);
    }

    // INS-21

    @Test
    public void due_followsTheRulesAndTheRates() {
        addExample();
        assertEquals(149_400, estimate().due);
        mRates = mRates.with("USD", "90");
        assertEquals(64_900 + 90_000, estimate().due);
        mRules.set(1, paused(mRules.get(1)));
        assertEquals(90_000, estimate().due);
        add("2026-04-30", 500);
        assertEquals(150_500, estimate().entered);
    }

    @Test
    public void due_onlyWithinTheDaysOfTheRule() {
        rule(1_000, Unit.MONTH, "2026-01-15", "2026-04-14");
        assertEquals("ends before its next day", 0, estimate().due);
        rule(1_000, Unit.MONTH, "2026-01-15", "2026-04-15");
        assertEquals(1_000, estimate().due);
        mRules.clear();
        rule(1_000, Unit.WEEK, "2026-04-17", null);
        assertEquals("the 17th and the 24th", 2_000, estimate().due);
        RecurringRule active = mRules.get(0);
        replaceLast(active.with(day("2026-04-18"), false, active.createdAt));
        assertEquals("only from the day on which it is active", 1_000, estimate().due);
        mRules.clear();
        rule(10, Unit.DAY, "1990-01-01", null);
        assertEquals("not today", 200, estimate().due);
        mRules.clear();
        monthly(1_000, "2026-01-31");
        assertEquals("the last day of a shorter month", 1_000, estimate().due);
        mRules.clear();
        monthly(1_000, "2026-05-01");
        monthly(1_000, "2026-01-10");
        assertEquals("next month, and today", 0, estimate().due);
    }

    @Test
    public void due_roundsEachExpense() {
        mRates = mRates.with("USD", "0.335");
        replaceLast(rule(1, Unit.WEEK, "2026-04-17", null).withCurrency("USD"));
        assertEquals("0.335 is nothing, twice", 0, estimate().due);
        replaceLast(mRules.get(0).edited("Rule", 2, null, null, null, null, Unit.WEEK, 1,
            day("2026-04-17"), null));
        assertEquals("0.67 is 1, twice", 2, estimate().due);
    }

    @Test
    public void withoutARate_isCountedAndLeftOut() {
        replaceLast(monthly(1_000, "2026-01-25").withCurrency("EUR"));
        replaceLast(monthly(1_000, "2026-01-05").withCurrency("EUR")); // was this month already
        replaceLast(paused(monthly(1_000, "2026-01-25").withCurrency("EUR")));
        monthly(300, "2026-01-25");
        assertEquals(1, estimate().leftOut);
        assertEquals(300, estimate().due);
    }

    // INS-22

    @Test
    public void madeFromAnExpenseOfALaterDay_countsOnce() {
        addEarlierExpense();
        add("2026-04-20", 150_000, true);
        RecurringRule rule = monthly(150_000, "2026-04-20");
        mRecorded.add(new RecurringOccurrence(rule.id, day("2026-04-20"), UUID.randomUUID()));
        MonthEstimate estimate = estimate();
        assertEquals(150_000, estimate.entered);
        assertEquals(0, estimate.due);
        mSpending.remove(1);
        assertEquals("nor again after it was deleted", 0, estimate().due);
        monthly(100, "2026-04-20");
        assertEquals("the record is only for its own rule", 100, estimate().due);
    }

    @Test
    public void refunds_doNotGoOn() {
        addEarlierExpense();
        add("2026-04-02", -50_000);
        add("2026-04-03", 20_000);
        MonthEstimate estimate = estimate();
        assertEquals(-30_000, estimate.spent);
        assertEquals(0, estimate.pace);
        assertEquals(0, estimate.perDay);
        assertEquals(-30_000, estimate.total);
    }

    @Test
    public void aLargePurchase_leavesThePaceAsItIs() {
        addExample();
        add("2026-04-02", 300_000); // now the most expensive day
        MonthEstimate before = estimate();
        add("2026-04-02", 5_000_000);
        MonthEstimate after = estimate();
        assertEquals(before.spent + 5_000_000, after.spent);
        assertEquals(before.pace, after.pace);
        assertEquals(before.total + 5_000_000, after.total);
    }

    @Test
    public void ofEqualDays_onlyOneIsLeftOut() {
        addEarlierExpense();
        add("2026-04-02", 900);
        add("2026-04-03", 900);
        assertEquals(100, estimate().perDay);
        assertEquals(2_000, estimate().pace);
    }

    @Test
    public void pace_isRoundedOnce() {
        addEarlierExpense();
        add("2026-04-02", 900);
        add("2026-04-03", 4);
        assertEquals("0.44", 0, estimate().perDay);
        assertEquals("8.89, not 20 times 0", 9, estimate().pace);
    }

    @Test
    public void recurringExpenses_areNotInThePace() {
        addEarlierExpense();
        add("2026-04-02", 900_000, true);
        add("2026-04-03", 800_000, true);
        assertEquals(0, estimate().pace);
        assertEquals(1_700_000, estimate().spent);
    }
}
