package io.github.satyanshs.kakei.data.backup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.ToIntFunction;

import io.github.satyanshs.kakei.data.database.BuiltInLabels;
import io.github.satyanshs.kakei.data.model.Category;
import io.github.satyanshs.kakei.data.model.Expense;
import io.github.satyanshs.kakei.data.model.ExpenseGroup;
import io.github.satyanshs.kakei.data.model.ExpensePhoto;
import io.github.satyanshs.kakei.data.model.ExpenseTag;
import io.github.satyanshs.kakei.data.model.RecurringOccurrence;
import io.github.satyanshs.kakei.data.model.RecurringRule;
import io.github.satyanshs.kakei.data.model.RuleTag;
import io.github.satyanshs.kakei.data.model.SavedSearch;
import io.github.satyanshs.kakei.data.model.SpendType;
import io.github.satyanshs.kakei.data.model.Tag;
import io.github.satyanshs.kakei.data.model.TrashItem;
import io.github.satyanshs.kakei.data.repository.Ordered;
import io.github.satyanshs.kakei.data.repository.PhotoStore;
import io.github.satyanshs.kakei.logic.money.Rates;
import io.github.satyanshs.kakei.logic.search.SearchContent;
import io.github.satyanshs.kakei.logic.tags.TagNames;
import io.github.satyanshs.kakei.logic.tags.Tags;
import io.github.satyanshs.kakei.logic.text.Texts;

/**
 * Decides what restoring a backup adds to the app, so that restoring it again adds nothing. Has no
 * Android dependencies.
 *
 * <p>As {@link ImportPlan} does for CSV files: what the app has stays as it is, and what is in the
 * trash in the app but not in the backup is taken out of it. Everything is matched by its id. Only
 * groups, categories, types and tags are also matched by name, because their names must stay unique.
 */
final class RestorePlan {
    final List<SpendType> newTypes = new ArrayList<>();
    final List<Category> newCategories = new ArrayList<>();
    /**
     * Built-in ones as the backup has them, to be stored in this order: one can be in it twice. Only
     * for an app that has nothing in it yet.
     */
    final List<SpendType> changedTypes = new ArrayList<>();
    final List<Category> changedCategories = new ArrayList<>();
    final List<ExpenseGroup> newGroups = new ArrayList<>();
    /** Groups to take out of the trash without their expenses, as {@link ImportPlan#restoredGroups}. */
    final List<ExpenseGroup> restoredGroups = new ArrayList<>();
    final List<Expense> newExpenses = new ArrayList<>();
    /** Expenses to take out of the trash, as they are afterwards. */
    final List<Expense> restoredExpenses = new ArrayList<>();
    final List<ExpensePhoto> newPhotos = new ArrayList<>();
    /** Photos that the app has in its database, but whose file only the backup has. */
    final Set<UUID> returnedPhotos = new HashSet<>();
    final List<RecurringRule> newRules = new ArrayList<>();
    /** Those that something new has, and in an app that has nothing in it yet all of them. */
    final List<Tag> newTags = new ArrayList<>();
    /** The tags of {@link #newExpenses}. An expense that the app has keeps those it has there. */
    final List<ExpenseTag> newExpenseTags = new ArrayList<>();
    /** The tags of {@link #newRules}. */
    final List<RuleTag> newRuleTags = new ArrayList<>();
    final List<SavedSearch> newSearches = new ArrayList<>();
    /** All of the backup. The database leaves out those it has. */
    final List<RecurringOccurrence> occurrences;
    /** The currencies of the app afterwards. */
    @NonNull Rates rates;
    int alreadyPresent;
    int photosMissing;
    int photosTooMany;

    private final BackupContent.Data mBackup;
    private final BackupContent.Data mApp;
    private final LocalDateTime mNow;
    /** From the ids in the backup to those in the app. */
    private final Map<UUID, UUID> mTypeIds = new HashMap<>();
    private final Map<UUID, UUID> mCategoryIds = new HashMap<>();
    private final Map<UUID, UUID> mGroupIds = new HashMap<>();
    /** As the others. Also has tags that the app does not get, because nothing would have them. */
    private final Map<UUID, UUID> mTagIds = new HashMap<>();
    /** The tags of the backup that the app does not have, by their ids. */
    private final Map<UUID, Tag> mUnknownTags = new LinkedHashMap<>();
    /** Ids of tags in the app that something new has. */
    private final Set<UUID> mUsedTags = new HashSet<>();
    /** Groups that are not in the trash afterwards. */
    private final Set<UUID> mActiveGroups = new HashSet<>();

    /**
     * @param availablePhotos photos whose file is missing in the app and could be read from the backup
     * @throws BackupException if an expense of the backup has no group
     * @throws Rates.MissingException if neither side has a rate between the two main currencies
     */
    @NonNull
    static RestorePlan create(@NonNull BackupContent.Data backup, @NonNull BackupContent.Data app,
                              @NonNull Set<UUID> availablePhotos, @NonNull LocalDateTime now)
        throws BackupException, Rates.MissingException {
        RestorePlan plan = new RestorePlan(backup, app, now);
        plan.planTypes();
        plan.planCategories();
        plan.planGroups();
        plan.planExpenses();
        plan.planPhotos(availablePhotos);
        plan.planRules();
        plan.matchTags();
        plan.planLinks();
        plan.planSearches(); // after everything whose ids they contain
        plan.planTags(); // last, when it is known which ones are used
        return plan;
    }

    private RestorePlan(BackupContent.Data backup, BackupContent.Data app, LocalDateTime now) {
        mBackup = backup;
        mApp = app;
        mNow = now;
        occurrences = backup.occurrences;
        // A new phone gets the currency of the backup, unless the user has already chosen one.
        rates = isAppEmpty() && app.rates.equals(Rates.NEW_APP)
            ? backup.rates : app.rates.completedBy(backup.rates);
    }

    int addedExpenses() {
        return newExpenses.size() + restoredExpenses.size();
    }

    /** From the ids of the categories in the backup to those of the ones they became in the app. */
    @NonNull
    Map<UUID, UUID> categoryIds() {
        return mCategoryIds;
    }

    /** As {@link #categoryIds}, for groups. */
    @NonNull
    Map<UUID, UUID> groupIds() {
        return mGroupIds;
    }

    /** A new phone: the labels in the app are only those that every app starts with. */
    private boolean isAppEmpty() {
        return mApp.groups.isEmpty() && mApp.expenses.isEmpty() && mApp.rules.isEmpty();
    }

    private void planTypes() {
        Map<UUID, SpendType> inApp = new HashMap<>();
        Map<String, UUID> byName = new HashMap<>();
        // Built-in ones that may still get the name and look that they have in the backup.
        Set<UUID> changeable = new HashSet<>();
        int position = 0;
        for (SpendType t : mApp.types) {
            inApp.put(t.id, t);
            byName.put(Texts.nameKey(t.name), t.id);
            if (isAppEmpty() && BuiltInLabels.TYPES.contains(t)) changeable.add(t.id);
            position = Math.max(position, t.position + 1);
        }
        for (SpendType t : mBackup.types) {
            SpendType old = inApp.get(t.id);
            if (old == null) continue;
            mTypeIds.put(t.id, t.id);
            if (!changeable.remove(t.id) || t.equals(old)) continue;
            String key = Texts.nameKey(t.name);
            UUID sameName = byName.get(key);
            if (sameName != null && !sameName.equals(t.id)) {
                if (!changeable.contains(sameName)) continue;
                // It was deleted before the backup, or gets another name below. Names must stay
                // unique, so the two swap.
                SpendType other = inApp.get(sameName);
                SpendType swapped = new SpendType(
                    other.id, old.name, old.colour, other.position);
                inApp.put(other.id, swapped);
                byName.put(Texts.nameKey(old.name), other.id);
                changedTypes.add(swapped);
            } else {
                byName.remove(Texts.nameKey(old.name));
            }
            byName.put(key, t.id);
            changedTypes.add(new SpendType(t.id, t.name, t.colour, old.position));
        }
        // Only now, because these join the one that has their name in the end.
        for (SpendType t : mBackup.types) {
            if (inApp.containsKey(t.id)) continue;
            String key = Texts.nameKey(t.name);
            UUID sameName = byName.get(key);
            if (sameName == null) {
                newTypes.add(new SpendType(t.id, t.name, t.colour, position++));
                byName.put(key, sameName = t.id);
            }
            mTypeIds.put(t.id, sameName);
        }
        if (isAppEmpty() && mApp.types.equals(BuiltInLabels.TYPES)) {
            takeOrder(mBackup.types, mApp.types, changedTypes, newTypes, mTypeIds, t -> t.id,
                t -> t.position, SpendType::at);
        }
    }

    private void planCategories() {
        Map<UUID, Category> inApp = new HashMap<>();
        Map<String, UUID> byName = new HashMap<>();
        // Built-in ones that may still get the name and look that they have in the backup.
        Set<UUID> changeable = new HashSet<>();
        int position = 0;
        for (Category c : mApp.categories) {
            inApp.put(c.id, c);
            byName.put(Texts.nameKey(c.name), c.id);
            if (isAppEmpty() && BuiltInLabels.CATEGORIES.contains(c)) changeable.add(c.id);
            position = Math.max(position, c.position + 1);
        }
        for (Category c : mBackup.categories) {
            Category old = inApp.get(c.id);
            if (old == null) continue;
            mCategoryIds.put(c.id, c.id);
            if (!changeable.remove(c.id) || c.equals(old)) continue;
            String key = Texts.nameKey(c.name);
            UUID sameName = byName.get(key);
            if (sameName != null && !sameName.equals(c.id)) {
                if (!changeable.contains(sameName)) continue;
                // It was deleted before the backup, or gets another name below. Names must stay
                // unique, so the two swap.
                Category other = inApp.get(sameName);
                Category swapped = new Category(other.id, old.name, old.icon, old.colour,
                    old.usualTypeId, other.position, old.flexible);
                inApp.put(other.id, swapped);
                byName.put(Texts.nameKey(old.name), other.id);
                changedCategories.add(swapped);
            } else {
                byName.remove(Texts.nameKey(old.name));
            }
            byName.put(key, c.id);
            changedCategories.add(new Category(
                c.id, c.name, c.icon, c.colour, mTypeIds.get(c.usualTypeId), old.position,
                c.flexible));
        }
        // Only now, because these join the one that has their name in the end.
        for (Category c : mBackup.categories) {
            if (inApp.containsKey(c.id)) continue;
            String key = Texts.nameKey(c.name);
            UUID sameName = byName.get(key);
            if (sameName == null) {
                newCategories.add(new Category(
                    c.id, c.name, c.icon, c.colour, mTypeIds.get(c.usualTypeId), position++,
                    c.flexible));
                byName.put(key, sameName = c.id);
            }
            mCategoryIds.put(c.id, sameName);
        }
        if (isAppEmpty() && mApp.categories.equals(BuiltInLabels.CATEGORIES)) {
            takeOrder(mBackup.categories, mApp.categories, changedCategories, newCategories,
                mCategoryIds, c -> c.id, c -> c.position, Category::at);
        }
    }

    /**
     * Plans the order of the backup, for an app in which the user has not made one. Labels that are
     * only in the app go to the end.
     *
     * @param changed what is planned for those in the app; gets each of them at most once
     * @param added what is planned to be added
     * @param ids those that the labels of the backup get in the app
     */
    private static <T> void takeOrder(List<T> backup, List<T> app, List<T> changed, List<T> added,
                                      Map<UUID, UUID> ids, Function<T, UUID> idOf,
                                      ToIntFunction<T> positionOf, BiFunction<T, Integer, T> at) {
        Map<UUID, T> planned = new LinkedHashMap<>();
        Set<UUID> toChange = new HashSet<>();
        Set<UUID> toAdd = new HashSet<>();
        for (T label : app) planned.put(idOf.apply(label), label);
        for (T label : changed) {
            planned.put(idOf.apply(label), label);
            toChange.add(idOf.apply(label));
        }
        for (T label : added) {
            planned.put(idOf.apply(label), label);
            toAdd.add(idOf.apply(label));
        }
        List<UUID> order = new ArrayList<>();
        for (T label : backup) order.add(ids.get(idOf.apply(label)));
        changed.clear();
        added.clear();
        int position = 0;
        for (T label : Ordered.by(order, new ArrayList<>(planned.values()), idOf)) {
            UUID id = idOf.apply(label);
            if (toAdd.contains(id)) added.add(at.apply(label, position));
            else if (toChange.contains(id) || positionOf.applyAsInt(label) != position) {
                changed.add(at.apply(label, position));
            }
            position++;
        }
    }

    private void planGroups() {
        Map<UUID, ExpenseGroup> inApp = new HashMap<>();
        Map<String, UUID> activeByName = new HashMap<>();
        for (ExpenseGroup group : mApp.groups) {
            inApp.put(group.id, group);
            if (group.trashedAt == null) {
                activeByName.put(group.name, group.id);
                mActiveGroups.add(group.id);
            }
        }
        // Those that the app has under the same id go first: another one of the same name must join
        // them, not take their name.
        List<ExpenseGroup> toRestore = new ArrayList<>();
        for (ExpenseGroup group : mBackup.groups) {
            ExpenseGroup known = inApp.get(group.id);
            if (known == null) continue;
            UUID sameName = activeByName.get(group.name);
            if (group.trashedAt == null && known.trashedAt != null && sameName != null) {
                mGroupIds.put(group.id, sameName);
                continue;
            }
            mGroupIds.put(group.id, group.id);
            if (group.trashedAt == null && known.trashedAt != null) toRestore.add(known);
        }
        for (ExpenseGroup group : toRestore) {
            String name = Texts.uniqueName(group.name, activeByName.keySet());
            restoredGroups.add(group.restoredAs(name));
            activeByName.put(name, group.id);
            mActiveGroups.add(group.id);
        }
        for (ExpenseGroup group : mBackup.groups) {
            if (mGroupIds.containsKey(group.id)) continue;
            UUID sameName = activeByName.get(group.name);
            if (group.trashedAt == null && sameName != null) {
                mGroupIds.put(group.id, sameName);
                continue;
            }
            mGroupIds.put(group.id, group.id);
            newGroups.add(new ExpenseGroup(group.id, group.name, group.createdAt, group.kind,
                group.month, group.startDate, group.endDate, inTrashSince(group.trashedAt)));
            if (group.trashedAt == null) {
                activeByName.put(group.name, group.id);
                mActiveGroups.add(group.id);
            }
        }
    }

    /**
     * What has been in the trash too long would be deleted at the next start of the app, before the
     * user has seen it. It gets its 30 days again. So does what is dated in the future, because a
     * clock was wrong: it would stay for years.
     */
    @Nullable
    private LocalDateTime inTrashSince(@Nullable LocalDateTime trashedAt) {
        return trashedAt == null || (trashedAt.plusDays(TrashItem.DAYS_KEPT).isAfter(mNow)
            && !trashedAt.isAfter(mNow)) ? trashedAt : mNow;
    }

    private void planExpenses() throws BackupException, Rates.MissingException {
        Map<UUID, LocalDateTime> groupTrashedInBackup = new HashMap<>();
        for (ExpenseGroup group : mBackup.groups) {
            groupTrashedInBackup.put(group.id, group.trashedAt);
        }
        Map<UUID, LocalDateTime> groupTrashedInApp = new HashMap<>();
        for (ExpenseGroup group : mApp.groups) groupTrashedInApp.put(group.id, group.trashedAt);
        Map<UUID, Expense> inApp = new HashMap<>();
        for (Expense expense : mApp.expenses) inApp.put(expense.id, expense);

        Set<UUID> seen = new HashSet<>();
        for (Expense expense : mBackup.expenses) {
            if (!seen.add(expense.id)) continue;
            UUID groupId = mGroupIds.get(expense.groupId);
            if (groupId == null) throw new BackupException(BackupException.Reason.DAMAGED);
            LocalDateTime trashedWithGroup = groupTrashedInBackup.get(expense.groupId);
            boolean trashed = expense.trashedAt != null || trashedWithGroup != null;
            Expense known = inApp.get(expense.id);
            if (known == null) {
                LocalDateTime trashedAt = expense.trashedAt;
                // In the trash with its group, but the app has the group outside the trash.
                if (trashedAt == null && mActiveGroups.contains(groupId)) trashedAt = trashedWithGroup;
                newExpenses.add(valued(new Expense(expense.id, groupId, expense.title, expense.date,
                    expense.amountMinor, mCategoryIds.get(expense.categoryId),
                    mTypeIds.get(expense.typeId), inTrashSince(trashedAt), expense.note,
                    expense.currency, expense.rate, expense.rateCurrency, expense.mainMinor)
                    .withSplit(expense.splitId).withFlexible(expense.flexible)));
            } else if (!trashed
                && (known.trashedAt != null || groupTrashedInApp.get(known.groupId) != null)) {
                restoredExpenses.add(known.restoredTo(
                    mActiveGroups.contains(known.groupId) ? known.groupId : groupId));
            } else {
                alreadyPresent++;
            }
        }
    }

    /** With the same currency, nothing is worth more or less than when the backup was made. */
    private Expense valued(Expense expense) throws Rates.MissingException {
        Expense valued = rates.main.equals(mBackup.rates.main) ? expense : expense.revalued(rates);
        rates = rates.knowing(valued);
        return valued;
    }

    private void planPhotos(Set<UUID> available) {
        Set<UUID> inApp = new HashSet<>();
        Map<UUID, Integer> counts = new HashMap<>();
        Map<UUID, Integer> positions = new HashMap<>();
        for (ExpensePhoto photo : mApp.photos) {
            inApp.add(photo.id);
            counts.merge(photo.expenseId, 1, Integer::sum);
            positions.merge(photo.expenseId, photo.position + 1, Math::max);
        }
        Set<UUID> expenses = new HashSet<>();
        for (Expense expense : mApp.expenses) expenses.add(expense.id);
        for (Expense expense : newExpenses) expenses.add(expense.id);
        Set<UUID> known = new HashSet<>(inApp);
        for (ExpensePhoto photo : mBackup.photos) {
            if (inApp.contains(photo.id) && available.contains(photo.id)) returnedPhotos.add(photo.id);
            if (!expenses.contains(photo.expenseId) || !known.add(photo.id)) continue;
            if (!available.contains(photo.id)) {
                photosMissing++;
            } else if (counts.merge(photo.expenseId, 1, Integer::sum) > PhotoStore.MAX_PER_EXPENSE) {
                photosTooMany++;
            } else {
                int position = positions.merge(photo.expenseId, 0, Math::max);
                positions.put(photo.expenseId, position + 1);
                newPhotos.add(new ExpensePhoto(photo.id, photo.expenseId, position));
            }
        }
    }

    private void planRules() throws Rates.MissingException {
        Set<UUID> known = new HashSet<>();
        for (RecurringRule rule : mApp.rules) known.add(rule.id);
        for (RecurringRule rule : mBackup.rules) {
            if (!known.add(rule.id)) continue;
            if (rates.of(rule.currency) == null) throw new Rates.MissingException(rule.currency);
            newRules.add(rule.edited(rule.title, rule.amountMinor, mCategoryIds.get(rule.categoryId),
                mTypeIds.get(rule.typeId), rule.note, mGroupIds.get(rule.groupId), rule.unit,
                rule.every, rule.startDate, rule.endDate));
        }
    }

    private void matchTags() {
        Map<String, UUID> byName = new HashMap<>();
        Set<UUID> inApp = new HashSet<>();
        for (Tag tag : Tags.of(mApp.tags).all()) {
            inApp.add(tag.id);
            byName.putIfAbsent(TagNames.key(tag.name), tag.id);
        }
        for (Tag tag : mBackup.tags) {
            if (mTagIds.containsKey(tag.id)) continue;
            if (inApp.contains(tag.id)) {
                mTagIds.put(tag.id, tag.id);
                continue;
            }
            String name = nameOf(tag);
            if (name.isEmpty()) continue;
            UUID sameName = byName.putIfAbsent(TagNames.key(name), tag.id);
            mTagIds.put(tag.id, sameName == null ? tag.id : sameName);
            if (sameName == null) mUnknownTags.put(tag.id, new Tag(tag.id, name));
        }
    }

    /** Only a damaged backup has names that need this. */
    private static String nameOf(Tag tag) {
        StringBuilder name = new StringBuilder(tag.name);
        for (int i = 0; i < name.length(); i++) {
            if (TagNames.isSeparator(name.charAt(i))) name.setCharAt(i, ' ');
        }
        return TagNames.shorten(name.toString());
    }

    /** Links to something that is not in the backup are left out. */
    private void planLinks() {
        Set<UUID> expenses = new HashSet<>();
        for (Expense expense : newExpenses) expenses.add(expense.id);
        Set<ExpenseTag> links = new HashSet<>();
        Map<UUID, Integer> counts = new HashMap<>();
        for (ExpenseTag old : mBackup.expenseTags) {
            UUID tag = mTagIds.get(old.tagId);
            if (tag == null || !expenses.contains(old.expenseId)) continue;
            ExpenseTag link = new ExpenseTag(old.expenseId, tag);
            if (!links.add(link) || counts.merge(old.expenseId, 1, Integer::sum)
                > FileTags.MAX_PER_EXPENSE) continue;
            newExpenseTags.add(link);
            mUsedTags.add(tag);
        }
        Set<UUID> rules = new HashSet<>();
        for (RecurringRule rule : newRules) rules.add(rule.id);
        Set<RuleTag> ruleLinks = new HashSet<>();
        counts.clear();
        for (RuleTag old : mBackup.ruleTags) {
            UUID tag = mTagIds.get(old.tagId);
            if (tag == null || !rules.contains(old.ruleId)) continue;
            RuleTag link = new RuleTag(old.ruleId, tag);
            if (!ruleLinks.add(link) || counts.merge(old.ruleId, 1, Integer::sum)
                > FileTags.MAX_PER_EXPENSE) continue;
            newRuleTags.add(link);
            mUsedTags.add(tag);
        }
    }

    private void planSearches() {
        Set<UUID> known = new HashSet<>();
        Map<String, SavedSearch> byName = new HashMap<>();
        int position = 0;
        for (SavedSearch search : mApp.searches) {
            known.add(search.id);
            byName.put(SavedSearch.nameKey(search.name), search);
            position = Math.max(position, search.position + 1);
        }
        for (SavedSearch old : mBackup.searches) {
            String name = SavedSearch.cleanName(
                Texts.cut(SavedSearch.cleanName(old.name), SavedSearch.MAX_NAME_LENGTH));
            if (name.isEmpty() || !known.add(old.id)) continue;
            String content = translated(old.content);
            SavedSearch sameName = byName.get(SavedSearch.nameKey(name));
            if (sameName != null) {
                if (isSameSearch(sameName.content, content)) continue;
                name = freeName(name, byName.keySet());
            }
            SavedSearch search = new SavedSearch(old.id, name, position++, content);
            newSearches.add(search);
            byName.put(SavedSearch.nameKey(name), search);
            mUsedTags.addAll(SearchContent.read(content).filter.tagIds());
        }
    }

    /** With the ids that things have in the app. What was missing in the backup stays missing. */
    private String translated(String content) {
        content = SearchContent.withIds(content, SearchContent.CATEGORIES, mCategoryIds);
        content = SearchContent.withIds(content, SearchContent.TYPES, mTypeIds);
        content = SearchContent.withIds(content, SearchContent.GROUPS, mGroupIds);
        return SearchContent.withIds(content, SearchContent.TAGS, mTagIds);
    }

    private static boolean isSameSearch(String a, String b) {
        if (a.equals(b)) return true;
        SearchContent first = SearchContent.read(a);
        SearchContent second = SearchContent.read(b);
        // What is damaged looks the same, whatever it was.
        return !first.isDamaged && !second.isDamaged && first.equals(second);
    }

    /** "Trip (2)" and so on, shortened so that the number still fits. */
    private static String freeName(String name, Set<String> takenKeys) {
        for (int i = 2; ; i++) {
            String number = " (" + i + ")";
            String numbered = SavedSearch.cleanName(
                Texts.cut(name, SavedSearch.MAX_NAME_LENGTH - number.length())) + number;
            if (!takenKeys.contains(SavedSearch.nameKey(numbered))) return numbered;
        }
    }

    /** A tag that was deleted in the app does not come back for nothing. */
    private void planTags() {
        for (Tag tag : mUnknownTags.values()) {
            if (isAppEmpty() || mUsedTags.contains(tag.id)) newTags.add(tag);
        }
    }
}
