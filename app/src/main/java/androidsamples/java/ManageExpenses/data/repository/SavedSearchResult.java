package androidsamples.java.ManageExpenses.data.repository;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import androidsamples.java.ManageExpenses.data.model.SavedSearch;

/** What became of saving, changing or renaming a {@link SavedSearch}. */
public final class SavedSearchResult {
    public enum Status {
        SAVED,
        /** The name is blank. */
        NAME_MISSING,
        /** Longer than {@link SavedSearch#MAX_NAME_LENGTH}. */
        NAME_TOO_LONG,
        /** Another one has this name; upper and lower case do not make a difference. */
        NAME_TAKEN,
        /** There are {@link SavedSearch#MAX_COUNT} already. */
        TOO_MANY,
        /** It has been deleted. */
        GONE
    }

    @NonNull public final Status status;
    /** As saved, or for NAME_TAKEN the one that has the name. */
    @Nullable public final SavedSearch search;

    SavedSearchResult(@NonNull Status status, @Nullable SavedSearch search) {
        this.status = status;
        this.search = search;
    }

    public boolean isSaved() {
        return status == Status.SAVED;
    }
}
