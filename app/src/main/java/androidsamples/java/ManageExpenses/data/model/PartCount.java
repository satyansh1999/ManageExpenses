package androidsamples.java.ManageExpenses.data.model;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;

import java.util.UUID;

/** How many parts of a split are outside the trash. */
public class PartCount {
    @NonNull
    @ColumnInfo(name = "split_id")
    public final UUID splitId;

    @ColumnInfo(name = "part_count")
    public final int partCount;

    public PartCount(@NonNull UUID splitId, int partCount) {
        this.splitId = splitId;
        this.partCount = partCount;
    }
}
