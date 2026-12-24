package androidsamples.java.ManageExpenses.logic.tags;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import androidsamples.java.ManageExpenses.data.backup.CsvBackup;
import androidsamples.java.ManageExpenses.logic.text.Texts;

/**
 * The rules for the names of tags: what a tag may be called, which names are the same, and where one
 * ends and the next begins. Pure Java.
 */
public final class TagNames {
    /**
     * The longest name, counted like the title of an expense. Never 36 or more: {@link CsvBackup}
     * could take such a tag for the id of an expense.
     */
    public static final int MAX_LENGTH = 30;
    /** Expenses from a file can have more; those stay. */
    public static final int MAX_PER_EXPENSE = 10;

    /** Why a name cannot be that of a tag. */
    public enum Problem {
        /** Nothing is left of it. While tags are typed this is no error: there is just no tag. */
        EMPTY,
        TOO_LONG,
        /** It contains a comma or a semicolon, which end a tag. */
        SEPARATOR
    }

    private TagNames() {}

    /**
     * The name as it is stored: without number signs at the start and without spaces around it, with
     * one space between words, and with accents as a part of their letter. Cleaning it again
     * changes nothing. This also prepares what is typed to search for tags.
     */
    @NonNull
    public static String clean(@NonNull String name) {
        String clean = cleanSpaces(name);
        int start = 0;
        while (start < clean.length() && (clean.charAt(start) == ' ' || isNumberSign(clean, start))) {
            start++;
        }
        return start == 0 ? clean : cleanSpaces(clean.substring(start));
    }

    /** Not if it is the beginning of the emoji of a key, which would be broken without it. */
    private static boolean isNumberSign(String text, int at) {
        if (text.charAt(at) != '#') return false;
        char next = at + 1 < text.length() ? text.charAt(at + 1) : ' ';
        return next != '\uFE0F' && next != '\u20E3';
    }

    /** As {@link #clean}, but leaves number signs. For names of other things. */
    @NonNull
    public static String cleanSpaces(@NonNull String text) {
        StringBuilder clean = new StringBuilder(text.length());
        String visible = text.replaceAll("[\u200B\u2060\uFEFF]", ""); // spaces without a width
        String composed = Normalizer.normalize(visible, Normalizer.Form.NFC);
        boolean space = false;
        for (int i = 0; i < composed.length(); i++) {
            char c = composed.charAt(i);
            if (Character.isWhitespace(c) || Character.isSpaceChar(c) || Character.isISOControl(c)) {
                space = true;
            } else {
                if (space && clean.length() > 0) clean.append(' ');
                space = false;
                clean.append(c);
            }
        }
        return clean.toString();
    }

    /** Two names are the same tag if their keys are equal: ignores case, and what is cleaned. */
    @NonNull
    public static String key(@NonNull String name) {
        return Texts.nameKey(clean(name));
    }

    /** @return why no tag can have this name, or null if one can */
    @Nullable
    public static Problem problem(@NonNull String name) {
        String clean = clean(name);
        if (clean.isEmpty()) return Problem.EMPTY;
        for (int i = 0; i < clean.length(); i++) {
            if (isSeparator(clean.charAt(i))) return Problem.SEPARATOR;
        }
        return clean.length() > MAX_LENGTH ? Problem.TOO_LONG : null;
    }

    /**
     * The tags in a text that was typed, pasted or read from a file, cleaned, in their order. Leaves
     * out empty ones, and those that are the same as one before. They can be too long.
     */
    @NonNull
    public static List<String> split(@NonNull String text) {
        List<String> names = new ArrayList<>();
        Set<String> keys = new HashSet<>();
        // First, because the Greek question mark becomes a semicolon.
        String composed = Normalizer.normalize(text, Normalizer.Form.NFC);
        int start = 0;
        for (int i = 0; i <= composed.length(); i++) {
            if (i < composed.length() && !isSeparator(composed.charAt(i))) continue;
            String name = clean(composed.substring(start, i));
            if (!name.isEmpty() && keys.add(key(name))) names.add(name);
            start = i + 1;
        }
        return names;
    }

    /** Whether a tag ends here: a comma, a semicolon, a tab or the end of a line. */
    public static boolean isSeparator(char c) {
        return c == ',' || c == ';' || c == '\t' || c == '\n' || c == '\r' || c == '\u000B'
            || c == '\f' || c == '\u0085' || c == '\u2028' || c == '\u2029';
    }

    /** For names from files, which cannot be typed again: cleaned, and cut if it is too long. */
    @NonNull
    public static String shorten(@NonNull String name) {
        String clean = clean(name);
        return clean.length() <= MAX_LENGTH ? clean : clean(Texts.cut(clean, MAX_LENGTH));
    }
}
