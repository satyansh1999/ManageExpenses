package androidsamples.java.ManageExpenses.data.model;

import androidx.room.ColumnInfo;

/** What was spent in some time, by the dates of the expenses. In the currency of the app. */
public final class PeriodTotal {
    @ColumnInfo(name = "total_minor")
    public final long totalMinor;

    @ColumnInfo(name = "expense_count")
    public final int expenseCount;

    /**
     * How much of it is not in the group of the month, and so not in the total of that group. 0 if
     * the time is not a month, or if the month has no group.
     */
    @ColumnInfo(name = "elsewhere_minor")
    public final long elsewhereMinor;

    public PeriodTotal(long totalMinor, int expenseCount, long elsewhereMinor) {
        this.totalMinor = totalMinor;
        this.expenseCount = expenseCount;
        this.elsewhereMinor = elsewhereMinor;
    }
}
