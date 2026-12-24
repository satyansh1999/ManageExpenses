package androidsamples.java.ManageExpenses.data.model;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

import androidsamples.java.ManageExpenses.logic.money.Rates;

/** A currency that is or was in use, with its latest rate. See {@link Rates}. */
@Entity(tableName = "currencies")
public class CurrencyRate {
    /** Three capital letters, as in ISO 4217. */
    @PrimaryKey
    @NonNull
    @ColumnInfo(name = "code")
    public final String code;

    /** What one unit is worth in the main currency, as a plain decimal number; "1" for that one. */
    @NonNull
    @ColumnInfo(name = "rate")
    public final String rate;

    /** The currency of the app. Exactly one row has this. */
    @ColumnInfo(name = "is_main")
    public final boolean isMain;

    public CurrencyRate(@NonNull String code, @NonNull String rate, boolean isMain) {
        this.code = code;
        this.rate = rate;
        this.isMain = isMain;
    }

    @Override
    public boolean equals(Object o) {
        if (!(o instanceof CurrencyRate)) return false;
        CurrencyRate other = (CurrencyRate) o;
        return code.equals(other.code) && rate.equals(other.rate) && isMain == other.isMain;
    }

    @Override
    public int hashCode() {
        return code.hashCode();
    }
}
