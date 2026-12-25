package io.github.satyanshs.kakei.data.database;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.room.ColumnInfo;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Update;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import io.github.satyanshs.kakei.data.model.ExpenseTag;
import io.github.satyanshs.kakei.data.model.RuleTag;
import io.github.satyanshs.kakei.data.model.Tag;
import io.github.satyanshs.kakei.data.model.TagItem;
import io.github.satyanshs.kakei.logic.tags.Tags;

/**
 * Tags, and which expenses and recurring expenses have them. Those links go with their expense, rule
 * or tag. Unlike a link that is there already, one to something that does not exist is an error.
 */
@Dao
public interface TagDao {
    /** A tag and a number. */
    class Count {
        @NonNull
        @ColumnInfo(name = "tag_id")
        public final UUID tagId;

        @ColumnInfo(name = "expense_count")
        public final int expenseCount;

        public Count(@NonNull UUID tagId, int expenseCount) {
            this.tagId = tagId;
            this.expenseCount = expenseCount;
        }
    }

    /** A tag and the date of its latest expense. */
    class LastUse {
        @NonNull
        @ColumnInfo(name = "tag_id")
        public final UUID tagId;

        @NonNull
        @ColumnInfo(name = "date")
        public final LocalDateTime date;

        public LastUse(@NonNull UUID tagId, @NonNull LocalDateTime date) {
            this.tagId = tagId;
            this.date = date;
        }
    }

    /** The links of expenses that are not in the trash. */
    String ACTIVE_LINKS = "expense_tags x JOIN expenses e ON e.id = x.expense_id "
        + "JOIN expense_groups g ON g.id = e.group_id "
        + "WHERE e.trashed_at IS NULL AND g.trashed_at IS NULL ";

    /**
     * For tags t: those that the user sees. One that only expenses in the trash have comes back with
     * them, and one that nothing has is deleted soon; see {@link #withoutLinks}.
     */
    String IN_USE = "(t.id IN (SELECT x.tag_id FROM " + ACTIVE_LINKS + ") "
        + "OR t.id IN (SELECT tag_id FROM rule_tags)) ";

    // Tags

    /** Those that are in use, in any order; see {@link Tags}. */
    @Query("SELECT t.* FROM tags t WHERE " + IN_USE)
    LiveData<List<Tag>> observeInUse();

    /** As {@link #observeInUse}, with the number of expenses that are not in the trash. */
    @Query("SELECT t.*, (SELECT COUNT(*) FROM " + ACTIVE_LINKS + "AND x.tag_id = t.id) "
        + "AS expense_count FROM tags t WHERE " + IN_USE)
    LiveData<List<TagItem>> observeItems();

    @Query("SELECT t.* FROM tags t WHERE " + IN_USE)
    List<Tag> inUse();

    /** Also those that are not in use. */
    @Query("SELECT * FROM tags")
    List<Tag> all();

    /** Those that nothing has, not even an expense in the trash. */
    @Query("SELECT id FROM tags WHERE id NOT IN (SELECT tag_id FROM expense_tags) "
        + "AND id NOT IN (SELECT tag_id FROM rule_tags)")
    List<UUID> withoutLinks();

    @Nullable
    @Query("SELECT * FROM tags WHERE id = :id")
    Tag find(UUID id);

    /** The caller must have checked that the names are free. */
    @Insert
    void insert(List<Tag> tags);

    @Update
    int update(Tag tag);

    /** Takes it off all expenses, also in the trash, and off all recurring expenses. */
    @Query("DELETE FROM tags WHERE id = :id")
    int delete(UUID id);

    // Which expenses have them

    @Query("SELECT tag_id FROM expense_tags WHERE expense_id = :expenseId ORDER BY tag_id")
    List<UUID> of(UUID expenseId);

    /** @param expenseIds at most 500, as everywhere */
    @Query("SELECT * FROM expense_tags WHERE expense_id IN (:expenseIds) ORDER BY expense_id, tag_id")
    List<ExpenseTag> of(List<UUID> expenseIds);

    /** Also of expenses in the trash. */
    @Query("SELECT * FROM expense_tags ORDER BY expense_id, tag_id")
    List<ExpenseTag> allOfExpenses();

    /** Leaves links alone that are there already. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    void insertOfExpenses(List<ExpenseTag> links);

    @Query("DELETE FROM expense_tags WHERE expense_id = :expenseId")
    void deleteOf(UUID expenseId);

    @Query("DELETE FROM expense_tags WHERE expense_id IN (:expenseIds)")
    void deleteOf(List<UUID> expenseIds);

    /** How many of the expenses have each tag, without those in the trash. Leaves out tags with none. */
    @Query("SELECT x.tag_id AS tag_id, COUNT(*) AS expense_count FROM " + ACTIVE_LINKS
        + "AND x.expense_id IN (:expenseIds) GROUP BY x.tag_id")
    List<Count> countAmong(List<UUID> expenseIds);

    @Query("SELECT COUNT(*) FROM " + ACTIVE_LINKS + "AND x.tag_id = :id")
    int countActive(UUID id);

    /** Also of expenses in the trash. */
    @Query("SELECT COUNT(*) FROM expense_tags WHERE tag_id = :id")
    int countExpenses(UUID id);

    /** The latest expense of each tag before a time, without the trash. */
    @Query("SELECT x.tag_id AS tag_id, MAX(e.date) AS date FROM " + ACTIVE_LINKS
        + "AND e.date < :before GROUP BY x.tag_id")
    List<LastUse> lastUses(LocalDateTime before);

    /** Gives another tag to every expense that has one, also in the trash. */
    @Query("INSERT OR IGNORE INTO expense_tags (expense_id, tag_id) "
        + "SELECT expense_id, :into FROM expense_tags WHERE tag_id = :from")
    void copyOnExpenses(UUID from, UUID into);

    // Which recurring expenses have them

    @Query("SELECT tag_id FROM rule_tags WHERE rule_id = :ruleId ORDER BY tag_id")
    List<UUID> ofRule(UUID ruleId);

    @Query("SELECT * FROM rule_tags ORDER BY rule_id, tag_id")
    List<RuleTag> allOfRules();

    /** Leaves links alone that are there already. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    void insertOfRules(List<RuleTag> links);

    @Query("DELETE FROM rule_tags WHERE rule_id = :ruleId")
    void deleteOfRule(UUID ruleId);

    @Query("SELECT COUNT(*) FROM rule_tags WHERE tag_id = :id")
    int countRules(UUID id);

    /** As {@link #copyOnExpenses}. */
    @Query("INSERT OR IGNORE INTO rule_tags (rule_id, tag_id) "
        + "SELECT rule_id, :into FROM rule_tags WHERE tag_id = :from")
    void copyOnRules(UUID from, UUID into);
}
