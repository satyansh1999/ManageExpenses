package androidsamples.java.ManageExpenses.logic.tags;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import androidsamples.java.ManageExpenses.data.model.Tag;
import androidsamples.java.ManageExpenses.logic.text.Texts;

/**
 * All tags of the app. Lists of expenses have only the ids of tags, and find the names here, so that a
 * new name needs no new list. Immutable, and pure Java.
 */
public final class Tags {
    public static final Tags NONE = new Tags(Collections.emptyList());

    /** Alphabetical without case and accents; "Cafe" before "Café". */
    public static final Comparator<Tag> BY_NAME = Comparator
        .comparing((Tag tag) -> Texts.searchKey(tag.name))
        .thenComparing(tag -> Texts.nameKey(tag.name))
        .thenComparing(tag -> tag.name)
        .thenComparing(tag -> tag.id);

    private final List<Tag> mAll;
    private final Map<UUID, Tag> mById = new HashMap<>();
    private final Map<String, Tag> mByKey = new HashMap<>();

    private Tags(Collection<Tag> tags) {
        List<Tag> sorted = new ArrayList<>(tags);
        sorted.sort(BY_NAME);
        mAll = Collections.unmodifiableList(sorted);
        for (Tag tag : sorted) {
            mById.put(tag.id, tag);
            mByKey.putIfAbsent(TagNames.key(tag.name), tag);
        }
    }

    @NonNull
    public static Tags of(@NonNull Collection<Tag> tags) {
        return tags.isEmpty() ? NONE : new Tags(tags);
    }

    /** In alphabetical order. */
    @NonNull
    public List<Tag> all() {
        return mAll;
    }

    public boolean isEmpty() {
        return mAll.isEmpty();
    }

    /** @return null if it has been deleted */
    @Nullable
    public Tag byId(@NonNull UUID id) {
        return mById.get(id);
    }

    /** The tag that has the same name, as {@link TagNames#key} says, or null. */
    @Nullable
    public Tag named(@NonNull String name) {
        return mByKey.get(TagNames.key(name));
    }

    /** The tags with these ids, in alphabetical order. Leaves out those that have been deleted. */
    @NonNull
    public List<Tag> among(@NonNull Collection<UUID> ids) {
        List<Tag> found = new ArrayList<>();
        if (ids.isEmpty()) return found;
        Set<UUID> wanted = new HashSet<>(ids);
        for (UUID id : wanted) {
            Tag tag = mById.get(id);
            if (tag != null) found.add(tag);
        }
        found.sort(BY_NAME);
        return found;
    }

    /** The names of {@link #among}. */
    @NonNull
    public List<String> names(@NonNull Collection<UUID> ids) {
        List<String> names = new ArrayList<>();
        for (Tag tag : among(ids)) names.add(tag.name);
        return names;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof Tags && mAll.equals(((Tags) o).mAll);
    }

    @Override
    public int hashCode() {
        return mAll.hashCode();
    }
}
