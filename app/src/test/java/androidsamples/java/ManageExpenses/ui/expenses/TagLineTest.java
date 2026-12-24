package androidsamples.java.ManageExpenses.ui.expenses;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import androidsamples.java.ManageExpenses.data.model.Expense;

/** What a row of a list says about the tags of its expense. Every character is one wide here. */
public class TagLineTest {
    private static final List<String> THREE = Arrays.asList("Goa", "Holiday", "Work");

    private static String line(List<String> names, String reason, int width) {
        TagLine line = TagLine.of(names, reason, more -> "+" + more,
            tried -> tried.text.length() <= width);
        int end = line.start + line.length;
        return line.length == 0 ? line.text : line.text.substring(0, line.start) + "["
            + line.text.substring(line.start, end) + "]" + line.text.substring(end);
    }

    /** TAG-18 */
    @Test
    public void wholeNames_asManyAsFit() {
        assertEquals("Goa, Holiday, Work", line(THREE, null, 18));
        assertEquals("Goa, Holiday +1", line(THREE, null, 17));
        assertEquals("Goa, Holiday +1", line(THREE, null, 15));
        assertEquals("Goa +2", line(THREE, null, 14));
        assertEquals("Goa +2", line(THREE, null, 6));
    }

    @Test
    public void ifNotEvenTheFirstFits_itIsCut() {
        assertEquals("Holi… +1", line(Arrays.asList("Holiday", "Work"), null, 8));
        assertEquals("Holid…", line(List.of("Holiday"), null, 6));
        assertEquals("no space before the dots", "New…", line(List.of("New flat"), null, 5));
        assertEquals("no half emoji", "a…", line(List.of("a\uD83C\uDF55bcd"), null, 3));
        assertEquals("Holiday +1", line(Arrays.asList("Holiday", "Work"), null, 0));
    }

    /** FIL-2 */
    @Test
    public void theFoundTag_comesFirst_andIsMarked() {
        assertEquals("[Wor]k, Goa, Holiday", line(THREE, "wor", 18));
        assertEquals("[Wor]k +2", line(THREE, "wor", 8));
        assertEquals("[Caf]\u00E9, Goa", line(Arrays.asList("Goa", "Caf\u00E9"), "CAF", 20));
        assertEquals("[Goa], Holiday, Work", line(THREE, "o", 18).replace("G[o]a", "[Goa]"));
        assertEquals("the others stay as they are", THREE.toString().replaceAll("[\\[\\]]", ""),
            line(THREE, "nowhere", 40));
    }

    @Test
    public void theMatch_isThere_alsoIfTheNameIsCut() {
        List<String> name = List.of("Birthday of a friend");
        assertEquals("[Birth]d\u2026", line(name, "birth", 7));
        assertEquals("\u2026a [friend]", line(name, "friend", 9));
        assertEquals("\u2026y [of]\u2026", line(name, "of", 6));
    }

    @Test
    public void theReason_isATag_onlyIfNeitherTitleNorNoteHasTheText() {
        Expense taxi = new Expense(UUID.randomUUID(), UUID.randomUUID(), "Taxi",
            LocalDateTime.of(2026, 2, 14, 12, 0), 100).withNote("to the caf\u00E9");
        assertEquals("wor", TagLine.reason(taxi, "wor"));
        assertEquals("Wor k", TagLine.reason(taxi, " #Wor  k "));
        assertNull(TagLine.reason(taxi, "TAX"));
        assertNull(TagLine.reason(taxi, "cafe"));
        assertNull(TagLine.reason(taxi, " "));
        assertNull(TagLine.reason(taxi, "#"));
    }
}
