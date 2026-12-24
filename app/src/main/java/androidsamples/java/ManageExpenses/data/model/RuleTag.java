package androidsamples.java.ManageExpenses.data.model;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;

import java.util.Objects;
import java.util.UUID;

/**
 * Says that a {@link RecurringRule} has a tag, which every expense gets that it adds from now on. Goes
 * with either of them.
 */
@Entity(
    tableName = "rule_tags",
    primaryKeys = {"rule_id", "tag_id"},
    foreignKeys = {
        @ForeignKey(entity = RecurringRule.class, parentColumns = "id", childColumns = "rule_id",
            onDelete = ForeignKey.CASCADE),
        @ForeignKey(entity = Tag.class, parentColumns = "id", childColumns = "tag_id",
            onDelete = ForeignKey.CASCADE)},
    indices = @Index("tag_id"))
public class RuleTag {
    @NonNull
    @ColumnInfo(name = "rule_id")
    public final UUID ruleId;

    @NonNull
    @ColumnInfo(name = "tag_id")
    public final UUID tagId;

    public RuleTag(@NonNull UUID ruleId, @NonNull UUID tagId) {
        this.ruleId = ruleId;
        this.tagId = tagId;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof RuleTag && ruleId.equals(((RuleTag) o).ruleId)
            && tagId.equals(((RuleTag) o).tagId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(ruleId, tagId);
    }
}
