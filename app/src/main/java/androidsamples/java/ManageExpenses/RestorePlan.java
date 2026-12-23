package androidsamples.java.ManageExpenses;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Decides what restoring a backup adds to the app, so that restoring it again adds nothing. Has no
 * Android dependencies.
 *
 * <p>As {@link ImportPlan} does for CSV files: what the app has stays as it is, and what is in the
 * trash in the app but not in the backup is taken out of it. Everything is matched by its id. Only
 * groups, categories and types are also matched by name, because their names must stay unique.
 */
final class RestorePlan {
    final List<SpendType> newTypes = new ArrayList<>();
    final List<Category> newCategories = new ArrayList<>();
    /** Built-in ones as the backup has them. Only for an app that has nothing in it yet. */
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
    /** All of the backup. The database leaves out those it has. */
    final List<RecurringOccurrence> occurrences;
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
    /** Groups that are not in the trash afterwards. */
    private final Set<UUID> mActiveGroups = new HashSet<>();

    /**
     * @param availablePhotos photos whose file is missing in the app and could be read from the backup
     * @throws BackupException if an expense of the backup has no group
     */
    @NonNull
    static RestorePlan create(@NonNull BackupContent.Data backup, @NonNull BackupContent.Data app,
                              @NonNull Set<UUID> availablePhotos, @NonNull LocalDateTime now)
        throws BackupException {
        RestorePlan plan = new RestorePlan(backup, app, now);
        plan.planTypes();
        plan.planCategories();
        plan.planGroups();
        plan.planExpenses();
        plan.planPhotos(availablePhotos);
        plan.planRules();
        return plan;
    }

    private RestorePlan(BackupContent.Data backup, BackupContent.Data app, LocalDateTime now) {
        mBackup = backup;
        mApp = app;
        mNow = now;
        occurrences = backup.occurrences;
    }

    int addedExpenses() {
        return newExpenses.size() + restoredExpenses.size();
    }

    /** A new phone: the labels in the app are only those that every app starts with. */
    private boolean isAppEmpty() {
        return mApp.groups.isEmpty() && mApp.expenses.isEmpty() && mApp.rules.isEmpty();
    }

    private void planTypes() {
        Map<UUID, SpendType> byId = new HashMap<>();
        Map<String, UUID> byName = new HashMap<>();
        int position = 0;
        for (SpendType t : mApp.types) {
            byId.put(t.id, t);
            byName.put(Texts.nameKey(t.name), t.id);
            position = Math.max(position, t.position + 1);
        }
        for (SpendType t : mBackup.types) {
            String key = Texts.nameKey(t.name);
            UUID sameName = byName.get(key);
            SpendType inApp = byId.get(t.id);
            if (inApp != null) {
                mTypeIds.put(t.id, t.id);
                boolean nameIsFree = sameName == null || sameName.equals(t.id);
                if (isAppEmpty() && BuiltInLabels.TYPES.contains(inApp) && !t.equals(inApp)
                    && nameIsFree) {
                    byName.remove(Texts.nameKey(inApp.name));
                    byName.put(key, t.id);
                    changedTypes.add(new SpendType(t.id, t.name, t.colour, inApp.position));
                }
            } else if (sameName != null) {
                mTypeIds.put(t.id, sameName);
            } else {
                newTypes.add(new SpendType(t.id, t.name, t.colour, position++));
                byName.put(key, t.id);
                mTypeIds.put(t.id, t.id);
            }
        }
    }

    private void planCategories() {
        Map<UUID, Category> byId = new HashMap<>();
        Map<String, UUID> byName = new HashMap<>();
        int position = 0;
        for (Category c : mApp.categories) {
            byId.put(c.id, c);
            byName.put(Texts.nameKey(c.name), c.id);
            position = Math.max(position, c.position + 1);
        }
        for (Category c : mBackup.categories) {
            String key = Texts.nameKey(c.name);
            UUID sameName = byName.get(key);
            Category inApp = byId.get(c.id);
            UUID usualType = mTypeIds.get(c.usualTypeId);
            if (inApp != null) {
                mCategoryIds.put(c.id, c.id);
                boolean nameIsFree = sameName == null || sameName.equals(c.id);
                if (isAppEmpty() && BuiltInLabels.CATEGORIES.contains(inApp) && !c.equals(inApp)
                    && nameIsFree) {
                    byName.remove(Texts.nameKey(inApp.name));
                    byName.put(key, c.id);
                    changedCategories.add(new Category(
                        c.id, c.name, c.icon, c.colour, usualType, inApp.position));
                }
            } else if (sameName != null) {
                mCategoryIds.put(c.id, sameName);
            } else {
                newCategories.add(new Category(
                    c.id, c.name, c.icon, c.colour, usualType, position++));
                byName.put(key, c.id);
                mCategoryIds.put(c.id, c.id);
            }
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

    private void planExpenses() throws BackupException {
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
                newExpenses.add(new Expense(expense.id, groupId, expense.title, expense.date,
                    expense.amountMinor, mCategoryIds.get(expense.categoryId),
                    mTypeIds.get(expense.typeId), inTrashSince(trashedAt), expense.note));
            } else if (!trashed
                && (known.trashedAt != null || groupTrashedInApp.get(known.groupId) != null)) {
                restoredExpenses.add(known.restoredTo(
                    mActiveGroups.contains(known.groupId) ? known.groupId : groupId));
            } else {
                alreadyPresent++;
            }
        }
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

    private void planRules() {
        Set<UUID> known = new HashSet<>();
        for (RecurringRule rule : mApp.rules) known.add(rule.id);
        for (RecurringRule rule : mBackup.rules) {
            if (!known.add(rule.id)) continue;
            newRules.add(rule.edited(rule.title, rule.amountMinor, mCategoryIds.get(rule.categoryId),
                mTypeIds.get(rule.typeId), rule.note, mGroupIds.get(rule.groupId), rule.unit,
                rule.every, rule.startDate, rule.endDate));
        }
    }
}
