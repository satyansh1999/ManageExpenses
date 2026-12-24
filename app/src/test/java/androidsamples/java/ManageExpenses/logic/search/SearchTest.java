package androidsamples.java.ManageExpenses.logic.search;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.ObjectStreamClass;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import androidsamples.java.ManageExpenses.data.database.BuiltInLabels;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.ExpenseItem;
import androidsamples.java.ManageExpenses.data.model.TitleSuggestion;
import androidsamples.java.ManageExpenses.logic.time.Period;

/** Tests SearchFilter, SearchResult, TitleSuggestion and Texts. */
public class SearchTest {
    private static final LocalDateTime DAY = LocalDateTime.of(2026, 3, 15, 0, 0);
    private static final UUID GROUP = UUID.randomUUID();
    private static final UUID FOOD = BuiltInLabels.CATEGORIES.get(0).id;

    private static Expense expense(String title, LocalDateTime date, long amount) {
        return new Expense(UUID.randomUUID(), GROUP, title, date, amount);
    }

    private static boolean finds(String text, String title) {
        return SearchFilter.ALL.withText(text).matches(expense(title, DAY, 1));
    }

    @Test
    public void textIgnoresCaseAndAccents() {
        assertTrue(finds("cafe", "Le Caf\u00E9"));
        assertTrue(finds("CAF\u00C9", "cafe"));
        assertTrue(finds(" lunch ", "Lunch with friends"));
        assertTrue(finds("smorrebrod", "Sm\u00F8rrebr\u00F8d"));
        assertTrue(finds("e\u0301clair", "\u00C9clair"));
        assertTrue(finds("\u03A3\u039F\u03A6\u039F\u03A3", "\u03C3\u03BF\u03C6\u03BF\u03C2"));
        assertTrue(finds("", ""));
        assertFalse(finds("tea", "Coffee"));
        // The vowel makes a different word in Hindi: "ki" and "ka".
        assertFalse(finds("\u0915\u093F", "\u0915\u093E"));
        // Not a pattern.
        assertFalse(finds(".*", "Lunch"));
        assertTrue(finds("100%", "100% juice"));
    }

    @Test
    public void datesAndAmountsIncludeTheirLimits() {
        SearchFilter dates = SearchFilter.ALL.withDates(LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 31));
        assertTrue(dates.matches(expense("", LocalDateTime.of(2026, 3, 1, 0, 0), 1)));
        assertTrue(dates.matches(expense("", LocalDateTime.of(2026, 3, 31, 23, 59, 59), 1)));
        assertFalse(dates.matches(expense("", LocalDateTime.of(2026, 4, 1, 0, 0), 1)));
        assertFalse(dates.matches(expense("", LocalDateTime.of(2026, 2, 28, 23, 59), 1)));
        assertTrue(dates.withDates(null, LocalDate.of(2026, 3, 1)).matches(expense("", DAY.minusYears(9), 1)));
        SearchFilter amounts = SearchFilter.ALL.withAmounts(100L, 200L);
        assertTrue(amounts.matches(expense("", DAY, 100)) && amounts.matches(expense("", DAY, 200)));
        assertFalse(amounts.matches(expense("", DAY, 99)) || amounts.matches(expense("", DAY, 201)));
        assertTrue(amounts.withAmounts(null, 0L).matches(expense("", DAY, -5)));
    }

    @Test
    public void labelsAndNotSet() {
        Expense none = expense("x", DAY, 1);
        Expense food = none.withLabels(FOOD, BuiltInLabels.NEED);
        SearchFilter onlyFood = SearchFilter.ALL.withCategories(Collections.singleton(FOOD));
        assertTrue(onlyFood.matches(food) && !onlyFood.matches(none));
        SearchFilter notSet = SearchFilter.ALL.withCategories(Collections.singleton(SearchFilter.NOT_SET));
        assertTrue(notSet.matches(none) && !notSet.matches(food));
        SearchFilter both = SearchFilter.ALL.withCategories(Arrays.asList(FOOD, SearchFilter.NOT_SET));
        assertTrue(both.matches(none) && both.matches(food));
        SearchFilter want = onlyFood.withTypes(Collections.singleton(BuiltInLabels.WANT));
        assertFalse("all parts must match", want.matches(food));
        assertFalse(SearchFilter.ALL.withGroups(Collections.singleton(FOOD)).matches(food));
        assertTrue(SearchFilter.ALL.withGroups(Collections.singleton(GROUP)).matches(food));
    }

    @Test
    public void emptyFilter() {
        assertTrue(SearchFilter.ALL.isEmpty());
        assertTrue(SearchFilter.ALL.withText("  ").isEmpty());
        assertFalse(SearchFilter.ALL.withText("x").isEmpty());
        assertFalse(SearchFilter.ALL.withAmounts(null, 5L).isEmpty());
        assertTrue(SearchFilter.ALL.withAmounts(null, 5L).withAmounts(null, null).isEmpty());
    }

    @Test
    public void survivesProcessDeath() throws Exception {
        SearchFilter filter = SearchFilter.ALL.withText("a").withDates(LocalDate.of(2026, 1, 2), null)
            .withAmounts(1L, 2L).withGroups(Collections.singleton(GROUP))
            .withCategories(Arrays.asList(FOOD, SearchFilter.NOT_SET))
            .withTypes(Collections.singleton(BuiltInLabels.WANT));
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        new ObjectOutputStream(bytes).writeObject(filter);
        Object restored =
            new ObjectInputStream(new ByteArrayInputStream(bytes.toByteArray())).readObject();
        assertEquals(filter, restored);
        assertEquals(LocalDate.of(2026, 1, 2), ((SearchFilter) restored).fromDate());
    }

    @Test
    public void resultHasTheTotalAndKeepsTheOrder() {
        List<ExpenseItem> all = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            all.add(new ExpenseItem(expense(i % 2 == 0 ? "Tea" : "Bus", DAY.minusDays(i), i),
                "Mar 2026", null, null, null, null, null));
        }
        SearchResult result = SearchResult.of(SearchFilter.ALL.withText("tea"), all, "INR");
        assertEquals(Arrays.asList(all.get(0), all.get(2), all.get(4)), result.items);
        assertEquals(6, result.totalMinor);
    }

    @Test
    public void suggestions() {
        List<Expense> newestFirst = Arrays.asList(
            expense("tea", DAY, 700).withLabels(FOOD, BuiltInLabels.NEED),
            expense("Team lunch", DAY.minusDays(1), 900),
            expense("Tea", DAY.minusDays(2), 500),
            expense("Iced tea", DAY.minusDays(3), 300),
            expense("Coffee", DAY.minusDays(4), 300));
        List<TitleSuggestion> found = TitleSuggestion.find(newestFirst, " TE", 10);
        assertEquals("[tea, Team lunch, Iced tea]", found.toString());
        assertEquals(700, found.get(0).amountMinor);
        assertEquals(FOOD, found.get(0).categoryId);
        assertEquals(BuiltInLabels.NEED, found.get(0).typeId);
        assertEquals(2, TitleSuggestion.find(newestFirst, "te", 2).size());
        assertTrue(TitleSuggestion.find(newestFirst, " ", 10).isEmpty());
        assertTrue(TitleSuggestion.find(newestFirst, "xyz", 10).isEmpty());
    }

    /** Android may bring back what v7 had saved when the app is updated behind an open search. */
    @Test
    public void aFilterSavedByV7_stillWorks() throws Exception {
        SearchFilter old = SearchFilter.ALL.withText("tea");
        java.lang.reflect.Field currencies = SearchFilter.class.getDeclaredField("mCurrencies");
        currencies.setAccessible(true);
        currencies.set(old, null);
        java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
        new java.io.ObjectOutputStream(bytes).writeObject(old);
        Object read = new java.io.ObjectInputStream(
            new java.io.ByteArrayInputStream(bytes.toByteArray())).readObject();
        assertEquals(SearchFilter.ALL.withText("tea"), read);
    }

    /** What the released v7.0.0 and v10.0.0 write for the same search; only v10 knows currencies. */
    @Test
    public void aFilterSavedByV10_keepsItsDays() throws Exception {
        SearchFilter filter = SearchFilter.ALL.withText("goa")
            .withDates(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31))
            .withAmounts(1_000_00L, null, null)
            .withCategories(Collections.singleton(SearchFilter.NOT_SET));
        assertEquals(filter, read("filter-v7.ser"));
        SearchFilter v10 = read("filter-v10.ser");
        assertEquals(filter.withCurrencies(Collections.singleton("INR")), v10);
        assertNull("nobody knows how they were chosen", v10.period());
        assertEquals(LocalDate.of(2026, 12, 1), v10.firstDay(LocalDate.of(2027, 1, 2)));
        assertEquals(LocalDate.of(2026, 12, 31), v10.lastDay(LocalDate.of(2027, 1, 2)));
        assertNull("that of the app", v10.amountCurrency());
    }

    /** Every change of the filter keeps the tags, and so does the end of the process. */
    @Test
    public void tagsOfAFilter_stayWithIt() throws Exception {
        UUID goa = UUID.randomUUID();
        java.util.List<UUID> both = java.util.Arrays.asList(goa, SearchFilter.NOT_SET);
        SearchFilter filter = SearchFilter.ALL.withTags(both, true).withText("a")
            .withDates(LocalDate.of(2026, 12, 1), null).withPeriod(Period.THIS_MONTH)
            .withAmounts(1L, 2L, "INR").withGroups(both).withCategories(both).withTypes(both)
            .withCurrencies(Collections.singleton("INR"));
        assertEquals(new java.util.HashSet<>(both), filter.tagIds());
        assertTrue(filter.needsAllTags());
        java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
        new java.io.ObjectOutputStream(bytes).writeObject(filter);
        assertEquals(filter, new ObjectInputStream(
            new java.io.ByteArrayInputStream(bytes.toByteArray())).readObject());
        assertFalse(filter.equals(filter.withTags(both, false)));
        assertFalse(filter.equals(filter.withTags(Collections.singleton(goa), true)));
        assertFalse("one tag is any and all", filter.withTags(
            Collections.singleton(goa), true).needsAllTags());
        assertTrue("saved before there were tags", read("filter-v10.ser").tagIds().isEmpty());
    }

    /**
     * The files have the names that the classes had until v13.0, when all were in one folder. The app
     * does not have to know them: an update closes the open screens, and nothing else is stored so.
     */
    private static SearchFilter read(String file) throws Exception {
        try (ObjectInputStream in = new ObjectInputStream(
                SearchTest.class.getResourceAsStream("/" + file)) {
            @Override
            protected Class<?> resolveClass(ObjectStreamClass type)
                throws IOException, ClassNotFoundException {
                return type.getName().equals("androidsamples.java.ManageExpenses.SearchFilter")
                    ? SearchFilter.class : super.resolveClass(type);
            }
        }) {
            return (SearchFilter) in.readObject();
        }
    }
}
