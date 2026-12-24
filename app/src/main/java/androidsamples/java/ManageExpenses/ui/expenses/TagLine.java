package androidsamples.java.ManageExpenses.ui.expenses;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntFunction;
import java.util.function.Predicate;

import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.logic.tags.TagNames;
import androidsamples.java.ManageExpenses.logic.text.Texts;

/**
 * The names of the tags of an expense on one line of a list: as many whole names as fit, then how many
 * there are besides, "Goa, Work +2". Pure Java; {@link TagLineView} knows what fits.
 */
final class TagLine {
    @NonNull final String text;
    /** Where the part is that a search has found, in {@link #text}. */
    final int start;
    /** 0 if nothing is to be marked. */
    final int length;

    private TagLine(String text, int start, int length) {
        this.text = text;
        this.start = start;
        this.length = length;
    }

    /**
     * What a search has found only in the tags of an expense, for {@link #of}.
     *
     * @return the text as it is in the names, or null if the title or the note has it, so that the tags
     *     are not the reason
     */
    @Nullable
    static String reason(@NonNull Expense expense, @NonNull String searched) {
        String key = Texts.searchKey(searched);
        String wanted = TagNames.clean(searched);
        if (key.isEmpty() || wanted.isEmpty() || Texts.searchKey(expense.title).contains(key)
            || (expense.note != null && Texts.searchKey(expense.note).contains(key))) {
            return null;
        }
        return wanted;
    }

    /**
     * @param names at least one, in their order
     * @param reason from {@link #reason}. The first tag that has it comes first, and is marked
     * @param more what to say for the number of names that are left out
     * @param fits whether there is room for a line
     */
    @NonNull
    static TagLine of(@NonNull List<String> names, @Nullable String reason,
                      @NonNull IntFunction<String> more, @NonNull Predicate<TagLine> fits) {
        List<String> ordered = new ArrayList<>(names);
        int[] match = null;
        for (int i = 0; reason != null && match == null && i < names.size(); i++) {
            match = Texts.find(names.get(i), reason);
            if (match != null) ordered.add(0, ordered.remove(i));
        }
        if (match == null) match = new int[] {0, 0};
        for (int count = ordered.size(); count > 0; count--) {
            int left = ordered.size() - count;
            TagLine line = new TagLine(String.join(", ", ordered.subList(0, count))
                + (left == 0 ? "" : " " + more.apply(left)), match[0], match[1] - match[0]);
            if (fits.test(line)) return line;
        }
        int left = ordered.size() - 1;
        return shorten(ordered.get(0), match, left == 0 ? "" : " " + more.apply(left), fits);
    }

    /** Cuts off the end of a name, and also its beginning if the match would not be there else. */
    private static TagLine shorten(String name, int[] match, String more, Predicate<TagLine> fits) {
        int length = match[1] - match[0];
        for (int end = name.length() - 1; end >= Math.max(1, match[1]); end--) {
            if (splitsEmoji(name, end)) continue;
            TagLine line =
                new TagLine(name.substring(0, end).trim() + "…" + more, match[0], length);
            if (fits.test(line)) return line;
        }
        for (int from = 1; from <= match[0]; from++) {
            if (splitsEmoji(name, from)) continue;
            String dots = match[1] == name.length() ? "" : "…";
            TagLine line = new TagLine(
                "…" + name.substring(from, match[1]) + dots + more, match[0] - from + 1, length);
            if (fits.test(line)) return line;
        }
        // Hardly any room at all. The view cuts off the rest.
        return new TagLine(name + more, match[0], length);
    }

    private static boolean splitsEmoji(String name, int at) {
        return Character.isLowSurrogate(name.charAt(at));
    }
}
