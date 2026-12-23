package androidsamples.java.ManageExpenses;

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

/**
 * Database version 3 (app v4) to version 4 (app v5): splits the single {@code diary_table} into
 * {@code expense_groups} and {@code expenses}.
 *
 * <p>Every expense is kept, including those that v4 could not show: expenses titled "_" and
 * expenses whose group had no "_" row.
 */
final class LegacyMigration extends Migration {
    /** Name for expenses that had no group name. */
    static final String UNNAMED_GROUP = "Ungrouped";
    /** Date for rows whose stored date cannot be read. */
    static final LocalDateTime UNKNOWN_DATE = LocalDateTime.of(1970, 1, 1, 0, 0);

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
            // An unreadable date is kept in the title, so that nothing the user typed is lost.
            String title = row.date != null || row.rawDate.isEmpty()
                ? row.text : (row.text + " (" + row.rawDate + ")").trim();
            db.execSQL(
                "INSERT INTO expenses (id, group_id, title, date, amount_minor) VALUES (?,?,?,?,?)",
                new Object[] {row.id, groupIds.get(row.group), title,
                    Converters.fromDate(row.dateOrUnknown()), toMinor(row.amount)});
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
                row.group = c.isNull(1) || c.getString(1).trim().isEmpty()
                    ? UNNAMED_GROUP : c.getString(1);
                row.text = c.isNull(2) ? "" : c.getString(2);
                row.rawDate = c.isNull(3) ? "" : c.getString(3);
                row.date = LegacyDate.parse(row.rawDate);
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
                    Converters.fromDate(entry.getValue().dateOrUnknown())});
        }
        return ids;
    }

    private static long toMinor(double amount) {
        if (Double.isNaN(amount) || Double.isInfinite(amount)) return 0;
        BigDecimal minor = BigDecimal.valueOf(amount).movePointRight(2)
            .setScale(0, RoundingMode.HALF_UP);
        // v1 to v3 had no upper limit; keep absurd values within what a long can hold.
        BigDecimal limit = BigDecimal.valueOf(Long.MAX_VALUE / 1_000_000);
        return minor.min(limit).max(limit.negate()).longValueExact();
    }
}
