package androidsamples.java.ManageExpenses.data.backup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

import androidsamples.java.ManageExpenses.data.database.BuiltInLabels;
import androidsamples.java.ManageExpenses.data.model.Category;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.ExpenseGroup;
import androidsamples.java.ManageExpenses.data.model.ExpenseTag;
import androidsamples.java.ManageExpenses.data.model.ImportRow;
import androidsamples.java.ManageExpenses.data.model.SpendType;
import androidsamples.java.ManageExpenses.data.model.Tag;
import androidsamples.java.ManageExpenses.logic.money.Rates;
import androidsamples.java.ManageExpenses.logic.text.Texts;
import androidsamples.java.ManageExpenses.logic.time.Months;

/**
 * Decides what an import adds to the app, so that importing the same file again adds nothing. Has no
 * Android dependencies.
 *
 * <p>An expense of the file that is in the trash is brought back instead of added a second time.
 * Otherwise restoring it later would leave two of them.
 */
public final class ImportPlan {
    /** Everything in the app, with the trash. */
    public static final class AppData {
        final List<ExpenseGroup> groups;
        final List<Expense> expenses;
        final List<Category> categories;
        final List<SpendType> types;
        /** Including the corrected ones. */
        final List<ImportRow> importRows;
        final Rates rates;
        final List<Tag> tags;

        /** Without tags. */
        public AppData(@NonNull List<ExpenseGroup> groups, @NonNull List<Expense> expenses,
                       @NonNull List<Category> categories, @NonNull List<SpendType> types,
                       @NonNull List<ImportRow> importRows, @NonNull Rates rates) {
            this(groups, expenses, categories, types, importRows, rates, Collections.emptyList());
        }

        public AppData(@NonNull List<ExpenseGroup> groups, @NonNull List<Expense> expenses,
                       @NonNull List<Category> categories, @NonNull List<SpendType> types,
                       @NonNull List<ImportRow> importRows, @NonNull Rates rates,
                       @NonNull List<Tag> tags) {
            this.groups = groups;
            this.expenses = expenses;
            this.categories = categories;
            this.types = types;
            this.importRows = importRows;
            this.rates = rates;
            this.tags = tags;
        }
    }

    public final List<SpendType> newTypes = new ArrayList<>();
    public final List<Category> newCategories = new ArrayList<>();
    public final List<ExpenseGroup> newGroups = new ArrayList<>();
    /**
     * Groups to take out of the trash, as they are afterwards. Only the group itself: its expenses
     * stay in the trash, except those that are in {@link #restoredExpenses}.
     */
    public final List<ExpenseGroup> restoredGroups = new ArrayList<>();
    public final List<Expense> newExpenses = new ArrayList<>();
    /** Expenses to take out of the trash, as they are afterwards. */
    public final List<Expense> restoredExpenses = new ArrayList<>();
    /**
     * The tags of {@link #newExpenses}. All other expenses keep those that they have in the app, also
     * if the file has others: which ones were taken off on purpose cannot be known.
     */
    public final List<ExpenseTag> newExpenseTags = new ArrayList<>();
    /** Unreadable rows that are not yet in the user's list. */
    public final List<ImportRow> newImportRows = new ArrayList<>();
    /** Expenses in the file that the app already has, possibly edited since. */
    public int alreadyPresent;
    /** Rows of the file that the user has to look at, whether new in the list or not. */
    public int unreadable;
    /** The currencies of the app afterwards. */
    @NonNull public Rates rates;

    private final AppData mApp;
    /** The groups that are not in the trash now. */
    private final Set<UUID> mActiveGroups = new HashSet<>();
    /** The group in the app for each group name in the file. */
    private final Map<String, UUID> mGroupIds = new HashMap<>();
    private final Map<UUID, Expense> mAppExpenses = new HashMap<>();
    /** Ids of expenses that are not in the trash once the plan is carried out. */
    private final Set<UUID> mActiveExpenses = new HashSet<>();

    /** By {@link Texts#nameKey}, with the new ones. */
    private final Map<String, UUID> mCategoryIds = new HashMap<>();
    private final Map<String, UUID> mTypeIds = new HashMap<>();

    private final FileTags mTags;

    private ImportPlan(AppData app) {
        mApp = app;
        mTags = new FileTags(app.tags);
        rates = app.rates;
        for (Category c : app.categories) mCategoryIds.put(Texts.nameKey(c.name), c.id);
        for (SpendType t : app.types) mTypeIds.put(Texts.nameKey(t.name), t.id);
    }

    /** What the rows of a file say about one group. */
    private static final class FileGroup {
        @Nullable UUID id;
        @Nullable LocalDateTime createdAt;
        @Nullable LocalDateTime newestExpense;
        /** The first row that says what kind of group it is; only in v6 files. */
        @Nullable CsvBackup.Row details;
    }

    /** For an app without categories, types and unreadable rows. */
    @NonNull
    public static ImportPlan create(@NonNull List<CsvBackup.Row> rows, @NonNull List<ExpenseGroup> appGroups,
                                    @NonNull List<Expense> appExpenses) throws Rates.MissingException {
        CsvBackup.Contents contents = new CsvBackup.Contents();
        contents.rows.addAll(rows);
        return create(contents, new AppData(appGroups, appExpenses, Collections.emptyList(),
            Collections.emptyList(), Collections.emptyList(), Rates.NEW_APP));
    }

    /** @throws Rates.MissingException if neither the app nor the file has a rate that is needed */
    @NonNull
    public static ImportPlan create(@NonNull CsvBackup.Contents contents, @NonNull AppData app)
        throws Rates.MissingException {
        ImportPlan plan = new ImportPlan(app);
        plan.planGroups(contents.rows);
        plan.planExpenses(contents.rows);
        plan.planUnreadableRows(contents.unreadableRows);
        return plan;
    }

    /** Expenses that are in the app because of the import and were not (visibly) there before. */
    public int addedExpenses() {
        return newExpenses.size() + restoredExpenses.size();
    }

    /** Tags that new expenses have and the app does not. */
    @NonNull
    public List<Tag> newTags() {
        return mTags.newTags;
    }

    /** @return the group in the app for a group name in the file */
    @NonNull
    public UUID groupIdOf(@NonNull String name) {
        UUID id = mGroupIds.get(name);
        if (id == null) throw new IllegalArgumentException("Not a group of the file");
        return id;
    }

    private void planGroups(List<CsvBackup.Row> rows) {
        Map<String, FileGroup> fileGroups = readGroups(rows);
        Map<UUID, ExpenseGroup> trash = new HashMap<>();
        Map<String, UUID> activeIdsByName = new HashMap<>();
        for (ExpenseGroup group : mApp.groups) {
            if (group.trashedAt == null) {
                mActiveGroups.add(group.id);
                activeIdsByName.put(group.name, group.id);
            } else {
                trash.put(group.id, group);
            }
        }
        // A group that the file names by its id must not be taken for one of the same name first.
        Map<String, ExpenseGroup> trashByName = new HashMap<>();
        Set<UUID> fileIds = new HashSet<>();
        for (FileGroup group : fileGroups.values()) fileIds.add(group.id);
        for (ExpenseGroup group : trash.values()) {
            if (fileIds.contains(group.id)) continue;
            ExpenseGroup other = trashByName.get(group.name);
            if (other == null || group.trashedAt.isAfter(other.trashedAt)) {
                trashByName.put(group.name, group);
            }
        }

        Set<UUID> usedIds = new HashSet<>();
        List<ExpenseGroup> toRestore = new ArrayList<>();
        for (Map.Entry<String, FileGroup> entry : fileGroups.entrySet()) {
            String name = entry.getKey();
            FileGroup group = entry.getValue();
            // The same id under two names can only come from editing the file by hand.
            UUID id = group.id != null && usedIds.add(group.id) ? group.id : null;
            // The id comes first, because the group may have been renamed since the export.
            if (id == null || !mActiveGroups.contains(id)) {
                if (activeIdsByName.containsKey(name)) {
                    id = activeIdsByName.get(name);
                } else if (id != null && trash.containsKey(id)) {
                    toRestore.add(trash.get(id));
                } else if (trashByName.containsKey(name)) {
                    toRestore.add(trashByName.get(name));
                    id = trashByName.get(name).id;
                } else {
                    if (id == null) id = UUID.randomUUID();
                    newGroups.add(newGroup(id, name, group));
                }
            }
            mGroupIds.put(name, id);
        }
        // Named last, when it is known which names are taken.
        Set<String> names = new HashSet<>(activeIdsByName.keySet());
        for (ExpenseGroup group : newGroups) names.add(group.name);
        for (ExpenseGroup group : toRestore) {
            String name = Texts.uniqueName(group.name, names);
            names.add(name);
            restoredGroups.add(group.restoredAs(name));
        }
    }

    private static Map<String, FileGroup> readGroups(List<CsvBackup.Row> rows) {
        Map<String, FileGroup> groups = new LinkedHashMap<>();
        for (CsvBackup.Row row : rows) {
            FileGroup group = groups.get(row.group);
            if (group == null) groups.put(row.group, group = new FileGroup());
            if (row.isGroup) {
                if (group.id == null) group.id = row.id;
                if (group.details == null && row.kind != null) group.details = row;
                // v4 could have several rows for one group; the newest counts, as in LegacyMigration.
                group.createdAt = later(group.createdAt, row.date);
            } else {
                group.newestExpense = later(group.newestExpense, row.date);
            }
        }
        return groups;
    }

    private static LocalDateTime later(@Nullable LocalDateTime a, LocalDateTime b) {
        return a == null || b.isAfter(a) ? b : a;
    }

    private static ExpenseGroup newGroup(UUID id, String name, FileGroup group) {
        LocalDateTime createdAt = group.createdAt != null ? group.createdAt : group.newestExpense;
        CsvBackup.Row details = group.details;
        if (details != null && details.kind == ExpenseGroup.Kind.CUSTOM) {
            return ExpenseGroup.custom(id, name, createdAt, details.from, details.to);
        }
        // Files from before v6 do not say what a group is, so its name has to.
        YearMonth month = details != null ? details.month : Months.recognise(name);
        return month != null ? ExpenseGroup.month(id, name, createdAt, month)
            : ExpenseGroup.custom(id, name, createdAt, null, null);
    }

    private boolean isActive(Expense expense) {
        return expense.trashedAt == null && mActiveGroups.contains(expense.groupId);
    }

    private void planExpenses(List<CsvBackup.Row> rows) throws Rates.MissingException {
        // Rows with an id go first: the expense that such a row stands for must not also be taken
        // for a row without id that happens to be equal.
        Set<UUID> fileIds = new HashSet<>();
        for (CsvBackup.Row row : rows) {
            if (!row.isGroup && row.id != null) fileIds.add(row.id);
        }
        for (CsvBackup.Row row : rows) if (!row.isGroup) mTags.read(row.tags);
        Map<UUID, String> namesInTrash = new HashMap<>();
        for (ExpenseGroup group : mApp.groups) {
            if (group.trashedAt != null) namesInTrash.put(group.id, group.name);
        }
        Set<UUID> groupsAfterwards = new HashSet<>(mActiveGroups);
        for (ExpenseGroup group : restoredGroups) groupsAfterwards.add(group.id);

        // For rows without an id. Each stands for one row only: two equal expenses may both be real.
        Map<List<Object>, List<Expense>> unmatched = new HashMap<>();
        Map<List<Object>, List<Expense>> unmatchedTrash = new HashMap<>();
        for (Expense expense : mApp.expenses) {
            mAppExpenses.put(expense.id, expense);
            boolean active = isActive(expense);
            if (active) mActiveExpenses.add(expense.id);
            if (fileIds.contains(expense.id)) continue;
            if (active) {
                addTo(unmatched, expense);
            } else {
                // If its group stays in the trash, it belongs to the group of the same name.
                UUID groupId = groupsAfterwards.contains(expense.groupId) ? expense.groupId
                    : mGroupIds.get(namesInTrash.get(expense.groupId));
                if (groupId != null) addTo(unmatchedTrash, expense.restoredTo(groupId));
            }
        }

        List<CsvBackup.Row> withoutId = new ArrayList<>();
        List<Expense> added = new ArrayList<>();
        for (CsvBackup.Row row : rows) {
            if (row.isGroup) continue;
            if (row.id == null) {
                withoutId.add(row);
                continue;
            }
            UUID groupId = groupIdOf(row.group);
            Expense inApp = mAppExpenses.get(row.id);
            if (mActiveExpenses.contains(row.id)) {
                alreadyPresent++;
            } else if (inApp != null) {
                restore(inApp.restoredTo(
                    groupsAfterwards.contains(inApp.groupId) ? inApp.groupId : groupId));
            } else {
                added.add(expense(row, row.id, groupId));
            }
        }
        // Equal times first, for all rows, so that no row takes the expense of another one.
        withoutId = match(withoutId, unmatched, true, e -> alreadyPresent++);
        withoutId = match(withoutId, unmatched, false, e -> alreadyPresent++);
        withoutId = match(withoutId, unmatchedTrash, true, this::restore);
        withoutId = match(withoutId, unmatchedTrash, false, this::restore);
        for (CsvBackup.Row row : withoutId) {
            added.add(expense(row, UUID.randomUUID(), groupIdOf(row.group)));
        }
        settle(added, rows);
    }

    /**
     * Finds the expenses of rows without an id, and takes them out of the map.
     *
     * @param exact false to look at the day only, for the rows that have no time. A row with a time
     *     never stands for an expense at 00:00:00: the two may be different, and leaving one out is
     *     worse than having one twice.
     * @return the rows for which there is no expense
     */
    private List<CsvBackup.Row> match(List<CsvBackup.Row> rows, Map<List<Object>, List<Expense>> app,
                                      boolean exact, Consumer<Expense> onFound) {
        List<CsvBackup.Row> rest = new ArrayList<>();
        for (CsvBackup.Row row : rows) {
            Expense found = null;
            List<Expense> sameDay = exact || !row.hasTime ? app.get(contentOf(
                groupIdOf(row.group), row.date, row.amountMinor, row.currency, row.title)) : null;
            for (int i = 0; sameDay != null && found == null && i < sameDay.size(); i++) {
                if (!exact || sameDay.get(i).date.equals(row.date)) found = sameDay.remove(i);
            }
            if (found == null) rest.add(row);
            else onFound.accept(found);
        }
        return rest;
    }

    private static void addTo(Map<List<Object>, List<Expense>> map, Expense e) {
        List<Object> content = contentOf(e.groupId, e.date, e.amountMinor, e.currency, e.title);
        List<Expense> equal = map.get(content);
        if (equal == null) map.put(content, equal = new ArrayList<>());
        equal.add(e);
    }

    /** What must be equal, apart from the time. */
    private static List<Object> contentOf(UUID groupId, LocalDateTime date, long amount,
                                          String currency, String title) {
        return Arrays.asList(groupId, date.toLocalDate(), amount, currency, title);
    }

    private void restore(Expense expense) {
        restoredExpenses.add(expense);
        mActiveExpenses.add(expense.id);
    }

    /** Only for a row whose expense is added: this also makes its categories, types and tags. */
    private Expense expense(CsvBackup.Row row, UUID id, UUID groupId) {
        mActiveExpenses.add(id);
        newExpenseTags.addAll(mTags.linksOf(id, row.tags));
        return new Expense(id, groupId, row.title, row.date, row.amountMinor,
            categoryNamed(row.category), typeNamed(row.type), null, row.note)
            .withCurrency(row.currency, row.rate, row.rateCurrency).withSplit(row.splitId);
    }

    /** Works out what the new expenses are worth in the currency of the app. */
    private void settle(List<Expense> expenses, List<CsvBackup.Row> rows)
        throws Rates.MissingException {
        boolean learned = false;
        for (Expense expense : expenses) {
            Expense settled;
            try {
                settled = expense.settled(rates, null);
            } catch (Rates.MissingException e) {
                if (learned) throw e;
                learned = true;
                learnFrom(rows);
                settled = expense.settled(rates, null);
            }
            rates = rates.knowing(settled);
            newExpenses.add(settled);
        }
    }

    /** Takes over rates that only the file has: the latest of each currency. */
    private void learnFrom(List<CsvBackup.Row> rows) {
        List<CsvBackup.Row> newestFirst = new ArrayList<>();
        for (CsvBackup.Row row : rows) if (row.rate != null) newestFirst.add(row);
        Collections.sort(newestFirst, (a, b) -> b.date.compareTo(a.date));
        // Twice, as one rate can be the way to another.
        for (int i = 0; i < 2; i++) {
            for (CsvBackup.Row row : newestFirst) {
                rates = rates.learnFrom(row.currency, row.rate, row.rateCurrency);
            }
        }
    }

    /** Finds or creates a category; null for an empty name. */
    @Nullable
    private UUID categoryNamed(String name) {
        String key = Texts.nameKey(name);
        if (key.isEmpty()) return null;
        UUID known = mCategoryIds.get(key);
        if (known != null) return known;
        UUID id = UUID.randomUUID();
        String icon = "other";
        String colour = COLOURS[mCategoryIds.size() % COLOURS.length];
        UUID usualType = null;
        for (Category builtIn : BuiltInLabels.CATEGORIES) { // one that the user has deleted
            if (!Texts.nameKey(builtIn.name).equals(key)) continue;
            if (!mCategoryIds.containsValue(builtIn.id)) id = builtIn.id;
            icon = builtIn.icon;
            colour = builtIn.colour;
            if (mTypeIds.containsValue(builtIn.usualTypeId)) usualType = builtIn.usualTypeId;
        }
        int position = 0;
        for (Category c : mApp.categories) position = Math.max(position, c.position + 1);
        newCategories.add(new Category(id, name.trim(), icon, colour, usualType,
            position + newCategories.size()));
        mCategoryIds.put(key, id);
        return id;
    }

    /** Finds or creates a type; null for an empty name. */
    @Nullable
    private UUID typeNamed(String name) {
        String key = Texts.nameKey(name);
        if (key.isEmpty()) return null;
        UUID known = mTypeIds.get(key);
        if (known != null) return known;
        UUID id = UUID.randomUUID();
        String colour = COLOURS[mTypeIds.size() % COLOURS.length];
        for (SpendType builtIn : BuiltInLabels.TYPES) {
            if (!Texts.nameKey(builtIn.name).equals(key)) continue;
            if (!mTypeIds.containsValue(builtIn.id)) id = builtIn.id;
            colour = builtIn.colour;
        }
        int position = 0;
        for (SpendType t : mApp.types) position = Math.max(position, t.position + 1);
        newTypes.add(new SpendType(id, name.trim(), colour, position + newTypes.size()));
        mTypeIds.put(key, id);
        return id;
    }

    /** Colours for categories and types that the file names but the app does not know. */
    private static final String[] COLOURS = {"red", "orange", "amber", "green", "teal", "cyan",
        "blue", "indigo", "purple", "pink", "brown"};

    /** Leaves out rows that an earlier import of the file has already brought up. */
    private void planUnreadableRows(List<ImportRow> rows) {
        Map<String, Integer> waiting = new HashMap<>();
        Map<String, Deque<UUID>> corrected = new HashMap<>();
        for (ImportRow row : mApp.importRows) {
            if (row.fixedExpenseId == null) {
                waiting.merge(row.rawText, 1, Integer::sum);
            } else {
                Deque<UUID> ids = corrected.get(row.rawText);
                if (ids == null) corrected.put(row.rawText, ids = new ArrayDeque<>());
                ids.add(row.fixedExpenseId);
            }
        }
        for (ImportRow row : rows) {
            Deque<UUID> correctedIds = corrected.get(row.rawText);
            // Its id is unknown to the file but not to us. If it is in the trash by now, correcting
            // the row again brings it back.
            if (row.expenseId == null && correctedIds != null && !correctedIds.isEmpty()) {
                row = row.withExpenseId(correctedIds.remove());
            }
            if (row.expenseId != null && mActiveExpenses.contains(row.expenseId)) {
                alreadyPresent++;
                continue;
            }
            unreadable++;
            Integer left = waiting.get(row.rawText);
            if (left != null && left > 0) waiting.put(row.rawText, left - 1);
            else newImportRows.add(row);
        }
    }
}
