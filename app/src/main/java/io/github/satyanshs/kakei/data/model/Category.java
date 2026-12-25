package io.github.satyanshs.kakei.data.model;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Ignore;
import androidx.room.Index;
import androidx.room.PrimaryKey;

import java.util.Objects;
import java.util.UUID;

import io.github.satyanshs.kakei.data.database.BuiltInLabels;
import io.github.satyanshs.kakei.data.repository.ExpenseRepository;
import io.github.satyanshs.kakei.logic.insights.FlexibleRule;

/** What money was spent on, such as "Food". {@link BuiltInLabels} has those of a new app. */
@Entity(
    tableName = "categories",
    foreignKeys = @ForeignKey(entity = SpendType.class, parentColumns = "id",
        childColumns = "usual_type_id", onDelete = ForeignKey.SET_NULL),
    indices = @Index("usual_type_id"))
public class Category {
    @PrimaryKey
    @NonNull
    @ColumnInfo(name = "id")
    public final UUID id;

    /** Unique, ignoring case. {@link ExpenseRepository} checks this, as SQLite ignores only the case of a to z. */
    @NonNull
    @ColumnInfo(name = "name")
    public final String name;

    /** Key of an icon, such as "food"; see {@code CategoryLook.Icon}. */
    @NonNull
    @ColumnInfo(name = "icon")
    public final String icon;

    /** Key of a colour, such as "orange"; see {@code CategoryLook.Colour}. */
    @NonNull
    @ColumnInfo(name = "colour")
    public final String colour;

    /** The {@link SpendType} that choosing this category fills in, or null. */
    @Nullable
    @ColumnInfo(name = "usual_type_id")
    public final UUID usualTypeId;

    /** Order in lists, which the user can change. A new category goes to the end. */
    @ColumnInfo(name = "position")
    public final int position;

    /** Whether spending on this is flexible, unless something else decides; see {@link FlexibleRule}. */
    @ColumnInfo(name = "flexible", defaultValue = "1")
    public final boolean flexible;

    /** As flexible as a category with this name is at first. */
    @Ignore
    public Category(@NonNull UUID id, @NonNull String name, @NonNull String icon,
                    @NonNull String colour, @Nullable UUID usualTypeId, int position) {
        this(id, name, icon, colour, usualTypeId, position, BuiltInLabels.isFlexibleAtFirst(name));
    }

    public Category(@NonNull UUID id, @NonNull String name, @NonNull String icon,
                    @NonNull String colour, @Nullable UUID usualTypeId, int position,
                    boolean flexible) {
        this.id = id;
        this.name = name;
        this.icon = icon;
        this.colour = colour;
        this.usualTypeId = usualTypeId;
        this.position = position;
        this.flexible = flexible;
    }

    @NonNull
    public Category at(int newPosition) {
        return new Category(id, name, icon, colour, usualTypeId, newPosition, flexible);
    }

    @Override
    public boolean equals(Object o) {
        if (!(o instanceof Category)) return false;
        Category other = (Category) o;
        return id.equals(other.id) && name.equals(other.name) && icon.equals(other.icon)
            && colour.equals(other.colour) && Objects.equals(usualTypeId, other.usualTypeId)
            && position == other.position && flexible == other.flexible;
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, name, icon, colour, usualTypeId, position, flexible);
    }
}
