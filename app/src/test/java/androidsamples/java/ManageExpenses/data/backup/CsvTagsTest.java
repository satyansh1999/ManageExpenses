package androidsamples.java.ManageExpenses.data.backup;

import static androidsamples.java.ManageExpenses.testing.FilesWithTags.GOA;
import static androidsamples.java.ManageExpenses.testing.FilesWithTags.GROUP;
import static androidsamples.java.ManageExpenses.testing.FilesWithTags.NOW;
import static androidsamples.java.ManageExpenses.testing.FilesWithTags.WORK;
import static androidsamples.java.ManageExpenses.testing.FilesWithTags.expenseId;
import static androidsamples.java.ManageExpenses.testing.FilesWithTags.id;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.StringReader;
import java.io.StringWriter;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.UUID;

import androidsamples.java.ManageExpenses.data.database.BuiltInLabels;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.ExpenseGroup;
import androidsamples.java.ManageExpenses.data.model.ExpenseTag;
import androidsamples.java.ManageExpenses.data.model.ImportRow;
import androidsamples.java.ManageExpenses.data.model.Tag;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.logic.money.Rates;
import androidsamples.java.ManageExpenses.logic.tags.TagNames;
import androidsamples.java.ManageExpenses.logic.tags.Tags;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.FilesWithTags;

/** Tags in CSV files. */
@RunWith(AndroidJUnit4.class)
public class CsvTagsTest {
    private static final String HEADER = "Group,Date,Amount,Description,ID,Category,Type,Kind,From,To,"
        + "Note,Currency,Rate,Rate currency,Split,Tags\n";
    private static final String DATE = "\"Sat, Oct 03, 2026 09:00:00\"";

    private FilesWithTags mApp;

    @Before
    public void open() {
        mApp = new FilesWithTags();
    }

    @After
    public void close() {
        mApp.close();
    }

    /** A row of version 13. @param tags the field as it is in the file, with its quotes */
    private static String row(UUID id, String title, String tags) {
        return "Trips," + DATE + ",50.00," + title + "," + (id == null ? "" : id)
            + ",,,,,,,INR,,,," + tags + "\n";
    }

    private Expense only(String title) {
        List<Expense> found = new ArrayList<>();
        for (Expense e : mApp.dao().allExpensesAndTrash()) if (e.title.equals(title)) found.add(e);
        assertEquals(title, 1, found.size());
        return found.get(0);
    }

    @Test
    public void tags_areTheLastColumn() throws Exception {
        mApp.fill();
        Tag odd = new Tag(id(4), "\u00e9t\u00e9 \"26\"");
        mApp.tags().insert(Collections.singletonList(odd));
        mApp.link(2, odd, WORK);
        mApp.exportCsv();
        String[] lines = mApp.read().split("\n");
        assertEquals(HEADER.trim(), lines[0]);
        assertTrue("a group", lines[1].endsWith(",Custom,,,,,,,,"));
        assertEquals("the expense in the trash is not there", 7, lines.length);
        assertTrue(lines[2], lines[2].endsWith(",Flight," + expenseId(1)
            + ",,,,,,,INR,,,,\"Goa, Work\""));
        assertTrue(lines[3], lines[3].endsWith(",,\"\u00e9t\u00e9 \"\"26\"\", Goa, Work\""));
        assertTrue(lines[4], lines[4].endsWith(",INR,,,,Work"));
        assertTrue(lines[5], lines[5].endsWith(",INR,,,,"));
        assertTrue("nothing about tags without expenses and searches",
            !mApp.read().contains("Fun") && !mApp.read().contains("Trip,"));
    }

    /** Example F. */
    @Test
    public void newExpenses_getTheTagsOfTheField() throws Exception {
        mApp.tags().insert(Collections.singletonList(GOA));
        String[][] fields = {{"\"goa, Work\"", "Goa, Work"}, {"Goa;Work;goa", "Goa, Work"},
            {"\" #Work , , ;\"", "Work"}, {"", ""}, {"\" , ;#\"", ""},
            {"\"b\u00a0 b,Cafe\u0301,CAF\u00c9\"", "b b, Caf\u00e9"}};
        StringBuilder text = new StringBuilder(HEADER);
        for (int i = 0; i < fields.length; i++) text.append(row(id(100 + i), "E" + i, fields[i][0]));
        mApp.write(text.toString());
        assertEquals(fields.length, mApp.importCsv().expenses);
        for (int i = 0; i < fields.length; i++) {
            assertEquals(fields[i][0], fields[i][1], mApp.tagsOf(id(100 + i)));
        }
        assertEquals("b b, Caf\u00e9, Goa, Work", mApp.allTags());
        assertEquals("the one of the app", GOA, mApp.tags().find(GOA.id));
    }

    @Test
    public void newTags_areSpelledAsTheyFirstAppear() throws Exception {
        mApp.addGroup();
        // The rows without id are added last, and the first row is of an expense that the app has.
        mApp.dao().insertExpenses(Collections.singletonList(new Expense(id(100), GROUP, "Known",
            LocalDateTime.of(2026, 10, 3, 9, 0), 5_000)));
        mApp.write(HEADER + row(id(100), "Known", "\"WORK, Only here\"") + row(null, "B", "gOA")
            + row(id(101), "C", "\"goa, work\""));
        assertEquals(2, mApp.importCsv().expenses);
        assertEquals("gOA, WORK", mApp.allTags());
        assertEquals("", mApp.tagsOf(id(100)));
        assertEquals("gOA, WORK", mApp.tagsOf(id(101)));
    }

    @Test
    public void tags_areFoundByName_inAnotherOrder() throws Exception {
        mApp.write("Group,Date,Amount,Description,ID, tAGS ,Category\n"
            + "Trips," + DATE + ",50.00,A," + id(100) + ",\"Goa, Work\",Food\n"
            + "Trips," + DATE + ",50.00,\"B, b\",,Goa,\n"
            // A title with commas and no quotes.
            + "Trips," + DATE + ",50.00,C, c, c," + id(102) + ",Work,Food\n");
        assertEquals(3, mApp.importCsv().expenses);
        assertEquals("Goa, Work", mApp.tagsOf(id(100)));
        assertEquals("Goa", mApp.tagsOf(only("B, b").id));
        assertEquals("Work", mApp.tagsOf(only("C, c, c").id));
    }

    @Test
    public void manyAndLongTags_areKept() throws Exception {
        StringBuilder many = new StringBuilder("\"");
        for (int i = 0; i < 25; i++) many.append("Tag ").append(i).append(", ");
        String thirty = "123456789 123456789 123456789 ";
        String text = many + thirty + "x, " + thirty + "y, 1234567890123456789012345678\ud83c\udf55"
            + "\ud83c\udf55\"";
        mApp.write(HEADER + row(id(100), "A", text)
            + row(id(101), "B", "\"" + new String(new char[200_000]).replace('\0', 'x') + "\""));
        ExpenseRepository.TransferResult result = mApp.importCsv();
        assertEquals(2, result.expenses);
        assertEquals(0, result.unreadable);
        List<String> names = Arrays.asList(mApp.tagsOf(id(100)).split(", "));
        assertEquals("25, the two that are the same after the cut, and one", 27, names.size());
        assertTrue(names.contains(thirty.trim()));
        assertTrue(names.contains("1234567890123456789012345678\ud83c\udf55"));
        assertEquals(TagNames.MAX_LENGTH, mApp.tagsOf(id(101)).length());
        assertEquals(0, mApp.importCsv().expenses);
    }

    /** Lists would fail with a row of more than 2 MB. */
    @Test
    public void damagedField_doesNotMakeTheAppUnusable() throws Exception {
        StringBuilder text = new StringBuilder("\"");
        for (int i = 0; i < 70_000; i++) text.append(Integer.toString(i, 36)).append(';');
        mApp.write(HEADER + row(id(100), "A", text + "\""));
        assertEquals(1, mApp.importCsv().expenses);
        assertEquals(FileTags.MAX_PER_EXPENSE, mApp.tags().of(id(100)).size());
        assertEquals(1, Await.value(mApp.repository.getExpenses(only("A").groupId)).size());
    }

    @Test
    public void knownExpense_keepsItsTags() throws Exception {
        mApp.fill();
        mApp.exportCsv();
        mApp.tags().deleteOf(expenseId(1));
        mApp.link(1, WORK);
        mApp.tags().deleteOf(expenseId(2));
        mApp.tags().delete(GOA.id);
        List<Object> before = mApp.everything();
        ExpenseRepository.TransferResult result = mApp.importCsv();
        assertEquals(0, result.expenses);
        assertEquals(5, result.alreadyPresent);
        assertEquals("Work", mApp.tagsOf(1));
        assertEquals("", mApp.tagsOf(2));
        assertEquals(before, mApp.everything());

        // Also if the file does not say which expense it is, and has other tags or none.
        mApp.write(mApp.read().replaceAll(",00000000-0000-4000-8000-\\d{12}", ","));
        assertEquals(5, mApp.importCsv().alreadyPresent);
        mApp.write(mApp.read().replace("\"Goa, Work\"", "New"));
        assertEquals(5, mApp.importCsv().alreadyPresent);
        assertEquals(before, mApp.everything());
    }

    @Test
    public void expenseFromTheTrash_keepsItsTags() throws Exception {
        mApp.fill();
        mApp.tags().deleteOf(expenseId(3));
        mApp.dao().trashExpenses(Arrays.asList(expenseId(1), expenseId(3)), NOW.minusDays(1));
        List<Object> links = Arrays.asList(mApp.tags().allOfExpenses(), mApp.tags().all());
        mApp.write(HEADER + row(expenseId(1), "Flight", "New") + row(expenseId(3), "Taxi", "Work")
            + "Trips,\"Mon, Oct 05, 2026 09:00:00\",700.00,Souvenir,,,,,,,,INR,,,,\"Work, New\"\n");
        assertEquals(3, mApp.importCsv().expenses);
        assertEquals(6, mApp.dao().allExpenses().size());
        assertEquals(links, Arrays.asList(mApp.tags().allOfExpenses(), mApp.tags().all()));
    }

    // Rows to fix

    private ImportRow onlyRow() {
        List<ImportRow> rows = Await.value(mApp.repository.getImportRows());
        assertEquals(1, rows.size());
        return rows.get(0);
    }

    private void fix(ImportRow row, String title) {
        assertTrue(Await.<Boolean>result(c -> mApp.repository.addImportRow(
            row, "Trips", title, NOW, 5_000, c)));
    }

    @Test
    public void rowToFix_keepsItsTags() throws Exception {
        mApp.tags().insert(Collections.singletonList(GOA));
        String text = HEADER + row(id(100), "A", "\"goa, Work\"").replace(DATE, "someday");
        mApp.write(text);
        assertEquals(1, mApp.importCsv().unreadable);
        assertEquals("goa, Work", onlyRow().tags);
        assertEquals("no tag for an expense that is not there", "Goa", mApp.allTags());
        fix(onlyRow(), "Fixed");
        assertEquals("Goa, Work", mApp.tagsOf(id(100)));
        assertEquals("Fixed", only("Fixed").title);

        List<Object> before = mApp.everything();
        assertEquals(0, mApp.importCsv().expenses);
        assertEquals(before, mApp.everything());
        assertTrue(Await.value(mApp.repository.getImportRows()).isEmpty());
    }

    @Test
    public void rowToFix_ofAnExpenseInTheTrash_keepsTheTagsThere() throws Exception {
        mApp.fill();
        mApp.dao().trashExpenses(Arrays.asList(expenseId(3), expenseId(4)), NOW.minusDays(1));
        mApp.write(HEADER + row(expenseId(3), "Taxi", "New").replace(DATE, "someday"));
        mApp.importCsv();
        fix(onlyRow(), "Taxi");
        assertEquals("Work", mApp.tagsOf(3));
        assertEquals("Fun, Goa, Work", mApp.allTags());
        // One that has none there gets them, as it gets the note of the row.
        mApp.write(HEADER + row(expenseId(4), "Lunch", "\"New, goa\"").replace(DATE, "someday"));
        mApp.importCsv();
        fix(onlyRow(), "Lunch");
        assertEquals("Goa, New", mApp.tagsOf(4));
    }

    @Test
    public void rowsThatCannotBeRead_haveTheTagsThatCanBeFound() throws Exception {
        String start = "Trips,someday,50.00,A," + id(100);
        assertEquals("Goa", unreadable(HEADER + start + ",,,,,,,INR,,,,Goa\n").tags);
        assertNull(unreadable(HEADER + start + ",,,,,,,INR,,,,\n").tags);
        assertNull(unreadable(HEADER + start + "\n").tags);
        assertNull(unreadable(HEADER.replace(",Tags", "") + start + ",,,,,,,INR,,,\n").tags);
        assertNull(unreadable(HEADER + start + ",,,,,,,INR,,,,\"Goa\n").tags);
    }

    private static ImportRow unreadable(String text) throws Exception {
        CsvBackup.Contents contents = CsvBackup.read(new StringReader(text));
        assertEquals(1, contents.unreadable);
        return contents.unreadableRows.get(0);
    }

    // Whole files

    @Test
    public void importTwice_addsNoTag() throws Exception {
        mApp.write(HEADER + row(id(100), "A", "\"Goa, Work\"") + row(null, "B", "goa;New")
            + row(id(100), "A", "Twice in the file"));
        assertEquals(2, mApp.importCsv().expenses);
        assertEquals("Goa, New, Work", mApp.allTags());
        List<Object> before = mApp.everything();
        assertEquals(0, mApp.importCsv().expenses);
        assertEquals(before, mApp.everything());
        // Not even if the tags were deleted.
        for (Tag tag : mApp.tags().all()) mApp.tags().delete(tag.id);
        assertEquals(0, mApp.importCsv().expenses);
        assertEquals("", mApp.allTags());
    }

    /** As they were before tags existed, in an app that has some. */
    @Test
    public void filesOfOldVersions_bringNoTags_andNothingTwice() throws Exception {
        String[][] files = {{"v3", "37"}, {"v4", "38"}, {"v5", "30"}, {"v6", "36"}, {"v7", "36"},
            {"v10", "47"}, {"v12", "54"}};
        for (String[] file : files) {
            mApp.newPhone();
            mApp.fill();
            List<Object> tags = Arrays.asList(mApp.tags().all(), mApp.tags().allOfExpenses());
            mApp.writeResource("export-" + file[0] + ".csv");
            assertEquals(file[0], Integer.parseInt(file[1]), mApp.importCsv().expenses);
            assertEquals(file[0], tags,
                Arrays.asList(mApp.tags().all(), mApp.tags().allOfExpenses()));
            for (ImportRow row : Await.value(mApp.repository.getImportRows())) assertNull(row.tags);
            List<Object> before = mApp.everything();
            assertEquals(file[0], 0, mApp.importCsv().expenses);
            assertEquals(file[0], before, mApp.everything());
        }
    }

    @Test
    public void exportIntoAnEmptyApp_givesTheSameApp() throws Exception {
        Random random = new Random(13);
        String[] names = {"Goa", "work", "C#", "say \"hi\"", "\u0928\u092e\u0938\u094d\u0924\u0947",
            "\ud83c\udf55", "#\ufe0f\u20e3 key", "2026", "=1+1", "'x'", "a.b/c", "_", "Caf\u00e9",
            "cafe", "123456789012345678901234567890"};
        mApp.addGroup();
        List<Tag> tags = new ArrayList<>();
        for (int i = 0; i < names.length; i++) tags.add(new Tag(id(200 + i), names[i]));
        mApp.tags().insert(tags);
        List<Expense> expenses = new ArrayList<>();
        List<ExpenseTag> links = new ArrayList<>();
        for (int i = 0; i < 300; i++) {
            Expense expense = new Expense(id(1000 + i), GROUP, i % 7 == 0 ? "a, b" : "T" + i,
                NOW.minusDays(i), i);
            expenses.add(expense);
            for (Tag tag : tags) {
                if (random.nextInt(5) == 0) links.add(new ExpenseTag(expense.id, tag.id));
            }
        }
        mApp.dao().insertExpenses(expenses);
        mApp.tags().insertOfExpenses(links);
        List<String> before = namesOfAll(expenses);
        mApp.exportCsv();
        String file = mApp.read();
        mApp.newPhone();
        assertEquals(300, mApp.importCsv().expenses);
        assertEquals(before, namesOfAll(expenses));
        assertEquals(names.length, mApp.tags().all().size());
        mApp.exportCsv();
        assertEquals(file, mApp.read());
    }

    private List<String> namesOfAll(List<Expense> expenses) {
        List<String> names = new ArrayList<>();
        for (Expense expense : expenses) names.add(mApp.tagsOf(expense.id));
        return names;
    }

    /** The import refuses files of more than 20 million characters. */
    @Test
    public void fiftyThousandExpenses_canBeImportedAgain() throws Exception {
        List<Tag> tags = new ArrayList<>();
        for (int i = 0; i < 200; i++) tags.add(new Tag(id(i), "Tag of a long trip " + i));
        ExpenseGroup group = new ExpenseGroup(GROUP, "Trips", NOW);
        String note = new String(new char[100]).replace('\0', 'n');
        List<Expense> expenses = new ArrayList<>();
        List<ExpenseTag> links = new ArrayList<>();
        for (int i = 0; i < 50_000; i++) {
            expenses.add(new Expense(id(1000 + i), GROUP, "Dinner with friends", NOW.minusHours(i),
                123_456, BuiltInLabels.CATEGORIES.get(0).id, BuiltInLabels.TYPES.get(0).id, null, note));
            for (int j = 0; j < 3; j++) {
                links.add(new ExpenseTag(id(1000 + i), tags.get((i + j * 7) % 200).id));
            }
        }
        StringWriter out = new StringWriter();
        CsvBackup.write(out, Collections.singletonList(group), expenses, BuiltInLabels.CATEGORIES,
            BuiltInLabels.TYPES, Rates.NEW_APP, Tags.of(tags), links);
        System.out.println("50,000 expenses: " + out.getBuffer().length() + " characters");
        CsvBackup.Contents contents = CsvBackup.read(new StringReader(out.toString()));
        assertEquals(0, contents.unreadable);
        ImportPlan plan = ImportPlan.create(contents, new ImportPlan.AppData(Collections.emptyList(),
            Collections.emptyList(), BuiltInLabels.CATEGORIES, BuiltInLabels.TYPES,
            Collections.emptyList(), Rates.NEW_APP));
        assertEquals(50_000, plan.newExpenses.size());
        assertEquals(150_000, plan.newExpenseTags.size());
        assertEquals(200, plan.newTags().size());
        ImportPlan again = ImportPlan.create(contents, new ImportPlan.AppData(plan.newGroups,
            plan.newExpenses, BuiltInLabels.CATEGORIES, BuiltInLabels.TYPES, Collections.emptyList(),
            plan.rates, plan.newTags()));
        assertEquals(50_000, again.alreadyPresent);
        assertEquals(0, again.newExpenses.size() + again.newExpenseTags.size() + again.newTags().size());
    }
}
