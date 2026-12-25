package io.github.satyanshs.kakei.data.model;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

import java.util.Objects;
import java.util.UUID;

/** How necessary an expense was, such as "Need". The app calls this "Type". */
@Entity(tableName = "spend_types")
public class SpendType {
    @PrimaryKey
    @NonNull
    @ColumnInfo(name = "id")
    public final UUID id;

    /** Unique, ignoring case, as for {@link Category#name}. */
    @NonNull
    @ColumnInfo(name = "name")
    public final String name;

    /** Key of a colour, such as "blue"; see {@code CategoryLook.Colour}. */
    @NonNull
    @ColumnInfo(name = "colour")
    public final String colour;

    /** Order in lists, which the user can change. A new type goes to the end. */
    @ColumnInfo(name = "position")
    public final int position;

    public SpendType(@NonNull UUID id, @NonNull String name, @NonNull String colour, int position) {
        this.id = id;
        this.name = name;
        this.colour = colour;
        this.position = position;
    }

    @NonNull
    public SpendType at(int newPosition) {
        return new SpendType(id, name, colour, newPosition);
    }

    @Override
    public boolean equals(Object o) {
        if (!(o instanceof SpendType)) return false;
        SpendType other = (SpendType) o;
        return id.equals(other.id) && name.equals(other.name) && colour.equals(other.colour)
            && position == other.position;
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, name, colour, position);
    }
}
