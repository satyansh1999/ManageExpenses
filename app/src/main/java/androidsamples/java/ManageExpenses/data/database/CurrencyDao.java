package androidsamples.java.ManageExpenses.data.database;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;

import java.util.List;

import androidsamples.java.ManageExpenses.data.model.CurrencyRate;
import androidsamples.java.ManageExpenses.logic.money.Rates;

/** The currencies in use and their latest rates. */
@Dao
public abstract class CurrencyDao {
    @Query("SELECT * FROM currencies")
    public abstract LiveData<List<CurrencyRate>> observeRows();

    @Query("SELECT * FROM currencies")
    abstract List<CurrencyRate> allRows();

    @Insert
    public abstract void insert(List<CurrencyRate> rows);

    @Query("DELETE FROM currencies")
    abstract void deleteAll();

    @NonNull
    public Rates rates() {
        return Rates.of(allRows());
    }

    /** Must run in a transaction. */
    public void save(@NonNull Rates rates) {
        deleteAll();
        insert(rates.toRows());
    }
}
