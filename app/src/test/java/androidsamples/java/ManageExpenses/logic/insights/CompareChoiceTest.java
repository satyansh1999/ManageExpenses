package androidsamples.java.ManageExpenses.logic.insights;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import androidsamples.java.ManageExpenses.data.database.BuiltInLabels;
import androidsamples.java.ManageExpenses.data.model.ExpenseGroup;
import androidsamples.java.ManageExpenses.logic.time.Months;
import androidsamples.java.ManageExpenses.ui.compare.CompareViewModel;

/** Which groups are compared when the chosen ones have changed. */
public class CompareChoiceTest {
    private final List<ExpenseGroup> mGroups = new ArrayList<>();

    private UUID month(int number) {
        YearMonth month = YearMonth.of(2025, 1).plusMonths(number - 1);
        ExpenseGroup group = ExpenseGroup.month(UUID.randomUUID(), Months.format(month),
            LocalDateTime.of(2025, 1, 1, 0, 0), month);
        mGroups.add(group);
        return group.id;
    }

    @Test
    public void withoutAChoice_theLatestAreCompared() {
        month(1);
        List<UUID> latest = Arrays.asList(month(4), month(3), month(2));
        assertEquals(latest, CompareChoice.resolve(null, mGroups));
        assertTrue(CompareChoice.resolve(null, Collections.emptyList()).isEmpty());
    }

    @Test
    public void theChoice_staysAsItIs() {
        UUID jan = month(1);
        month(2);
        month(3);
        UUID apr = month(4);
        month(5);
        assertEquals(Arrays.asList(jan, apr),
            CompareChoice.resolve(Arrays.asList(jan, apr), mGroups));
    }

    @Test
    public void deletedGroups_areLeftOut_untilTheyAreBack() {
        UUID jan = month(1);
        UUID feb = month(2);
        UUID mar = month(3);
        UUID apr = month(4);
        List<UUID> chosen = Arrays.asList(jan, feb, mar);
        ExpenseGroup deleted = mGroups.remove(1);
        assertEquals(Arrays.asList(jan, mar), CompareChoice.resolve(chosen, mGroups));
        ExpenseGroup second = mGroups.remove(0);
        assertEquals("one is not enough", Arrays.asList(apr, mar),
            CompareChoice.resolve(chosen, mGroups));
        mGroups.add(deleted);
        mGroups.add(second);
        assertEquals(chosen, CompareChoice.resolve(chosen, mGroups));
    }

    @Test
    public void rules_followTheCalendar() {
        List<UUID> ids = new ArrayList<>();
        for (int i = 1; i <= 14; i++) ids.add(month(i)); // until Feb 2026
        mGroups.add(new ExpenseGroup(UUID.randomUUID(), "Goa", LocalDateTime.now()));
        LocalDate february = LocalDate.of(2026, 2, 28);
        assertEquals(Arrays.asList(ids.get(13), ids.get(12), ids.get(11)),
            CompareChoice.Rule.LATEST_3.choose(mGroups, february));
        assertEquals(6, CompareChoice.Rule.LATEST_6.choose(mGroups, february).size());
        assertEquals(Arrays.asList(ids.get(1), ids.get(13)),
            CompareChoice.Rule.YEAR_AGO.choose(mGroups, february));
        assertTrue("no group yet",
            CompareChoice.Rule.YEAR_AGO.choose(mGroups, february.plusDays(1)).isEmpty());
        assertEquals("months still to come do not count", Arrays.asList(ids.get(11), ids.get(10),
            ids.get(9)), CompareChoice.Rule.LATEST_3.choose(mGroups, LocalDate.of(2025, 12, 1)));
        month(3); // March 2025 for the second time
        assertTrue("twice the same month is no comparison",
            CompareChoice.Rule.YEAR_AGO.choose(mGroups, february.plusDays(1)).isEmpty());
        for (CompareChoice.Rule rule : CompareChoice.Rule.values()) {
            assertEquals(rule, CompareChoice.Rule.of(rule.key));
        }
        assertNull(CompareChoice.Rule.of("something new"));
    }

    @Test
    public void monthsInARow_areRecognised() {
        month(11);
        assertFalse("one is no row", compare().isMonthsInARow());
        month(13);
        month(12);
        assertTrue("over the turn of the year", compare().isMonthsInARow());
        month(15);
        assertFalse(compare().isMonthsInARow());
        mGroups.remove(3);
        mGroups.add(new ExpenseGroup(UUID.randomUUID(), "Goa", LocalDateTime.now()));
        assertFalse(compare().isMonthsInARow());
    }

    @Test
    public void damagedChoices_areHarmless() {
        List<UUID> ids = new ArrayList<>();
        for (int i = 1; i <= 14; i++) ids.add(month(i));
        assertEquals(12, CompareChoice.resolve(ids, mGroups).size());
        assertEquals("the same one twice", 3, CompareChoice.resolve(
            Arrays.asList(ids.get(0), ids.get(0)), mGroups).size());
        assertEquals(ids, CompareChoice.read(CompareChoice.write(ids)));
        assertNull(CompareChoice.read(null));
        assertTrue(CompareChoice.read("").isEmpty());
        assertEquals(ids.subList(0, 1), CompareChoice.read(ids.get(0) + ",x-y"));
        assertEquals(CompareChoice.View.TOTALS, CompareChoice.View.of("something new"));
    }

    @Test
    public void theViewByDay_needsMonths() {
        month(1);
        month(2);
        assertEquals(CompareChoice.View.DAYS,
            CompareViewModel.possible(CompareChoice.View.DAYS, compare()));
        mGroups.add(new ExpenseGroup(UUID.randomUUID(), "Goa", LocalDateTime.now()));
        assertEquals(CompareChoice.View.TOTALS,
            CompareViewModel.possible(CompareChoice.View.DAYS, compare()));
        assertEquals(CompareChoice.View.TYPES,
            CompareViewModel.possible(CompareChoice.View.TYPES, compare()));
    }

    private Comparison compare() {
        return Comparison.create(mGroups, Collections.emptyList(), BuiltInLabels.CATEGORIES,
            BuiltInLabels.TYPES, LocalDate.of(2026, 1, 1));
    }
}
