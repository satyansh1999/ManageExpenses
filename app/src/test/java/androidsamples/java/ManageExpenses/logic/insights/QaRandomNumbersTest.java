package androidsamples.java.ManageExpenses.logic.insights;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import androidx.test.core.app.ApplicationProvider;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

import androidsamples.java.ManageExpenses.data.database.BuiltInLabels;
import androidsamples.java.ManageExpenses.data.model.Category;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.logic.money.Money;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.QaSlowNumbers;
import androidsamples.java.ManageExpenses.testing.QaWorld;

/**
 * Compares the nine sections of v11, from the real database to the numbers that a card shows, with
 * {@link QaSlowNumbers} on many random sets of expenses.
 */
@RunWith(AndroidJUnit4.class)
public class QaRandomNumbersTest {
    private static final java.util.regex.Pattern REASON = java.util.regex.Pattern.compile(
        "starts never|starts|no comparison|too short|too recent|only recurring|only INR|"
            + "none above zero|no expenses|no rows|no recurring");

    private final Map<String, Integer> mSeen = new TreeMap<>();
    private final Map<String, String> mDifferences = new TreeMap<>();
    private final Map<String, Integer> mDifferenceCounts = new TreeMap<>();

    private void compare(QaWorld world, long seed) {
        if (world.slow.first() == null) return; // the empty screen
        InsightsChoice choice = world.choose();
        List<Object> numbers = world.numbers(choice);
        for (int i = 0; i < QaWorld.SECTIONS.length; i++) {
            String fast = QaWorld.fast(QaWorld.SECTIONS[i], numbers.get(i));
            String slow = QaWorld.slow(QaWorld.SECTIONS[i], world.slow);
            java.util.regex.Matcher reason = REASON.matcher(slow);
            String kind = QaWorld.SECTIONS[i].key + ": " + (reason.find() ? reason.group() : "numbers");
            mSeen.merge(kind, 1, Integer::sum);
            if (slow.equals(fast)) continue;
            mDifferenceCounts.merge(QaWorld.SECTIONS[i].key, 1, Integer::sum);
            mDifferences.putIfAbsent(QaWorld.SECTIONS[i].key, "seed " + seed + ", today " + world.slow.today
                + ", first " + world.slow.first() + ", time " + world.slow.from + " " + world.slow.until
                + ", grid " + world.slow.gridFrom + " " + world.slow.gridUntil + ", without "
                + world.slow.without + "\n--- specification\n" + slow + "\n--- app\n" + fast);
        }
    }

    private void report() {
        StringBuilder text = new StringBuilder();
        mDifferences.forEach((section, difference) -> text.append("\n##### ").append(section).append(": ")
            .append(mDifferenceCounts.get(section)).append(" times, first: ").append(difference));
        System.out.println("QA cases: " + mSeen);
        assertEquals(mSeen + text.toString(), 0, mDifferences.size());
    }

    @Test
    public void randomExpenses() {
        for (long seed = 1; seed <= 250; seed++) {
            QaWorld world = new QaWorld(seed);
            world.fill();
            for (int i = 0; i < 3; i++) compare(world, seed);
            world.database.close();
        }
        report();
    }

    /** The same expenses on every day of two months, among them February. */
    @Test
    public void everyTodayOfAMonth() {
        for (long seed = 1001; seed <= 1008; seed++) {
            QaWorld world = new QaWorld(seed);
            world.fill();
            LocalDate start = seed % 2 == 0 ? LocalDate.of(seed % 4 == 0 ? 2024 : 2025, 2, 1)
                : YearMonth.from(world.slow.today).atDay(1);
            for (int day = 0; day < 33; day++) {
                world.slow.today = start.plusDays(day);
                compare(world, seed);
            }
            world.database.close();
        }
        report();
        assertTrue(mSeen.toString(), mSeen.containsKey("estimate: numbers"));
    }

    /** Sections that count the same expenses must say the same. INS-32 and the totals. */
    @Test
    public void sectionsAgreeWithEachOther() {
        int compared = 0;
        for (long seed = 2_001; seed <= 2_100; seed++) {
            QaWorld world = new QaWorld(seed);
            world.fill();
            if (world.slow.first() == null) continue;
            InsightsChoice choice = world.choose().with(c -> {
                c.weekSpan = c.gridSpan;
                c.weekDates = c.gridDates;
                c.withoutRecurring = c.gridWithoutRecurring;
            });
            List<Object> numbers = world.numbers(choice);
            List<Spending> spending = new ArrayList<>();
            for (QaSlowNumbers.Row row : world.slow.rows) {
                if (!row.inTrash) {
                    spending.add(new Spending(row.date, row.worth, row.category, null, row.recurring));
                }
            }
            Insights old = Insights.create(new SpendingHistory(spending), world.slow.categories,
                BuiltInLabels.TYPES, choice, null, EnumSet.of(DayOfWeek.SUNDAY), world.slow.today,
                Arrays.asList(InsightsSection.MONTHS, InsightsSection.WEEKDAYS));
            String when = "seed " + seed;
            assertEquals(when, old.all.total, ((CategoryShares) numbers.get(2)).total);
            assertEquals(when, old.all.total, ((CurrencyTotals) numbers.get(8)).total);
            assertEquals(when, old.all.total, ((FixedSpending) numbers.get(7)).all.total);

            CategoryWeekdays grid = (CategoryWeekdays) numbers.get(5);
            if (old.weekdays == null || grid.state != CategoryWeekdays.State.ROWS) continue;
            long shown = 0;
            for (CategoryWeekdays.Row row : grid.rows) for (long each : row.averages) shown += each;
            long all = 0;
            for (long each : old.weekdays.averages) all += each;
            boolean below = false;
            for (UUID category : categoriesOf(world)) {
                long sum = 0;
                for (QaSlowNumbers.Row row : world.slow.rows) {
                    if (!row.inTrash && java.util.Objects.equals(row.category, category)
                        && !row.day.isBefore(grid.days.from) && !row.day.isAfter(grid.days.until)
                        && !(world.slow.without && row.recurring)) sum += row.worth;
                }
                below |= sum < 0;
            }
            if (below) continue;
            compared++;
            assertTrue(when + ": " + shown + " " + all, Math.abs(shown - all) <= 7 * 9);
            world.database.close();
        }
        assertTrue("" + compared, compared > 20);
    }

    private static List<UUID> categoriesOf(QaWorld world) {
        List<UUID> ids = new ArrayList<>();
        for (Category each : world.slow.categories) ids.add(each.id);
        ids.add(null);
        return ids;
    }

    /** INS-5: what each expense is worth in dollars, worked out by hand. */
    @Test
    public void anotherMainCurrency() {
        BigDecimal dollar = new BigDecimal("84.5");
        for (long seed = 2_201; seed <= 2_260; seed++) {
            QaWorld world = new QaWorld(seed);
            world.fill();
            LocalDate day = world.slow.today;
            ExpenseRepository repository = new ExpenseRepository(ApplicationProvider.getApplicationContext(),
                world.database, () -> day.atTime(12, 0));
            Await.<Boolean>result(c -> repository.changeCurrency("USD", "84.5", c));
            world.rates = world.database.currencyDao().rates();
            world.slow.main = "USD";
            for (QaSlowNumbers.Row row : world.slow.rows) {
                Expense stored = world.database.expenseDao().findExpenseOrTrash(row.id);
                assertEquals("as it was entered", row.amount, stored.amountMinor);
                assertEquals(row.currency, stored.currency);
                row.worth = row.currency.equals("USD") ? row.amount : BigDecimal.valueOf(row.amount)
                    .multiply(stored.rate == null ? BigDecimal.ONE : new BigDecimal(stored.rate))
                    .divide(dollar, 0, RoundingMode.HALF_UP).min(BigDecimal.valueOf(Money.MAX_STORED_MINOR))
                    .max(BigDecimal.valueOf(-Money.MAX_STORED_MINOR)).longValueExact();
            }
            world.slow.rates.remove("USD");
            world.slow.rates.put("INR", BigDecimal.ONE.divide(dollar, 40, RoundingMode.HALF_UP).toPlainString());
            for (String code : new String[] {"JPY", "EUR", "KWD"}) {
                world.slow.rates.put(code, new BigDecimal(world.slow.rates.get(code))
                    .divide(dollar, 40, RoundingMode.HALF_UP).toPlainString());
            }
            compare(world, seed);
            world.database.close();
        }
        report();
    }
}
