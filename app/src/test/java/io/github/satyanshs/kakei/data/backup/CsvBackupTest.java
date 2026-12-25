package io.github.satyanshs.kakei.data.backup;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.StringReader;
import java.io.StringWriter;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.UUID;

import io.github.satyanshs.kakei.data.database.BuiltInLabels;
import io.github.satyanshs.kakei.data.database.LegacyMigration;
import io.github.satyanshs.kakei.data.model.Category;
import io.github.satyanshs.kakei.data.model.Expense;
import io.github.satyanshs.kakei.data.model.ExpenseGroup;
import io.github.satyanshs.kakei.data.model.ImportRow;
import io.github.satyanshs.kakei.data.model.SpendType;
import io.github.satyanshs.kakei.logic.money.Money;
import io.github.satyanshs.kakei.logic.money.Rates;

public class CsvBackupTest {
    private static final List<Category> NO_CATEGORIES = Collections.emptyList();
    private static final List<SpendType> NO_TYPES = Collections.emptyList();
    private static final LocalDateTime DAY = LocalDateTime.of(2024, 1, 1, 0, 0);
    private static final String V4 = "Group,Date,Amount,Description\n";
    private static final List<ExpenseGroup> NO_GROUPS = Collections.emptyList();
    private static final String V12 =
        "Group,Date,Amount,Description,ID,Category,Type,Kind,From,To,Note,"
            + "Currency,Rate,Rate currency,Split\n";
    private static final String V13 = V12.replace("\n", ",Tags\n");
    private static final String V16 = V13.replace("\n", ",Flexible\n");
    private static final String V7 =
        "Group,Date,Amount,Description,ID,Category,Type,Kind,From,To,Note\n";
    private static final String V6 =
        "Group,Date,Amount,Description,ID,Category,Type,Kind,From,To\n";
    private static final String V5 = "Group,Date,Amount,Description,ID\n";

    private static CsvBackup.Contents read(String text) throws IOException {
        return CsvBackup.read(new StringReader(text));
    }

    private static void assertExpense(CsvBackup.Row row, String group, LocalDateTime date,
                                      long amount, String title) {
        assertEquals(group, row.group);
        assertEquals(date, row.date);
        assertEquals(amount, row.amountMinor);
        assertEquals(title, row.title);
        assertFalse(row.isGroup);
    }

    /** Reads a file that must hold exactly one row, an expense in "Food" on January 1. */
    private static void assertOnlyExpense(String text, long amount, String title) throws Exception {
        CsvBackup.Contents contents = read(text);
        assertEquals(text, 1, contents.rows.size());
        assertEquals(text, 0, contents.unreadable);
        assertExpense(contents.rows.get(0), "Food", DAY, amount, title);
    }

    // Writing

    @Test
    public void write_format() throws Exception {
        ExpenseGroup group = new ExpenseGroup(new UUID(0, 1), "Food, etc", DAY.plusHours(9));
        Expense expense = new Expense(new UUID(0, 2), group.id, "a \"b\"\\", DAY.plusSeconds(5), -1250);
        StringWriter out = new StringWriter();
        CsvBackup.write(out, Collections.singletonList(group), Collections.singletonList(expense), NO_CATEGORIES, NO_TYPES, Rates.NEW_APP);
        assertEquals(V16
            + "\"Food, etc\",\"Mon, Jan 01, 2024 09:00:00\",0.00,_,00000000-0000-0000-0000-000000000001"
            + ",,,Custom,,,,,,,,,\n"
            + "\"Food, etc\",\"Mon, Jan 01, 2024 00:00:05\",-12.50,\"a \"\"b\"\"\\\","
            + "00000000-0000-0000-0000-000000000002,,,,,,,INR,,,,,\n", out.toString());
    }

    @Test
    public void write_kindsAndLabels() throws Exception {
        List<ExpenseGroup> groups = Arrays.asList(
            ExpenseGroup.month(new UUID(0, 1), "Feb 24", DAY, YearMonth.of(2024, 2)),
            ExpenseGroup.custom(new UUID(0, 2), "Goa", DAY, LocalDate.of(2024, 2, 3), null));
        List<Expense> expenses = Collections.singletonList(new Expense(new UUID(0, 3), new UUID(0, 2),
            "Bus", DAY, 100, BuiltInLabels.CATEGORIES.get(2).id, BuiltInLabels.SAVINGS));
        StringWriter out = new StringWriter();
        CsvBackup.write(out, groups, expenses, BuiltInLabels.CATEGORIES, BuiltInLabels.TYPES, Rates.NEW_APP);
        String date = "\"Mon, Jan 01, 2024 00:00:00\"";
        assertEquals(V16
            + "Feb 24," + date + ",0.00,_,00000000-0000-0000-0000-000000000001,,,Month,2024-02-01,2024-02-29,,,,,,,\n"
            + "Goa," + date + ",0.00,_,00000000-0000-0000-0000-000000000002,,,Custom,2024-02-03,,,,,,,,\n"
            + "Goa," + date + ",1.00,Bus,00000000-0000-0000-0000-000000000003,Travel,Savings/Investment,,,,,INR,,,,,\n",
            out.toString());
        ImportPlan plan = ImportPlan.create(read(out.toString()), new ImportPlan.AppData(NO_GROUPS,
            Collections.emptyList(), BuiltInLabels.CATEGORIES, BuiltInLabels.TYPES,
            Collections.emptyList(), Rates.NEW_APP));
        assertEquals(groups, plan.newGroups);
        assertEquals(expenses, plan.newExpenses);
        assertTrue(plan.newCategories.isEmpty() && plan.newTypes.isEmpty());
    }

    // Notes, since v7

    @Test
    public void notes_roundTrip() throws Exception {
        ExpenseGroup group = new ExpenseGroup(new UUID(0, 1), "Food", DAY);
        String[] notes = {null, "for Sam", " a, \"b\"\r\nc\n\nd ", "_", ",,,", "\uD83C\uDF55\\"};
        List<Expense> expenses = new ArrayList<>();
        for (String note : notes) {
            expenses.add(new Expense(new UUID(1, expenses.size()), group.id, "Tea", DAY, 100, null, null,
                null, note));
        }
        StringWriter out = new StringWriter();
        CsvBackup.write(out, Collections.singletonList(group), expenses, NO_CATEGORIES, NO_TYPES, Rates.NEW_APP);
        CsvBackup.Contents contents = read(out.toString());
        assertEquals(0, contents.unreadable);
        ImportPlan plan = ImportPlan.create(contents.rows, NO_GROUPS, Collections.emptyList());
        assertEquals(expenses, plan.newExpenses);
    }

    @Test
    public void notes_ofUnreadableRowsAreKept_andLongOnesCut() throws Exception {
        String row = "Food,someday,1.00,Tea," + UUID.randomUUID() + ",,,,,,\"see, below\"\n";
        assertEquals("see, below", read(V7 + row).unreadableRows.get(0).note);
        assertNull(read(V7 + row.replace("\"see, below\"", "")).unreadableRows.get(0).note);

        char[] text = new char[Expense.MAX_NOTE_LENGTH + 10];
        Arrays.fill(text, 'x');
        text[Expense.MAX_NOTE_LENGTH - 1] = '\uD83C';
        text[Expense.MAX_NOTE_LENGTH] = '\uDF55';
        String csv = V7 + "Food,\"Mon, Jan 01, 2024\",1.00,Tea,,,,,,," + new String(text) + "\n";
        Expense expense = ImportPlan.create(
            read(csv).rows, NO_GROUPS, Collections.emptyList()).newExpenses.get(0);
        assertEquals("no half emoji", Expense.MAX_NOTE_LENGTH - 1, expense.note.length());
    }

    /** Since v16. */
    @Test
    public void flexible_roundTrip_andOtherWordsSayNothing() throws Exception {
        ExpenseGroup group = new ExpenseGroup(new UUID(0, 1), "Food", DAY);
        List<Expense> expenses = Arrays.asList(
            new Expense(new UUID(0, 2), group.id, "Rent", DAY, 100).withFlexible(false),
            new Expense(new UUID(0, 3), group.id, "Cinema", DAY, 200).withFlexible(true),
            new Expense(new UUID(0, 4), group.id, "Bus", DAY, 300));
        StringWriter out = new StringWriter();
        CsvBackup.write(out, Collections.singletonList(group), expenses, NO_CATEGORIES, NO_TYPES,
            Rates.NEW_APP);
        assertTrue(out.toString().contains(",INR,,,,,No\n") && out.toString().contains(",Yes\n"));
        assertEquals(expenses, ImportPlan.create(
            read(out.toString()).rows, NO_GROUPS, Collections.emptyList()).newExpenses);
        String other = out.toString().replace(",No\n", ",maybe\n").replace(",Yes\n", ", YES\n");
        List<Expense> read = ImportPlan.create(
            read(other).rows, NO_GROUPS, Collections.emptyList()).newExpenses;
        assertNull(read.get(0).flexible);
        assertEquals(true, read.get(1).flexible);
    }

    // The parts of a split, since v12

    private static final UUID SPLIT = UUID.fromString("0a1b2c3d-4e5f-4a6b-8c7d-9e0f1a2b3c4d");
    private static final String SPLIT_TEXT = "0a1b2c3d4e5f4a6b8c7d9e0f1a2b3c4d";

    @Test
    public void split_comesAfterTheRate_withoutHyphens() throws Exception {
        ExpenseGroup group = new ExpenseGroup(new UUID(0, 1), "Food", DAY);
        List<Expense> expenses = Arrays.asList(
            new Expense(new UUID(0, 2), group.id, "Milk", DAY, 100).withSplit(SPLIT),
            new Expense(new UUID(0, 3), group.id, "Soap", DAY, 200).withSplit(SPLIT),
            new Expense(new UUID(0, 4), group.id, "Bus", DAY, 300));
        StringWriter out = new StringWriter();
        CsvBackup.write(out, Collections.singletonList(group), expenses, NO_CATEGORIES, NO_TYPES,
            Rates.NEW_APP);
        String[] lines = out.toString().split("\n");
        assertTrue(lines[0], lines[0].endsWith(",Rate currency,Split,Tags,Flexible"));
        assertTrue("a group", lines[1].endsWith(",,,,,,,"));
        assertTrue(lines[2], lines[2].endsWith(",INR,,," + SPLIT_TEXT + ",,"));
        assertTrue(lines[3], lines[3].endsWith(",INR,,," + SPLIT_TEXT + ",,"));
        assertTrue(lines[4], lines[4].endsWith(",INR,,,,,"));
        CsvBackup.Contents contents = read(out.toString());
        assertEquals(0, contents.unreadable);
        assertNull(contents.rows.get(0).splitId);
        ImportPlan plan = ImportPlan.create(contents.rows, NO_GROUPS, Collections.emptyList());
        assertEquals(expenses, plan.newExpenses);
    }

    @Test
    public void split_isNeverTakenForTheId() throws Exception {
        String start = V12 + "Food,\"Mon, Jan 01, 2024\",1.00,";
        String end = ",Food,Need,,,,,INR,,," + SPLIT_TEXT;
        UUID id = UUID.randomUUID();
        // Rows without an ID; in the second one the title looks like one.
        assertSplit(start + "Tea," + end, null, "Tea", SPLIT);
        assertSplit(start + id + "," + end, null, id.toString(), SPLIT);
        assertSplit(start + SPLIT_TEXT + "," + end, null, SPLIT_TEXT, SPLIT);
        // Commas in a title without quotes: here the ID is looked for.
        assertSplit(start + "Tea, hot, sweet," + end, null, "Tea, hot, sweet", SPLIT);
        assertSplit(start + "Tea, hot, sweet," + id + end, id, "Tea, hot, sweet", SPLIT);
        assertSplit(start + "Tea," + id + end, id, "Tea", SPLIT);
        // The other way round: the ID is not taken for the split.
        assertSplit(start + "Tea," + id + end.replace(SPLIT_TEXT, ""), id, "Tea", null);
        assertSplit(start + "Tea," + id, id, "Tea", null);
    }

    private static void assertSplit(String text, UUID id, String title, UUID split)
        throws Exception {
        CsvBackup.Contents contents = read(text);
        assertEquals(text, 0, contents.unreadable);
        assertEquals(text, 1, contents.rows.size());
        CsvBackup.Row row = contents.rows.get(0);
        assertExpense(row, "Food", DAY, 100, title);
        assertEquals(text, id, row.id);
        assertEquals(text, split, row.splitId);
    }

    @Test
    public void badSplit_isIgnored() throws Exception {
        UUID id = UUID.randomUUID();
        for (String bad : new String[] {"", " ", "x", "12", "1-1-1-1-1", SPLIT_TEXT + "0",
            SPLIT_TEXT.substring(1), SPLIT_TEXT.replace('0', 'g'), "\"a, \"\"b\"\"\"", "Split"}) {
            String row = "Food,\"Mon, Jan 01, 2024\",1.00,Tea," + id + ",,,,,,,USD,84.5,INR," + bad;
            assertSplit(V12 + row, id, "Tea", null);
            Expense expense = ImportPlan.create(
                read(V12 + row).rows, NO_GROUPS, Collections.emptyList()).newExpenses.get(0);
            assertNull(expense.splitId);
            assertEquals(8450, expense.mainMinor);
        }
        // A group has none, whatever the file says.
        assertNull(read(V12 + "Food,\"Mon, Jan 01, 2024\",0.00,_," + id + ",,,Custom,,,,,,,"
            + SPLIT_TEXT).rows.get(0).splitId);
    }

    @Test
    public void split_isFoundByName_inAnotherOrder() throws Exception {
        UUID id = UUID.randomUUID();
        String start = "Food,\"Mon, Jan 01, 2024\",1.00,Tea," + id + ",";
        String head = "Group,Date,Amount,Description,ID,";
        assertSplit(head + "Split,Category\n" + start + SPLIT_TEXT + ",Food", id, "Tea", SPLIT);
        assertSplit(head + "Colour,sPLIT ,Note\n" + start + "red," + SPLIT_TEXT.toUpperCase() + ",x",
            id, "Tea", SPLIT);
        // As a program may write it that knows the form of an id.
        assertSplit(head + "Category,Split\n" + start + "Food," + SPLIT, id, "Tea", SPLIT);
        // The last columns of a file from before v12 are not taken for it.
        assertSplit(V7 + start + ",,,,," + SPLIT_TEXT, id, "Tea", null);
    }

    // v6 files

    @Test
    public void readV6_acceptsWhatEditorsDo() throws Exception {
        String start = V6 + "Food,\"Mon, Jan 01, 2024\",1.00,";
        UUID id = UUID.randomUUID();
        assertLabels(start + "Tea," + id + ",Food,Need,,,", id, "Tea", "Food", "Need");
        assertLabels(start + "Tea,,Food,Need", null, "Tea", "Food", "Need");
        assertLabels(start + "Tea," + id, id, "Tea", "", "");
        assertLabels(start + "Tea", null, "Tea", "", "");
        // Commas in a title without quotes.
        assertLabels(start + "Tea, hot, sweet," + id + ",Food,Need,,,", id, "Tea, hot, sweet", "Food", "Need");
        assertLabels(start + "Tea, hot,,Food,Need,,,", null, "Tea, hot", "Food", "Need");
        assertLabels(start + "Tea, hot", null, "Tea, hot", "", "");
        // A column that a later version adds.
        assertLabels(V6.replace("\n", ",Colour\n") + "Food,\"Mon, Jan 01, 2024\",1.00,Tea," + id
            + ",Food,Need,,,,red", id, "Tea", "Food", "Need");
    }

    private static void assertLabels(String text, UUID id, String title, String category, String type)
        throws Exception {
        CsvBackup.Contents contents = read(text);
        assertEquals(text, 1, contents.rows.size());
        CsvBackup.Row row = contents.rows.get(0);
        assertExpense(row, "Food", DAY, 100, title);
        assertEquals(text, id, row.id);
        assertEquals(text, category, row.category);
        assertEquals(text, type, row.type);
    }

    @Test
    public void readV6_groupsWithBadDetails() throws Exception {
        String row = ",\"Mon, Jan 01, 2024\",0.00,_,,,,";
        assertEquals(ExpenseGroup.Kind.MONTH, planGroup("Mar 26" + row + "Month,x,x").kind);
        assertEquals(YearMonth.of(2026, 3), planGroup("Mar 26" + row + "Month,x,x").month);
        assertEquals("a name that says nothing", ExpenseGroup.Kind.CUSTOM,
            planGroup("Goa" + row + "Month,,").kind);
        assertEquals("no kind, so by name", ExpenseGroup.Kind.MONTH, planGroup("Mar 26" + row + ",,").kind);
        ExpenseGroup trip = planGroup("Mar 26" + row + "custom,2024-02-03,2024-02-01");
        assertEquals(ExpenseGroup.Kind.CUSTOM, trip.kind);
        assertEquals(LocalDate.of(2024, 2, 3), trip.startDate);
        assertNull("before the start", trip.endDate);
    }

    private static ExpenseGroup planGroup(String row) throws Exception {
        ImportPlan plan = ImportPlan.create(read(V6 + row).rows, NO_GROUPS, Collections.emptyList());
        assertEquals(1, plan.newGroups.size());
        assertEquals(0, plan.newExpenses.size());
        return plan.newGroups.get(0);
    }

    private static void assertUnreadable(ImportRow row, int line, ImportRow.Reason reason,
                                         String group, String date, String amount, String title) {
        assertEquals(line, row.lineNumber);
        assertEquals(reason, row.reason);
        assertEquals(group, row.groupName);
        assertEquals(date, row.dateText);
        assertEquals(amount, row.amountText);
        assertEquals(title, row.title);
    }

    @Test
    public void unreadableRowsAreDescribed() throws Exception {
        UUID id = UUID.randomUUID();
        List<ImportRow> v6 = read((V6
            + "\"Food, etc\",yesterday,1.00,\"a, b\"," + id + ",Travel,Need,,,\n"
            + "Food,\"Mon, Jan 01, 2024\",,x\n"
            + "Food,,,x\n"
            + "\"unclosed\n"
            + "x,y\n"
            + "Food,never,0.00,_," + id + ",,,Custom,,\n").replace("\n", "\r\n")).unreadableRows;
        assertEquals(6, v6.size());
        assertUnreadable(v6.get(0), 2, ImportRow.Reason.DATE, "Food, etc", "yesterday", "1.00", "a, b");
        assertEquals("\"Food, etc\",yesterday,1.00,\"a, b\"," + id + ",Travel,Need,,,", v6.get(0).rawText);
        assertEquals(id, v6.get(0).expenseId);
        assertEquals("Travel", v6.get(0).categoryName);
        assertEquals("Need", v6.get(0).typeName);
        assertUnreadable(v6.get(1), 3, ImportRow.Reason.AMOUNT, "Food", "Mon, Jan 01, 2024", "", "x");
        assertUnreadable(v6.get(2), 4, ImportRow.Reason.DATE_AND_AMOUNT, "Food", "", "", "x");
        assertUnreadable(v6.get(3), 5, ImportRow.Reason.QUOTES, null, null, null, null);
        assertEquals("\"unclosed", v6.get(3).rawText);
        assertUnreadable(v6.get(4), 6, ImportRow.Reason.COLUMNS, null, null, null, null);
        assertNull("the id of a group", v6.get(5).expenseId);

        List<ImportRow> v3 = read("Food,Mon, Jan 01, 2024,1.0,ok\n"
            + "Food, etc,Mon, Jan 01, 2024,NaN,a, b\n"
            + "Food,lun., janv. 01, 2024,1.0,d\n"
            + "Food,someday,5.0,e").unreadableRows;
        assertUnreadable(v3.get(0), 2, ImportRow.Reason.AMOUNT, "Food, etc", "Mon, Jan 01, 2024", "NaN", "a, b");
        assertUnreadable(v3.get(1), 3, ImportRow.Reason.DATE, "Food", "lun., janv. 01, 2024", "1.0", "d");
        assertUnreadable(v3.get(2), 4, ImportRow.Reason.DATE, "Food", "someday", "5.0", "e");
    }

    // What the app exports comes back unchanged

    private static void assertRoundTrip(List<ExpenseGroup> groups, List<Expense> expenses)
        throws Exception {
        StringWriter out = new StringWriter();
        CsvBackup.write(out, groups, expenses, NO_CATEGORIES, NO_TYPES, Rates.NEW_APP);
        // With and without what a spreadsheet does to the file.
        for (String text : new String[] {out.toString(), "\uFEFF" + out}) {
            CsvBackup.Contents contents = read(text);
            assertEquals(0, contents.unreadable);
            ImportPlan plan = ImportPlan.create(contents.rows, Collections.emptyList(),
                Collections.emptyList());
            assertEquals(groups, plan.newGroups);
            assertEquals(expenses, plan.newExpenses);
            assertEquals(0, plan.alreadyPresent);
        }
    }

    @Test
    public void roundTrip_difficultTexts() throws Exception {
        List<ExpenseGroup> groups = new ArrayList<>();
        List<Expense> expenses = new ArrayList<>();
        String[] texts = {"plain", "a,b", "\"", "\"\"", "\"quoted\"", "say \"hi\", ok", "\",\"", "back\\slash",
            "\\", "\\\"", "line\nbreak", "\r", "a\r\nb\rc", " leading", "trailing ", " ", "\t", "\n",
            "\uD83C\uDF55 pizza", "caf\u00E9 \u0939\u093F\u0928\u094D\u0926\u0940", "_", "Group",
            "Group,Date,Amount,Description,ID", V6, "Mon, Jan 01, 2024", "x,Mon, Jan 01, 2024,5,y",
            "00000000-0000-0000-0000-000000000001", "\uFEFF", "NaN", "'", ";", "#", "=1+1", "null"};
        for (String text : texts) {
            // Blank group names cannot be created in the app.
            String name = text.trim().isEmpty() ? text + "x" + text : text;
            ExpenseGroup group = new ExpenseGroup(UUID.randomUUID(), name, DAY.plusDays(groups.size()));
            groups.add(group);
            expenses.add(new Expense(UUID.randomUUID(), group.id, text, DAY, 1250));
        }
        expenses.add(new Expense(UUID.randomUUID(), groups.get(0).id, "", DAY, 100));
        assertRoundTrip(groups, expenses);
    }

    @Test
    public void roundTrip_amountsAndDates() throws Exception {
        ExpenseGroup group = new ExpenseGroup(UUID.randomUUID(), "Food", LegacyMigration.UNKNOWN_DATE);
        ExpenseGroup empty = new ExpenseGroup(UUID.randomUUID(), "Empty", DAY);
        List<Expense> expenses = new ArrayList<>();
        for (long amount : new long[] {0, 1, -1, -1250, Money.MAX_MINOR, Money.MAX_STORED_MINOR,
            -Money.MAX_STORED_MINOR}) {
            expenses.add(new Expense(UUID.randomUUID(), group.id, "x", DAY, amount));
            expenses.add(new Expense(UUID.randomUUID(), group.id, "_", DAY, amount));
        }
        for (int day = 0; day < 366; day++) {
            expenses.add(new Expense(UUID.randomUUID(), group.id, "", DAY.plusDays(day).plusSeconds(day), 5));
        }
        assertRoundTrip(Arrays.asList(group, empty), expenses);
    }

    @Test
    public void roundTrip_randomTexts() throws Exception {
        Random random = new Random(5);
        String alphabet = "ab,,\"\"\n\r\\ _0";
        for (int run = 0; run < 3000; run++) {
            List<ExpenseGroup> groups = new ArrayList<>();
            List<Expense> expenses = new ArrayList<>();
            for (int i = 0; i < 3; i++) {
                ExpenseGroup group = new ExpenseGroup(UUID.randomUUID(),
                    i + randomText(random, alphabet), DAY);
                groups.add(group);
                expenses.add(new Expense(UUID.randomUUID(), group.id, randomText(random, alphabet),
                    DAY, random.nextInt(3)));
            }
            assertRoundTrip(groups, expenses);
        }
    }

    private static String randomText(Random random, String alphabet) {
        StringBuilder text = new StringBuilder();
        for (int n = random.nextInt(7); n > 0; n--) {
            text.append(alphabet.charAt(random.nextInt(alphabet.length())));
        }
        return text.toString();
    }

    @Test
    public void roundTrip_emptyApp() throws Exception {
        assertRoundTrip(Collections.emptyList(), Collections.emptyList());
    }

    // v4 files

    @Test
    public void readV4() throws Exception {
        CsvBackup.Contents contents = read(V4
            + "Food,\"Mon, Jan 01, 2024 08:00:00\",0.00,_\n"
            + "Food,\"Mon, Jan 01, 2024 13:45:00\",12.50,Lunch\n"
            + "\"Trip, Goa\",\"Mon, Jan 01, 2024\",3.00,\"a, \"\"b\"\" \\ c\"\n"
            + "Food,\"Mon, Jan 01, 2024\",5.00,_\n"
            + "Food,\"Mon, Jan 01, 2024\",0.00,\n");
        assertEquals(5, contents.rows.size());
        assertEquals(0, contents.unreadable);
        assertTrue(contents.rows.get(0).isGroup);
        assertExpense(contents.rows.get(1), "Food", LocalDateTime.of(2024, 1, 1, 13, 45), 1250, "Lunch");
        assertExpense(contents.rows.get(2), "Trip, Goa", DAY, 300, "a, \"b\" \\ c");
        assertExpense(contents.rows.get(3), "Food", DAY, 500, "_");
        assertExpense(contents.rows.get(4), "Food", DAY, 0, "");
        assertNull(contents.rows.get(1).id);
    }

    @Test
    public void readV4_acceptsWhatEditorsDo() throws Exception {
        String row = "Food,\"Mon, Jan 01, 2024\",12.50,Lunch";
        assertOnlyExpense("\uFEFF" + V4 + row, 1250, "Lunch");
        assertOnlyExpense((V4 + row + "\n").replace("\n", "\r\n"), 1250, "Lunch");
        assertOnlyExpense("\n\r\n" + V4 + "\n  \n" + row + "\n\n,,,\n", 1250, "Lunch");
        assertOnlyExpense("\"Group\",\"Date\",\"Amount\",\"Description\"\r\n"
            + "\"Food\",\"Mon, Jan 01, 2024\",\"12.50\",\"Lunch\"\r\n", 1250, "Lunch");
        // v4 did not require the header.
        assertOnlyExpense(row, 1250, "Lunch");
        // Commas in a title without quotes, and a missing last column.
        assertOnlyExpense(V4 + row + ", late", 1250, "Lunch, late");
        assertOnlyExpense(V4 + "Food,\"Mon, Jan 01, 2024\",12.50", 1250, "");
    }

    @Test
    public void readV4_keepsLineBreaksInTitles() throws Exception {
        assertOnlyExpense(V4 + "Food,\"Mon, Jan 01, 2024\",1.00,\"a\r\n\r\nb\"\r\n", 100, "a\r\n\r\nb");
    }

    /** v4 did not shorten a file that it replaced, so a cut-off piece of an old row can follow. */
    @Test
    public void readV4_skipsLeftoversOfAnOlderFile() throws Exception {
        String row = "Food,\"Mon, Jan 01, 2024\",12.50,Lunch\n";
        for (String leftover : new String[] {"unch\n", "\"\n", ", with \"\"friends\"\"\"\n",
            "\",12.50,\"a, b\"\n", " Jan 01, 2024\",12.50,Lunch\n", "\uFFFD\"", "\"never closed"}) {
            String text = V4 + row + leftover + (leftover.endsWith("\n") ? row : "");
            CsvBackup.Contents contents = read(text);
            assertEquals(leftover, 1, contents.unreadable);
            assertEquals(leftover, leftover.endsWith("\n") ? 2 : 1, contents.rows.size());
        }
    }

    // v2 and v3 files

    @Test
    public void readV3() throws Exception {
        CsvBackup.Contents contents = read("Food,Mon, Jan 01, 2024,0.0,_\n"
            + "Food,Mon, Jan 01, 2024,12.5,Lunch, with commas\n"
            + "Trip, Goa,Tue, Jan 02, 2024,1.2E7,\n"
            + "Food,Tue, Sept 05, 2023,12.345,19\" screen \\ \"new\"\n");
        assertEquals(4, contents.rows.size());
        assertEquals(0, contents.unreadable);
        assertTrue(contents.rows.get(0).isGroup);
        assertExpense(contents.rows.get(1), "Food", DAY, 1250, "Lunch, with commas");
        assertExpense(contents.rows.get(2), "Trip, Goa", DAY.plusDays(1), 1_200_000_000, "");
        assertExpense(contents.rows.get(3), "Food", LocalDateTime.of(2023, 9, 5, 0, 0), 1235,
            "19\" screen \\ \"new\"");
    }

    @Test
    public void readV3_difficultRows() throws Exception {
        assertOnlyExpense("Food,Mon, Jan 01, 2024,12.5,\"unclosed", 1250, "\"unclosed");
        assertOnlyExpense("\uFEFFFood,Mon, Jan 01, 2024,12.5, spaces \r\n\r\n", 1250, " spaces ");
        // The first date counts; one in the title does not.
        assertOnlyExpense("Food,Mon, Jan 01, 2024,12.5,for,Tue, Jan 02, 2024,7,x",
            1250, "for,Tue, Jan 02, 2024,7,x");
        // The title is that of a v3 row, although the file has a header.
        assertOnlyExpense(V4 + "Food,Mon, Jan 01, 2024,12.5,a, b", 1250, "a, b");

        CsvBackup.Row dateInName = read("Trip,Fri, Mar 01, 2024,Mon, Jan 01, 2024,5.0,x").rows.get(0);
        assertExpense(dateInName, "Trip,Fri, Mar 01, 2024", DAY, 500, "x");
        CsvBackup.Row quoteInName = read("\"Best\" of,Mon, Jan 01, 2024,5.0,x").rows.get(0);
        assertExpense(quoteInName, "\"Best\" of", DAY, 500, "x");
    }

    // Bad rows

    @Test
    public void unreadableRowsAreCounted() throws Exception {
        CsvBackup.Contents v4 = read(V4
            + "Food,yesterday,1.00,a\n"
            + "Food,\"Mon, Jan 32, 2024\",1.00,b\n"
            + "Food,\"Mon, Jan 01, 2024\",NaN,c\n"
            + "Food,\"Mon, Jan 01, 2024\",Infinity,d\n"
            + "Food,\"Mon, Jan 01, 2024\",-Infinity,d\n"
            + "Food,\"Mon, Jan 01, 2024\",,e\n"
            + "Food,\"Mon, Jan 01, 2024\",1e300,f\n"
            + "Food,,0.00,_\n"
            + "junk\n"
            + "Food,\"Mon, Jan 01, 2024\",-1.00,ok\n");
        assertEquals(9, v4.unreadable);
        assertEquals(1, v4.rows.size());

        CsvBackup.Contents v3 = read("Food,Mon, Jan 01, 2024,1.0,ok\n"
            + "Food,Mon, Jan 01, 2024,NaN,a\n"
            + "Food,Mon, Jan 01, 2024,Infinity,Tue, Jan 02, 2024,5.0,b\n"
            + "Food,Mon, Jan 01, 2024,abc,c\n"
            + "Food,lun., janv. 01, 2024,1.0,d\n");
        assertEquals(4, v3.unreadable);
        assertEquals(1, v3.rows.size());
    }

    @Test
    public void otherFilesAreRefused() throws Exception {
        for (String text : new String[] {"", "\n\n", "\uFEFF", "hello", "a,b,c,d\n1,2,3,4\n",
            "\u0000\u0001\"\uFFFD,\"\"\"\n\r\"", "Date,Group,Amount\n"}) {
            assertThrows(text, CsvBackup.UnknownFormatException.class, () -> read(text));
        }
        // With our header it is our file, even if nothing in it can be used.
        assertEquals(0, read(V4).unreadable);
        assertEquals(1, read(V5 + "bad row").unreadable);
    }

    @Test
    public void noTextMakesTheReaderFail() {
        Random random = new Random(7);
        String alphabet = "\"\",,\n\r\\ a";
        for (int run = 0; run < 100_000; run++) {
            StringBuilder text = new StringBuilder(V4);
            for (int i = 0; i < 4; i++) text.append(randomText(random, alphabet));
            try {
                read(text.toString());
            } catch (IOException e) {
                throw new AssertionError(text.toString(), e);
            }
        }
    }

    // Names and ids

    @Test
    public void blankGroupNamesBecomeUngrouped() throws Exception {
        for (String text : new String[] {V4 + ",\"Mon, Jan 01, 2024\",1.00,x",
            V4 + "\"  \",\"Mon, Jan 01, 2024\",1.00,x", ",Mon, Jan 01, 2024,1.0,x"}) {
            assertEquals(LegacyMigration.UNNAMED_GROUP, read(text).rows.get(0).group);
        }
    }

    @Test
    public void readV5_ids() throws Exception {
        String start = V5 + "Food,\"Mon, Jan 01, 2024\",1.00,";
        UUID id = UUID.randomUUID();
        assertEquals(id, read(start + "x," + id).rows.get(0).id);
        assertEquals(id, read(start + "x," + id.toString().toUpperCase()).rows.get(0).id);
        assertNull(read(start + "x,").rows.get(0).id);
        assertNull(read(start + "x").rows.get(0).id);
        assertEquals("x", read(start + "x,").rows.get(0).title);
        // Rows typed in by hand.
        assertEquals("x, y", read(start + "x, y").rows.get(0).title);
        assertEquals("x, y", read(start + "x, y," + id).rows.get(0).title);
        assertEquals("x,1-1-1-1-1", read(start + "x,1-1-1-1-1").rows.get(0).title);
    }

    @Test
    public void twoExportsInOneFile() throws Exception {
        ExpenseGroup group = new ExpenseGroup(UUID.randomUUID(), "Food", DAY);
        StringWriter out = new StringWriter();
        CsvBackup.write(out, Collections.singletonList(group), Collections.emptyList(), NO_CATEGORIES, NO_TYPES, Rates.NEW_APP);
        group = new ExpenseGroup(UUID.randomUUID(), "Food", DAY.plusDays(1));
        CsvBackup.write(out, Collections.singletonList(group), Collections.emptyList(), NO_CATEGORIES, NO_TYPES, Rates.NEW_APP);
        CsvBackup.Contents contents = read(out.toString());
        assertEquals(2, contents.rows.size());
        assertTrue(contents.rows.get(0).isGroup && contents.rows.get(1).isGroup);
    }

    private static List<String> titles(byte[] file) throws Exception {
        List<String> titles = new ArrayList<>();
        for (CsvBackup.Row row : CsvBackup.read(() -> new ByteArrayInputStream(file)).rows) {
            titles.add(row.title);
        }
        return titles;
    }

    @Test
    public void findsOutTheEncoding() throws Exception {
        String text = "Group,Date,Amount,Description\n"
            + "Food,\"Sun, Mar 01, 2026 08:00:00\",1.00,Caf\u00E9 \u20AC\n";
        List<String> expected = Collections.singletonList("Caf\u00E9 \u20AC");
        for (String charset : new String[] {"UTF-8", "windows-1252", "UTF-16"}) {
            assertEquals(charset, expected, titles(text.getBytes(charset)));
        }
        assertEquals(expected, titles(("\uFEFF" + text).getBytes("UTF-8")));
        assertEquals(expected, titles(("\uFEFF" + text).getBytes("UTF-16LE")));
        assertThrows(CsvBackup.UnknownFormatException.class, () -> titles(new byte[0]));
    }

    /** The end of an older file, which v4 could leave there, began in the middle of a letter. */
    @Test
    public void oneDamagedLetterDoesNotDamageTheOthers() throws Exception {
        ByteArrayOutputStream file = new ByteArrayOutputStream();
        file.write(("Group,Date,Amount,Description\n"
            + "Food,\"Sun, Mar 01, 2026 08:00:00\",1.00,\u091A\u093E\u092F\n").getBytes("UTF-8"));
        file.write(0xA4);
        file.write("d,\"Sun, Mar 01, 2026 09:00:00\",1.00,old\n".getBytes("UTF-8"));
        assertEquals(Arrays.asList("\u091A\u093E\u092F", "old"), titles(file.toByteArray()));
    }
}
