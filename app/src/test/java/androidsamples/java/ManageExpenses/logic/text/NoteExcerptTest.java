package androidsamples.java.ManageExpenses.logic.text;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDateTime;
import java.util.UUID;

import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.logic.search.SearchFilter;

/** What the search shows of a note. */
public class NoteExcerptTest {
    private static Expense tea(String note) {
        return new Expense(UUID.randomUUID(), UUID.randomUUID(), "Tea", LocalDateTime.MIN, 100)
            .withNote(note);
    }

    /** The excerpt with the match in brackets. */
    private static String excerpt(String note, String searched) {
        NoteExcerpt found = NoteExcerpt.of(tea(note), searched);
        if (found == null) return null;
        int end = found.start + found.length;
        return found.text.substring(0, found.start) + "[" + found.text.substring(found.start, end)
            + "]" + found.text.substring(end);
    }

    @Test
    public void onlyWhenTheTitleDoesNotMatch() {
        assertNull(excerpt("tea with milk", "TEA"));
        assertNull(excerpt("with milk", "sugar"));
        assertNull(excerpt("with milk", " "));
        assertNull(excerpt(null, "milk"));
        assertEquals("with [milk]", excerpt("with milk", " MILK "));
    }

    @Test
    public void ignoresAccents_andMarksTheOriginal() {
        assertEquals("im [Café] am Eck", excerpt("im Café am Eck", "cafe"));
        assertEquals("im [Cafe\u0301] am Eck", excerpt("im Cafe\u0301 am Eck", "café"));
        assertEquals("[Straße] 5", excerpt("Straße 5", "strasse"));
        assertEquals("[Stra]ße 5", excerpt("Straße 5", "stra"));
        assertEquals("[ΟΔΟΣ] 5", excerpt("ΟΔΟΣ 5", "οδος"));
        assertEquals("a 🍵 [b]", excerpt("a 🍵 b", "b"));
    }

    @Test
    public void shortensLongNotes_atAWord_onOneLine() {
        assertEquals("…it from the [milk] man",
            excerpt("We bought it\nfrom the milk\nman", "milk"));
        assertEquals("[x]" + "y".repeat(80) + "…", excerpt("x" + "y".repeat(500), "x"));
        assertEquals("…" + "y".repeat(16) + "[x]", excerpt("y".repeat(500) + "x", "x"));
        assertEquals("[a b]", excerpt("\n a b", "a b"));
    }

    /** Whatever the search finds must have an excerpt, or the row could not say why it is there. */
    @Test
    public void agreesWithTheSearch() {
        String[] notes = {"Crème brûlée", "naïve ŁÓDŹ", "Æsop œuvre", "İstanbul ılık", "ﬃ ß", "हिन्दी नोट"};
        for (String note : notes) {
            for (int from = 0; from < note.length(); from++) {
                for (int to = from + 1; to <= note.length(); to++) {
                    String part = note.substring(from, to);
                    boolean matches = SearchFilter.ALL.withText(part).matches(tea(note));
                    if (!matches || Texts.searchKey(part).isEmpty()
                        || "tea".contains(Texts.searchKey(part))) continue;
                    NoteExcerpt found = NoteExcerpt.of(tea(note), part);
                    assertNotNull(note + ": " + part, found);
                    assertTrue(found.start + found.length <= found.text.length());
                }
            }
        }
    }
}
