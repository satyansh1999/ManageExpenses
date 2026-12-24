package androidsamples.java.ManageExpenses.data.repository;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import androidsamples.java.ManageExpenses.data.database.ExpenseDatabase;
import androidsamples.java.ManageExpenses.data.database.SavedSearchDao;
import androidsamples.java.ManageExpenses.data.model.SavedSearch;
import androidsamples.java.ManageExpenses.data.repository.SavedSearchResult.Status;
import androidsamples.java.ManageExpenses.logic.search.SearchContent;
import androidsamples.java.ManageExpenses.logic.search.SearchFilter;
import androidsamples.java.ManageExpenses.logic.search.SortOrder;
import androidsamples.java.ManageExpenses.logic.text.Texts;

/**
 * Changes the {@link SavedSearch}es of a database. Each method must run in a transaction, because it
 * looks first at what is there. {@link ExpenseRepository} does that.
 */
public final class SearchStore {
    private final SavedSearchDao mDao;

    SearchStore(@NonNull ExpenseDatabase database) {
        mDao = database.savedSearchDao();
    }

    /** As {@link ExpenseRepository#addSavedSearch}. */
    @NonNull
    SavedSearchResult add(@NonNull String name, @NonNull SearchFilter filter,
                          @NonNull SortOrder order, boolean replaces) {
        String clean = SavedSearch.cleanName(name);
        Status problem = problemOf(clean);
        if (problem != null) return new SavedSearchResult(problem, null);
        List<SavedSearch> all = mDao.all();
        String content = SearchContent.write(filter, order);
        SavedSearch same = named(all, clean);
        if (same != null && !replaces) return new SavedSearchResult(Status.NAME_TAKEN, same);
        // The place in the list stays, and the name is as it was typed now.
        if (same != null) return update(new SavedSearch(same.id, clean, same.position, content));
        if (all.size() >= SavedSearch.MAX_COUNT) return new SavedSearchResult(Status.TOO_MANY, null);
        int position = all.isEmpty() ? 0 : all.get(all.size() - 1).position + 1;
        SavedSearch added = new SavedSearch(UUID.randomUUID(), clean, position, content);
        mDao.insert(Collections.singletonList(added));
        return new SavedSearchResult(Status.SAVED, added);
    }

    /** As {@link ExpenseRepository#updateSavedSearch}. */
    @NonNull
    SavedSearchResult update(@NonNull UUID id, @NonNull SearchFilter filter,
                             @NonNull SortOrder order) {
        SavedSearch old = mDao.find(id);
        if (old == null) return new SavedSearchResult(Status.GONE, null);
        return update(new SavedSearch(
            id, old.name, old.position, SearchContent.write(filter, order)));
    }

    /** As {@link ExpenseRepository#renameSavedSearch}. */
    @NonNull
    SavedSearchResult rename(@NonNull UUID id, @NonNull String name) {
        SavedSearch old = mDao.find(id);
        if (old == null) return new SavedSearchResult(Status.GONE, null);
        String clean = SavedSearch.cleanName(name);
        // The name that it has is fine, also if a restore has made it longer than allowed.
        if (clean.equals(old.name)) return new SavedSearchResult(Status.SAVED, old);
        Status problem = problemOf(clean);
        if (problem != null) return new SavedSearchResult(problem, null);
        for (SavedSearch other : mDao.all()) {
            if (!other.id.equals(id)
                && SavedSearch.nameKey(other.name).equals(SavedSearch.nameKey(clean))) {
                return new SavedSearchResult(Status.NAME_TAKEN, other);
            }
        }
        return update(new SavedSearch(id, clean, old.position, old.content));
    }

    private SavedSearchResult update(SavedSearch changed) {
        mDao.update(Collections.singletonList(changed));
        return new SavedSearchResult(Status.SAVED, changed);
    }

    /** @return false if it was gone already */
    boolean delete(@NonNull UUID id) {
        return mDao.delete(id) > 0;
    }

    /** Puts them in this order. Those that are not in the list go to the end, as they were. */
    void order(@NonNull List<UUID> ids) {
        Map<UUID, SavedSearch> left = new LinkedHashMap<>();
        for (SavedSearch search : mDao.all()) left.put(search.id, search);
        List<SavedSearch> ordered = new ArrayList<>();
        for (UUID id : ids) {
            SavedSearch search = left.remove(id);
            if (search != null) ordered.add(search);
        }
        ordered.addAll(left.values());
        List<SavedSearch> moved = new ArrayList<>();
        for (int i = 0; i < ordered.size(); i++) {
            SavedSearch search = ordered.get(i);
            if (search.position == i) continue;
            moved.add(new SavedSearch(search.id, search.name, i, search.content));
        }
        mDao.update(moved);
    }

    // Names

    @Nullable
    private static Status problemOf(String cleanName) {
        return cleanName.isEmpty() ? Status.NAME_MISSING
            : cleanName.length() > SavedSearch.MAX_NAME_LENGTH ? Status.NAME_TOO_LONG : null;
    }

    @Nullable
    private static SavedSearch named(List<SavedSearch> all, String name) {
        String key = SavedSearch.nameKey(name);
        for (SavedSearch search : all) if (SavedSearch.nameKey(search.name).equals(key)) return search;
        return null;
    }

    /**
     * A name to suggest: this one, as much of it as is allowed. If one of the searches has it, a number
     * comes after it: "Goa (2)".
     */
    @NonNull
    public static String freeName(@NonNull String wanted, @NonNull List<SavedSearch> all) {
        Set<String> taken = new HashSet<>();
        for (SavedSearch search : all) taken.add(SavedSearch.nameKey(search.name));
        String clean = SavedSearch.cleanName(wanted);
        String name = cut(clean, "");
        for (int i = 2; taken.contains(SavedSearch.nameKey(name)); i++) {
            name = cut(clean, " (" + i + ")");
        }
        return name;
    }

    private static String cut(String name, String end) {
        String start = Texts.cut(name, SavedSearch.MAX_NAME_LENGTH - end.length());
        return SavedSearch.cleanName(start == null ? "" : start) + end;
    }
}
