package androidsamples.java.ManageExpenses.data.repository;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.annotation.VisibleForTesting;

import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import androidsamples.java.ManageExpenses.data.model.Tag;
import androidsamples.java.ManageExpenses.logic.search.SearchFilter;

/**
 * Remembers which tag was merged into which other one. The database has only the tag that is left, but
 * the filter of an open screen can still have the old one, also after the end of the process.
 *
 * <p>Has only tags that no longer exist. One that was deleted is not here, and so finds nothing.
 */
public final class MergedTags {
    @VisibleForTesting public static final String PREFS = "merged_tags";

    private final Context mContext;
    /** The new id for each old one, which may have been merged again. Null until it is needed. */
    private Map<UUID, UUID> mNewIds;

    MergedTags(@NonNull Context context) {
        mContext = context;
    }

    private SharedPreferences prefs() {
        return mContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private Map<UUID, UUID> newIds() {
        if (mNewIds == null) {
            mNewIds = new HashMap<>();
            for (Map.Entry<String, ?> entry : prefs().getAll().entrySet()) {
                mNewIds.put(
                    UUID.fromString(entry.getKey()), UUID.fromString((String) entry.getValue()));
            }
        }
        return mNewIds;
    }

    /** Call before the transaction ends, so that nobody can see the merge without this. */
    synchronized void add(@NonNull UUID from, @NonNull UUID into) {
        newIds().remove(into); // it exists, so there can be no circle
        newIds().put(from, into);
        prefs().edit().remove(into.toString()).putString(from.toString(), into.toString()).commit();
    }

    /** For tags that exist, after all: a merge has failed, or a restore has brought them back. */
    synchronized void forget(@NonNull Collection<Tag> existing) {
        SharedPreferences.Editor editor = prefs().edit();
        boolean isChanged = false;
        for (Tag tag : existing) {
            if (newIds().remove(tag.id) == null) continue;
            editor.remove(tag.id.toString());
            isChanged = true;
        }
        if (isChanged) editor.commit();
    }

    /** The same filter with the tags that are left, each once. */
    @NonNull
    synchronized SearchFilter applyTo(@NonNull SearchFilter filter) {
        if (filter.tagIds().isEmpty()) return filter;
        Set<UUID> ids = new HashSet<>();
        for (UUID id : filter.tagIds()) {
            for (UUID next = id; next != null; next = newIds().get(next)) id = next;
            ids.add(id);
        }
        return ids.equals(filter.tagIds()) ? filter : filter.withTags(ids, filter.needsAllTags());
    }
}
