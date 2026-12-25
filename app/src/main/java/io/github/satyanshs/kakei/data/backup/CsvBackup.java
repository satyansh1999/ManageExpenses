package io.github.satyanshs.kakei.data.backup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.opencsv.RFC4180Parser;
import com.opencsv.RFC4180ParserBuilder;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import io.github.satyanshs.kakei.data.database.LegacyDate;
import io.github.satyanshs.kakei.data.database.LegacyMigration;
import io.github.satyanshs.kakei.data.model.Category;
import io.github.satyanshs.kakei.data.model.Expense;
import io.github.satyanshs.kakei.data.model.ExpenseGroup;
import io.github.satyanshs.kakei.data.model.ExpenseTag;
import io.github.satyanshs.kakei.data.model.ImportRow;
import io.github.satyanshs.kakei.data.model.SpendType;
import io.github.satyanshs.kakei.data.model.Tag;
import io.github.satyanshs.kakei.logic.money.Money;
import io.github.satyanshs.kakei.logic.money.Rates;
import io.github.satyanshs.kakei.logic.tags.Tags;
import io.github.satyanshs.kakei.logic.time.Months;

/**
 * Reads and writes the CSV files used for export and import. Has no Android dependencies.
 *
 * <p>Nine layouts exist:
 * <ul>
 *   <li>v16: as v13, with the column {@code Flexible} at the end: Yes, No, or nothing if the user has
 *       not said it.
 *   <li>v13: as v12, with the column {@code Tags} at the end: the names, separated by commas.
 *   <li>v12: as v8, with the column {@code Split} at the end; see {@link SplitLink}.
 *   <li>v8: as v7, with the columns {@code Currency,Rate,Rate currency} at the end. Files without
 *       them are in rupees.
 *   <li>v7: as v6, with the column {@code Note} at the end.
 *   <li>v6: header {@code Group,Date,Amount,Description,ID,Category,Type,Kind,From,To}. Expenses have
 *       a category and a type, groups have the last three.
 *   <li>v5: header {@code Group,Date,Amount,Description,ID}, quoted as in RFC 4180.
 *   <li>v4: the same without the ID.
 *   <li>v2 and v3: no header and no quoting at all, although every date contains two commas:
 *       {@code Food,Mon, Jan 01, 2024,12.5,Lunch}.
 * </ul>
 * In all of them a row with the description "_" and amount 0 stands for the group itself.
 */
public final class CsvBackup {
    private static final String[] HEADER = {"Group", "Date", "Amount", "Description", "ID",
        "Category", "Type", "Kind", "From", "To", "Note", "Currency", "Rate", "Rate currency", "Split",
        "Tags", "Flexible"};
    /** Columns that every file with a header has. */
    private static final int V4_COLUMNS = 4;
    private static final int TITLE = 3;
    private static final int ID = 4;
    private static final String KIND_MONTH = "Month";
    private static final String KIND_CUSTOM = "Custom";
    private static final String GROUP_MARK = "_";
    private static final String YES = "Yes";
    private static final String NO = "No";
    /** The dates of v4, which {@link LegacyDate} reads. */
    private static final DateTimeFormatter DATE =
        DateTimeFormatter.ofPattern("EEE, MMM dd, uuuu HH:mm:ss", Locale.US);
    /** Over 100,000 expenses. Stops a video picked by mistake from using up the memory. */
    private static final int MAX_CHARS = 20_000_000;
    /**
     * Of a title or a name. Android cannot load a row of more than about 2 MB, and then every list
     * with it fails. No text that somebody typed is as long as this.
     */
    static final int MAX_TEXT = 100_000;

    private CsvBackup() {}

    /** The file has neither a known header nor a single row that can be read. */
    public static final class UnknownFormatException extends IOException {
        UnknownFormatException() {
            super("This is not an expenses file");
        }
    }

    /** A group or an expense, as found in a file. */
    public static final class Row {
        final String group;
        final LocalDateTime date;
        /** False if the file has only the day, as v2 and v3 wrote it. The time is then 00:00:00. */
        boolean hasTime = true;
        final long amountMinor;
        final String title;
        /** Null in files from before v5. */
        @Nullable final UUID id;
        final boolean isGroup;
        /** Name of the category of an expense; empty for "Not set" and in files from before v6. */
        public String category = "";
        /** Name of the type of an expense, as for the category. */
        public String type = "";
        /** Of an expense; null if it has none and in files from before v7. */
        @Nullable public String note;
        /** Of an expense, as in {@link Expense}. Files from before v8 have only rupees. */
        public String currency = Rates.RUPEE;
        @Nullable public String rate;
        @Nullable public String rateCurrency;
        /** Of an expense that is part of a split, as in {@link Expense}; else null. */
        @Nullable UUID splitId;
        /** The names of the tags of an expense, for {@link FileTags}; null if it has none. */
        @Nullable public String tags;
        /** Of an expense, as in {@link Expense}. */
        @Nullable Boolean flexible;
        /** Of a group in a file from v6 on; null if the file does not say it. */
        @Nullable ExpenseGroup.Kind kind;
        /** Month of a month group. */
        @Nullable YearMonth month;
        @Nullable LocalDate from;
        @Nullable LocalDate to;

        public Row(String group, LocalDateTime date, long amountMinor, String title, @Nullable UUID id,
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
    public static final class Contents {
        public final List<Row> rows = new ArrayList<>();
        /** Rows that were left out because they have no readable date or amount. */
        final List<ImportRow> unreadableRows = new ArrayList<>();
        /** Number of {@link #unreadableRows}. */
        int unreadable;
    }

    /** As the other {@code write}, for expenses without tags. */
    public static void write(@NonNull Writer out, @NonNull List<ExpenseGroup> groups,
                             @NonNull List<Expense> expenses, @NonNull List<Category> categories,
                             @NonNull List<SpendType> types, @NonNull Rates rates)
        throws IOException {
        write(out, groups, expenses, categories, types, rates, Tags.NONE, Collections.emptyList());
    }

    /**
     * Writes all groups and then all expenses, in the given order.
     *
     * @param rates for expenses that have no rate of their own, because they are from a time when
     *     their currency was that of the app
     * @param links may also have those of other expenses, which are left out
     */
    public static void write(@NonNull Writer out, @NonNull List<ExpenseGroup> groups,
                             @NonNull List<Expense> expenses, @NonNull List<Category> categories,
                             @NonNull List<SpendType> types, @NonNull Rates rates, @NonNull Tags tags,
                             @NonNull List<ExpenseTag> links)
        throws IOException {
        writeRow(out, HEADER);
        Map<UUID, String> labels = new HashMap<>();
        labels.put(null, "");
        for (Category category : categories) labels.put(category.id, category.name);
        for (SpendType type : types) labels.put(type.id, type.name);
        Map<UUID, String> tagsOf = namesOfTags(tags, links);
        Map<UUID, String> names = new HashMap<>();
        // First, because read() takes the first "_" row with a group's name as the group.
        for (ExpenseGroup group : groups) {
            names.put(group.id, group.name);
            writeRow(out, group.name, DATE.format(group.createdAt), Money.format(0), GROUP_MARK,
                group.id.toString(), "", "", group.isMonth() ? KIND_MONTH : KIND_CUSTOM,
                dayOrEmpty(group.month != null ? group.month.atDay(1) : group.startDate),
                dayOrEmpty(group.month != null ? group.month.atEndOfMonth() : group.endDate), "",
                "", "", "", "", "", "");
        }
        for (Expense expense : expenses) {
            boolean own = expense.rate != null || expense.currency.equals(rates.main);
            String rate = own ? expense.rate : rates.of(expense.currency);
            writeRow(out, names.get(expense.groupId), DATE.format(expense.date),
                Money.format(expense.amountMinor), expense.title, expense.id.toString(),
                labels.get(expense.categoryId), labels.get(expense.typeId), "", "", "",
                expense.note == null ? "" : expense.note, expense.currency,
                rate == null ? "" : rate,
                rate == null ? "" : own ? expense.rateCurrency : rates.main,
                expense.splitId == null ? "" : SplitLink.write(expense.splitId),
                tagsOf.getOrDefault(expense.id, ""),
                expense.flexible == null ? "" : expense.flexible ? YES : NO);
        }
    }

    /** The names of the tags of each expense that has some, in alphabetical order. */
    private static Map<UUID, String> namesOfTags(Tags tags, List<ExpenseTag> links) {
        Map<UUID, List<UUID>> expensesOf = new HashMap<>();
        for (ExpenseTag link : links) {
            expensesOf.computeIfAbsent(link.tagId, id -> new ArrayList<>()).add(link.expenseId);
        }
        Map<UUID, String> names = new HashMap<>();
        for (Tag tag : tags.all()) {
            for (UUID expense : expensesOf.getOrDefault(tag.id, Collections.emptyList())) {
                names.merge(expense, tag.name, (before, name) -> before + ", " + name);
            }
        }
        return names;
    }

    private static String dayOrEmpty(@Nullable LocalDate day) {
        return day == null ? "" : day.toString();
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

    /** Opens the file from its start; may be used several times. */
    public interface Source {
        @NonNull
        InputStream open() throws IOException;
    }

    /**
     * Reads a file as {@link #read(Reader)} does, and finds out its encoding. The app writes UTF-8,
     * but Excel saves CSV as Windows-1252, and some programs as UTF-16 with a byte order mark.
     */
    @NonNull
    public static Contents read(@NonNull Source file) throws IOException {
        try (InputStream in = file.open()) {
            int first = in.read();
            int second = in.read();
            if ((first == 0xFE && second == 0xFF) || (first == 0xFF && second == 0xFE)) {
                return read(file, StandardCharsets.UTF_16);
            }
        }
        try (InputStream in = file.open()) {
            // This decoder fails at the first letter that is not UTF-8.
            return read(new InputStreamReader(in, StandardCharsets.UTF_8.newDecoder()));
        } catch (CharacterCodingException e) {
            return read(file, isMostlyUtf8(file)
                ? StandardCharsets.UTF_8 : Charset.forName("windows-1252"));
        }
    }

    private static Contents read(Source file, Charset charset) throws IOException {
        try (InputStream in = file.open()) {
            return read(new InputStreamReader(in, charset));
        }
    }

    /**
     * v4 could leave the end of an older export in a file, which may begin in the middle of a
     * letter. One such place must not damage all other letters of the file.
     */
    private static boolean isMostlyUtf8(Source file) throws IOException {
        String text;
        try (InputStream in = file.open()) {
            Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8);
            if (reader.read() == '\uFEFF') return true;
            text = readAll(reader);
        }
        int balance = 0;
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) == '\uFFFD') balance--;
            else if (text.charAt(i) > 127) balance++;
        }
        return balance > 0;
    }

    /**
     * Reads a file in any of the nine layouts.
     *
     * @throws UnknownFormatException if nothing in it looks like an export. A file with a header is
     *     never refused: if all its rows are bad, they are only counted as unreadable.
     */
    @NonNull
    public static Contents read(@NonNull Reader in) throws IOException {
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
        /** Position of each column after the first four, by lower-case name; from the last header. */
        private final Map<String, Integer> mExtraColumns = new HashMap<>();
        /** The line at {@link #mCountedTo}, counted from 1. */
        private int mLine = 1;
        private int mCountedTo;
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
                String[] fields = null;
                if (!mHasHeader) row = findRow(line.split(",", -1));
                if (row == null) {
                    mPos = start;
                    fields = nextRecord();
                    if (fields != null) {
                        if (readHeader(fields)) continue;
                        row = rowFromColumns(fields);
                        if (row == null) row = findRow(fields);
                    }
                }
                if (row == null) {
                    addUnreadable(start, fields, false);
                } else if (isTooLong(row)) {
                    addUnreadable(start, fields != null ? fields : line.split(",", -1), true);
                } else {
                    mContents.rows.add(row);
                }
            }
            if (!mHasHeader && mContents.rows.isEmpty()) throw new UnknownFormatException();
            return mContents;
        }

        private static boolean isTooLong(Row row) {
            return Math.max(Math.max(row.group.length(), row.title.length()),
                Math.max(row.category.length(), row.type.length())) > MAX_TEXT;
        }

        /** @param fields null if the quotes do not match */
        private void addUnreadable(int start, @Nullable String[] fields, boolean tooLong) {
            for (; mCountedTo < start; mCountedTo++) {
                if (mText.charAt(mCountedTo) == '\n') mLine++;
            }
            String raw = withoutCr(mText.substring(start, Math.min(mPos - 1, mText.length())));
            mContents.unreadableRows.add(describe(mLine, raw, fields, tooLong));
            mContents.unreadable++;
        }

        /** Finds what can be told apart in a row that cannot be read. */
        private ImportRow describe(int line, String raw, @Nullable String[] fields,
                                   boolean tooLong) {
            if (fields == null) {
                return new ImportRow(0, line, raw, ImportRow.Reason.QUOTES, null, null, null, null,
                    null, null, null, null);
            }
            if (fields.length < TITLE) {
                return new ImportRow(0, line, raw, ImportRow.Reason.COLUMNS, null, null, null, null,
                    null, null, null, null);
            }
            String group = fields[0];
            String date = fields[1];
            String amount = fields[2];
            String title;
            UUID id = null;
            String category = "";
            String type = "";
            String note = null;
            String currency = null;
            String rate = null;
            String rateCurrency = null;
            String tags = null;
            int year = findYear(fields);
            if (year > 0) { // the layout of v2 and v3, with a date in three pieces
                group = join(fields, 0, year - 2);
                date = join(fields, year - 2, year + 1);
                amount = fields[year + 1];
                title = join(fields, year + 2, fields.length);
            } else {
                int titleEnd = titleEnd(fields);
                title = join(fields, TITLE, titleEnd);
                // The id of a group must not become that of an expense.
                if (!GROUP_MARK.equals(title)) id = parseId(extra(fields, titleEnd, "ID"));
                category = extra(fields, titleEnd, "Category");
                type = extra(fields, titleEnd, "Type");
                note = emptyToNull(extra(fields, titleEnd, "Note"));
                currency = readCurrency(extra(fields, titleEnd, "Currency"));
                rate = readRate(fields, titleEnd);
                rateCurrency = rate == null ? null
                    : readCurrency(extra(fields, titleEnd, "Rate currency"));
                tags = emptyToNull(extra(fields, titleEnd, "Tags"));
            }
            boolean badDate = LegacyDate.parse(date) == null;
            boolean badAmount = parseAmount(amount) == null;
            ImportRow.Reason reason = tooLong ? ImportRow.Reason.TOO_LONG
                : !badAmount ? ImportRow.Reason.DATE
                : badDate ? ImportRow.Reason.DATE_AND_AMOUNT : ImportRow.Reason.AMOUNT;
            return new ImportRow(0, line, raw, reason, LegacyMigration.groupName(group), date.trim(),
                amount.trim(), title, id, category, type, null, note, currency, rate, rateCurrency,
                tags);
        }

        /** @return null if it is not the code of a currency */
        @Nullable
        private static String readCurrency(String text) {
            String code = text.trim().toUpperCase(Locale.ROOT);
            return code.isEmpty() ? Rates.RUPEE : Rates.isCode(code) ? code : null;
        }

        /** @return null if there is none, or it does not say in which currency it is */
        @Nullable
        private String readRate(String[] fields, int titleEnd) {
            String currency = extra(fields, titleEnd, "Rate currency").trim();
            return currency.isEmpty() || readCurrency(currency) == null ? null
                : Rates.parse(extra(fields, titleEnd, "Rate"));
        }

        /** @return the position of the year in a date that is split at its commas, or 0 */
        private static int findYear(String[] fields) {
            for (int i = TITLE; i + 1 < fields.length; i++) {
                if (isYear(fields[i]) && (isNumber(fields[i + 1])
                    || LegacyDate.parse(join(fields, i - 2, i + 1)) != null)) {
                    return i;
                }
            }
            return 0;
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
            if (fields.length < V4_COLUMNS) return false;
            for (int i = 0; i < V4_COLUMNS; i++) {
                if (!HEADER[i].equalsIgnoreCase(fields[i].trim())) return false;
            }
            mHasHeader = true;
            mHasIds = fields.length > ID && HEADER[ID].equalsIgnoreCase(fields[ID].trim());
            mExtraColumns.clear();
            // By name, so that columns that a later version adds do no harm.
            for (int i = V4_COLUMNS; i < fields.length; i++) {
                mExtraColumns.put(fields[i].trim().toLowerCase(Locale.ROOT), i);
            }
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

            int titleEnd = titleEnd(fields);
            String kind = extra(fields, titleEnd, "Kind").trim();
            Row row = newRow(fields[0], date, amount, join(fields, TITLE, titleEnd),
                parseId(extra(fields, titleEnd, "ID")), !kind.isEmpty());
            row.hasTime = fields[1].indexOf(':') >= 0;
            if (!row.isGroup) {
                row.currency = readCurrency(extra(fields, titleEnd, "Currency"));
                if (row.currency == null) return null;
                row.rate = readRate(fields, titleEnd);
                if (row.rate != null) {
                    row.rateCurrency = readCurrency(extra(fields, titleEnd, "Rate currency"));
                }
                row.category = extra(fields, titleEnd, "Category").trim();
                row.type = extra(fields, titleEnd, "Type").trim();
                row.note = emptyToNull(extra(fields, titleEnd, "Note"));
                row.splitId = SplitLink.parse(extra(fields, titleEnd, "Split"));
                row.tags = emptyToNull(extra(fields, titleEnd, "Tags"));
                String flexible = extra(fields, titleEnd, "Flexible").trim();
                row.flexible = flexible.equalsIgnoreCase(YES) ? Boolean.TRUE
                    : flexible.equalsIgnoreCase(NO) ? Boolean.FALSE : null;
            } else if (!kind.isEmpty()) {
                readGroupDetails(row, kind, parseDay(extra(fields, titleEnd, "From")),
                    parseDay(extra(fields, titleEnd, "To")));
            }
            return row;
        }

        private static void readGroupDetails(Row row, String kind, @Nullable LocalDate from,
                                             @Nullable LocalDate to) {
            if (kind.equalsIgnoreCase(KIND_MONTH)) {
                row.month = from != null ? YearMonth.from(from) : Months.recognise(row.group);
                if (row.month != null) row.kind = ExpenseGroup.Kind.MONTH;
            } else if (kind.equalsIgnoreCase(KIND_CUSTOM)) {
                row.kind = ExpenseGroup.Kind.CUSTOM;
                row.from = from;
                row.to = from != null && to != null && to.isBefore(from) ? null : to;
            }
        }

        /**
         * Finds where the title ends. That is after one field, unless somebody typed a title with
         * commas and no quotes.
         *
         * @return the position of the ID column in this row, if the file has one
         */
        private int titleEnd(String[] fields) {
            int length = fields.length;
            if (!mHasIds || length <= ID) return length;
            boolean onlyIds = mExtraColumns.size() == 1;
            if (onlyIds) {
                // v5. Anything but an id in the last column belongs to the title.
                String last = fields[length - 1].trim();
                return last.isEmpty() || parseId(last) != null ? length - 1 : length;
            }
            if (isIdOrEmpty(fields[ID])) return ID;
            for (int i = ID + 1; i < length; i++) {
                if (parseId(fields[i]) != null) return i;
            }
            for (int i = ID + 1; i < length; i++) {
                if (fields[i].trim().isEmpty()) return i;
            }
            return length;
        }

        private static boolean isIdOrEmpty(String text) {
            return text.trim().isEmpty() || parseId(text) != null;
        }

        /** @return the field of a column after the title, or "" if the file or the row has none */
        private String extra(String[] fields, int titleEnd, String column) {
            Integer position = mExtraColumns.get(column.toLowerCase(Locale.ROOT));
            if (position == null) return "";
            int i = titleEnd + position - V4_COLUMNS;
            return i < fields.length ? fields[i] : "";
        }

        @Nullable
        private static String emptyToNull(String text) {
            return text.trim().isEmpty() ? null : text;
        }

        @Nullable
        private static LocalDate parseDay(String text) {
            try {
                return LocalDate.parse(text.trim());
            } catch (DateTimeException e) {
                LocalDateTime date = LegacyDate.parse(text);
                return date == null ? null : date.toLocalDate();
            }
        }

        /**
         * Reads a row without quotes. Group and title may contain commas, so this looks for three
         * fields that form a date and are followed by a number.
         */
        @Nullable
        private Row findRow(String[] fields) {
            for (int i = 1; i + 3 < fields.length; i++) {
                if (!isYear(fields[i + 2]) || !isNumber(fields[i + 3])) continue;
                LocalDateTime date = LegacyDate.parse(join(fields, i, i + 3));
                if (date == null) continue;
                Long amount = parseAmount(fields[i + 3]);
                if (amount == null) return null;
                Row row = newRow(join(fields, 0, i), date, amount,
                    join(fields, i + 4, fields.length), null, false);
                row.hasTime = fields[i + 2].indexOf(':') >= 0;
                return row;
            }
            return null;
        }

        private static boolean isYear(String text) {
            return text.matches("\\s*\\p{Nd}{4}\\s*");
        }

        /** @param hasKind the row says what kind of group it is, which only a group does */
        private Row newRow(String group, LocalDateTime date, long amount, String title,
                           @Nullable UUID id, boolean hasKind) {
            String name = LegacyMigration.groupName(group);
            boolean isGroup = GROUP_MARK.equals(title) && amount == 0;
            // An expense may look just like that as well. In v6 it has no kind. In v5 each group has
            // only one such row. Without ids v4 could write several, all of which mean the group.
            boolean isFirst = !isGroup || mGroupsRead.add(name);
            if (isGroup && id != null) isGroup = hasKind || (isFirst && !hasColumn("Kind"));
            return new Row(name, date, amount, title, id, isGroup);
        }

        private boolean hasColumn(String name) {
            return mExtraColumns.containsKey(name.toLowerCase(Locale.ROOT));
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
        private static UUID parseId(String field) {
            String text = field.trim();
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
