package androidsamples.java.ManageExpenses.data.database;

import android.database.Cursor;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import androidsamples.java.ManageExpenses.logic.money.Money;

/**
 * Database version 3 (app v4) to version 4 (app v5): splits the single {@code diary_table} into
 * {@code expense_groups} and {@code expenses}.
 *
 * <p>Every expense is kept, including those that v4 could not show: expenses titled "_" and
 * expenses whose group had no "_" row.
 */
public final class LegacyMigration extends Migration {
    /** Name for expenses that had no group name. */
    public static final String UNNAMED_GROUP = "Ungrouped";
    /** Date for rows whose stored date cannot be read. */
    public static final LocalDateTime UNKNOWN_DATE = LocalDateTime.of(1970, 1, 1, 0, 0);

    LegacyMigration() {
        super(3, 4);
    }

    private static final class Row {
        String id;
        String group;
        String text;
        String rawDate;
        @Nullable LocalDateTime date;
        double amount;

        /** v4 stored a group as an expense titled "_" with amount 0. */
        boolean isGroup() {
            return "_".equals(text) && amount == 0.0;
        }

        LocalDateTime dateOrUnknown() {
            return date != null ? date : UNKNOWN_DATE;
        }
    }

    @Override
    public void migrate(@NonNull SupportSQLiteDatabase db) {
        createTables(db);
        List<Row> rows = readRows(db);
        Map<String, String> groupIds = insertGroups(db, rows);

        for (Row row : rows) {
            if (row.isGroup()) continue;
            // A date or amount that the new table cannot hold is kept in the title, so that nothing
            // the user typed is lost.
            String title = row.text;
            if (row.date == null) title = addNote(title, row.rawDate);
            if (!isStorable(row.amount)) title = addNote(title, String.valueOf(row.amount));
            db.execSQL(
                "INSERT INTO expenses (id, group_id, title, date, amount_minor) VALUES (?,?,?,?,?)",
                new Object[] {row.id, groupIds.get(row.group), title,
                    Converters.fromDateTime(row.dateOrUnknown()), toMinor(row.amount)});
        }
        db.execSQL("DROP TABLE diary_table");
    }

    // Must match app/schemas/.../4.json exactly, or Room refuses to open the database.
    private static void createTables(SupportSQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `expense_groups` (`id` TEXT NOT NULL, "
            + "`name` TEXT NOT NULL, `created_at` TEXT NOT NULL, PRIMARY KEY(`id`))");
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_expense_groups_name` "
            + "ON `expense_groups` (`name`)");
        db.execSQL("CREATE TABLE IF NOT EXISTS `expenses` (`id` TEXT NOT NULL, "
            + "`group_id` TEXT NOT NULL, `title` TEXT NOT NULL, `date` TEXT NOT NULL, "
            + "`amount_minor` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`group_id`) "
            + "REFERENCES `expense_groups`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )");
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_expenses_group_id` ON `expenses` (`group_id`)");
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_expenses_date` ON `expenses` (`date`)");
    }

    private static List<Row> readRows(SupportSQLiteDatabase db) {
        List<Row> rows = new ArrayList<>();
        try (Cursor c = db.query("SELECT id, `group`, text, date, amount FROM diary_table")) {
            while (c.moveToNext()) {
                Row row = new Row();
                row.id = c.getString(0);
                row.group = groupName(c.isNull(1) ? "" : c.getString(1));
                row.text = c.isNull(2) ? "" : c.getString(2);
                row.rawDate = c.isNull(3) ? "" : c.getString(3);
                row.date = LegacyDate.parse(row.rawDate);
                // Migration 2 to 3 added this time to every date, even to an empty one.
                if (row.date == null) row.rawDate = row.rawDate.replaceFirst(" 00:00:00$", "").trim();
                row.amount = c.getDouble(4);
                rows.add(row);
            }
        }
        return rows;
    }

    /**
     * Creates one group per name. Its creation date is that of its newest "_" row, as in v4, or of
     * its newest expense if it has no such row.
     *
     * @return group id by group name
     */
    private static Map<String, String> insertGroups(SupportSQLiteDatabase db, List<Row> rows) {
        Map<String, Row> newest = new HashMap<>();
        for (Row row : rows) {
            Row best = newest.get(row.group);
            if (best == null
                || (row.isGroup() && !best.isGroup())
                || (row.isGroup() == best.isGroup()
                    && row.dateOrUnknown().isAfter(best.dateOrUnknown()))) {
                newest.put(row.group, row);
            }
        }
        Map<String, String> ids = new HashMap<>();
        for (Map.Entry<String, Row> entry : newest.entrySet()) {
            String id = UUID.randomUUID().toString();
            ids.put(entry.getKey(), id);
            db.execSQL("INSERT INTO expense_groups (id, name, created_at) VALUES (?,?,?)",
                new Object[] {id, entry.getKey(),
                    Converters.fromDateTime(entry.getValue().dateOrUnknown())});
        }
        return ids;
    }

    /** @return the name itself, or {@link #UNNAMED_GROUP} if it is blank */
    public static String groupName(String name) {
        return name.trim().isEmpty() ? UNNAMED_GROUP : name;
    }

    private static String addNote(String title, String note) {
        return note.isEmpty() ? title : (title + " (" + note + ")").trim();
    }

    private static boolean isStorable(double amount) {
        return Math.abs(amount) <= Money.MAX_STORED_MINOR / 100.0;
    }

    private static long toMinor(double amount) {
        if (Double.isNaN(amount)) return 0;
        if (!isStorable(amount)) {
            return amount > 0 ? Money.MAX_STORED_MINOR : -Money.MAX_STORED_MINOR;
        }
        return BigDecimal.valueOf(amount).movePointRight(2)
            .setScale(0, RoundingMode.HALF_UP).longValueExact();
    }
}
