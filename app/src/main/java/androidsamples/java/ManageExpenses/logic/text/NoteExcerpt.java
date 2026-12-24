package androidsamples.java.ManageExpenses.logic.text;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import androidsamples.java.ManageExpenses.data.model.Expense;

/** The part of a note that a search has found. Pure Java. */
public final class NoteExcerpt {
    /** Characters before the match. Few, so that the match is visible even in a large font. */
    private static final int BEFORE = 16;
    /** Characters after it; the row cuts off what it has no room for. */
    private static final int AFTER = 80;

    /** On one line, with dots where something is left out. */
    @NonNull public final String text;
    /** Where the match is in {@link #text}. */
    public final int start;
    public final int length;

    private NoteExcerpt(String text, int start, int length) {
        this.text = text;
        this.start = start;
        this.length = length;
    }

    /** @return null if the title contains the text, or neither does */
    @Nullable
    public static NoteExcerpt of(@NonNull Expense expense, @NonNull String searched) {
        String note = expense.note;
        if (note == null || searched.trim().isEmpty()
            || Texts.searchKey(expense.title).contains(Texts.searchKey(searched))) {
            return null;
        }
        int[] found = Texts.find(note, searched);
        if (found == null) return null;
        int from = Math.max(0, found[0] - BEFORE);
        if (from > 0) from = startOfWord(note, from, found[0]);
        String before = oneLine(note.substring(from, found[0]));
        if (from > 0) before = "…" + before;
        else before = before.replaceFirst("^ +", "");
        String match = oneLine(note.substring(found[0], found[1]));
        String rest = note.substring(found[1]);
        String after = oneLine(Texts.cut(rest, AFTER));
        if (rest.length() > AFTER) after += "…";
        return new NoteExcerpt(before + match + after, before.length(), match.length());
    }

    /** The first beginning of a word in the range, or the start of the range if there is none. */
    private static int startOfWord(String text, int from, int to) {
        for (int i = from; i < to; i++) {
            if (Character.isWhitespace(text.charAt(i - 1))
                && !Character.isWhitespace(text.charAt(i))) {
                return i;
            }
        }
        // Not in the middle of an emoji.
        return Character.isLowSurrogate(text.charAt(from)) ? from + 1 : from;
    }

    private static String oneLine(String text) {
        return text.replaceAll("\\s+", " ");
    }
}
