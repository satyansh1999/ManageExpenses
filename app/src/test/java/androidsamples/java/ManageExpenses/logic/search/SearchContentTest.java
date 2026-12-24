package androidsamples.java.ManageExpenses.logic.search;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.ExpenseItem;
import androidsamples.java.ManageExpenses.logic.money.Rates;
import androidsamples.java.ManageExpenses.logic.time.Period;

/** The stored form of saved searches (SAVE-1, SAVE-23, UPD-5). */
@RunWith(AndroidJUnit4.class)
public class SearchContentTest {
    private static final UUID A = UUID.fromString("aaaaaaaa-1111-4222-8333-444444444444");
    private static final UUID B = UUID.fromString("bbbbbbbb-1111-4222-8333-444444444444");
    private static final UUID C = UUID.fromString("cccccccc-1111-4222-8333-444444444444");
    private static final LocalDate DAY = LocalDate.of(2026, 12, 24);

    /** Each part alone, with the text that is stored. If one of these changes, saved searches break. */
    private static Map<String, SearchFilter> parts() {
        SearchFilter all = SearchFilter.ALL;
        Map<String, SearchFilter> parts = new LinkedHashMap<>();
        parts.put("", all);
        parts.put("\"text\":\"a \\\"b\\\" #goa \"", all.withText("a \"b\" #goa "));
        parts.put("\"period\":\"THIS_MONTH\"", all.withPeriod(Period.THIS_MONTH));
        parts.put("\"period\":\"LAST_MONTH\"", all.withPeriod(Period.LAST_MONTH));
        parts.put("\"period\":\"THIS_YEAR\"", all.withPeriod(Period.THIS_YEAR));
        parts.put("\"from\":\"2026-12-01\"", all.withDates(LocalDate.of(2026, 12, 1), null));
        parts.put("\"from\":\"2026-12-01\",\"to\":\"2026-12-31\"",
            all.withDates(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31)));
        parts.put("\"min\":100000,\"currency\":\"INR\"", all.withAmounts(100_000L, null, "INR"));
        parts.put("\"min\":-5,\"max\":9200000000000,\"currency\":\"USD\"",
            all.withAmounts(-5L, 9_200_000_000_000L, "USD"));
        parts.put("\"max\":7", all.withAmounts(null, 7L, null));
        parts.put("\"categories\":[\"" + A + "\",\"none\"]",
            all.withCategories(Arrays.asList(SearchFilter.NOT_SET, A)));
        parts.put("\"types\":[\"none\"]", all.withTypes(Collections.singleton(SearchFilter.NOT_SET)));
        parts.put("\"groups\":[\"" + A + "\",\"" + B + "\"]", all.withGroups(Arrays.asList(B, A)));
        parts.put("\"currencies\":[\"EUR\",\"INR\"]", all.withCurrencies(Arrays.asList("INR", "EUR")));
        parts.put("\"tags\":[\"" + A + "\"],\"tagMode\":\"any\"",
            all.withTags(Collections.singleton(A), true)); // no difference with one tag
        parts.put("\"tags\":[\"" + A + "\",\"none\"],\"tagMode\":\"any\"",
            all.withTags(Arrays.asList(SearchFilter.NOT_SET, A), false));
        parts.put("\"tags\":[\"" + A + "\",\"" + B + "\"],\"tagMode\":\"all\"",
            all.withTags(Arrays.asList(A, B), true));
        return parts;
    }

    @Test
    public void eachPart_isWrittenAndRead() {
        parts().forEach((json, filter) -> {
            String text = "{" + json + (json.isEmpty() ? "" : ",") + "\"order\":\"OLDEST_FIRST\"}";
            assertEquals(text, SearchContent.write(filter, SortOrder.OLDEST_FIRST));
            SearchContent read = SearchContent.read(text);
            assertEquals(text, filter, read.filter);
            assertEquals(SortOrder.OLDEST_FIRST, read.order);
            assertFalse(read.isDamaged);
        });
        for (SortOrder order : SortOrder.values()) {
            assertEquals(order, SearchContent.read(SearchContent.write(SearchFilter.ALL, order)).order);
        }
    }

    @Test
    public void allPartsTogether() {
        SearchFilter filter = SearchFilter.ALL.withText("\u0917\u094B\u0935\u093E \uD83C\uDF55")
            .withPeriod(Period.LAST_MONTH).withAmounts(1L, 2L, "JPY").withCategories(Set.of(A))
            .withTypes(Set.of(B)).withGroups(Set.of(C)).withCurrencies(Set.of("USD"))
            .withTags(Set.of(A, B, C), true);
        SearchContent read = SearchContent.read(SearchContent.write(filter, SortOrder.LARGEST_FIRST));
        assertEquals(filter, read.filter);
        assertTrue(read.filter.needsAllTags());
        assertFalse(read.isDamaged);
    }

    @Test
    public void unknownNames_areIgnored() {
        SearchContent read = SearchContent.read(
            "{\"future\":{\"x\":[1]},\"text\":\"goa\",\"order\":\"NEWEST_FIRST\",\"colour\":null}");
        assertEquals(SearchFilter.ALL.withText("goa"), read.filter);
        assertFalse(read.isDamaged);
    }

    /** A part that is damaged, or from a later version, must not make the search find more. */
    @Test
    public void damagedParts_findNothing_andLeaveTheOthers() {
        String[] damaged = {"\"text\":5", "\"text\":null", "\"period\":\"NEXT_MONTH\"", "\"period\":7",
            "\"from\":\"2026-13-01\"", "\"to\":\"soon\"", "\"from\":20261201", "\"from\":null",
            "\"min\":\"5\"", "\"max\":1.5", "\"min\":1,\"max\":[]", "\"min\":99999999999999999999",
            "\"min\":1,\"currency\":3", "\"categories\":[\"x\"]", "\"categories\":\"" + A + "\"",
            "\"types\":[null]", "\"types\":[\"1-1-1-1-1\"]", "\"groups\":[{}]", "\"groups\":7",
            "\"currencies\":[1]", "\"currencies\":{}", "\"tags\":[\"goa\"]", "\"tags\":null",
            "\"tags\":[\"" + A + "\"],\"tagMode\":\"none of them\"",
            "\"tags\":[\"none\"],\"tagMode\":1"};
        List<ExpenseItem> items = items();
        for (String part : damaged) {
            SearchContent read = SearchContent.read("{" + part + ",\"order\":\"OLDEST_FIRST\"}");
            assertTrue(part, read.isDamaged);
            assertEquals(part, SortOrder.OLDEST_FIRST, read.order);
            assertTrue(part, find(read.filter, items).isEmpty());
            // Once it is saved again, it still finds nothing.
            SearchFilter again = SearchContent.read(SearchContent.write(read.filter, read.order)).filter;
            assertEquals(part, read.filter, again);
        }
        SearchContent mixed = SearchContent.read("{\"text\":\"tea\",\"min\":\"5\",\"period\":\"THIS_YEAR\"}");
        assertEquals("tea", mixed.filter.text());
        assertEquals(Period.THIS_YEAR, mixed.filter.period());
        // Taking the damaged part out, as the cross of its chip does, leaves the rest.
        assertEquals(1, find(mixed.filter.withAmounts(null, null, null), items).size());
    }

    /** With other values in the same list, those still work, as after a deletion. */
    @Test
    public void damagedValueInAList_leavesTheOtherValues() {
        SearchContent read =
            SearchContent.read("{\"categories\":[\"none\",\"x\"],\"currencies\":[\"INR\",2]}");
        assertTrue(read.isDamaged);
        assertEquals(2, find(read.filter, items()).size());
    }

    @Test
    public void unknownOrder_isTheUsualOne() {
        for (String order : new String[] {"\"BY_TITLE\"", "4"}) {
            SearchContent read = SearchContent.read("{\"text\":\"tea\",\"order\":" + order + "}");
            assertEquals(SortOrder.NEWEST_FIRST, read.order);
            assertTrue(read.isDamaged);
            assertEquals(1, find(read.filter, items()).size());
        }
        assertFalse(SearchContent.read("{}").isDamaged);
    }

    @Test
    public void whatIsNoObject_findsNothing() {
        String brackets = String.join("", Collections.nCopies(100_000, "["));
        for (String text : new String[] {"", " ", "null", "[]", "5", "{", "{\"text\":", "goa",
            brackets}) {
            SearchContent read = SearchContent.read(text);
            assertTrue(read.isDamaged);
            assertFalse(read.filter.isEmpty());
            assertTrue(find(read.filter, items()).isEmpty());
            assertSame(text, SearchContent.withIds(text, SearchContent.TAGS, Map.of(A, B)));
        }
    }

    /** Whatever happens to a stored text, reading it does not fail. */
    @Test
    public void anyDamage_canBeRead() {
        Random random = new Random(3);
        for (String json : parts().keySet()) {
            String text = "{" + json + ",\"order\":\"NEWEST_FIRST\"}";
            for (int i = 0; i < 300; i++) {
                StringBuilder damaged = new StringBuilder(text);
                for (int k = random.nextInt(3); k >= 0; k--) {
                    int at = random.nextInt(damaged.length());
                    if (random.nextBoolean()) damaged.deleteCharAt(at);
                    else damaged.setCharAt(at, "\"{}[]:,0x-".charAt(random.nextInt(10)));
                }
                SearchContent read = SearchContent.read(damaged.toString());
                assertEquals(read, SearchContent.read(SearchContent.write(read.filter, read.order)));
                SearchContent.withIds(damaged.toString(), SearchContent.TAGS, Map.of(A, B));
            }
        }
    }

    /** SAVE-25: after a merge the remaining tag is there once, and nothing else has changed. */
    @Test
    public void withIds_afterAMerge() throws Exception {
        String text = "{\"future\":1,\"tags\":[\"" + A + "\",\"" + B + "\",7],\"tagMode\":\"all\","
            + "\"groups\":[\"" + A + "\"],\"min\":\"broken\"}";
        String merged = SearchContent.withIds(text, SearchContent.TAGS, Map.of(A, B));
        JSONObject json = new JSONObject(merged);
        assertEquals("[\"" + B + "\",7]", json.getJSONArray("tags").toString());
        assertEquals("[\"" + A + "\"]", json.getJSONArray("groups").toString());
        assertEquals(1, json.getInt("future"));
        assertEquals("broken", json.getString("min"));

        String both = SearchContent.write(SearchFilter.ALL.withTags(Set.of(A, B), true), SortOrder.NEWEST_FIRST);
        assertEquals("all of Goa, Work is now Work alone",
            SearchFilter.ALL.withTags(Set.of(B), false),
            SearchContent.read(SearchContent.withIds(both, SearchContent.TAGS, Map.of(A, B))).filter);
        assertSame(both, SearchContent.withIds(both, SearchContent.TAGS, Map.of(C, A)));
        assertSame(both, SearchContent.withIds(both, SearchContent.GROUPS, Map.of(A, C)));
    }

    /** Two ids can change places, and "Not set" is no id. */
    @Test
    public void withIds_forARestore() {
        Map<UUID, UUID> swap = new HashMap<>(Map.of(A, B, B, A, SearchFilter.NOT_SET, C));
        SearchFilter filter = SearchFilter.ALL.withCategories(
            new HashSet<>(Arrays.asList(A, B, SearchFilter.NOT_SET)));
        String text = SearchContent.write(filter, SortOrder.NEWEST_FIRST);
        assertEquals(filter, SearchContent.read(
            SearchContent.withIds(text, SearchContent.CATEGORIES, swap)).filter);
    }

    @Test
    public void equals_isAboutWhatIsSearched() {
        SearchContent one = SearchContent.read("{\"text\":\"a\",\"tags\":[\"" + A + "\",\"" + B + "\"]}");
        SearchContent same = SearchContent.read("{\"tags\":[\"" + B + "\",\"" + A + "\"],\"tagMode\":\"any\","
            + "\"text\":\"a\",\"order\":\"NEWEST_FIRST\"}");
        assertEquals(one, same);
        assertEquals(one.hashCode(), same.hashCode());
        assertNotEquals(one, SearchContent.read("{\"text\":\"a\"}"));
        assertNotEquals(one, SearchContent.read("{\"text\":\"a\",\"tags\":[\"" + A + "\",\"" + B
            + "\"],\"order\":\"OLDEST_FIRST\"}"));
        assertNull(same.filter.amountCurrency());
    }

    /** Until lists go by their tags, a filter for tags must not show expenses without them. */
    @Test
    public void filterForTags_neverShowsWhatHasNone() {
        assertTrue(find(SearchFilter.ALL.withTags(Set.of(A), false), items()).isEmpty());
        assertFalse(SearchFilter.ALL.withTags(Set.of(A), false).isEmpty());
        assertEquals(SearchFilter.ALL, SearchFilter.ALL.withTags(Set.of(A), false).withTags(Set.of(), true));
    }

    private static List<ExpenseItem> find(SearchFilter filter, List<ExpenseItem> items) {
        return SearchResult.of(filter, items, "INR", new SearchFacts(DAY, Rates.NEW_APP)).items;
    }

    /** Without categories; one of them with a title that says "tea". */
    private static List<ExpenseItem> items() {
        LocalDateTime date = DAY.atTime(9, 0);
        UUID group = UUID.randomUUID();
        return Arrays.asList(
            new ExpenseItem(new Expense(UUID.randomUUID(), group, "Tea", date, 500), "Food", null, null,
                null, null, null),
            new ExpenseItem(new Expense(UUID.randomUUID(), group, "Bus", date, 100), "Food", null, null,
                null, null, null));
    }
}
