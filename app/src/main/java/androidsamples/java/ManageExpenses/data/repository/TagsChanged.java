package androidsamples.java.ManageExpenses.data.repository;

import androidx.annotation.NonNull;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import androidsamples.java.ManageExpenses.logic.tags.TagNames;

/**
 * What {@link ExpenseRepository#changeTags} did, and what {@link ExpenseRepository#undoTags} needs to
 * take it back.
 */
public final class TagsChanged {
    /** The tags that each expense had that has really changed. */
    @NonNull final Map<UUID, List<UUID>> before;
    /** Expenses that would have more than {@link TagNames#MAX_PER_EXPENSE} and are as before. */
    public final int full;

    TagsChanged(@NonNull Map<UUID, List<UUID>> before, int full) {
        Map<UUID, List<UUID>> copy = new HashMap<>();
        before.forEach((id, tags) -> copy.put(id, Collections.unmodifiableList(new ArrayList<>(tags))));
        this.before = Collections.unmodifiableMap(copy);
        this.full = full;
    }

    /** The expenses that have other tags than before. */
    public int count() {
        return before.size();
    }
}
