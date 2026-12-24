package androidsamples.java.ManageExpenses.logic.tags;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.Tag;
import androidsamples.java.ManageExpenses.logic.text.Texts;

/** Which tags to offer while an expense is edited. Pure Java. */
public final class TagSuggestions {
    /** With nothing typed. */
    static final int MAX_AT_FIRST = 8;
    /** With something typed. */
    static final int MAX_FOUND = 20;

    private TagSuggestions() {}

    /**
     * With nothing typed: first the tags of the last expense of the same title, then the others that
     * were used, the latest first. With something typed: all whose name contains it, first those that
     * begin with it, then those in which another word does.
     *
     * @param lastUsed the day of the latest expense of each tag, without the trash and the future
     * @param ofTitle the tags of the latest expense that has the title typed now
     * @param typed as it is in the field
     * @param chosen the tags that the expense has already; they are not offered
     */
    @NonNull
    public static List<Tag> find(@NonNull Tags tags, @NonNull Map<UUID, LocalDate> lastUsed,
                                 @NonNull Collection<UUID> ofTitle, @NonNull String typed,
                                 @NonNull Collection<UUID> chosen) {
        Set<UUID> left = new HashSet<>(chosen);
        List<Tag> found = new ArrayList<>();
        String wanted = Texts.searchKey(TagNames.clean(typed));
        if (wanted.isEmpty()) {
            for (Tag tag : tags.among(ofTitle)) if (left.add(tag.id)) found.add(tag);
            List<Tag> used = new ArrayList<>();
            for (Tag tag : tags.all()) {
                if (lastUsed.containsKey(tag.id) && left.add(tag.id)) used.add(tag);
            }
            used.sort(latestFirst(lastUsed));
            found.addAll(used);
            return first(found, MAX_AT_FIRST);
        }
        List<List<Tag>> parts = new ArrayList<>();
        for (int i = 0; i < 3; i++) parts.add(new ArrayList<>());
        for (Tag tag : tags.all()) {
            String name = Texts.searchKey(tag.name);
            if (left.contains(tag.id) || !name.contains(wanted)) continue;
            parts.get(name.startsWith(wanted) ? 0 : hasWordWith(name, wanted) ? 1 : 2).add(tag);
        }
        for (List<Tag> part : parts) {
            part.sort(latestFirst(lastUsed));
            found.addAll(part);
        }
        return first(found, MAX_FOUND);
    }

    /** Those that were never used at the end. The sort is stable, so equal ones stay alphabetical. */
    private static Comparator<Tag> latestFirst(Map<UUID, LocalDate> lastUsed) {
        return Comparator.comparing(tag -> lastUsed.get(tag.id),
            Comparator.nullsLast(Comparator.reverseOrder()));
    }

    private static List<Tag> first(List<Tag> tags, int max) {
        return tags.size() <= max ? tags : new ArrayList<>(tags.subList(0, max));
    }

    /** Whether a word in the middle of the name begins with it. */
    private static boolean hasWordWith(String name, String wanted) {
        for (int at = name.indexOf(wanted); at != -1; at = name.indexOf(wanted, at + 1)) {
            if (at > 0 && !isPartOfWord(name.codePointBefore(at))) return true;
        }
        return false;
    }

    private static boolean isPartOfWord(int c) {
        if (Character.isLetterOrDigit(c)) return true;
        int type = Character.getType(c); // in Hindi, for example, vowels are such marks
        return type == Character.NON_SPACING_MARK || type == Character.COMBINING_SPACING_MARK;
    }

    /**
     * The latest expense with this title, the whole one, ignoring case and accents.
     *
     * @param newestFirst all expenses that are not in the trash
     */
    @Nullable
    public static Expense latestWithTitle(@NonNull List<Expense> newestFirst, @NonNull String title) {
        String key = Texts.searchKey(title);
        if (key.isEmpty()) return null;
        for (Expense expense : newestFirst) {
            if (Texts.searchKey(expense.title).equals(key)) return expense;
        }
        return null;
    }
}
