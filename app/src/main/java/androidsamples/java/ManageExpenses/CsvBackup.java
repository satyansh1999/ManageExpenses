package androidsamples.java.ManageExpenses;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.opencsv.RFC4180Parser;
import com.opencsv.RFC4180ParserBuilder;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Reads and writes the CSV files used for export and import. Has no Android dependencies.
 *
 * <p>Three layouts exist:
 * <ul>
 *   <li>v5: header {@code Group,Date,Amount,Description,ID}, quoted as in RFC 4180.
 *   <li>v4: the same without the ID.
 *   <li>v2 and v3: no header and no quoting at all, although every date contains two commas:
 *       {@code Food,Mon, Jan 01, 2024,12.5,Lunch}.
 * </ul>
 * In all of them a row with the description "_" and amount 0 stands for the group itself.
 */
public final class CsvBackup {
    private static final String[] HEADER = {"Group", "Date", "Amount", "Description", "ID"};
    private static final String GROUP_MARK = "_";
    /** The dates of v4, which {@link LegacyDate} reads. */
    private static final DateTimeFormatter DATE =
        DateTimeFormatter.ofPattern("EEE, MMM dd, uuuu HH:mm:ss", Locale.US);
    /** Over 100,000 expenses. Stops a video picked by mistake from using up the memory. */
    private static final int MAX_CHARS = 20_000_000;

    private CsvBackup() {}

    /** The file has neither a known header nor a single row that can be read. */
    static final class UnknownFormatException extends IOException {
        UnknownFormatException() {
            super("This is not an expenses file");
        }
    }

    /** A group or an expense, as found in a file. */
    static final class Row {
        final String group;
        final LocalDateTime date;
        final long amountMinor;
        final String title;
        /** Null in files from before v5. */
        @Nullable final UUID id;
        final boolean isGroup;

        Row(String group, LocalDateTime date, long amountMinor, String title, @Nullable UUID id,
            boolean isGroup) {
            this.group = group;
            this.date = date;
            this.amountMinor = amountMinor;
            this.title = title;
            this.id = id;
            this.isGroup = isGroup;
        }
    }

    /** What a file contains, in the order of the file. */
    static final class Contents {
        final List<Row> rows = new ArrayList<>();
        /** Rows that were left out because they have no readable date or amount. */
        int unreadable;
    }

    /** Writes all groups and then all expenses, in the given order. */
    static void write(@NonNull Writer out, @NonNull List<ExpenseGroup> groups,
                      @NonNull List<Expense> expenses) throws IOException {
        writeRow(out, HEADER);
        Map<UUID, String> names = new HashMap<>();
        // First, because read() takes the first "_" row with a group's name as the group.
        for (ExpenseGroup group : groups) {
            names.put(group.id, group.name);
            writeRow(out, group.name, DATE.format(group.createdAt), Money.format(0), GROUP_MARK,
                group.id.toString());
        }
        for (Expense expense : expenses) {
            writeRow(out, names.get(expense.groupId), DATE.format(expense.date),
                Money.format(expense.amountMinor), expense.title, expense.id.toString());
        }
    }

    private static void writeRow(Writer out, String... fields) throws IOException {
        for (int i = 0; i < fields.length; i++) {
            if (i > 0) out.write(',');
            out.write(quoteIfNeeded(fields[i]));
        }
        out.write('\n');
    }

    private static String quoteIfNeeded(String field) {
        boolean plain = field.indexOf(',') < 0 && field.indexOf('"') < 0
            && field.indexOf('\n') < 0 && field.indexOf('\r') < 0
            && field.equals(field.trim()); // Some spreadsheets drop spaces that are not quoted.
        return plain ? field : '"' + field.replace("\"", "\"\"") + '"';
    }

    /**
     * Reads a file in any of the three layouts.
     *
     * @throws UnknownFormatException if nothing in it looks like an export. A file with a header is
     *     never refused: if all its rows are bad, they are only counted as unreadable.
     */
    @NonNull
    static Contents read(@NonNull Reader in) throws IOException {
        return new Parser(readAll(in)).parse();
    }

    private static String readAll(Reader in) throws IOException {
        StringBuilder text = new StringBuilder();
        char[] buffer = new char[8192];
        for (int n; (n = in.read(buffer)) != -1; ) {
            text.append(buffer, 0, n);
            if (text.length() > MAX_CHARS) throw new IOException("The file is too large");
        }
        boolean hasByteOrderMark = text.length() > 0 && text.charAt(0) == '\uFEFF';
        return text.substring(hasByteOrderMark ? 1 : 0);
    }

    private static final class Parser {
        // The default parser of opencsv, which v4 used, drops backslashes. CSVReader is not used
        // because it turns \r into \n and gives up on the whole file at one unmatched quote.
        private final RFC4180Parser mFieldParser = new RFC4180ParserBuilder().build();
        private final String mText;
        private final Contents mContents = new Contents();
        private int mPos;
        private boolean mHasHeader;
        private boolean mHasIds;
        /** Names whose "_" row has been read, since the last header. */
        private final Set<String> mGroupsRead = new HashSet<>();

        Parser(String text) {
            mText = text;
        }

        Contents parse() throws IOException {
            while (mPos < mText.length()) {
                int start = mPos;
                String line = nextLine();
                if (isBlank(line)) continue;
                Row row = null;
                if (!mHasHeader) row = findRow(line.split(",", -1));
                if (row == null) {
                    mPos = start;
                    String[] fields = nextRecord();
                    if (fields != null) {
                        if (readHeader(fields)) continue;
                        row = rowFromColumns(fields);
                        if (row == null) row = findRow(fields);
                    }
                }
                if (row != null) mContents.rows.add(row);
                else mContents.unreadable++;
            }
            if (!mHasHeader && mContents.rows.isEmpty()) throw new UnknownFormatException();
            return mContents;
        }

        /** Spreadsheets write an empty row as a line of commas. */
        private static boolean isBlank(String line) {
            for (int i = 0; i < line.length(); i++) {
                if (line.charAt(i) != ',' && line.charAt(i) > ' ') return false;
            }
            return true;
        }

        private String nextLine() {
            int end = mText.indexOf('\n', mPos);
            if (end < 0) end = mText.length();
            String line = mText.substring(mPos, end);
            mPos = end + 1;
            return withoutCr(line);
        }

        private static String withoutCr(String line) {
            return line.endsWith("\r") ? line.substring(0, line.length() - 1) : line;
        }

        /**
         * Reads up to the next line break that is not inside quotes.
         *
         * @return the fields, or null if the quotes do not match. Then only one line is skipped, so
         *     that the rows after it are still read. v4 left such lines at the end of a file when
         *     it replaced a longer one.
         */
        @Nullable
        private String[] nextRecord() throws IOException {
            boolean inQuotes = false;
            boolean atFieldStart = true;
            int end = mPos;
            for (; end < mText.length(); end++) {
                char c = mText.charAt(end);
                if (inQuotes) {
                    if (c != '"') continue;
                    if (mText.startsWith("\"", end + 1)) {
                        end++;
                    } else if (end + 1 == mText.length() || mText.startsWith(",", end + 1)
                        || mText.startsWith("\n", end + 1) || mText.startsWith("\r\n", end + 1)) {
                        inQuotes = false;
                    } else {
                        break;
                    }
                } else if (c == '\n') {
                    break;
                } else {
                    inQuotes = c == '"' && atFieldStart;
                    atFieldStart = c == ',';
                }
            }
            if (inQuotes) {
                nextLine();
                return null;
            }
            String record = withoutCr(mText.substring(mPos, end));
            mPos = end + 1;
            return mFieldParser.parseLine(record);
        }

        /** Two exports pasted into one file have a header in the middle, too. */
        private boolean readHeader(String[] fields) {
            if (fields.length < 4) return false;
            for (int i = 0; i < 4; i++) {
                if (!HEADER[i].equalsIgnoreCase(fields[i].trim())) return false;
            }
            mHasHeader = true;
            mHasIds = fields.length > 4 && HEADER[4].equalsIgnoreCase(fields[4].trim());
            mGroupsRead.clear();
            return true;
        }

        /** Reads a row whose date is one quoted field. */
        @Nullable
        private Row rowFromColumns(String[] fields) {
            if (fields.length < 3) return null;
            LocalDateTime date = LegacyDate.parse(fields[1]);
            Long amount = parseAmount(fields[2]);
            if (date == null || amount == null) return null;

            int titleEnd = fields.length;
            UUID id = null;
            if (mHasIds && titleEnd > 4) {
                String last = fields[titleEnd - 1].trim();
                id = parseId(last);
                // Anything else in the last column belongs to a title with unquoted commas.
                if (id != null || last.isEmpty()) titleEnd--;
            }
            return newRow(fields[0], date, amount, join(fields, 3, titleEnd), id);
        }

        /**
         * Reads a row without quotes. Group and title may contain commas, so this looks for three
         * fields that form a date and are followed by a number.
         */
        @Nullable
        private Row findRow(String[] fields) {
            for (int i = 1; i + 3 < fields.length; i++) {
                if (!fields[i + 2].matches("\\s*\\p{Nd}{4}\\s*") || !isNumber(fields[i + 3])) continue;
                LocalDateTime date = LegacyDate.parse(join(fields, i, i + 3));
                if (date == null) continue;
                Long amount = parseAmount(fields[i + 3]);
                return amount == null ? null
                    : newRow(join(fields, 0, i), date, amount, join(fields, i + 4, fields.length), null);
            }
            return null;
        }

        private Row newRow(String group, LocalDateTime date, long amount, String title,
                           @Nullable UUID id) {
            String name = LegacyMigration.groupName(group);
            boolean isGroup = GROUP_MARK.equals(title) && amount == 0;
            // An expense may look just like that as well. With ids, each group has only one such
            // row; without them v4 could write several, all of which mean the group.
            if (isGroup && !mGroupsRead.add(name) && id != null) isGroup = false;
            return new Row(name, date, amount, title, id, isGroup);
        }

        @Nullable
        private static Long parseAmount(String text) {
            return Money.parse(text, Money.MAX_STORED_MINOR);
        }

        /** Also true for "NaN" and "Infinity", which v3 could write as an amount. */
        private static boolean isNumber(String text) {
            try {
                Double.parseDouble(text);
                return true;
            } catch (NumberFormatException e) {
                return false;
            }
        }

        @Nullable
        private static UUID parseId(String text) {
            try {
                UUID id = UUID.fromString(text);
                // fromString also accepts shortened ids such as "1-1-1-1-1".
                return id.toString().equalsIgnoreCase(text) ? id : null;
            } catch (IllegalArgumentException e) {
                return null;
            }
        }

        private static String join(String[] fields, int from, int to) {
            StringBuilder text = new StringBuilder();
            for (int i = from; i < to; i++) {
                if (i > from) text.append(',');
                text.append(fields[i]);
            }
            return text.toString();
        }
    }
}
