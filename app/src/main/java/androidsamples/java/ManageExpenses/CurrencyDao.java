package androidsamples.java.ManageExpenses;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;

import java.util.List;

/** The currencies in use and their latest rates. */
@Dao
public abstract class CurrencyDao {
    @Query("SELECT * FROM currencies")
    abstract LiveData<List<CurrencyRate>> observeRows();

    @Query("SELECT * FROM currencies")
    abstract List<CurrencyRate> allRows();

    @Insert
    abstract void insert(List<CurrencyRate> rows);

    @Query("DELETE FROM currencies")
    abstract void deleteAll();

    @NonNull
    Rates rates() {
        return Rates.of(allRows());
    }

    /** Must run in a transaction. */
    void save(@NonNull Rates rates) {
        deleteAll();
        insert(rates.toRows());
    }
}
