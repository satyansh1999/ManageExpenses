package androidsamples.java.ManageExpenses.logic.time;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import androidsamples.java.ManageExpenses.data.model.ExpenseGroup;

public class MonthsTest {
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 3, 15, 13, 45, 7, 999);

    private static ExpenseGroup month(int year, int month) {
        YearMonth value = YearMonth.of(year, month);
        return ExpenseGroup.month(UUID.randomUUID(), Months.format(value), NOW, value);
    }

    @Test
    public void recognisesTheUsualForms() {
        for (String name : new String[] {"Mar 2026", "March 2026", "Mar 26", "Mar'26", "Mar-2026",
            "2026-03", "mar 2026", "MARCH 2026", " Mar  2026 ", "Mar\u201926", "Mar '26", "mAR-26"}) {
            assertEquals(name, YearMonth.of(2026, 3), Months.recognise(name));
        }
        assertEquals(YearMonth.of(2025, 9), Months.recognise("Sept 2025"));
        assertEquals(YearMonth.of(2025, 5), Months.recognise("May 2025"));
        assertEquals(YearMonth.of(2025, 12), Months.recognise("2025-12"));
    }

    @Test
    public void everythingElseIsCustom() {
        for (String name : new String[] {"", " ", "March", "May", "Mar", "2026", "Mar2026", "Mar 2",
            "Mar 202", "Mar 20266", "Marc 2026", "Marathon 2026", "Goa Mar 2026", "Mar 2026 trip",
            "Mar 2026 (2)", "2026-13", "2026-00", "2026-3", "2026-03-01", "03-2026", "May 5000",
            "Mai 2026", "Mar\n", "Trip 26", "-2026", "Mar - ", "\u092E\u093E\u0930\u094D\u091A 2026"}) {
            assertNull(name, Months.recognise(name));
        }
    }

    @Test
    public void namesAreEnglishAndRecognised() {
        Locale before = Locale.getDefault();
        try {
            for (Locale locale : new Locale[] {Locale.US, Locale.GERMANY, new Locale("ar", "EG"),
                new Locale("hi", "IN")}) {
                Locale.setDefault(locale);
                assertEquals("Mar 2026", Months.format(YearMonth.of(2026, 3)));
                for (int i = 1; i <= 12; i++) {
                    YearMonth month = YearMonth.of(2026, i);
                    assertEquals(month, Months.recognise(Months.format(month)));
                }
            }
        } finally {
            Locale.setDefault(before);
        }
    }

    @Test
    public void nextFreeMonth() {
        YearMonth march = YearMonth.of(2026, 3);
        assertEquals(march, Months.nextFree(march, Collections.emptyList()));
        List<ExpenseGroup> groups = Arrays.asList(month(2026, 2), month(2026, 3),
            ExpenseGroup.month(UUID.randomUUID(), "april 26", NOW, YearMonth.of(2026, 4)),
            new ExpenseGroup(UUID.randomUUID(), "May 2026", NOW), month(2026, 7));
        assertEquals(YearMonth.of(2026, 6), Months.nextFree(march, groups));
        assertEquals(YearMonth.of(2027, 1), Months.nextFree(YearMonth.of(2026, 12),
            Collections.singletonList(month(2026, 12))));
    }

    @Test
    public void newExpensesAreDatedInsideTheMonth() {
        LocalDateTime now = NOW.withNano(0);
        assertEquals(now, Months.dateForNewExpense(month(2026, 3), NOW));
        assertEquals(LocalDateTime.of(2026, 2, 28, 13, 45, 7),
            Months.dateForNewExpense(month(2026, 2), NOW));
        assertEquals(LocalDateTime.of(2024, 2, 29, 13, 45, 7),
            Months.dateForNewExpense(month(2024, 2), NOW));
        assertEquals(LocalDateTime.of(2026, 4, 1, 13, 45, 7),
            Months.dateForNewExpense(month(2026, 4), NOW));
        assertEquals(LocalDateTime.of(2025, 3, 31, 13, 45, 7),
            Months.dateForNewExpense(month(2025, 3), NOW));
        assertEquals(now, Months.dateForNewExpense(
            new ExpenseGroup(UUID.randomUUID(), "Goa", NOW.minusYears(1)), NOW));
    }

    @Test
    public void neighbours_areTheNearestMonthsThatExist() {
        ExpenseGroup jan = month(2026, 1);
        ExpenseGroup may = month(2026, 5);
        // As an update can leave them; the first screen shows the one that was added later first.
        ExpenseGroup secondMay = ExpenseGroup.month(
            UUID.randomUUID(), "May 26", NOW.plusDays(1), YearMonth.of(2026, 5));
        ExpenseGroup dec = month(2025, 12);
        ExpenseGroup trip = new ExpenseGroup(UUID.randomUUID(), "Feb 2026", NOW);
        List<ExpenseGroup> groups = Arrays.asList(secondMay, trip, may, dec, jan);
        assertNull(Months.neighbour(groups, dec.id, -1));
        assertEquals(jan, Months.neighbour(groups, dec.id, 1));
        assertEquals(may, Months.neighbour(groups, jan.id, 1));
        assertEquals(secondMay, Months.neighbour(groups, may.id, 1));
        assertEquals(may, Months.neighbour(groups, secondMay.id, -1));
        assertNull(Months.neighbour(groups, secondMay.id, 1));
        assertNull("not a month", Months.neighbour(groups, trip.id, 1));
        assertNull("deleted", Months.neighbour(groups, UUID.randomUUID(), 1));
    }
}
