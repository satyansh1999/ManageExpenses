package androidsamples.java.ManageExpenses.data.database;

import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;
import androidx.room.Update;

import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;

import androidsamples.java.ManageExpenses.data.model.Category;
import androidsamples.java.ManageExpenses.data.model.CurrencySum;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.ExpenseGroup;
import androidsamples.java.ManageExpenses.data.model.ExpenseItem;
import androidsamples.java.ManageExpenses.data.model.GroupSummary;
import androidsamples.java.ManageExpenses.data.model.ImportRow;
import androidsamples.java.ManageExpenses.data.model.PartCount;
import androidsamples.java.ManageExpenses.data.model.PeriodTotal;
import androidsamples.java.ManageExpenses.data.model.SpendType;
import androidsamples.java.ManageExpenses.data.model.TrashItem;
import androidsamples.java.ManageExpenses.logic.insights.Spending;

/**
 * All database access. The methods that return plain values must not run on the main thread.
 *
 * <p>"Active" means: not in the trash. An expense is active if neither it nor its group is there.
 */
@Dao
public interface ExpenseDao {
    String ACTIVE_EXPENSES = "SELECT e.* FROM expenses e JOIN expense_groups g ON g.id = e.group_id "
        + "WHERE e.trashed_at IS NULL AND g.trashed_at IS NULL ";

    String ACTIVE_ITEMS = "SELECT e.*, g.name AS group_name, c.name AS category_name, "
        + "c.icon AS category_icon, c.colour AS category_colour, t.name AS type_name, "
        + "t.colour AS type_colour, "
        + "(SELECT COUNT(*) FROM expense_photos p WHERE p.expense_id = e.id) AS photo_count, "
        + "EXISTS (SELECT 1 FROM recurring_occurrences o WHERE o.expense_id = e.id) AS is_recurring, "
        // Whether another part of the same split is outside the trash. No link, no rows to look at.
        + "EXISTS (SELECT 1 FROM expenses o JOIN expense_groups og ON og.id = o.group_id "
        + "WHERE o.split_id = e.split_id AND o.id != e.id AND o.trashed_at IS NULL "
        + "AND og.trashed_at IS NULL) AS is_split, "
        // Not joined: an expense must stay one row, however many tags it has.
        + "(SELECT group_concat(x.tag_id) FROM expense_tags x WHERE x.expense_id = e.id) AS tag_ids "
        + "FROM expenses e JOIN expense_groups g ON g.id = e.group_id "
        + "LEFT JOIN categories c ON c.id = e.category_id "
        + "LEFT JOIN spend_types t ON t.id = e.type_id "
        + "WHERE e.trashed_at IS NULL AND g.trashed_at IS NULL ";

    String SUMMARIES = "SELECT g.*, COALESCE(SUM(e.main_minor), 0) AS total_minor, "
        + "COUNT(e.id) AS expense_count, "
        + "COALESCE(SUM(e.id IS NOT NULL AND e.category_id IS NULL), 0) AS without_category, "
        + "COALESCE(SUM(e.id IS NOT NULL AND e.currency != "
        + "(SELECT code FROM currencies WHERE is_main)), 0) AS converted "
        + "FROM expense_groups g LEFT JOIN expenses e ON e.group_id = g.id AND e.trashed_at IS NULL "
        + "WHERE g.trashed_at IS NULL ";

    String NEWEST_FIRST = "ORDER BY e.date DESC, e.id";

    // Groups

    @Query("SELECT * FROM expense_groups WHERE trashed_at IS NULL ORDER BY created_at DESC, name")
    LiveData<List<ExpenseGroup>> observeGroups();

    /** Months first, latest first; then the other groups, newest first. */
    @Query(SUMMARIES + "GROUP BY g.id ORDER BY g.kind = 'MONTH' DESC, g.month DESC, "
        + "g.created_at DESC, g.name")
    LiveData<List<GroupSummary>> observeGroupSummaries();

    @Query(SUMMARIES + "AND g.id = :id GROUP BY g.id")
    LiveData<GroupSummary> observeGroupSummary(UUID id);

    @Query("SELECT COALESCE(SUM(e.main_minor), 0) FROM expenses e "
        + "JOIN expense_groups g ON g.id = e.group_id "
        + "WHERE e.trashed_at IS NULL AND g.trashed_at IS NULL")
    LiveData<Long> observeTotal();

    @Query("SELECT COALESCE(SUM(e.main_minor), 0) FROM expenses e "
        + "JOIN expense_groups g ON g.id = e.group_id "
        + "WHERE e.trashed_at IS NULL AND g.trashed_at IS NULL AND g.month = :month")
    long totalOfMonth(YearMonth month);

    /**
     * The total of the expenses of a time, whatever group they are in.
     *
     * @param from the first moment, or null
     * @param before the moment after the last one, or null
     * @param month if the time is a month, else null; see {@link PeriodTotal#elsewhereMinor}
     */
    @Query("SELECT COALESCE(SUM(e.main_minor), 0) AS total_minor, COUNT(*) AS expense_count, "
        + "COALESCE(SUM(CASE WHEN g.month IS :month THEN 0 ELSE e.main_minor END), 0) "
        + "* EXISTS (SELECT 1 FROM expense_groups WHERE month = :month AND trashed_at IS NULL) "
        + "AS elsewhere_minor FROM expenses e JOIN expense_groups g ON g.id = e.group_id "
        + "WHERE e.trashed_at IS NULL AND g.trashed_at IS NULL "
        + "AND (:from IS NULL OR e.date >= :from) AND (:before IS NULL OR e.date < :before)")
    LiveData<PeriodTotal> observeTotalBetween(@Nullable LocalDateTime from,
                                              @Nullable LocalDateTime before,
                                              @Nullable YearMonth month);

    /** Emits null when the group does not exist or has been deleted. */
    @Query("SELECT * FROM expense_groups WHERE id = :id AND trashed_at IS NULL")
    LiveData<ExpenseGroup> observeGroup(UUID id);

    @Nullable
    @Query("SELECT * FROM expense_groups WHERE id = :id AND trashed_at IS NULL")
    ExpenseGroup findGroup(UUID id);

    @Nullable
    @Query("SELECT * FROM expense_groups WHERE name = :name AND trashed_at IS NULL")
    ExpenseGroup findGroupByName(String name);

    /** Active groups, oldest first, so that an import recreates them in the same order. */
    @Query("SELECT * FROM expense_groups WHERE trashed_at IS NULL ORDER BY created_at, name")
    List<ExpenseGroup> allGroups();

    @Query("SELECT * FROM expense_groups")
    List<ExpenseGroup> allGroupsAndTrash();

    /** The caller must have checked that the name is free. */
    @Insert
    void insertGroup(ExpenseGroup group);

    @Update
    void updateGroup(ExpenseGroup group);

    @Query("UPDATE expense_groups SET trashed_at = :now WHERE id = :id AND trashed_at IS NULL")
    int trashGroup(UUID id, LocalDateTime now);

    /** Deletes a group for good, and with it all its expenses. Only if it is in the trash. */
    @Query("DELETE FROM expense_groups WHERE id = :id AND trashed_at IS NOT NULL")
    int deleteTrashedGroup(UUID id);

    // Expenses

    /** Newest first. */
    @Query("SELECT * FROM expenses e WHERE group_id = :groupId AND trashed_at IS NULL " + NEWEST_FIRST)
    LiveData<List<Expense>> observeExpenses(UUID groupId);

    @Query("SELECT * FROM expenses WHERE group_id IN (:groupIds) AND trashed_at IS NULL")
    LiveData<List<Expense>> observeExpensesOf(List<UUID> groupIds);

    @Query(ACTIVE_ITEMS + "AND e.group_id = :groupId " + NEWEST_FIRST)
    LiveData<List<ExpenseItem>> observeItems(UUID groupId);

    @Query(ACTIVE_ITEMS + NEWEST_FIRST)
    LiveData<List<ExpenseItem>> observeAllItems();

    /** The active parts of a split, in whatever group, newest first. */
    @Query(ACTIVE_ITEMS + "AND e.split_id = :splitId " + NEWEST_FIRST)
    LiveData<List<ExpenseItem>> observeParts(UUID splitId);

    /** What the charts need of all active expenses, in any order. */
    @Query("SELECT e.date AS date, e.main_minor AS main_minor, e.category_id AS category_id, "
        + "e.type_id AS type_id, "
        + "EXISTS (SELECT 1 FROM recurring_occurrences o WHERE o.expense_id = e.id) AS is_recurring "
        + "FROM expenses e JOIN expense_groups g ON g.id = e.group_id "
        + "WHERE e.trashed_at IS NULL AND g.trashed_at IS NULL")
    LiveData<List<Spending>> observeSpending();

    /** Whether there are active expenses. */
    @Query("SELECT EXISTS (SELECT 1 FROM expenses e JOIN expense_groups g ON g.id = e.group_id "
        + "WHERE e.trashed_at IS NULL AND g.trashed_at IS NULL)")
    LiveData<Boolean> observeHasExpenses();

    /**
     * The ten active expenses of a time that are worth most, and more than nothing. Of equal ones the
     * latest first.
     *
     * @param before the moment after the last one
     */
    @Query(ACTIVE_ITEMS + "AND e.main_minor > 0 AND e.date >= :from AND e.date < :before "
        + "AND NOT (:withoutRecurring AND EXISTS "
        + "(SELECT 1 FROM recurring_occurrences o WHERE o.expense_id = e.id)) "
        + "ORDER BY e.main_minor DESC, e.date DESC, e.id LIMIT 10")
    LiveData<List<ExpenseItem>> observeBiggest(LocalDateTime from, LocalDateTime before,
                                               boolean withoutRecurring);

    /** How many active expenses of a time are worth more than nothing. */
    @Query("SELECT COUNT(*) FROM expenses e JOIN expense_groups g ON g.id = e.group_id "
        + "WHERE e.trashed_at IS NULL AND g.trashed_at IS NULL AND e.main_minor > 0 "
        + "AND e.date >= :from AND e.date < :before")
    LiveData<Integer> observeCountAboveZero(LocalDateTime from, LocalDateTime before);

    /** The active expenses of a time by the currency that they were entered in. */
    @Query("SELECT e.currency AS currency, SUM(e.amount_minor) AS sum_minor, "
        + "SUM(e.main_minor) AS worth_minor, COUNT(*) AS expense_count "
        + "FROM expenses e JOIN expense_groups g ON g.id = e.group_id "
        + "WHERE e.trashed_at IS NULL AND g.trashed_at IS NULL "
        + "AND e.date >= :from AND e.date < :before "
        + "GROUP BY e.currency ORDER BY worth_minor DESC, e.currency")
    LiveData<List<CurrencySum>> observeCurrencySums(LocalDateTime from, LocalDateTime before);

    /** Active expenses, oldest first. */
    @Query(ACTIVE_EXPENSES + "ORDER BY e.date, e.id")
    List<Expense> allExpenses();

    @Query(ACTIVE_EXPENSES + NEWEST_FIRST)
    List<Expense> allExpensesNewestFirst();

    @Query("SELECT * FROM expenses")
    List<Expense> allExpensesAndTrash();

    /** With those in the trash. */
    @Query("SELECT COUNT(*) FROM expenses")
    int countExpenses();

    /** @return null if there is none or it is in the trash */
    @Nullable
    @Query(ACTIVE_EXPENSES + "AND e.id = :id")
    Expense findExpense(UUID id);

    @Nullable
    @Query("SELECT * FROM expenses WHERE id = :id")
    Expense findExpenseOrTrash(UUID id);

    @Insert
    void insertExpenses(List<Expense> expenses);

    @Update
    void updateExpense(Expense expense);

    @Update
    void updateExpenses(List<Expense> expenses);

    @Query("UPDATE expenses SET category_id = :categoryId WHERE id IN (:ids)")
    void setCategory(List<UUID> ids, @Nullable UUID categoryId);

    @Query("UPDATE expenses SET type_id = :typeId WHERE id IN (:ids)")
    void setType(List<UUID> ids, @Nullable UUID typeId);

    @Query("UPDATE expenses SET group_id = :groupId WHERE id IN (:ids)")
    void moveExpenses(List<UUID> ids, UUID groupId);

    /** Those of the ids that are active expenses. */
    @Query("SELECT e.id FROM expenses e JOIN expense_groups g ON g.id = e.group_id "
        + "WHERE e.trashed_at IS NULL AND g.trashed_at IS NULL AND e.id IN (:ids)")
    List<UUID> activeAmong(List<UUID> ids);

    /** How many active parts each of the splits has. Leaves out those that have none. */
    @Query("SELECT e.split_id AS split_id, COUNT(*) AS part_count "
        + "FROM expenses e JOIN expense_groups g ON g.id = e.group_id "
        + "WHERE e.trashed_at IS NULL AND g.trashed_at IS NULL AND e.split_id IN (:splitIds) "
        + "GROUP BY e.split_id")
    List<PartCount> countParts(List<UUID> splitIds);

    /** Those of the ids that are expenses, also in the trash. */
    @Query("SELECT id FROM expenses WHERE id IN (:ids)")
    List<UUID> existing(List<UUID> ids);

    // Trash

    @Query("SELECT g.id AS id, 1 AS is_group, g.name AS name, NULL AS group_name, "
        + "0 AS group_in_trash, g.trashed_at AS trashed_at, "
        + "(SELECT COALESCE(SUM(main_minor), 0) FROM expenses "
        + "WHERE group_id = g.id AND trashed_at IS NULL) AS amount_minor, "
        + "(SELECT COUNT(*) FROM expenses WHERE group_id = g.id AND trashed_at IS NULL) "
        + "AS expense_count, "
        + "(SELECT COUNT(*) FROM expenses WHERE group_id = g.id) AS all_expense_count, "
        + "NULL AS currency "
        + "FROM expense_groups g WHERE g.trashed_at IS NOT NULL "
        + "UNION ALL "
        + "SELECT e.id, 0, e.title, g.name, g.trashed_at IS NOT NULL, e.trashed_at, e.amount_minor, "
        + "0, 0, e.currency FROM expenses e JOIN expense_groups g ON g.id = e.group_id "
        + "WHERE e.trashed_at IS NOT NULL "
        + "ORDER BY trashed_at DESC, is_group DESC, name, id")
    LiveData<List<TrashItem>> observeTrash();

    @Nullable
    @Query("SELECT * FROM expense_groups WHERE id = :id AND trashed_at IS NOT NULL")
    ExpenseGroup findTrashedGroup(UUID id);

    @Query("UPDATE expenses SET trashed_at = :now WHERE id IN (:ids)")
    void trashExpenses(List<UUID> ids, LocalDateTime now);

    @Query("UPDATE expenses SET trashed_at = NULL WHERE id IN (:ids)")
    int restoreExpenses(List<UUID> ids);

    /**
     * Puts the expenses of a group that is in the trash there on their own, with the same date, so
     * that they stay when the group is brought back.
     */
    @Query("UPDATE expenses SET trashed_at = "
        + "(SELECT trashed_at FROM expense_groups WHERE id = :groupId) "
        + "WHERE group_id = :groupId AND trashed_at IS NULL")
    void separateFromTrashedGroup(UUID groupId);

    @Query("UPDATE expenses SET trashed_at = :now WHERE trashed_at IS NOT NULL")
    void dateTrashedExpenses(LocalDateTime now);

    @Query("UPDATE expense_groups SET trashed_at = :now WHERE trashed_at IS NOT NULL")
    void dateTrashedGroups(LocalDateTime now);

    /** Deletes an expense for good. Only if it is in the trash on its own. */
    @Query("DELETE FROM expenses WHERE id = :id AND trashed_at IS NOT NULL")
    int deleteTrashedExpense(UUID id);

    @Query("DELETE FROM expenses WHERE trashed_at <= :until")
    void deleteExpensesTrashedUntil(LocalDateTime until);

    /**
     * Spares a group with an expense that was deleted later than the group. That needs a clock that
     * was set back, but the expense has been promised its full time.
     */
    @Query("DELETE FROM expense_groups WHERE trashed_at <= :until AND NOT EXISTS "
        + "(SELECT 1 FROM expenses WHERE group_id = expense_groups.id AND trashed_at > :until)")
    void deleteGroupsTrashedUntil(LocalDateTime until);

    @Query("DELETE FROM expenses WHERE trashed_at IS NOT NULL")
    void deleteAllTrashedExpenses();

    @Query("DELETE FROM expense_groups WHERE trashed_at IS NOT NULL")
    void deleteAllTrashedGroups();

    // Categories and types

    @Query("SELECT * FROM categories ORDER BY position, name")
    LiveData<List<Category>> observeCategories();

    @Query("SELECT * FROM categories ORDER BY position, name")
    List<Category> allCategories();

    @Insert
    void insertCategory(Category category);

    @Insert
    void insertCategories(List<Category> categories);

    @Update
    void updateCategory(Category category);

    /** Expenses and trash with this category become "Not set". */
    @Query("DELETE FROM categories WHERE id = :id")
    int deleteCategory(UUID id);

    /** With those in the trash. */
    @Query("SELECT COUNT(*) FROM expenses WHERE category_id = :id")
    int countWithCategory(UUID id);

    /**
     * The categories of the latest active expenses, the most frequent first. Of equal ones the one that
     * was used last.
     *
     * @param latest how many expenses count
     */
    @Query("SELECT category_id FROM (SELECT e.category_id AS category_id, e.date AS date "
        + "FROM expenses e JOIN expense_groups g ON g.id = e.group_id "
        + "WHERE e.trashed_at IS NULL AND g.trashed_at IS NULL AND e.category_id IS NOT NULL "
        + NEWEST_FIRST + " LIMIT :latest) GROUP BY category_id "
        + "ORDER BY COUNT(*) DESC, MAX(date) DESC, category_id LIMIT :limit")
    List<UUID> usualCategories(int latest, int limit);

    @Query("SELECT * FROM spend_types ORDER BY position, name")
    LiveData<List<SpendType>> observeTypes();

    @Query("SELECT * FROM spend_types ORDER BY position, name")
    List<SpendType> allTypes();

    @Insert
    void insertType(SpendType type);

    @Insert
    void insertTypes(List<SpendType> types);

    @Update
    void updateType(SpendType type);

    /** Expenses and trash with this type become "Not set"; so does the usual type of categories. */
    @Query("DELETE FROM spend_types WHERE id = :id")
    int deleteType(UUID id);

    /** With those in the trash. */
    @Query("SELECT COUNT(*) FROM expenses WHERE type_id = :id")
    int countWithType(UUID id);

    /** @param id of a category or a type */
    @Query("SELECT COUNT(*) FROM expenses e JOIN expense_groups g ON g.id = e.group_id "
        + "WHERE (e.trashed_at IS NOT NULL OR g.trashed_at IS NOT NULL) "
        + "AND (e.category_id = :id OR e.type_id = :id)")
    int countInTrash(UUID id);

    // Rows of imported files that could not be read

    @Query("SELECT * FROM import_rows WHERE fixed_expense_id IS NULL ORDER BY id")
    LiveData<List<ImportRow>> observeImportRows();

    /** Including those that the user has corrected. */
    @Query("SELECT * FROM import_rows")
    List<ImportRow> allImportRows();

    @Nullable
    @Query("SELECT * FROM import_rows WHERE id = :id AND fixed_expense_id IS NULL")
    ImportRow findImportRow(long id);

    @Insert
    void insertImportRows(List<ImportRow> rows);

    @Query("UPDATE import_rows SET fixed_expense_id = :expenseId WHERE id = :id")
    void markImportRowFixed(long id, UUID expenseId);

    @Query("DELETE FROM import_rows WHERE id = :id AND fixed_expense_id IS NULL")
    int deleteImportRow(long id);

    @Query("DELETE FROM import_rows WHERE fixed_expense_id IS NULL")
    int deleteImportRows();

    /** Forgets rows whose expense has come into the app in another way. */
    @Query("DELETE FROM import_rows WHERE fixed_expense_id IS NULL AND expense_id IN "
        + "(SELECT e.id FROM expenses e JOIN expense_groups g ON g.id = e.group_id "
        + "WHERE e.trashed_at IS NULL AND g.trashed_at IS NULL)")
    void deleteSettledImportRows();
}
