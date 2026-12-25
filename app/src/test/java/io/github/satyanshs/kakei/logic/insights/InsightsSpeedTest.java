package io.github.satyanshs.kakei.logic.insights;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Random;
import java.util.UUID;

import io.github.satyanshs.kakei.data.database.BuiltInLabels;
import io.github.satyanshs.kakei.data.model.CurrencySum;
import io.github.satyanshs.kakei.data.model.RecurringRule;
import io.github.satyanshs.kakei.logic.money.Rates;

/**
 * INS-10: the numbers of all sections of the tab Insights, from 20,000 expenses in ten years, take
 * less than a second. The app works them out in the background.
 */
public class InsightsSpeedTest {
    private static final LocalDate TODAY = LocalDate.of(2026, 4, 10);
    private static final LocalDate FIRST = TODAY.minusYears(10);
    private static final int EXPENSES = 20_000;
    private static final long MAX_MILLIS = 1_000;

    @Test
    public void allSections_takeLessThanASecond() {
        List<Spending> spending = spending();
        List<RecurringRule> rules = rules();
        List<CurrencySum> currencies = new ArrayList<>();
        for (String code : new String[] {"INR", "USD", "EUR", "JPY"}) {
            currencies.add(new CurrencySum(code, 1_000_000, 2_000_000, 5_000));
        }
        InsightsChoice choice = new InsightsChoice().with(change -> { // the most of everything
            change.span = InsightsChoice.Span.DATES;
            change.dates = new InsightsChoice.Days(FIRST, TODAY);
            change.weekSpan = InsightsChoice.WeekSpan.ALL;
            change.gridSpan = InsightsChoice.WeekSpan.ALL;
        });
        long best = Long.MAX_VALUE;
        for (int run = 0; run < 3; run++) { // the computer may be busy with something else
            long start = System.nanoTime();
            calculate(spending, rules, currencies, choice);
            best = Math.min(best, (System.nanoTime() - start) / 1_000_000);
        }
        assertTrue(best + " ms", best < MAX_MILLIS);
    }

    private static void calculate(List<Spending> spending, List<RecurringRule> rules,
                                  List<CurrencySum> currencies, InsightsChoice choice) {
        SpendingHistory history = new SpendingHistory(spending);
        InsightsTime time = InsightsTime.of(choice, TODAY);
        Insights insights = Insights.create(history, BuiltInLabels.CATEGORIES, BuiltInLabels.TYPES,
            choice, null, EnumSet.of(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY), TODAY,
            Arrays.asList(InsightsSection.values()));
        assertEquals(Insights.MAX_MONTHS, insights.time.months.size());
        assertTrue(MonthEstimate.of(history, rules, Collections.emptyList(), Rates.NEW_APP, TODAY)
            .hasEstimate);
        assertTrue(YearAgo.of(history, time).hasComparison());
        assertTrue(CategoryShares.of(history, BuiltInLabels.CATEGORIES, time).total != 0);
        assertTrue(!CategoryChanges.of(history, BuiltInLabels.CATEGORIES, TODAY).isTooShort());
        CategoryWeekdays.of(history, BuiltInLabels.CATEGORIES, choice, TODAY);
        NoSpendDays.of(history, time, true);
        FixedSpending.of(history, time, BuiltInLabels.CATEGORIES, BuiltInLabels.TYPES);
        CurrencyTotals.of(currencies, "INR", time);
    }

    private static List<Spending> spending() {
        Random random = new Random(11);
        int days = (int) ChronoUnit.DAYS.between(FIRST, TODAY) + 1;
        List<Spending> spending = new ArrayList<>();
        for (int i = 0; i < EXPENSES; i++) {
            int category = random.nextInt(BuiltInLabels.CATEGORIES.size() + 1) - 1;
            int type = random.nextInt(BuiltInLabels.TYPES.size() + 1) - 1;
            UUID categoryId = category < 0 ? null : BuiltInLabels.CATEGORIES.get(category).id;
            UUID typeId = type < 0 ? null : BuiltInLabels.TYPES.get(type).id;
            spending.add(new Spending(FIRST.plusDays(random.nextInt(days)).atTime(12, 0),
                1 + random.nextInt(500_000), categoryId, typeId, random.nextInt(10) == 0));
        }
        return spending;
    }

    /** Daily ones have the most days left in the month. */
    private static List<RecurringRule> rules() {
        List<RecurringRule> rules = new ArrayList<>();
        for (int i = 0; i < 50; i++) {
            rules.add(RecurringRule.create("Rule", 1_000 + i, null, null, null, null,
                RecurringRule.Unit.DAY, 1, FIRST, null));
        }
        return rules;
    }
}
