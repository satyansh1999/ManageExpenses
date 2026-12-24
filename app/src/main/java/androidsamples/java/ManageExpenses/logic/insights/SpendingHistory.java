package androidsamples.java.ManageExpenses.logic.insights;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.time.LocalDate;
import java.util.Collections;
import java.util.List;

/** All expenses that count, for the sections of the tab Insights. Pure Java, immutable. */
public final class SpendingHistory {
    /** In any order. */
    @NonNull final List<Spending> all;
    /** The day of the earliest and of the latest expense, which can be after today. Null if none. */
    @Nullable final LocalDate first;
    @Nullable final LocalDate last;

    public SpendingHistory(@NonNull List<Spending> all) {
        this.all = Collections.unmodifiableList(all);
        LocalDate first = null;
        LocalDate last = null;
        for (Spending each : all) {
            LocalDate date = each.date.toLocalDate();
            if (first == null || date.isBefore(first)) first = date;
            if (last == null || date.isAfter(last)) last = date;
        }
        this.first = first;
        this.last = last;
    }

    /** Whether the first expense is at least a week ago on this day, counting both days. */
    boolean hasWeekUntil(@NonNull LocalDate day) {
        return first != null && !first.plusDays(6).isAfter(day);
    }
}
