package androidsamples.java.ManageExpenses.data.repository;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.time.LocalDate;
import java.util.UUID;

import androidsamples.java.ManageExpenses.data.model.Category;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.RecurringRule;
import androidsamples.java.ManageExpenses.logic.insights.InsightsSection;
import androidsamples.java.ManageExpenses.testing.QaSlowNumbers;
import androidsamples.java.ManageExpenses.testing.QaWorld;

/** INS-2 and INS-20 to INS-35 with the numbers that the product specification gives. */
@RunWith(AndroidJUnit4.class)
public class QaExamplesTest {
    private QaWorld mWorld;

    @Before
    public void open() {
        mWorld = new QaWorld(1);
        mWorld.start("2026-04-10");
    }

    @After
    public void close() {
        mWorld.database.close();
    }

    private void again(String today) {
        mWorld.database.close();
        mWorld = new QaWorld(1);
        mWorld.start(today);
    }

    private UUID category(String name) {
        for (Category each : mWorld.slow.categories) if (each.name.equals(name)) return each.id;
        throw new AssertionError(name);
    }

    private void today(String today) {
        mWorld.slow.today = LocalDate.parse(today);
    }

    /** @param expected with the names of categories in place of their ids */
    private void assertText(InsightsSection section, String expected) {
        String text = mWorld.text(section);
        for (Category each : mWorld.slow.categories) text = text.replace(each.id.toString(), each.name);
        assertEquals(expected, text);
    }

    // 2.1

    private void addEstimate() {
        mWorld.add("2025-12-01", 10, "Food", false);
        RecurringRule rent = mWorld.addRule(20_000, "INR", RecurringRule.Unit.MONTH, "2026-04-01", null, false);
        Expense paid = mWorld.add("2026-04-01", 20_000, "Rent", false);
        mWorld.slow.rows.get(1).recurring = true;
        mWorld.record(rent.id, "2026-04-01", paid.id);
        mWorld.add("2026-04-04", 1_500, "Shopping", false);
        for (int day = 5; day <= 8; day++) mWorld.add("2026-04-0" + day, 1_100, "Food", false);
        mWorld.add("2026-04-10", 100, "Food", false);
        mWorld.add("2026-04-20", 1_500, "Health", false);
        mWorld.addRule(649, "INR", RecurringRule.Unit.MONTH, "2026-01-15", null, false);
        mWorld.addRule(10, "USD", RecurringRule.Unit.MONTH, "2026-01-25", null, false);
        mWorld.addRule(5_000, "INR", RecurringRule.Unit.MONTH, "2026-01-20", null, true);
    }

    @Test
    public void estimate() {
        addEstimate();
        assertText(InsightsSection.ESTIMATE, "spent 2600000 entered 150000 due 149400 left out 0"
            + " a day 50000 days 20 pace 1000000 total 3899400");
        // INS-22: another 50,000 on the most expensive day.
        mWorld.add("2026-04-04", 50_000, "Shopping", false);
        assertText(InsightsSection.ESTIMATE, "spent 7600000 entered 150000 due 149400 left out 0"
            + " a day 50000 days 20 pace 1000000 total 8899400");
    }

    /** INS-20 */
    @Test
    public void estimate_startsOnTheFifthDay_andEndsWithWhatIsSpent() {
        addEstimate();
        today("2026-04-04");
        assertText(InsightsSection.ESTIMATE,
            "spent 2150000 entered 600000 due 149400 left out 0 starts 2026-04-05");
        today("2026-04-05");
        assertTrue(mWorld.text(InsightsSection.ESTIMATE).contains(" total "));
        today("2026-04-30");
        assertText(InsightsSection.ESTIMATE,
            "spent 2750000 entered 0 due 0 left out 0 a day 20690 days 0 pace 0 total 2750000");
        again("2026-04-11");
        mWorld.add("2026-04-08", 100, "Food", false);
        assertText(InsightsSection.ESTIMATE, "spent 10000 entered 0 due 0 left out 0 starts 2026-04-12");
        today("2026-04-12");
        assertText(InsightsSection.ESTIMATE,
            "spent 10000 entered 0 due 0 left out 0 a day 0 days 18 pace 0 total 10000");
    }

    /** INS-21 and INS-22 */
    @Test
    public void estimate_recurring() {
        mWorld.add("2026-01-01", 10, "Food", false);
        mWorld.add("2026-04-02", -500, "Food", false);
        mWorld.addRule(100, "INR", RecurringRule.Unit.WEEK, "2026-04-08", "2026-04-28", false); // 15, 22
        mWorld.addRule(1_000, "INR", RecurringRule.Unit.MONTH, "2026-01-20", "2026-04-19", false);
        mWorld.addRule(7, "INR", RecurringRule.Unit.MONTH, "2026-01-31", null, false); // on the 30th
        mWorld.addRule(9, "GBP", RecurringRule.Unit.DAY, "2026-04-11", null, false);
        RecurringRule from = mWorld.addRule(40, "INR", RecurringRule.Unit.MONTH, "2026-04-25", null, false);
        Expense later = mWorld.add("2026-04-25", 40, "Food", false);
        mWorld.record(from.id, "2026-04-25", later.id);
        mWorld.slow.rows.get(2).recurring = true;
        assertText(InsightsSection.ESTIMATE, "spent -50000 entered 4000 due 20700 left out 1"
            + " a day 0 days 20 pace 0 total -25300");
    }

    // 2.2

    private void addYearAgo() {
        for (String each : new String[] {"2025-01-05 25000", "2025-02-28 28000", "2025-03-01 40000",
            "2025-04-10 7000", "2025-04-20 24000", "2025-11-30 500", "2025-12-01 700", "2026-01-31 30000",
            "2026-02-01 28000", "2026-03-31 35000", "2026-04-10 12000", "2026-04-20 9000"}) {
            mWorld.add(each.split(" ")[0], Double.parseDouble(each.split(" ")[1]), "Food", false);
        }
    }

    /** INS-2, INS-23 and INS-25 */
    @Test
    public void yearAgo() {
        addYearAgo();
        assertText(InsightsSection.YEAR_AGO, "all\n2025-11-01 2025-11-30 50000 no data\n"
            + "2025-12-01 2025-12-31 70000 no data\n"
            + "2026-01-01 2026-01-31 3000000 against 2025-01-01 2025-01-31 2500000\n"
            + "2026-02-01 2026-02-28 2800000 against 2025-02-01 2025-02-28 2800000\n"
            + "2026-03-01 2026-03-31 3500000 against 2025-03-01 2025-03-31 4000000\n"
            + "2026-04-01 2026-04-10 1200000 against 2025-04-01 2025-04-10 700000\n"
            + "10500000 against 10000000");
    }

    /** INS-24 */
    @Test
    public void yearAgo_36Months_andFebruary() {
        again("2025-02-28");
        mWorld.add("2022-01-01", 1, "Food", false);
        mWorld.add("2024-02-29", 7, "Food", false);
        mWorld.add("2025-02-28", 9, "Food", false);
        mWorld.time("2022-03-01", "2025-02-28");
        String text = mWorld.text(InsightsSection.YEAR_AGO);
        assertTrue(text, text.startsWith("cut\n2024-03-01"));
        assertTrue(text, text.contains("\n2025-02-01 2025-02-28 900 against 2024-02-01 2024-02-29 700\n"));
    }

    // 2.3

    /** INS-2 and INS-26 */
    @Test
    public void shares() {
        mWorld.add("2026-01-05", 120_000, "Rent", true);
        mWorld.add("2026-01-05", 45_000, "Groceries", false);
        mWorld.add("2026-01-05", 30_000, "Food", false);
        mWorld.add("2026-01-05", -2_000, "Shopping", false);
        mWorld.add("2026-04-30", 5_000, null, false);
        assertText(InsightsSection.SHARES, "total 19800000\nRent 12000000 60\nGroceries 4500000 23\n"
            + "Food 3000000 15\nShopping -200000 0\nnull 500000 2");
    }

    // 2.4

    /** INS-2 and INS-27 */
    @Test
    public void changes() {
        mWorld.add("2025-09-01", 36_000, "Food", false);
        mWorld.add("2026-03-31", 9_000, "Food", false);
        mWorld.add("2025-10-01", 120_000, "Rent", true);
        mWorld.add("2026-03-01", 20_000, "Rent", true);
        mWorld.add("2026-02-28", 24_000, "Shopping", false);
        mWorld.add("2026-03-02", 500, "Shopping", false);
        mWorld.add("2026-01-02", 3_000, "Travel", false);
        mWorld.add("2026-03-02", 8_000, "Travel", false);
        mWorld.add("2026-01-02", 1_500, "Gifts", false);
        mWorld.add("2026-01-02", 6_000, "Health", false);
        mWorld.add("2026-03-02", 1_100, "Health", false);
        mWorld.add("2026-03-02", 700, null, false);
        mWorld.add("2026-04-02", 99_999, "Bills", false);
        String expected = "2026-03 from 2025-09\nup\nTravel 750000 800000 50000 1500\n"
            + "Food 300000 900000 600000 50\nnull 70000 70000 0 none new\ndown\n"
            + "Shopping -350000 50000 400000 -88\nGifts -25000 0 25000 -100 nothing";
        assertText(InsightsSection.CHANGES, expected);
        today("2026-04-01");
        assertText(InsightsSection.CHANGES, expected);
        today("2026-03-31");
        assertTrue(mWorld.text(InsightsSection.CHANGES).startsWith("2026-02 from 2025-09"));
    }

    /** INS-28 */
    @Test
    public void changes_needTwoMonthsToAverage() {
        mWorld.add("2026-02-01", 100, "Food", false);
        assertText(InsightsSection.CHANGES, "too short 2026-03");
        mWorld.add("2026-01-31", 100, "Food", false);
        assertText(InsightsSection.CHANGES,
            "2026-03 from 2026-01\nup\ndown\nFood -10000 0 10000 -100 nothing");
    }

    // 2.5

    @Test
    public void biggest() {
        mWorld.add("2025-12-24", 45_000, "Shopping", false);
        mWorld.add("2026-01-10", 300, "Travel", false, "USD", "84.5");
        mWorld.add("2026-02-03", 25_350, "Shopping", false);
        for (String month : new String[] {"2025-11", "2025-12", "2026-01", "2026-02", "2026-03", "2026-04"}) {
            mWorld.add(month + "-01", 20_000, "Rent", true);
        }
        mWorld.add("2026-04-20", 1_500, "Health", false);
        mWorld.add("2026-04-20", -10_000, "Health", false);
        mWorld.slow.without = true;
        assertEquals("2025-12-24 4500000,2026-02-03 2535000,2026-01-10 2535000,2026-04-20 150000", titles());
        mWorld.slow.without = false;
        assertEquals("2025-12-24 4500000,2026-02-03 2535000,2026-01-10 2535000,2026-04-01 2000000,"
            + "2026-03-01 2000000,2026-02-01 2000000,2026-01-01 2000000,2025-12-01 2000000,"
            + "2025-11-01 2000000,2026-04-20 150000", titles());
    }

    private String titles() {
        String text = mWorld.text(InsightsSection.BIGGEST);
        for (QaSlowNumbers.Row row : mWorld.slow.rows) text = text.replace(row.id.toString(), "" + row.day);
        return text.trim().replace("\n", ",");
    }

    // 2.6

    @Test
    public void grid() {
        mWorld.add("2025-01-01", 1, "Food", false);
        mWorld.time("2026-03-14", "2026-04-10");
        for (String day : new String[] {"2026-03-14", "2026-03-21", "2026-03-28", "2026-04-04"}) {
            mWorld.add(day, 2_000, "Groceries", false);
            mWorld.add(LocalDate.parse(day).plusDays(6).toString(), 600, "Food", false);
        }
        mWorld.add("2026-03-18", 800, "Groceries", false);
        mWorld.add("2026-03-21", 1_200, "Food", false);
        assertText(InsightsSection.CATEGORY_WEEKDAYS, "2026-03-14 2026-04-10\n"
            + "[Groceries]: 0(0) 0(0) 20000(1) 0(0) 0(0) 200000(5) 0(0)\n"
            + "[Food]: 0(0) 0(0) 0(0) 0(0) 60000(5) 30000(3) 0(0)");
    }

    /** INS-32 */
    @Test
    public void grid_eightRows_orSevenAndAllOthers() {
        String[] names = {"Food", "Groceries", "Travel", "Rent", "Bills", "Shopping", "Health"};
        for (int i = 0; i < names.length; i++) mWorld.add("2026-03-02", 100 - i, names[i], false);
        mWorld.add("2026-03-03", 500, null, false);
        assertEquals(9, mWorld.text(InsightsSection.CATEGORY_WEEKDAYS).split("\n").length);
        mWorld.add("2026-03-04", 5, "Gifts", false);
        mWorld.add("2026-03-04", -5, "Other", false);
        String[] lines = mWorld.text(InsightsSection.CATEGORY_WEEKDAYS).split("\n");
        assertEquals("the time, 7 and all others", 9, lines.length);
        assertTrue(lines[8], lines[8].startsWith("[" + category("Gifts") + ", null]:"));
    }

    // 2.7

    /** INS-2 and INS-33 */
    @Test
    public void noSpend() {
        mWorld.add("2025-01-01", 1, "Food", false);
        mWorld.time("2026-03-01", "2026-03-31");
        for (int day : new int[] {2, 5, 6, 14, 15, 20, 31}) {
            mWorld.add(LocalDate.of(2026, 3, day).toString(), 10, "Food", false);
        }
        mWorld.add("2026-03-01", 20_000, "Rent", true);
        mWorld.add("2026-03-25", -100, "Food", false);
        mWorld.slow.without = true;
        assertText(InsightsSection.NO_SPEND,
            "2026-03-01 2026-03-31: 24 of 31 77% run 10 2026-03-21 2026-03-30");
        mWorld.slow.without = false;
        assertText(InsightsSection.NO_SPEND,
            "2026-03-01 2026-03-31: 23 of 31 74% run 10 2026-03-21 2026-03-30");
        mWorld.add("2026-03-25", 100, "Food", false);
        assertText(InsightsSection.NO_SPEND,
            "2026-03-01 2026-03-31: 22 of 31 71% run 7 2026-03-07 2026-03-13");
        today("2026-03-31");
        assertText(InsightsSection.NO_SPEND,
            "2026-03-01 2026-03-30: 22 of 30 73% run 7 2026-03-07 2026-03-13");
    }

    // 2.8

    @Test
    public void fixed() {
        double[] flexible = {8_000, 6_000, 13_000, -2_000};
        for (int month = 1; month <= 4; month++) {
            mWorld.add("2026-0" + month + "-01", 22_000, "Rent", true);
            mWorld.add("2026-0" + month + "-05", flexible[month - 1], "Food", false);
        }
        mWorld.time("2026-01-01", "2026-04-30");
        assertText(InsightsSection.FIXED, "total 11300000\n2026-01 2200000 800000\n2026-02 2200000 600000\n"
            + "2026-03 2200000 1300000\n2026-04 2200000 -200000");
    }

    // 2.9

    /** INS-2 and INS-35 */
    @Test
    public void currencies() {
        for (int i = 0; i < 40; i++) mWorld.add("2026-01-05", 3_750, "Food", false);
        assertText(InsightsSection.CURRENCIES, "only INR");
        mWorld.add("2026-01-05", 300, "Food", false, "USD", "84.5");
        mWorld.add("2026-02-05", 100, "Food", false, "USD", "83");
        mWorld.add("2026-02-05", 5_000, "Food", false, "JPY", "0.56");
        mWorld.add("2026-02-05", -50, "Food", false, "EUR", "90");
        assertText(InsightsSection.CURRENCIES, "total 18195000\nINR 15000000 15000000 40 80\n"
            + "USD 40000 3365000 2 18\nJPY 500000 280000 1 2\nEUR -5000 -450000 1 0");
    }
}
