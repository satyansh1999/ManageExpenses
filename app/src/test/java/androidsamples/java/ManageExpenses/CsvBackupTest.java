package androidsamples.java.ManageExpenses;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.IOException;
import java.io.StringReader;
import java.io.StringWriter;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.UUID;

public class CsvBackupTest {
    private static final LocalDateTime DAY = LocalDateTime.of(2024, 1, 1, 0, 0);
    private static final String V4 = "Group,Date,Amount,Description\n";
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
    private static void assertOnlyExpense(String text, long amount, String title) throws IOException {
        CsvBackup.Contents contents = read(text);
        assertEquals(text, 1, contents.rows.size());
        assertEquals(text, 0, contents.unreadable);
        assertExpense(contents.rows.get(0), "Food", DAY, amount, title);
    }

    // Writing

    @Test
    public void write_format() throws IOException {
        ExpenseGroup group = new ExpenseGroup(new UUID(0, 1), "Food, etc", DAY.plusHours(9));
        Expense expense = new Expense(new UUID(0, 2), group.id, "a \"b\"\\", DAY.plusSeconds(5), -1250);
        StringWriter out = new StringWriter();
        CsvBackup.write(out, Collections.singletonList(group), Collections.singletonList(expense));
        assertEquals("Group,Date,Amount,Description,ID\n"
            + "\"Food, etc\",\"Mon, Jan 01, 2024 09:00:00\",0.00,_,00000000-0000-0000-0000-000000000001\n"
            + "\"Food, etc\",\"Mon, Jan 01, 2024 00:00:05\",-12.50,\"a \"\"b\"\"\\\","
            + "00000000-0000-0000-0000-000000000002\n", out.toString());
    }

    // What the app exports comes back unchanged

    private static void assertRoundTrip(List<ExpenseGroup> groups, List<Expense> expenses)
        throws IOException {
        StringWriter out = new StringWriter();
        CsvBackup.write(out, groups, expenses);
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
    public void roundTrip_difficultTexts() throws IOException {
        List<ExpenseGroup> groups = new ArrayList<>();
        List<Expense> expenses = new ArrayList<>();
        String[] texts = {"plain", "a,b", "\"", "\"\"", "\"quoted\"", "say \"hi\", ok", "\",\"", "back\\slash",
            "\\", "\\\"", "line\nbreak", "\r", "a\r\nb\rc", " leading", "trailing ", " ", "\t", "\n",
            "\uD83C\uDF55 pizza", "caf\u00E9 \u0939\u093F\u0928\u094D\u0926\u0940", "_", "Group",
            "Group,Date,Amount,Description,ID", "Mon, Jan 01, 2024", "x,Mon, Jan 01, 2024,5,y",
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
    public void roundTrip_amountsAndDates() throws IOException {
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
    public void roundTrip_randomTexts() throws IOException {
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
    public void roundTrip_emptyApp() throws IOException {
        assertRoundTrip(Collections.emptyList(), Collections.emptyList());
    }

    // v4 files

    @Test
    public void readV4() throws IOException {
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
    public void readV4_acceptsWhatEditorsDo() throws IOException {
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
    public void readV4_keepsLineBreaksInTitles() throws IOException {
        assertOnlyExpense(V4 + "Food,\"Mon, Jan 01, 2024\",1.00,\"a\r\n\r\nb\"\r\n", 100, "a\r\n\r\nb");
    }

    /** v4 did not shorten a file that it replaced, so a cut-off piece of an old row can follow. */
    @Test
    public void readV4_skipsLeftoversOfAnOlderFile() throws IOException {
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
    public void readV3() throws IOException {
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
    public void readV3_difficultRows() throws IOException {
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
    public void unreadableRowsAreCounted() throws IOException {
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
    public void otherFilesAreRefused() throws IOException {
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
    public void blankGroupNamesBecomeUngrouped() throws IOException {
        for (String text : new String[] {V4 + ",\"Mon, Jan 01, 2024\",1.00,x",
            V4 + "\"  \",\"Mon, Jan 01, 2024\",1.00,x", ",Mon, Jan 01, 2024,1.0,x"}) {
            assertEquals(LegacyMigration.UNNAMED_GROUP, read(text).rows.get(0).group);
        }
    }

    @Test
    public void readV5_ids() throws IOException {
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
    public void twoExportsInOneFile() throws IOException {
        ExpenseGroup group = new ExpenseGroup(UUID.randomUUID(), "Food", DAY);
        StringWriter out = new StringWriter();
        CsvBackup.write(out, Collections.singletonList(group), Collections.emptyList());
        group = new ExpenseGroup(UUID.randomUUID(), "Food", DAY.plusDays(1));
        CsvBackup.write(out, Collections.singletonList(group), Collections.emptyList());
        CsvBackup.Contents contents = read(out.toString());
        assertEquals(2, contents.rows.size());
        assertTrue(contents.rows.get(0).isGroup && contents.rows.get(1).isGroup);
    }
}
