package io.github.satyanshs.kakei.data.database;

import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Update;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import io.github.satyanshs.kakei.data.model.RecurringItem;
import io.github.satyanshs.kakei.data.model.RecurringOccurrence;
import io.github.satyanshs.kakei.data.model.RecurringRule;

/** Rules for expenses that come again, and the days for which they have been added. */
@Dao
public interface RecurringDao {
    @Query("SELECT r.*, g.name AS group_name, g.trashed_at IS NOT NULL AS group_in_trash, "
        + "c.name AS category_name, c.icon AS category_icon, c.colour AS category_colour, "
        + "t.name AS type_name FROM recurring_rules r "
        + "LEFT JOIN expense_groups g ON g.id = r.group_id "
        + "LEFT JOIN categories c ON c.id = r.category_id "
        + "LEFT JOIN spend_types t ON t.id = r.type_id "
        + "ORDER BY r.paused, r.created_at, r.id")
    LiveData<List<RecurringItem>> observeItems();

    @Query("SELECT * FROM recurring_rules ORDER BY created_at, id")
    List<RecurringRule> allRules();

    @Query("SELECT * FROM recurring_rules ORDER BY created_at, id")
    LiveData<List<RecurringRule>> observeRules();

    @Query("SELECT COUNT(*) FROM recurring_rules WHERE paused = 0")
    int countActiveRules();

    @Nullable
    @Query("SELECT * FROM recurring_rules WHERE id = :id")
    RecurringRule findRule(UUID id);

    /** The rule that has added an expense or was made from it; the newest, if there are several. */
    @Nullable
    @Query("SELECT r.* FROM recurring_rules r JOIN recurring_occurrences o ON o.rule_id = r.id "
        + "WHERE o.expense_id = :expenseId ORDER BY r.created_at DESC, r.id LIMIT 1")
    RecurringRule findRuleOf(UUID expenseId);

    /** Whether an expense has such a rule. */
    @Query("SELECT EXISTS (SELECT 1 FROM recurring_occurrences WHERE expense_id = :expenseId)")
    LiveData<Boolean> observeIsRecurring(UUID expenseId);

    @Insert
    void insertRule(RecurringRule rule);

    @Insert
    void insertRules(List<RecurringRule> rules);

    @Update
    void updateRule(RecurringRule rule);

    @Query("DELETE FROM recurring_rules WHERE id = :id")
    int deleteRule(UUID id);

    @Query("SELECT day FROM recurring_occurrences WHERE rule_id = :ruleId")
    List<LocalDate> daysOf(UUID ruleId);

    /** @return null if it has never added anything */
    @Nullable
    @Query("SELECT MAX(day) FROM recurring_occurrences WHERE rule_id = :ruleId")
    LocalDate lastDayOf(UUID ruleId);

    @Query("SELECT * FROM recurring_occurrences ORDER BY rule_id, day")
    List<RecurringOccurrence> allOccurrences();

    /** The records for the days after {@code day}, also those whose expense or rule was deleted. */
    @Query("SELECT * FROM recurring_occurrences WHERE day > :day ORDER BY rule_id, day")
    LiveData<List<RecurringOccurrence>> observeOccurrencesAfter(LocalDate day);

    /** Leaves days alone that are there already. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    void insertOccurrences(List<RecurringOccurrence> occurrences);
}
