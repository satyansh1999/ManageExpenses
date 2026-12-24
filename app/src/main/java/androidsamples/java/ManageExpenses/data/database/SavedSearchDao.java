package androidsamples.java.ManageExpenses.data.database;

import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;
import androidx.room.Update;

import java.util.List;
import java.util.UUID;

import androidsamples.java.ManageExpenses.data.model.SavedSearch;

/** The searches that the user has saved. */
@Dao
public interface SavedSearchDao {
    @Query("SELECT * FROM saved_searches ORDER BY position, name, id")
    LiveData<List<SavedSearch>> observeAll();

    @Query("SELECT * FROM saved_searches ORDER BY position, name, id")
    List<SavedSearch> all();

    @Nullable
    @Query("SELECT * FROM saved_searches WHERE id = :id")
    SavedSearch find(UUID id);

    /** The caller must have checked that the names are free. */
    @Insert
    void insert(List<SavedSearch> searches);

    @Update
    int update(List<SavedSearch> searches);

    @Query("DELETE FROM saved_searches WHERE id = :id")
    int delete(UUID id);
}
