package io.github.satyanshs.kakei.logic.insights;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.ColumnInfo;
import androidx.room.Ignore;

import java.time.LocalDateTime;
import java.util.UUID;

import io.github.satyanshs.kakei.data.model.Expense;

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

    /** As {@link Expense#flexible}. */
    @Nullable
    @ColumnInfo(name = "flexible")
    public final Boolean flexible;

    /** Of an expense that does not say whether it is flexible. */
    @Ignore
    public Spending(@NonNull LocalDateTime date, long mainMinor, @Nullable UUID categoryId,
                    @Nullable UUID typeId, boolean isRecurring) {
        this(date, mainMinor, categoryId, typeId, isRecurring, null);
    }

    public Spending(@NonNull LocalDateTime date, long mainMinor, @Nullable UUID categoryId,
                    @Nullable UUID typeId, boolean isRecurring, @Nullable Boolean flexible) {
        this.date = date;
        this.mainMinor = mainMinor;
        this.categoryId = categoryId;
        this.typeId = typeId;
        this.isRecurring = isRecurring;
        this.flexible = flexible;
    }
}
