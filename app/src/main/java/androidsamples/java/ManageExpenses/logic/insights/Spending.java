package androidsamples.java.ManageExpenses.logic.insights;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.ColumnInfo;

import java.time.LocalDateTime;
import java.util.UUID;

import androidsamples.java.ManageExpenses.data.model.Expense;

/** What {@link Insights} needs of an expense: no texts, because it reads all expenses at once. */
public final class Spending {
    @NonNull
    @ColumnInfo(name = "date")
    public final LocalDateTime date;

    /** As {@link Expense#mainMinor}. */
    @ColumnInfo(name = "main_minor")
    public final long mainMinor;

    /** Null for "Not set". */
    @Nullable
    @ColumnInfo(name = "category_id")
    public final UUID categoryId;

    /** Null for "Not set". */
    @Nullable
    @ColumnInfo(name = "type_id")
    public final UUID typeId;

    /** Whether a recurring expense has added it or was made from it. */
    @ColumnInfo(name = "is_recurring")
    public final boolean isRecurring;

    public Spending(@NonNull LocalDateTime date, long mainMinor, @Nullable UUID categoryId,
                    @Nullable UUID typeId, boolean isRecurring) {
        this.date = date;
        this.mainMinor = mainMinor;
        this.categoryId = categoryId;
        this.typeId = typeId;
        this.isRecurring = isRecurring;
    }
}
