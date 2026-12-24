package androidsamples.java.ManageExpenses.data.model;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

import java.util.Objects;
import java.util.UUID;

import androidsamples.java.ManageExpenses.logic.search.SearchContent;
import androidsamples.java.ManageExpenses.logic.tags.TagNames;
import androidsamples.java.ManageExpenses.logic.text.Texts;

/** A search with a name that the user has given it. */
@Entity(tableName = "saved_searches")
public class SavedSearch {
    /** The longest name, counted like the title of an expense. */
    public static final int MAX_NAME_LENGTH = 50;
    /** The user cannot save more; a restore can bring more. */
    public static final int MAX_COUNT = 50;

    @PrimaryKey
    @NonNull
    @ColumnInfo(name = "id")
    public final UUID id;

    /** As {@link #cleanName} returns it. No two have the same {@link #nameKey}. */
    @NonNull
    @ColumnInfo(name = "name")
    public final String name;

    /** Order in the list. */
    @ColumnInfo(name = "position")
    public final int position;

    /** What it searches for, from {@link SearchContent#write}. */
    @NonNull
    @ColumnInfo(name = "content")
    public final String content;

    public SavedSearch(@NonNull UUID id, @NonNull String name, int position,
                       @NonNull String content) {
        this.id = id;
        this.name = name;
        this.position = position;
        this.content = content;
    }

    /** Without spaces around it, and with only one between two words. Can be empty or too long. */
    @NonNull
    public static String cleanName(@NonNull String name) {
        return TagNames.cleanSpaces(name);
    }

    /** Two names are the same if their keys are equal. */
    @NonNull
    public static String nameKey(@NonNull String name) {
        return Texts.nameKey(cleanName(name));
    }

    @Override
    public boolean equals(Object o) {
        if (!(o instanceof SavedSearch)) return false;
        SavedSearch other = (SavedSearch) o;
        return id.equals(other.id) && name.equals(other.name) && position == other.position
            && content.equals(other.content);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, name, position, content);
    }
}
