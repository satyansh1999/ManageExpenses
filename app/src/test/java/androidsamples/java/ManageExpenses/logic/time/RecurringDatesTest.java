package androidsamples.java.ManageExpenses.logic.time;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;

import androidsamples.java.ManageExpenses.data.model.RecurringOccurrence;
import androidsamples.java.ManageExpenses.data.model.RecurringRule;
import androidsamples.java.ManageExpenses.data.model.RecurringRule.Unit;

public class RecurringDatesTest {
    private static LocalDate day(String text) {
        return LocalDate.parse(text);
    }

    private static void check(String start, Unit unit, int every, String from, String to,
                              String... expected) {
        List<LocalDate> dates = new ArrayList<>();
        for (String text : expected) dates.add(day(text));
        assertEquals(dates, RecurringDates.between(day(start), unit, every, day(from), day(to)));
    }

    @Test
    public void lastDayOfTheMonth_returnsTo31() {
        check("2026-01-31", Unit.MONTH, 1, "2026-01-01", "2026-06-30",
            "2026-01-31", "2026-02-28", "2026-03-31", "2026-04-30", "2026-05-31", "2026-06-30");
        check("2024-01-30", Unit.MONTH, 1, "2024-02-01", "2024-03-31", "2024-02-29", "2024-03-30");
        check("2025-12-31", Unit.MONTH, 2, "2026-01-01", "2026-06-30",
            "2026-02-28", "2026-04-30", "2026-06-30");
        // From a day that is after the shortened one.
        check("2026-01-31", Unit.MONTH, 1, "2026-03-01", "2026-03-31", "2026-03-31");
    }

    @Test
    public void leapDay() {
        check("2024-02-29", Unit.YEAR, 1, "2025-01-01", "2028-12-31",
            "2025-02-28", "2026-02-28", "2027-02-28", "2028-02-29");
        check("2024-02-29", Unit.YEAR, 2, "2025-01-01", "2028-12-31", "2026-02-28", "2028-02-29");
    }

    @Test
    public void daysAndWeeks() {
        check("2026-02-26", Unit.DAY, 3, "2026-02-01", "2026-03-05",
            "2026-02-26", "2026-03-01", "2026-03-04");
        check("2026-02-26", Unit.WEEK, 2, "2026-02-27", "2026-03-26", "2026-03-12", "2026-03-26");
    }

    @Test
    public void nothingDue() {
        check("2026-02-26", Unit.DAY, 1, "2026-02-01", "2026-02-25");
        check("2026-02-26", Unit.DAY, 1, "2026-03-05", "2026-03-04");
        check("2026-02-26", Unit.YEAR, 999, "2026-02-27", "2099-12-31");
    }

    /** Compares the calculation with simply trying every number. */
    @Test
    public void anyRange_isTheSameAsCounting() {
        Random random = new Random(7);
        for (int i = 0; i < 3000; i++) {
            Unit unit = Unit.values()[random.nextInt(4)];
            int every = 1 + random.nextInt(random.nextBoolean() ? 3 : 40);
            LocalDate start = day("2023-01-01").plusDays(random.nextInt(800));
            LocalDate from = day("2023-01-01").plusDays(random.nextInt(2000));
            LocalDate to = from.plusDays(random.nextInt(900));
            List<LocalDate> expected = new ArrayList<>();
            for (int n = 0; ; n++) {
                LocalDate date = RecurringDates.date(start, unit, every, n);
                if (date.isAfter(to)) break;
                if (!date.isBefore(from)) expected.add(date);
            }
            assertEquals(start + " " + unit + " " + every + " " + from + " " + to, expected,
                RecurringDates.between(start, unit, every, from, to));
        }
    }

    @Test
    public void nextDate_andCount() {
        RecurringRule rule = RecurringRule.create("Rent", 1, null, null, null, null, Unit.MONTH, 1,
            day("2026-01-31"), day("2026-04-15"));
        assertEquals(day("2026-01-31"), rule.nextDate(day("2025-06-01")));
        assertEquals("not today itself", day("2026-02-28"), rule.nextDate(day("2026-01-31")));
        assertEquals(day("2026-03-31"), rule.nextDate(day("2026-02-28")));
        assertNull("April 30 is after the end", rule.nextDate(day("2026-03-31")));
        assertEquals(0, rule.countDue(day("2026-01-30")));
        assertEquals(2, rule.countDue(day("2026-03-30")));
        assertEquals(3, rule.countDue(day("2030-01-01")));
    }

    /** The id must never change, or expenses that are there already would be added again. */
    @Test
    public void idOfAnOccurrence_staysTheSame() {
        UUID rule = new UUID(1, 2);
        assertEquals("c37fab04-a025-3849-a513-435a57a46bca", RecurringOccurrence.of(rule, day("2026-03-31")).expenseId.toString());
        assertTrue(!RecurringOccurrence.of(rule, day("2026-03-30")).expenseId.equals(
            RecurringOccurrence.of(rule, day("2026-03-31")).expenseId));
    }
}
