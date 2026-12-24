package androidsamples.java.ManageExpenses.logic.tags;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.Tag;

/** Which tags are offered, in which order (TAG-14 to TAG-16). */
public class TagSuggestionsTest {
    private final List<Tag> mTags = new ArrayList<>();
    private final Map<UUID, LocalDate> mLastUsed = new HashMap<>();

    /** @param day of December, or 0 for a tag that no expense has */
    private Tag tag(String name, int day) {
        Tag tag = new Tag(UUID.randomUUID(), name);
        mTags.add(tag);
        if (day > 0) mLastUsed.put(tag.id, LocalDate.of(2026, 12, day));
        return tag;
    }

    private List<String> find(String typed, List<Tag> ofTitle, Tag... chosen) {
        List<UUID> titleIds = new ArrayList<>();
        for (Tag tag : ofTitle) titleIds.add(tag.id);
        List<UUID> chosenIds = new ArrayList<>();
        for (Tag tag : chosen) chosenIds.add(tag.id);
        List<String> names = new ArrayList<>();
        for (Tag tag : TagSuggestions.find(Tags.of(mTags), mLastUsed, titleIds, typed, chosenIds)) {
            names.add(tag.name);
        }
        return names;
    }

    private static List<Tag> none() {
        return Collections.emptyList();
    }

    @Test
    public void exampleC() {
        tag("Goa", 11);
        Tag work = tag("Work", 5);
        tag("Gym", 0);
        assertEquals(Arrays.asList("Work", "Goa"), find("", List.of(work))); // the title "taxi"
        assertEquals(Arrays.asList("Goa", "Work"), find("", none())); // "Bus"
        assertEquals(Arrays.asList("Goa", "Gym"), find("g", none()));
        assertEquals(Arrays.asList("Goa", "Work"), find("o", none()));
    }

    @Test
    public void nothingTyped_atMostEight_equalDaysAlphabetical() {
        for (String name : new String[] {"j", "i", "h", "g", "f", "e", "d", "c", "b", "a"}) tag(name, 3);
        Tag latest = tag("z", 4);
        Tag unused = tag("unused", 0);
        assertEquals(Arrays.asList("z", "a", "b", "c", "d", "e", "f", "g"), find("", none()));
        assertEquals("one of the title, even if it has no day",
            Arrays.asList("unused", "z", "a", "b", "c", "d", "e", "f"), find(" # ", List.of(unused)));
        assertEquals(Arrays.asList("a", "b", "c", "d", "e", "f", "g", "h"),
            find("", List.of(latest), latest));
    }

    @Test
    public void typed_beginningFirst_thenOtherWords_thenTheRest() {
        tag("Big trip", 20);
        tag("Strip", 25);
        tag("Trip old", 1);
        tag("Tripod", 2);
        tag("Trip unused", 0);
        tag("Road-trip", 21);
        tag("Goa", 26);
        assertEquals(Arrays.asList("Tripod", "Trip old", "Trip unused", "Road-trip", "Big trip", "Strip"),
            find("#TRIP", none()));
        assertEquals("a second place in the name counts", Arrays.asList("Xtrip trip", "Strip"),
            typedAmong("trip", "Strip", "Xtrip trip"));
    }

    private static List<String> typedAmong(String typed, String... names) {
        TagSuggestionsTest other = new TagSuggestionsTest();
        for (String name : names) other.tag(name, 1);
        return other.find(typed, none());
    }

    @Test
    public void typed_ignoresAccents_andAtMostTwenty() {
        for (int i = 10; i < 40; i++) tag("Caf\u00E9 " + i, 0);
        List<String> found = find("cafe", none());
        assertEquals(20, found.size());
        assertEquals("Caf\u00E9 10", found.get(0));
        assertTrue(find("nothing", none()).isEmpty());
    }

    /** A vowel sign in the middle of a Hindi word does not begin a new one. */
    @Test
    public void typed_marksBelongToTheWord() {
        // The letter "ta" after a vowel sign, and after a space
        assertEquals(Arrays.asList("\u0915 \u0924", "\u0915\u093E\u0924"),
            typedAmong("\u0924", "\u0915\u093E\u0924", "\u0915 \u0924"));
    }

    @Test
    public void latestWithTitle_theWholeOne() {
        LocalDateTime day = LocalDateTime.of(2026, 12, 5, 9, 0);
        UUID group = UUID.randomUUID();
        Expense stand = new Expense(UUID.randomUUID(), group, "Taxi stand", day.plusDays(1), 1);
        Expense taxi = new Expense(UUID.randomUUID(), group, "T\u00E1xi ", day, 1);
        Expense older = new Expense(UUID.randomUUID(), group, "taxi", day.minusDays(1), 1);
        List<Expense> all = Arrays.asList(stand, taxi, older);
        assertEquals(taxi, TagSuggestions.latestWithTitle(all, " TAXI"));
        assertNull(TagSuggestions.latestWithTitle(all, "tax"));
        assertNull(TagSuggestions.latestWithTitle(all, " "));
    }
}
