package androidsamples.java.ManageExpenses.data.database;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.sqlite.db.SupportSQLiteDatabase;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import androidsamples.java.ManageExpenses.QuickAddActivity;
import androidsamples.java.ManageExpenses.data.model.Category;
import androidsamples.java.ManageExpenses.data.model.SpendType;

/**
 * The categories and types that a new database starts with. The user can change and delete them.
 *
 * <p>The names are not in the strings files because they are data: they are stored in the database
 * and written to CSV files. The ids are the same in every installation, so that a file or backup
 * from another phone finds them. Never change an id.
 */
public final class BuiltInLabels {
    public static final UUID NEED = typeId(1);
    public static final UUID WANT = typeId(2);
    public static final UUID SAVINGS = typeId(3);

    public static final List<SpendType> TYPES = Collections.unmodifiableList(Arrays.asList(
        new SpendType(NEED, "Need", "blue", 0),
        new SpendType(WANT, "Want", "orange", 1),
        new SpendType(SAVINGS, "Savings/Investment", "teal", 2)));

    public static final List<Category> CATEGORIES = createCategories();

    private BuiltInLabels() {}

    private static List<Category> createCategories() {
        List<Category> list = new ArrayList<>();
        add(list, 1, "Food", "food", "orange", NEED);
        add(list, 2, "Groceries", "groceries", "green", NEED);
        add(list, 3, "Travel", "travel", "cyan", WANT);
        add(list, 4, "Rent", "home", "brown", NEED);
        add(list, 5, "Bills", "bills", "amber", NEED);
        add(list, 6, "Shopping", "shopping", "blue", WANT);
        add(list, 7, "Health", "health", "red", NEED);
        add(list, 8, "Entertainment", "entertainment", "purple", WANT);
        add(list, 9, "Education", "education", "indigo", NEED);
        add(list, 10, "Investment", "investment", "teal", SAVINGS);
        add(list, 11, "Gifts", "gift", "pink", WANT);
        add(list, 12, "Other", "other", "grey", null);
        return Collections.unmodifiableList(list);
    }

    private static void add(List<Category> list, int number, String name, String icon,
                            String colour, @Nullable UUID usualType) {
        list.add(new Category(new UUID(0x4000L, 0x8000_0000_0000_0C00L + number), name, icon, colour,
            usualType, list.size()));
    }

    private static UUID typeId(int number) {
        return new UUID(0x4000L, 0x8000_0000_0000_0D00L + number);
    }

    /**
     * The built-in categories that are still there under their names. They say nothing about the user,
     * so they may be shown without the PIN; see {@link QuickAddActivity#hidesData}.
     */
    @NonNull
    public static List<Category> unchanged(@NonNull List<Category> stored) {
        List<Category> unchanged = new ArrayList<>();
        for (Category builtIn : CATEGORIES) {
            for (Category c : stored) {
                if (c.id.equals(builtIn.id) && c.name.equals(builtIn.name)) unchanged.add(builtIn);
            }
        }
        return unchanged;
    }

    /** As {@link #unchanged}, for types. */
    @NonNull
    public static List<SpendType> unchangedTypes(@NonNull List<SpendType> stored) {
        List<SpendType> unchanged = new ArrayList<>();
        for (SpendType builtIn : TYPES) {
            for (SpendType t : stored) {
                if (t.id.equals(builtIn.id) && t.name.equals(builtIn.name)) unchanged.add(builtIn);
            }
        }
        return unchanged;
    }

    /** Fills the empty tables of database version 5, for a new database and for an upgraded one. */
    static void insertInto(@NonNull SupportSQLiteDatabase db) {
        for (SpendType type : TYPES) {
            db.execSQL("INSERT INTO spend_types (id, name, colour, position) VALUES (?,?,?,?)",
                new Object[] {type.id.toString(), type.name, type.colour, type.position});
        }
        for (Category category : CATEGORIES) {
            db.execSQL("INSERT INTO categories (id, name, icon, colour, usual_type_id, position) "
                    + "VALUES (?,?,?,?,?,?)",
                new Object[] {category.id.toString(), category.name, category.icon, category.colour,
                    category.usualTypeId == null ? null : category.usualTypeId.toString(),
                    category.position});
        }
    }
}
