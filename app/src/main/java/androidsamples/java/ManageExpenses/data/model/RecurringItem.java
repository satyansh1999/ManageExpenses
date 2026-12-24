package androidsamples.java.ManageExpenses.data.model;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.ColumnInfo;
import androidx.room.Embedded;

import java.util.Objects;

/** A {@link RecurringRule} with everything that a row of the list of rules shows. */
public class RecurringItem {
    @NonNull
    @Embedded
    public final RecurringRule rule;

    /** The fixed group of the rule, or null if its expenses go to the month groups. */
    @Nullable
    @ColumnInfo(name = "group_name")
    public final String groupName;

    /** The fixed group is in the trash. Until it is restored, the expenses go to the month groups. */
    @ColumnInfo(name = "group_in_trash")
    public final boolean groupInTrash;

    /** Null if the category is "Not set"; then so are the icon and the colour. */
    @Nullable
    @ColumnInfo(name = "category_name")
    public final String categoryName;

    @Nullable
    @ColumnInfo(name = "category_icon")
    public final String categoryIcon;

    @Nullable
    @ColumnInfo(name = "category_colour")
    public final String categoryColour;

    @Nullable
    @ColumnInfo(name = "type_name")
    public final String typeName;

    public RecurringItem(@NonNull RecurringRule rule, @Nullable String groupName,
                         boolean groupInTrash, @Nullable String categoryName,
                         @Nullable String categoryIcon, @Nullable String categoryColour,
                         @Nullable String typeName) {
        this.rule = rule;
        this.groupName = groupName;
        this.groupInTrash = groupInTrash;
        this.categoryName = categoryName;
        this.categoryIcon = categoryIcon;
        this.categoryColour = categoryColour;
        this.typeName = typeName;
    }

    @Override
    public boolean equals(Object o) {
        if (!(o instanceof RecurringItem)) return false;
        RecurringItem other = (RecurringItem) o;
        return rule.equals(other.rule) && Objects.equals(groupName, other.groupName)
            && groupInTrash == other.groupInTrash && Objects.equals(categoryName, other.categoryName)
            && Objects.equals(categoryIcon, other.categoryIcon)
            && Objects.equals(categoryColour, other.categoryColour)
            && Objects.equals(typeName, other.typeName);
    }

    @Override
    public int hashCode() {
        return rule.hashCode();
    }
}
