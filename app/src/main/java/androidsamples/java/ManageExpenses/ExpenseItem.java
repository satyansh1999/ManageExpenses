package androidsamples.java.ManageExpenses;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.ColumnInfo;
import androidx.room.Embedded;
import androidx.room.Ignore;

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

    @ColumnInfo(name = "photo_count")
    public final int photoCount;

    /** Added by a {@link RecurringRule}, or the expense that one was made from. */
    @ColumnInfo(name = "is_recurring")
    public final boolean isRecurring;

    /** Part of a split of which at least one other part is outside the trash. */
    @ColumnInfo(name = "is_split")
    public final boolean isSplit;

    public ExpenseItem(@NonNull Expense expense, @NonNull String groupName,
                       @Nullable String categoryName, @Nullable String categoryIcon,
                       @Nullable String categoryColour, @Nullable String typeName,
                       @Nullable String typeColour, int photoCount, boolean isRecurring,
                       boolean isSplit) {
        this.expense = expense;
        this.groupName = groupName;
        this.categoryName = categoryName;
        this.categoryIcon = categoryIcon;
        this.categoryColour = categoryColour;
        this.typeName = typeName;
        this.typeColour = typeColour;
        this.photoCount = photoCount;
        this.isRecurring = isRecurring;
        this.isSplit = isSplit;
    }

    /** No part of a split. */
    @Ignore
    public ExpenseItem(@NonNull Expense expense, @NonNull String groupName,
                       @Nullable String categoryName, @Nullable String categoryIcon,
                       @Nullable String categoryColour, @Nullable String typeName,
                       @Nullable String typeColour, int photoCount, boolean isRecurring) {
        this(expense, groupName, categoryName, categoryIcon, categoryColour, typeName, typeColour,
            photoCount, isRecurring, false);
    }

    /** Without photos, not repeated and no part of a split. */
    @Ignore
    public ExpenseItem(@NonNull Expense expense, @NonNull String groupName,
                       @Nullable String categoryName, @Nullable String categoryIcon,
                       @Nullable String categoryColour, @Nullable String typeName,
                       @Nullable String typeColour) {
        this(expense, groupName, categoryName, categoryIcon, categoryColour, typeName, typeColour, 0,
            false);
    }

    /** Whether the row should show the icon for a note or photos. */
    public boolean hasNoteOrPhotos() {
        return expense.hasNote() || photoCount > 0;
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
            && Objects.equals(typeColour, other.typeColour)
            && photoCount == other.photoCount && isRecurring == other.isRecurring
            && isSplit == other.isSplit;
    }

    @Override
    public int hashCode() {
        return expense.hashCode();
    }
}
