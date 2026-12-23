package androidsamples.java.ManageExpenses;

import static org.junit.Assert.assertEquals;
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
