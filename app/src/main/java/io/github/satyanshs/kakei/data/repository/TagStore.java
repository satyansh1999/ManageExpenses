package io.github.satyanshs.kakei.data.repository;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import io.github.satyanshs.kakei.data.database.ExpenseDao;
import io.github.satyanshs.kakei.data.database.ExpenseDatabase;
import io.github.satyanshs.kakei.data.database.SavedSearchDao;
import io.github.satyanshs.kakei.data.database.TagDao;
import io.github.satyanshs.kakei.data.model.Expense;
import io.github.satyanshs.kakei.data.model.ExpenseTag;
import io.github.satyanshs.kakei.data.model.RuleTag;
import io.github.satyanshs.kakei.data.model.SavedSearch;
import io.github.satyanshs.kakei.data.model.Tag;
import io.github.satyanshs.kakei.data.model.TagUses;
import io.github.satyanshs.kakei.logic.search.SearchContent;
import io.github.satyanshs.kakei.logic.tags.TagInput;
import io.github.satyanshs.kakei.logic.tags.TagNames;
import io.github.satyanshs.kakei.logic.tags.Tags;

/**
 * The one place that writes tags, and which expenses and recurring expenses have them. For {@link
 * ExpenseRepository}: every method must run in a transaction.
 */
final class TagStore {
    private final ExpenseDao mExpenses;
    private final TagDao mTags;
    private final SavedSearchDao mSearches;

    TagStore(@NonNull ExpenseDatabase database) {
        mExpenses = database.expenseDao();
        mTags = database.tagDao();
        mSearches = database.savedSearchDao();
    }

    // From what an editor hands over to tags

    /** The tags that are meant, each once, and those among them that have to be added first. */
    private static final class Found {
        final Set<UUID> ids = new LinkedHashSet<>();
        final List<Tag> added = new ArrayList<>();
        /** Whether all were chosen from tags that exist, and none was typed. */
        boolean allChosen = true;
    }

    /**
     * Writes nothing. Leaves out tags that have been deleted.
     *
     * @throws IllegalArgumentException for a name that no tag can have. The editors have to check it
     */
    private Found find(Collection<TagInput> inputs) {
        Found found = new Found();
        if (inputs.isEmpty()) return found;
        List<Tag> all = mTags.all();
        Set<UUID> known = new HashSet<>();
        for (Tag tag : all) known.add(tag.id);
        Tags byName = null; // only if it is needed: usually nothing new is typed
        Map<String, UUID> added = new HashMap<>();
        for (TagInput input : inputs) {
            if (input.id != null) {
                if (known.contains(input.id)) found.ids.add(input.id);
                continue;
            }
            String name = TagNames.clean(input.newName);
            TagNames.Problem problem = TagNames.problem(name);
            if (problem == TagNames.Problem.EMPTY) continue;
            if (problem != null) throw new IllegalArgumentException("Not a tag: " + problem);
            found.allChosen = false;
            if (byName == null) byName = Tags.of(all);
            Tag existing = byName.named(name);
            UUID id = existing != null ? existing.id : added.get(TagNames.key(name));
            if (id == null) {
                Tag tag = new Tag(UUID.randomUUID(), name);
                found.added.add(tag);
                added.put(TagNames.key(name), id = tag.id);
            }
            found.ids.add(id);
        }
        return found;
    }

    /** The ids of those tags that exist. */
    @NonNull
    List<UUID> existing(@NonNull Collection<TagInput> inputs) {
        Found found = find(inputs);
        for (Tag tag : found.added) found.ids.remove(tag.id);
        return new ArrayList<>(found.ids);
    }

    /**
     * An expense from a file can have more tags than the user can give one. It keeps them, and so
     * does what is made from it: a duplicate, a part, a recurring expense.
     */
    private static void checkCount(Found found, int before, boolean isNew) {
        int count = found.ids.size();
        if (count <= TagNames.MAX_PER_EXPENSE || count <= before || isNew && found.allChosen) return;
        throw new IllegalArgumentException("Too many tags: " + count);
    }

    // One expense or recurring expense

    @NonNull
    List<UUID> of(@NonNull UUID expenseId) {
        return mTags.of(expenseId);
    }

    /**
     * Gives an expense exactly these tags, and adds those to the app that are new.
     *
     * @param isNew whether the expense has only just been added
     * @throws IllegalArgumentException if there are more than {@link TagNames#MAX_PER_EXPENSE}, and
     *     more than it had. The editors have to check that
     */
    void set(@NonNull UUID expenseId, @NonNull Collection<TagInput> inputs, boolean isNew) {
        Found found = find(inputs);
        Set<UUID> before = new HashSet<>(mTags.of(expenseId));
        checkCount(found, before.size(), isNew);
        if (found.ids.equals(before)) return;
        mTags.insert(found.added);
        mTags.deleteOf(expenseId);
        mTags.insertOfExpenses(links(expenseId, found.ids));
    }

    private static List<ExpenseTag> links(UUID expenseId, Collection<UUID> tagIds) {
        List<ExpenseTag> links = new ArrayList<>();
        for (UUID id : tagIds) links.add(new ExpenseTag(expenseId, id));
        return links;
    }

    /** As {@link #set}, for a recurring expense. */
    void setOfRule(@NonNull UUID ruleId, @NonNull Collection<TagInput> inputs, boolean isNew) {
        Found found = find(inputs);
        Set<UUID> before = new HashSet<>(mTags.ofRule(ruleId));
        checkCount(found, before.size(), isNew);
        if (found.ids.equals(before)) return;
        mTags.insert(found.added);
        mTags.deleteOfRule(ruleId);
        List<RuleTag> links = new ArrayList<>();
        for (UUID id : found.ids) links.add(new RuleTag(ruleId, id));
        mTags.insertOfRules(links);
    }

    /** Gives new expenses the tags that a recurring expense has now. */
    void copyFromRule(@NonNull UUID ruleId, @NonNull List<Expense> expenses) {
        if (expenses.isEmpty()) return;
        List<UUID> tagIds = mTags.ofRule(ruleId);
        List<ExpenseTag> links = new ArrayList<>();
        for (Expense expense : expenses) links.addAll(links(expense.id, tagIds));
        mTags.insertOfExpenses(links);
    }

    /** Gives an expense the tags back that it had, except for those that have been deleted. */
    void restore(@NonNull UUID expenseId, @NonNull List<UUID> tagIds) {
        List<UUID> existing = existing(TagInput.existing(tagIds));
        mTags.deleteOf(expenseId);
        mTags.insertOfExpenses(links(expenseId, existing));
    }

    // Several expenses

    /**
     * See {@link ExpenseRepository#changeTags}. A tag that is both added and removed is added.
     *
     * @param expenseIds each once, without those in the trash
     */
    @NonNull
    TagsChanged change(@NonNull List<UUID> expenseIds, @NonNull TagChange change) {
        Found added = find(change.added);
        Map<UUID, List<UUID>> before = new HashMap<>();
        Map<UUID, Set<UUID>> after = new HashMap<>();
        int full = 0;
        for (List<UUID> part : ExpenseRepository.inParts(expenseIds)) {
            Map<UUID, List<UUID>> tags = tagsOf(part);
            for (UUID id : part) {
                List<UUID> old = tags.getOrDefault(id, Collections.emptyList());
                Set<UUID> now = new LinkedHashSet<>(old);
                now.removeAll(change.removed);
                now.addAll(added.ids);
                if (now.equals(new HashSet<>(old))) continue;
                if (now.size() > TagNames.MAX_PER_EXPENSE && now.size() > old.size()) {
                    full++;
                    continue;
                }
                before.put(id, old);
                after.put(id, now);
            }
        }
        if (!after.isEmpty()) {
            mTags.insert(added.added);
            replace(after);
        }
        return new TagsChanged(before, full);
    }

    private Map<UUID, List<UUID>> tagsOf(List<UUID> expenseIds) {
        Map<UUID, List<UUID>> tags = new HashMap<>();
        for (ExpenseTag link : mTags.of(expenseIds)) {
            tags.computeIfAbsent(link.expenseId, id -> new ArrayList<>()).add(link.tagId);
        }
        return tags;
    }

    /** Gives each of these expenses exactly the tags that the map has for it. */
    private void replace(Map<UUID, ? extends Collection<UUID>> tags) {
        for (List<UUID> part : ExpenseRepository.inParts(new ArrayList<>(tags.keySet()))) {
            List<ExpenseTag> links = new ArrayList<>();
            for (UUID id : part) links.addAll(links(id, tags.get(id)));
            mTags.deleteOf(part);
            mTags.insertOfExpenses(links);
        }
    }

    /**
     * See {@link ExpenseRepository#undoTags}. Expenses in the trash get their tags back, too.
     *
     * @return false if some of the expenses no longer exist
     */
    boolean undo(@NonNull TagsChanged changed) {
        Set<UUID> known = new HashSet<>();
        for (Tag tag : mTags.all()) known.add(tag.id);
        Map<UUID, List<UUID>> tags = new HashMap<>();
        for (List<UUID> part : ExpenseRepository.inParts(new ArrayList<>(changed.before.keySet()))) {
            for (UUID id : mExpenses.existing(part)) {
                List<UUID> old = new ArrayList<>(changed.before.get(id));
                old.retainAll(known);
                tags.put(id, old);
            }
        }
        replace(tags);
        return tags.size() == changed.count();
    }

    // The tags themselves

    /** See {@link ExpenseRepository#renameTag}. */
    @NonNull
    TagResult rename(@NonNull UUID id, @NonNull String name) {
        TagNames.Problem problem = TagNames.problem(name);
        if (problem != null) return new TagResult(statusFor(problem), null);
        if (mTags.find(id) == null) return new TagResult(TagResult.Status.GONE, null);
        Tag renamed = new Tag(id, TagNames.clean(name));
        Tag other = otherNamed(renamed);
        if (other != null && isInUse(other.id)) {
            return new TagResult(TagResult.Status.NAME_TAKEN, other);
        }
        // The user cannot see the other one, so there is nothing to ask.
        if (other != null) merge(other.id, id);
        mTags.update(renamed);
        return new TagResult(TagResult.Status.SAVED, renamed);
    }

    private boolean isInUse(UUID id) {
        return mTags.countActive(id) > 0 || mTags.countRules(id) > 0;
    }

    private static TagResult.Status statusFor(TagNames.Problem problem) {
        switch (problem) {
            case EMPTY:
                return TagResult.Status.NAME_MISSING;
            case TOO_LONG:
                return TagResult.Status.NAME_TOO_LONG;
            default:
                return TagResult.Status.NAME_NOT_ALLOWED;
        }
    }

    @Nullable
    private Tag otherNamed(Tag tag) {
        String key = TagNames.key(tag.name);
        for (Tag other : mTags.all()) {
            if (!other.id.equals(tag.id) && TagNames.key(other.name).equals(key)) return other;
        }
        return null;
    }

    /** See {@link ExpenseRepository#mergeTags}. */
    boolean merge(@NonNull UUID from, @NonNull UUID into) {
        if (from.equals(into) || mTags.find(from) == null || mTags.find(into) == null) return false;
        mTags.copyOnExpenses(from, into);
        mTags.copyOnRules(from, into);
        Map<UUID, UUID> newIds = Collections.singletonMap(from, into);
        List<SavedSearch> changed = new ArrayList<>();
        for (SavedSearch search : mSearches.all()) {
            String content = SearchContent.withIds(search.content, SearchContent.TAGS, newIds);
            if (content.equals(search.content)) continue;
            changed.add(new SavedSearch(search.id, search.name, search.position, content));
        }
        mSearches.update(changed);
        mTags.delete(from); // and with it all its links
        return true;
    }

    @NonNull
    TagUses count(@NonNull UUID id) {
        int expenses = mTags.countActive(id);
        int searches = 0;
        for (SavedSearch search : mSearches.all()) {
            if (SearchContent.read(search.content).filter.tagIds().contains(id)) searches++;
        }
        return new TagUses(
            expenses, mTags.countExpenses(id) - expenses, mTags.countRules(id), searches);
    }

    /**
     * Deletes the tags that nothing has any more. A tag that a saved search looks for stays, though
     * the user does not see it: once an expense gets it again, the search finds it.
     */
    void deleteUnused() {
        List<UUID> unused = mTags.withoutLinks();
        if (unused.isEmpty()) return;
        Set<UUID> searched = new HashSet<>();
        for (SavedSearch search : mSearches.all()) {
            searched.addAll(SearchContent.read(search.content).filter.tagIds());
        }
        for (UUID id : unused) if (!searched.contains(id)) mTags.delete(id);
    }

    /** See {@link ExpenseRepository#deleteTag}. */
    boolean delete(@NonNull UUID id) {
        return mTags.delete(id) > 0;
    }
}
