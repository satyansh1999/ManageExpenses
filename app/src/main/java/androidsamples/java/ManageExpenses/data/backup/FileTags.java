package androidsamples.java.ManageExpenses.data.backup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import androidsamples.java.ManageExpenses.data.model.ExpenseTag;
import androidsamples.java.ManageExpenses.data.model.Tag;
import androidsamples.java.ManageExpenses.logic.tags.TagNames;
import androidsamples.java.ManageExpenses.logic.tags.Tags;

/**
 * Finds the tags that a CSV file names, and makes those that the app does not have. Has no Android
 * dependencies.
 */
public final class FileTags {
    /**
     * Of one expense. Nobody has as many, but a damaged file could: Android cannot load a row of more
     * than about 2 MB, and lists have the ids of all tags of an expense in its row.
     */
    static final int MAX_PER_EXPENSE = 1000;

    /** Those that {@link #linksOf} has used and that the app does not have yet. */
    public final List<Tag> newTags = new ArrayList<>();

    /** By {@link TagNames#key}, with the new ones. */
    private final Map<String, UUID> mIds = new HashMap<>();
    /** The first spelling of each tag in the file, by its key. */
    private final Map<String, String> mSpellings = new HashMap<>();
    /** The keys for each text, because many expenses have the same tags. */
    private final Map<String, Collection<String>> mKeys = new HashMap<>();

    /** @param appTags all tags of the app */
    public FileTags(@NonNull Collection<Tag> appTags) {
        for (Tag tag : Tags.of(appTags).all()) mIds.putIfAbsent(TagNames.key(tag.name), tag.id);
    }

    /**
     * The names in a field of a file, by their keys and in their order. A name that is too long is
     * cut.
     */
    private static Map<String, String> namesByKey(String text) {
        Map<String, String> names = new LinkedHashMap<>();
        for (String part : TagNames.split(text)) {
            if (names.size() == MAX_PER_EXPENSE) break;
            String name = TagNames.shorten(part);
            names.putIfAbsent(TagNames.key(name), name);
        }
        return names;
    }

    /** The names in a field of a file as an expense would get them, each once. */
    @NonNull
    public static List<String> namesIn(@Nullable String text) {
        return text == null ? new ArrayList<>() : new ArrayList<>(namesByKey(text).values());
    }

    /**
     * Notes how the tags in a field are spelled. Call this for the whole file in its order before
     * {@link #linksOf}, as a new tag is spelled as it first appears.
     */
    void read(@Nullable String text) {
        if (text == null || mKeys.containsKey(text)) return;
        Map<String, String> names = namesByKey(text);
        names.forEach(mSpellings::putIfAbsent);
        mKeys.put(text, new ArrayList<>(names.keySet()));
    }

    /** Gives an expense the tags in a field, and makes those that are missing. */
    @NonNull
    public List<ExpenseTag> linksOf(@NonNull UUID expenseId, @Nullable String text) {
        List<ExpenseTag> links = new ArrayList<>();
        if (text == null) return links;
        read(text);
        for (String key : mKeys.get(text)) {
            UUID id = mIds.get(key);
            if (id == null) {
                id = UUID.randomUUID();
                newTags.add(new Tag(id, mSpellings.get(key)));
                mIds.put(key, id);
            }
            links.add(new ExpenseTag(expenseId, id));
        }
        return links;
    }
}
