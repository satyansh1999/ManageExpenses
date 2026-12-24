package androidsamples.java.ManageExpenses.logic.tags;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import androidsamples.java.ManageExpenses.data.model.Tag;

/**
 * A tag that an editor has chosen: one that exists, by its id, or a new one, by its name. Nothing is
 * stored until the expense is saved.
 *
 * <p>When it is saved, an id that is gone by then is left out, and the tag is not made again. A name
 * that exists by then becomes that tag.
 */
public final class TagInput {
    private static final String EXISTING = "id:";
    private static final String NEW = "new:";

    /** Null for a new one. */
    @Nullable public final UUID id;
    /** Cleaned by {@link TagNames#clean}; null for one that exists, as it can be renamed meanwhile. */
    @Nullable public final String newName;

    private TagInput(@Nullable UUID id, @Nullable String newName) {
        this.id = id;
        this.newName = newName;
    }

    @NonNull
    public static TagInput existing(@NonNull UUID id) {
        return new TagInput(id, null);
    }

    @NonNull
    public static List<TagInput> existing(@NonNull Iterable<UUID> ids) {
        List<TagInput> inputs = new ArrayList<>();
        for (UUID id : ids) inputs.add(existing(id));
        return inputs;
    }

    /** @param name one without a {@link TagNames#problem} */
    @NonNull
    public static TagInput named(@NonNull String name) {
        return new TagInput(null, TagNames.clean(name));
    }

    /** What was typed: the tag of this name if there is one, else a new one. */
    @NonNull
    public static TagInput typed(@NonNull String name, @NonNull Tags tags) {
        Tag tag = tags.named(name);
        return tag == null ? named(name) : existing(tag.id);
    }

    /** The name to show, or null if the tag has been deleted. */
    @Nullable
    public String nameIn(@NonNull Tags tags) {
        if (id == null) return newName;
        Tag tag = tags.byId(id);
        return tag == null ? null : tag.name;
    }

    /** For the saved state of a screen. */
    @NonNull
    public static ArrayList<String> toStrings(@NonNull List<TagInput> inputs) {
        ArrayList<String> texts = new ArrayList<>();
        for (TagInput input : inputs) {
            texts.add(input.id != null ? EXISTING + input.id : NEW + input.newName);
        }
        return texts;
    }

    /** @param texts from {@link #toStrings}, or null for none, as in the state of an older version */
    @NonNull
    public static List<TagInput> fromStrings(@Nullable List<String> texts) {
        List<TagInput> inputs = new ArrayList<>();
        if (texts == null) return inputs;
        for (String text : texts) {
            inputs.add(text.startsWith(EXISTING)
                ? existing(UUID.fromString(text.substring(EXISTING.length())))
                : named(text.substring(NEW.length())));
        }
        return inputs;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof TagInput && Objects.equals(id, ((TagInput) o).id)
            && Objects.equals(newName, ((TagInput) o).newName);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, newName);
    }
}
