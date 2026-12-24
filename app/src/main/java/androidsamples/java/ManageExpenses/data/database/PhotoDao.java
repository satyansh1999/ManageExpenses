package androidsamples.java.ManageExpenses.data.database;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;

import java.util.List;
import java.util.UUID;

import androidsamples.java.ManageExpenses.data.model.ExpensePhoto;

/** Which photo belongs to which expense. The rows go with their expense. */
@Dao
public interface PhotoDao {
    @Query("SELECT * FROM expense_photos WHERE expense_id = :expenseId ORDER BY position, id")
    LiveData<List<ExpensePhoto>> observe(UUID expenseId);

    @Query("SELECT * FROM expense_photos WHERE expense_id = :expenseId ORDER BY position, id")
    List<ExpensePhoto> of(UUID expenseId);

    @Query("SELECT * FROM expense_photos ORDER BY expense_id, position, id")
    List<ExpensePhoto> all();

    @Query("SELECT id FROM expense_photos")
    List<UUID> allIds();

    @Insert
    void insert(List<ExpensePhoto> photos);

    @Query("DELETE FROM expense_photos WHERE expense_id = :expenseId")
    void deleteOf(UUID expenseId);
}
