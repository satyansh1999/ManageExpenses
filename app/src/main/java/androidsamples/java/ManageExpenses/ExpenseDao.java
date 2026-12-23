package androidsamples.java.ManageExpenses;

import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Update;

import java.util.List;
import java.util.UUID;

/** All database access. The methods that return plain values must not run on the main thread. */
@Dao
public interface ExpenseDao {
    @Query("SELECT * FROM expense_groups ORDER BY created_at DESC, name")
    LiveData<List<ExpenseGroup>> observeGroups();

    /** Emits null when the group does not exist or has been deleted. */
    @Query("SELECT * FROM expense_groups WHERE id = :id")
    LiveData<ExpenseGroup> observeGroup(UUID id);

    /** Newest first. */
    @Query("SELECT * FROM expenses WHERE group_id = :groupId ORDER BY date DESC, id")
    LiveData<List<Expense>> observeExpenses(UUID groupId);

    @Nullable
    @Query("SELECT * FROM expenses WHERE id = :id")
    Expense findExpense(UUID id);

    @Nullable
    @Query("SELECT * FROM expense_groups WHERE name = :name")
    ExpenseGroup findGroupByName(String name);

    /** Oldest first, so that an import recreates the groups in the same order. */
    @Query("SELECT * FROM expense_groups ORDER BY created_at, name")
    List<ExpenseGroup> allGroups();

    @Query("SELECT * FROM expenses ORDER BY date, id")
    List<Expense> allExpenses();

    /** @return -1 if a group with this name already exists */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    long insertGroup(ExpenseGroup group);

    /** @return 0 if the group is gone or the name is taken */
    @Query("UPDATE OR IGNORE expense_groups SET name = :name WHERE id = :id")
    int renameGroup(UUID id, String name);

    /** Also deletes the expenses of the group. */
    @Query("DELETE FROM expense_groups WHERE id = :id")
    void deleteGroup(UUID id);

    /** Deletes all groups and with them all expenses. */
    @Query("DELETE FROM expense_groups")
    void deleteAll();

    @Insert
    void insertExpense(Expense expense);

    @Insert
    void insertExpenses(List<Expense> expenses);

    @Update
    void updateExpense(Expense expense);

    @Query("DELETE FROM expenses WHERE id = :id")
    void deleteExpense(UUID id);
}
