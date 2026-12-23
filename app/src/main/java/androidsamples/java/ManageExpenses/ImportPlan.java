package androidsamples.java.ManageExpenses;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Decides what an import adds to the app, so that importing the same file again adds nothing. Has no
 * Android dependencies.
 */
final class ImportPlan {
    final List<ExpenseGroup> newGroups = new ArrayList<>();
    final List<Expense> newExpenses = new ArrayList<>();
    /** Expenses in the file that the app already has, possibly edited since. */
    int alreadyPresent;

    private ImportPlan() {}

    /** What the rows of a file say about one group. */
    private static final class FileGroup {
        @Nullable UUID id;
        @Nullable LocalDateTime createdAt;
        @Nullable LocalDateTime newestExpense;
    }

    @NonNull
    static ImportPlan create(@NonNull List<CsvBackup.Row> rows, @NonNull List<ExpenseGroup> appGroups,
                             @NonNull List<Expense> appExpenses) {
        ImportPlan plan = new ImportPlan();
        plan.addExpenses(rows, plan.addGroups(rows, appGroups), appExpenses);
        return plan;
    }

    /** @return the id that each group name in the file has in the app */
    private Map<String, UUID> addGroups(List<CsvBackup.Row> rows, List<ExpenseGroup> appGroups) {
        Set<UUID> appIds = new HashSet<>();
        Map<String, UUID> appIdsByName = new HashMap<>();
        for (ExpenseGroup group : appGroups) {
            appIds.add(group.id);
            appIdsByName.put(group.name, group.id);
        }
        Map<String, UUID> result = new HashMap<>();
        Set<UUID> usedIds = new HashSet<>();
        for (Map.Entry<String, FileGroup> entry : readGroups(rows).entrySet()) {
            String name = entry.getKey();
            FileGroup group = entry.getValue();
            // The same id under two names can only come from editing the file by hand.
            UUID id = group.id != null && usedIds.add(group.id) ? group.id : null;
            // The id comes first, because the group may have been renamed since the export.
            if (id == null || !appIds.contains(id)) {
                if (appIdsByName.containsKey(name)) {
                    id = appIdsByName.get(name);
                } else {
                    if (id == null) id = UUID.randomUUID();
                    newGroups.add(new ExpenseGroup(id, name,
                        group.createdAt != null ? group.createdAt : group.newestExpense));
                }
            }
            result.put(name, id);
        }
        return result;
    }

    private static Map<String, FileGroup> readGroups(List<CsvBackup.Row> rows) {
        Map<String, FileGroup> groups = new LinkedHashMap<>();
        for (CsvBackup.Row row : rows) {
            FileGroup group = groups.get(row.group);
            if (group == null) groups.put(row.group, group = new FileGroup());
            if (row.isGroup) {
                if (group.id == null) group.id = row.id;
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

    private void addExpenses(List<CsvBackup.Row> rows, Map<String, UUID> groupIds,
                             List<Expense> appExpenses) {
        Map<UUID, Expense> appById = new HashMap<>();
        // Counted, because two equal expenses may both be real.
        Map<List<Object>, Integer> unmatched = new HashMap<>();
        for (Expense expense : appExpenses) {
            appById.put(expense.id, expense);
            unmatched.merge(contentOf(expense), 1, Integer::sum);
        }
        // Rows with an id go first: the expense that such a row stands for must not also be taken
        // for a row without id that happens to be equal.
        Set<UUID> usedIds = new HashSet<>();
        for (CsvBackup.Row row : rows) {
            if (row.isGroup || row.id == null || !usedIds.add(row.id)) continue;
            Expense inApp = appById.get(row.id);
            if (inApp != null) unmatched.merge(contentOf(inApp), -1, Integer::sum);
        }

        Set<UUID> takenIds = new HashSet<>(appById.keySet());
        for (CsvBackup.Row row : rows) {
            if (row.isGroup) continue;
            Expense expense = new Expense(row.id != null ? row.id : UUID.randomUUID(),
                groupIds.get(row.group), row.title, row.date, row.amountMinor);
            boolean present;
            if (row.id != null) {
                present = !takenIds.add(row.id);
            } else {
                Integer left = unmatched.get(contentOf(expense));
                present = left != null && left > 0;
                if (present) unmatched.put(contentOf(expense), left - 1);
            }
            if (present) alreadyPresent++;
            else newExpenses.add(expense);
        }
    }

    private static List<Object> contentOf(Expense e) {
        return Arrays.asList(e.groupId, e.date, e.amountMinor, e.title);
    }
}
