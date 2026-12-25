package io.github.satyanshs.kakei.data.repository;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import io.github.satyanshs.kakei.data.model.Tag;
import io.github.satyanshs.kakei.logic.tags.TagNames;

/** What became of giving a tag another name. */
public final class TagResult {
    public enum Status {
        SAVED,
        /** {@link TagNames.Problem#EMPTY} */
        NAME_MISSING,
        /** {@link TagNames.Problem#TOO_LONG} */
        NAME_TOO_LONG,
        /** {@link TagNames.Problem#SEPARATOR} */
        NAME_NOT_ALLOWED,
        /** Another tag has this name. {@link ExpenseRepository#mergeTags} makes one of the two. */
        NAME_TAKEN,
        /** It has been deleted. */
        GONE
    }

    @NonNull public final Status status;
    /** The tag as saved, or for NAME_TAKEN the one that has the name. */
    @Nullable public final Tag tag;

    TagResult(@NonNull Status status, @Nullable Tag tag) {
        this.status = status;
        this.tag = tag;
    }

    public boolean isSaved() {
        return status == Status.SAVED;
    }
}
