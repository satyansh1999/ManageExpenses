package androidsamples.java.ManageExpenses.data.model;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;

/** What was spent in one currency. */
public final class CurrencySum {
    /** Its code, such as "USD". */
    @NonNull
    @ColumnInfo(name = "currency")
    public final String currency;

    /** In this currency, in hundredths. */
    @ColumnInfo(name = "sum_minor")
    public final long sumMinor;

    /** The same in the currency of the app: each expense at its own rate. */
    @ColumnInfo(name = "worth_minor")
    public final long worthMinor;

    @ColumnInfo(name = "expense_count")
    public final int expenseCount;

    public CurrencySum(@NonNull String currency, long sumMinor, long worthMinor, int expenseCount) {
        this.currency = currency;
        this.sumMinor = sumMinor;
        this.worthMinor = worthMinor;
        this.expenseCount = expenseCount;
    }
}
