package androidsamples.java.ManageExpenses.logic.time;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import androidsamples.java.ManageExpenses.data.model.ExpenseGroup;

/** Finds the group to offer for a new expense that would go to the group of its month. Pure Java. */
public final class TripOffer {
    private TripOffer() {}

    /**
     * The custom group with a first and a last day that the day lies between, such as the trip that
     * the user is on. Of several, the one that began last.
     *
     * @param groups null if they are not known yet
     * @param chosen the group that is chosen already, which need not be offered
     */
    @Nullable
    public static ExpenseGroup find(@Nullable List<ExpenseGroup> groups, @NonNull LocalDate day,
                                    @Nullable UUID chosen) {
        ExpenseGroup found = null;
        if (groups == null) return null;
        for (ExpenseGroup group : groups) {
            if (group.isMonth() || group.startDate == null || group.endDate == null
                || day.isBefore(group.startDate) || day.isAfter(group.endDate)) continue;
            if (found == null || group.startDate.isAfter(found.startDate)) found = group;
        }
        return found == null || found.id.equals(chosen) ? null : found;
    }
}
