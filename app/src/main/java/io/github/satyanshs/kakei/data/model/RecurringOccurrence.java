package io.github.satyanshs.kakei.data.model;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.Index;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

/**
 * Remembers that a {@link RecurringRule} has added its expense for a day, so that it never does so
 * again: not after the expense was deleted, moved or changed, and not after a restore.
 *
 * <p>There are deliberately no foreign keys. The record stays when the expense is deleted for good
 * and when the rule is deleted, because a backup may bring the rule back.
 */
@Entity(tableName = "recurring_occurrences", primaryKeys = {"rule_id", "day"},
    indices = @Index("expense_id"))
public class RecurringOccurrence {
    @NonNull
    @ColumnInfo(name = "rule_id")
    public final UUID ruleId;

    @NonNull
    @ColumnInfo(name = "day")
    public final LocalDate day;

    @NonNull
    @ColumnInfo(name = "expense_id")
    public final UUID expenseId;

    public RecurringOccurrence(@NonNull UUID ruleId, @NonNull LocalDate day,
                               @NonNull UUID expenseId) {
        this.ruleId = ruleId;
        this.day = day;
        this.expenseId = expenseId;
    }

    /**
     * The occurrence with the id that its expense gets. The id is always the same for a rule and a
     * day: if this record is lost, for example because the expenses come from a CSV file, or if a
     * second phone has the same rule, the expense is still recognised.
     */
    @NonNull
    public static RecurringOccurrence of(@NonNull UUID ruleId, @NonNull LocalDate day) {
        // Never change this text: expenses that are there already have ids made of it.
        String name = EarlierName.get() + " recurring " + ruleId + " " + day;
        return new RecurringOccurrence(ruleId, day,
            UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8)));
    }

    @Override
    public boolean equals(Object o) {
        if (!(o instanceof RecurringOccurrence)) return false;
        RecurringOccurrence other = (RecurringOccurrence) o;
        return ruleId.equals(other.ruleId) && day.equals(other.day)
            && expenseId.equals(other.expenseId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(ruleId, day, expenseId);
    }
}
