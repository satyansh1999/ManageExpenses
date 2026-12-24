package androidsamples.java.ManageExpenses.logic.search;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.ExpenseItem;
import androidsamples.java.ManageExpenses.logic.money.Rates;
import androidsamples.java.ManageExpenses.logic.time.Period;

/** Dates of a filter that move on with the calendar, and those that do not. */
public class FilterPeriodTest {
    private static final SearchFilter THIS_MONTH = SearchFilter.ALL.withPeriod(Period.THIS_MONTH);
    private static final SearchFilter LAST_MONTH = SearchFilter.ALL.withPeriod(Period.LAST_MONTH);
    private static final SearchFilter THIS_YEAR = SearchFilter.ALL.withPeriod(Period.THIS_YEAR);

    private static LocalDate day(String date) {
        return LocalDate.parse(date);
    }

    private static ExpenseItem item(String title, String date) {
        return new ExpenseItem(new Expense(UUID.randomUUID(), UUID.randomUUID(), title,
            day(date).atTime(23, 59, 59), 100), "Trip", null, null, null, null, null);
    }

    /** The titles, which are the dates here. */
    private static List<String> found(SearchFilter filter, String today, String... dates) {
        List<ExpenseItem> all = new ArrayList<>();
        for (String date : dates) all.add(item(date, date));
        List<String> titles = new ArrayList<>();
        for (ExpenseItem item : SearchResult.of(filter, all, "INR",
                new SearchFacts(day(today), Rates.NEW_APP)).items) {
            titles.add(item.expense.title);
        }
        return titles;
    }

    private static void assertDays(String from, String until, SearchFilter filter, String today) {
        assertEquals(day(from), filter.firstDay(day(today)));
        assertEquals(day(until), filter.lastDay(day(today)));
        String before = day(from).minusDays(1).toString();
        String after = day(until).plusDays(1).toString();
        assertEquals(Arrays.asList(from, until), found(filter, today, before, from, until, after));
    }

    /** Example G. */
    @Test
    public void chosenInDecember_andReadInJanuary() throws Exception {
        SearchFilter december =
            SearchFilter.ALL.withDates(day("2026-12-01"), day("2026-12-31"));
        String[] dinner = {"2026-12-11"};
        assertEquals(1, found(THIS_MONTH, "2026-12-24", dinner).size());
        assertEquals(0, found(LAST_MONTH, "2026-12-24", dinner).size());
        assertEquals(1, found(december, "2026-12-24", dinner).size());
        assertEquals(0, found(copy(THIS_MONTH), "2027-01-02", dinner).size());
        assertEquals(1, found(copy(LAST_MONTH), "2027-01-02", dinner).size());
        assertEquals(1, found(copy(december), "2027-01-02", dinner).size());
    }

    @Test
    public void overTheEndOfTheYear() {
        assertDays("2026-12-01", "2026-12-31", THIS_MONTH, "2026-12-31");
        assertDays("2027-01-01", "2027-01-31", THIS_MONTH, "2027-01-01");
        assertDays("2026-11-01", "2026-11-30", LAST_MONTH, "2026-12-31");
        assertDays("2026-12-01", "2026-12-31", LAST_MONTH, "2027-01-01");
        assertDays("2026-01-01", "2026-12-31", THIS_YEAR, "2026-12-31");
        assertDays("2027-01-01", "2027-12-31", THIS_YEAR, "2027-01-01");
    }

    @Test
    public void inALeapYear() {
        assertDays("2028-02-01", "2028-02-29", THIS_MONTH, "2028-02-29");
        assertDays("2028-02-01", "2028-02-29", LAST_MONTH, "2028-03-31");
        assertDays("2027-02-01", "2027-02-28", LAST_MONTH, "2027-03-31");
        assertDays("2028-01-01", "2028-12-31", THIS_YEAR, "2028-02-29");
    }

    /** What was chosen counts, not what it means today. */
    @Test
    public void aPeriod_isNotTheSameAsItsDays() {
        LocalDate today = LocalDate.now();
        SearchFilter days = SearchFilter.ALL.withDates(
            Period.THIS_MONTH.firstDay(today), Period.THIS_MONTH.lastDay(today));
        assertNotEquals(days, THIS_MONTH);
        assertNotEquals(THIS_MONTH, LAST_MONTH);
        assertEquals(THIS_MONTH, SearchFilter.ALL.withPeriod(Period.THIS_MONTH));
        assertEquals(THIS_MONTH.hashCode(),
            SearchFilter.ALL.withPeriod(Period.THIS_MONTH).hashCode());
        assertFalse(THIS_MONTH.isEmpty());
    }

    @Test
    public void aPeriodAndDays_replaceEachOther() {
        SearchFilter fixed = THIS_MONTH.withDates(day("2026-12-24"), null);
        assertNull(fixed.period());
        assertEquals(SearchFilter.ALL.withDates(day("2026-12-24"), null), fixed);
        assertEquals(THIS_MONTH, fixed.withPeriod(Period.THIS_MONTH));
        assertNull(THIS_MONTH.fromDate());
        assertNull(THIS_MONTH.toDate());
        assertTrue(THIS_MONTH.withDates(null, null).isEmpty());
    }

    @Test
    public void everyOtherPart_keepsThePeriodAndTheCurrency() {
        SearchFilter filter = THIS_MONTH.withAmounts(1L, 2L, "USD");
        List<UUID> ids = List.of(UUID.randomUUID());
        for (SearchFilter changed : Arrays.asList(filter.withText("x"), filter.withGroups(ids),
                filter.withCategories(ids), filter.withTypes(ids),
                filter.withCurrencies(List.of("EUR")))) {
            assertEquals(Period.THIS_MONTH, changed.period());
            assertEquals("USD", changed.amountCurrency());
        }
        assertEquals("USD", filter.withPeriod(Period.THIS_YEAR).amountCurrency());
        assertEquals("USD", filter.withDates(day("2026-12-24"), null).amountCurrency());
    }

    /** Filters are saved with these names, by Android and later in the database. */
    @Test
    public void theNames_neverChange() {
        assertEquals("[THIS_MONTH, LAST_MONTH, THIS_YEAR]", Arrays.toString(Period.values()));
    }

    /** As through the end of the process. */
    static SearchFilter copy(SearchFilter filter) throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        new ObjectOutputStream(bytes).writeObject(filter);
        SearchFilter read = (SearchFilter) new ObjectInputStream(
            new ByteArrayInputStream(bytes.toByteArray())).readObject();
        assertEquals(filter, read);
        return read;
    }
}
