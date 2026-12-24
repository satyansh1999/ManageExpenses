package androidsamples.java.ManageExpenses.logic.tags;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.UUID;

import androidsamples.java.ManageExpenses.data.model.Tag;

/** The rules for names of tags (TAG-1 to TAG-6), and the order of tags. */
public class TagNamesTest {
    private static final String CAFE = "Caf\u00E9";
    private static final String CAFE_IN_PARTS = "Cafe\u0301";

    @Test
    public void clean_exampleOfTheSpecification() {
        assertEquals("Goa 2026", TagNames.clean("#  Goa   2026 "));
    }

    @Test
    public void clean_numberSigns() {
        assertEquals("C#", TagNames.clean("C#"));
        assertEquals("a#b", TagNames.clean("##a#b"));
        assertEquals("goa", TagNames.clean(" # # goa"));
        assertEquals("", TagNames.clean("###"));
        String keycap = "#\uFE0F\u20E3"; // an emoji that begins with a number sign
        assertEquals(keycap + " 1", TagNames.clean("#" + keycap + " 1"));
    }

    @Test
    public void clean_everyKindOfSpace() {
        for (String space : new String[] {" ", "\u00A0", "\u2007", "\u202F", "\u3000", "\u2003", "\u2000",
            "\t", "\n", "\u0085", "\u2028", "\u0000"}) {
            assertEquals("Road trip", TagNames.clean(space + "Road" + space + " " + space + "trip" + space));
        }
        assertEquals("Goa", TagNames.clean("\uFEFFG\u200Bo\u2060a"));
        assertEquals("", TagNames.clean(" \u00A0\u200B"));
    }

    @Test
    public void accentsOfTheirOwn_becomeOneLetter() {
        assertEquals(CAFE, TagNames.clean(CAFE_IN_PARTS));
        assertEquals(TagNames.key(CAFE), TagNames.key(CAFE_IN_PARTS));
        assertEquals(CAFE, TagNames.clean("Cafe\u200B\u0301"));
    }

    @Test
    public void key_ignoresCaseAndCleaning_butNotAccents() {
        for (String same : new String[] {"goa 2026", "GOA 2026", "#Goa  2026", " Goa\u00A02026 "}) {
            assertEquals(TagNames.key("Goa 2026"), TagNames.key(same));
        }
        assertNotEquals(TagNames.key("Cafe"), TagNames.key(CAFE));
        assertNotEquals(TagNames.key("C"), TagNames.key("C#"));
        assertEquals("sigma", TagNames.key("\u039F\u03A3"), TagNames.key("\u03BF\u03C2"));
    }

    @Test
    public void otherScriptsAndEmoji_stay() {
        String hindi = "\u0917\u094B\u0935\u093E \u092F\u093E\u0924\u094D\u0930\u093E"; // Goa trip
        String family = "\uD83D\uDC68\u200D\uD83D\uDC69\u200D\uD83D\uDC67"; // joined by characters
        for (String name : new String[] {hindi, family, "\uD83C\uDFD6\uFE0F Goa", "\u65C5\u884C",
            "\"x\" (1/2)"}) {
            assertEquals(name, TagNames.clean(name));
            assertNull(TagNames.problem(name));
        }
    }

    @Test
    public void problem() {
        String thirty = String.join("", Collections.nCopies(30, "x"));
        assertNull(TagNames.problem(thirty));
        assertNull("counted when it is clean", TagNames.problem("# " + thirty + "  "));
        assertEquals(TagNames.Problem.TOO_LONG, TagNames.problem(thirty + "x"));
        assertEquals("as titles are counted", TagNames.Problem.TOO_LONG,
            TagNames.problem(String.join("", Collections.nCopies(16, "\uD83C\uDF55"))));
        assertEquals(TagNames.Problem.EMPTY, TagNames.problem(" # "));
        assertEquals(TagNames.Problem.SEPARATOR, TagNames.problem("a, b"));
        assertEquals(TagNames.Problem.SEPARATOR, TagNames.problem("a;"));
        assertEquals("the Greek question mark", TagNames.Problem.SEPARATOR, TagNames.problem("a\u037Eb"));
    }

    /** Example B, and the table of example F. */
    @Test
    public void split_examplesOfTheSpecification() {
        assertEquals(Arrays.asList("goa", "cafe", "Road trip"), TagNames.split("#goa, cafe;  Road  trip "));
        assertEquals(Arrays.asList("Goa", "Work", "Fun"), TagNames.split("Goa, Work; Fun"));
        assertEquals(Arrays.asList("goa", "Work"), TagNames.split("goa, Work"));
        assertEquals(Arrays.asList("Goa", "Work"), TagNames.split("Goa;Work;goa"));
        assertEquals(Collections.singletonList("Work"), TagNames.split(" #Work , , ;"));
        assertTrue(TagNames.split("").isEmpty());
        assertTrue(TagNames.split(" ,;# \n").isEmpty());
    }

    @Test
    public void split_atLinesAndTabs() {
        assertEquals(Arrays.asList("a", "b", "c", "d", "e"), TagNames.split("a\r\nb\tc\u2028d\u037Ee"));
    }

    @Test
    public void shorten() {
        String name = String.join("", Collections.nCopies(29, "x"));
        assertEquals(name + "y", TagNames.shorten(name + "yz"));
        assertEquals("no space at the end", name, TagNames.shorten(name + " yz"));
        assertEquals("no half emoji", name, TagNames.shorten(name + "\uD83C\uDF55"));
        assertEquals("Goa", TagNames.shorten("#Goa "));
        assertTrue("never like an id",
            TagNames.shorten(UUID.randomUUID().toString()).length() < 36);
    }

    /** Whatever is typed: cleaning twice changes nothing, and what is stored is allowed. */
    @Test
    public void anyText() {
        String[] parts = {"#", " ", ",", ";", "\n", "\u00A0", "\u200B", "a", "E", "e\u0301", "\u0301",
            "\uFE0F", "\u20E3", "\u037E", "\uD83C\uDF55", "\u0130", "\u00DF", "\u0915\u093F",
            "\uD83C", "\u2000", "\u212B"};
        Random random = new Random(1);
        for (int i = 0; i < 20_000; i++) {
            StringBuilder typed = new StringBuilder();
            for (int k = random.nextInt(12); k >= 0; k--) typed.append(parts[random.nextInt(parts.length)]);
            String text = typed.toString();
            String clean = TagNames.clean(text);
            assertEquals(text, clean, TagNames.clean(clean));
            assertEquals(text, TagNames.key(text), TagNames.key(clean));
            List<String> names = TagNames.split(text);
            assertEquals(text, names, TagNames.split(String.join(", ", names)));
            for (String name : names) {
                String shorter = TagNames.shorten(name);
                assertNull(text, TagNames.problem(shorter));
                assertEquals(text, shorter, TagNames.clean(shorter));
            }
        }
    }

    // Tags

    private static Tag tag(String name) {
        return new Tag(UUID.nameUUIDFromBytes(name.getBytes()), name);
    }

    @Test
    public void tags_areAlphabetical_withoutCaseAndAccents() {
        Tags tags = Tags.of(Arrays.asList(tag("Zoo"), tag("\u00C9cole"), tag(CAFE), tag("work"), tag("Eat"),
            tag("cafe"), tag("Goa")));
        assertEquals("[cafe, " + CAFE + ", Eat, \u00C9cole, Goa, work, Zoo]", tags.all().toString());
        assertEquals(Arrays.asList("cafe", "Goa", "Zoo"), tags.names(Arrays.asList(
            tag("Zoo").id, tag("Goa").id, UUID.randomUUID(), tag("cafe").id, tag("Goa").id)));
    }

    @Test
    public void tags_areFoundByIdAndName() {
        Tags tags = Tags.of(Arrays.asList(tag("Goa"), tag(CAFE)));
        assertEquals(tag("Goa"), tags.named("# GOA "));
        assertEquals(tag(CAFE), tags.named(CAFE_IN_PARTS));
        assertNull(tags.named("cafe"));
        assertEquals(tag("Goa"), tags.byId(tag("Goa").id));
        assertNull(tags.byId(UUID.randomUUID()));
        assertTrue(Tags.NONE.isEmpty());
        assertFalse(tags.isEmpty());
        assertEquals(tags, Tags.of(Arrays.asList(tag(CAFE), tag("Goa"))));
    }

    // TagInput

    @Test
    public void input_isATagThatExists_orANewName() {
        Tags tags = Tags.of(Collections.singletonList(tag("Goa")));
        assertEquals(TagInput.existing(tag("Goa").id), TagInput.typed("#goa", tags));
        assertEquals("Goa", TagInput.typed("#goa", tags).nameIn(tags));
        assertEquals(TagInput.named("Trip"), TagInput.typed(" #Trip ", tags));
        assertEquals("Trip", TagInput.typed(" #Trip ", tags).nameIn(tags));
        assertNull("deleted", TagInput.existing(UUID.randomUUID()).nameIn(tags));
    }

    @Test
    public void input_survivesTheEndOfTheProcess() {
        List<TagInput> inputs = Arrays.asList(TagInput.existing(tag("Goa").id), TagInput.named("id:x"),
            TagInput.named("new: " + CAFE), TagInput.named("\uD83C\uDF55"));
        assertEquals(inputs, TagInput.fromStrings(TagInput.toStrings(inputs)));
        assertTrue("the state of v12", TagInput.fromStrings(null).isEmpty());
    }
}
