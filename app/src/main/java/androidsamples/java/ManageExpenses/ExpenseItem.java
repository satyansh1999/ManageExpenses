package androidsamples.java.ManageExpenses;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.ColumnInfo;
import androidx.room.Embedded;

import java.util.Objects;

/** An expense with everything that a row of a list shows. */
public class ExpenseItem {
    @NonNull
    @Embedded
    public final Expense expense;

    @NonNull
    @ColumnInfo(name = "group_name")
    public final String groupName;

    /** Null if the category is "Not set"; then so are the icon and the colour. */
    @Nullable
    @ColumnInfo(name = "category_name")
    public final String categoryName;

    /** Key for {@code CategoryLook.Icon.of}. */
    @Nullable
    @ColumnInfo(name = "category_icon")
    public final String categoryIcon;

    /** Key for {@code CategoryLook.Colour.of}. */
    @Nullable
    @ColumnInfo(name = "category_colour")
    public final String categoryColour;

    /** Null if the type is "Not set"; then so is the colour. */
    @Nullable
    @ColumnInfo(name = "type_name")
    public final String typeName;

    @Nullable
    @ColumnInfo(name = "type_colour")
    public final String typeColour;

    public ExpenseItem(@NonNull Expense expense, @NonNull String groupName,
                       @Nullable String categoryName, @Nullable String categoryIcon,
                       @Nullable String categoryColour, @Nullable String typeName,
                       @Nullable String typeColour) {
        this.expense = expense;
        this.groupName = groupName;
        this.categoryName = categoryName;
        this.categoryIcon = categoryIcon;
        this.categoryColour = categoryColour;
        this.typeName = typeName;
        this.typeColour = typeColour;
    }

    @Override
    public boolean equals(Object o) {
        if (!(o instanceof ExpenseItem)) return false;
        ExpenseItem other = (ExpenseItem) o;
        return expense.equals(other.expense) && groupName.equals(other.groupName)
            && Objects.equals(categoryName, other.categoryName)
            && Objects.equals(categoryIcon, other.categoryIcon)
            && Objects.equals(categoryColour, other.categoryColour)
            && Objects.equals(typeName, other.typeName)
            && Objects.equals(typeColour, other.typeColour);
    }

    @Override
    public int hashCode() {
        return expense.hashCode();
    }
}
