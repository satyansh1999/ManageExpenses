package androidsamples.java.ManageExpenses.data.repository;

import androidx.annotation.NonNull;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import androidsamples.java.ManageExpenses.logic.tags.TagInput;

/** Which tags several expenses get and lose. All other tags stay as they are on each of them. */
public final class TagChange {
    @NonNull public final List<TagInput> added;
    @NonNull public final Set<UUID> removed;

    public TagChange(@NonNull Collection<TagInput> added, @NonNull Collection<UUID> removed) {
        this.added = Collections.unmodifiableList(new ArrayList<>(added));
        this.removed = Collections.unmodifiableSet(new LinkedHashSet<>(removed));
    }

    /** True if this changes nothing. */
    public boolean isNone() {
        return added.isEmpty() && removed.isEmpty();
    }
}
