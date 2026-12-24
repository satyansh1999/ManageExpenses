package androidsamples.java.ManageExpenses.data.backup;

import static androidsamples.java.ManageExpenses.testing.FilesWithTags.FUN;
import static androidsamples.java.ManageExpenses.testing.FilesWithTags.GOA;
import static androidsamples.java.ManageExpenses.testing.FilesWithTags.GROUP;
import static androidsamples.java.ManageExpenses.testing.FilesWithTags.NOW;
import static androidsamples.java.ManageExpenses.testing.FilesWithTags.PASSWORD;
import static androidsamples.java.ManageExpenses.testing.FilesWithTags.WORK;
import static androidsamples.java.ManageExpenses.testing.FilesWithTags.expenseId;
import static androidsamples.java.ManageExpenses.testing.FilesWithTags.id;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import androidsamples.java.ManageExpenses.data.model.Category;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.ExpenseGroup;
import androidsamples.java.ManageExpenses.data.model.ExpenseTag;
import androidsamples.java.ManageExpenses.data.model.RecurringRule;
import androidsamples.java.ManageExpenses.data.model.RuleTag;
import androidsamples.java.ManageExpenses.data.model.SavedSearch;
import androidsamples.java.ManageExpenses.data.model.SpendType;
import androidsamples.java.ManageExpenses.data.model.Tag;
import androidsamples.java.ManageExpenses.logic.money.Rates;
import androidsamples.java.ManageExpenses.logic.search.SearchContent;
import androidsamples.java.ManageExpenses.logic.search.SearchFilter;
import androidsamples.java.ManageExpenses.logic.time.Period;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.FilesWithTags;

/** Tags and saved searches in encrypted backups. */
@RunWith(AndroidJUnit4.class)
public class BackupTagsTest {
    private FilesWithTags mApp;

    @Before
    public void open() {
        mApp = new FilesWithTags();
    }

    @After
    public void close() {
        mApp.close();
    }

    private static SearchFilter withTags(UUID... ids) {
        return SearchFilter.ALL.withTags(new HashSet<>(Arrays.asList(ids)), false);
    }

    private String searchNames() {
        List<String> names = new ArrayList<>();
        for (SavedSearch search : mApp.searches()) names.add(search.name);
        return names.toString();
    }

    private SearchFilter search(int position) {
        return SearchContent.read(mApp.searches().get(position).content).filter;
    }

    private static UUID only(Collection<UUID> ids) {
        assertEquals(1, ids.size());
        return ids.iterator().next();
    }

    private void addRule(UUID id, Tag... tags) {
        mApp.database.recurringDao().insertRules(Collections.singletonList(new RecurringRule(id,
            "Rent", 100, null, null, null, null, RecurringRule.Unit.MONTH, 1,
            LocalDate.of(2027, 1, 1), null, LocalDate.of(2027, 1, 1), false, NOW, Rates.RUPEE)));
        for (Tag tag : tags) {
            mApp.tags().insertOfRules(Collections.singletonList(new RuleTag(id, tag.id)));
        }
    }

    // Example I

    @Test
    public void emptyApp_getsEverything() {
        mApp.fill();
        addRule(id(40), GOA, WORK);
        mApp.addSearch(id(51), "A second one", SearchFilter.ALL.withText("taxi"));
        List<Object> before = mApp.everything();
        mApp.backUp();
        assertEquals(before, mApp.everything());
        mApp.newPhone();
        assertEquals(6, mApp.restore().expenses);
        assertEquals(before, mApp.everything());
        assertEquals("[Trip, A second one]", searchNames());
        assertEquals("Goa, Work", mApp.tagsOf(1));
        assertEquals("in the trash", "Goa", mApp.tagsOf(6));
        assertEquals("Fun, Goa, Work", mApp.allTags());
    }

    @Test
    public void allExpensesAreThere_andGoaWasDeleted() {
        mApp.fill();
        mApp.backUp();
        mApp.tags().delete(GOA.id);
        mApp.tags().delete(FUN.id);
        List<Object> before = mApp.everything();
        assertEquals(6, mApp.restore().alreadyPresent);
        assertEquals("the search is there, so nothing needs Goa", before, mApp.everything());

        mApp.database.savedSearchDao().delete(id(50));
        mApp.restore();
        assertEquals("[Trip]", searchNames());
        assertEquals("Goa, Work", mApp.allTags());
        assertEquals(GOA.id, only(search(0).tagIds()));
        assertEquals(0, mApp.tags().countExpenses(GOA.id));
        assertEquals("Work", mApp.tagsOf(1));
    }

    @Test
    public void tagOfTheSameName_isUsed() {
        mApp.fill();
        mApp.backUp();
        mApp.newPhone();
        Tag own = new Tag(id(77), "GOA");
        mApp.dao().insertGroup(new ExpenseGroup(id(11), "Mine", NOW));
        mApp.dao().insertExpenses(Collections.singletonList(
            new Expense(id(30), id(11), "Own", NOW, 1)));
        mApp.tags().insert(Collections.singletonList(own));
        mApp.tags().insertOfExpenses(Collections.singletonList(new ExpenseTag(id(30), own.id)));
        mApp.restore();
        assertEquals("GOA, Work", mApp.allTags());
        for (int expense : new int[] {2, 5, 6}) assertEquals("GOA", mApp.tagsOf(expense));
        assertEquals("GOA, Work", mApp.tagsOf(1));
        assertEquals("", mApp.tagsOf(4));
        assertEquals("GOA", mApp.tagsOf(id(30)));
        assertEquals(own.id, only(search(0).tagIds()));
    }

    @Test
    public void searchWithTheSameName_getsANumber() {
        mApp.fill();
        mApp.backUp();
        mApp.newPhone();
        mApp.tags().insert(Collections.singletonList(WORK));
        mApp.addSearch(id(60), "TRIP", withTags(WORK.id));
        mApp.restore();
        assertEquals("[TRIP, Trip (2)]", searchNames());
        assertEquals(WORK.id, only(search(0).tagIds()));
        assertEquals(GOA.id, only(search(1).tagIds()));
        List<Object> before = mApp.everything();
        mApp.restore();
        assertEquals(before, mApp.everything());
    }

    // More about each kind

    @Test
    public void restoringTwice_addsNothing() {
        mApp.fill();
        addRule(id(40), GOA);
        mApp.backUp();
        mApp.newPhone();
        mApp.tags().insert(Collections.singletonList(new Tag(id(77), "goa")));
        mApp.restore();
        List<Object> before = mApp.everything();
        BackupResult again = mApp.restore();
        assertEquals(0, again.expenses + again.rules);
        assertEquals(6, again.alreadyPresent);
        assertEquals(before, mApp.everything());
    }

    @Test
    public void whatTheAppHas_keepsItsTags() {
        mApp.fill();
        addRule(id(40), GOA);
        mApp.dao().trashExpenses(Collections.singletonList(expenseId(4)), NOW.minusDays(1));
        mApp.link(4, FUN);
        mApp.backUp();
        // One was renamed, some were taken off, and two expenses went into the trash since.
        mApp.tags().update(new Tag(GOA.id, "Goa 2026"));
        mApp.tags().deleteOf(expenseId(1));
        mApp.tags().deleteOf(expenseId(2));
        mApp.link(2, FUN);
        mApp.tags().deleteOfRule(id(40));
        mApp.dao().trashExpenses(Arrays.asList(expenseId(1), expenseId(2)), NOW.minusDays(1));
        List<Object> links = Arrays.asList(
            mApp.tags().all(), mApp.tags().allOfExpenses(), mApp.tags().allOfRules());
        assertEquals("out of the trash", 2, mApp.restore().expenses);
        assertEquals(links, Arrays.asList(
            mApp.tags().all(), mApp.tags().allOfExpenses(), mApp.tags().allOfRules()));
        assertEquals("", mApp.tagsOf(1));
        assertEquals("Fun", mApp.tagsOf(2));
    }

    @Test
    public void newRule_bringsItsTags_andTheOnesItNeeds() {
        mApp.fill();
        addRule(id(40), FUN, WORK);
        mApp.backUp();
        mApp.database.recurringDao().deleteRule(id(40));
        mApp.tags().delete(FUN.id);
        assertEquals("Goa, Work", mApp.allTags());
        assertEquals(1, mApp.restore().rules);
        assertEquals("Fun, Goa, Work", mApp.allTags());
        assertEquals(new HashSet<>(Arrays.asList(FUN.id, WORK.id)),
            new HashSet<>(mApp.tags().ofRule(id(40))));
    }

    @Test
    public void searches_areTranslated() {
        Category car = new Category(id(70), "Car", "car", "red", null, 30);
        SpendType fee = new SpendType(id(71), "Fee", "blue", 7);
        UUID gone = id(99);
        mApp.fill();
        mApp.dao().insertCategory(car);
        mApp.dao().insertType(fee);
        SearchFilter filter = withTags(GOA.id, SearchFilter.NOT_SET, gone).withText("x")
            .withPeriod(Period.THIS_MONTH).withCategories(Collections.singleton(car.id))
            .withTypes(new HashSet<>(Arrays.asList(fee.id, SearchFilter.NOT_SET)))
            .withGroups(new HashSet<>(Arrays.asList(GROUP, gone)))
            .withAmounts(100_000L, null, "INR");
        mApp.addSearch(id(51), "All of it", filter);
        mApp.backUp();

        mApp.newPhone();
        mApp.dao().insertCategory(new Category(id(80), "car", "car", "red", null, 30));
        mApp.dao().insertType(new SpendType(id(81), "FEE", "blue", 7));
        mApp.dao().insertGroup(new ExpenseGroup(id(82), "Trips", NOW));
        mApp.tags().insert(Collections.singletonList(new Tag(id(83), "goa")));
        mApp.restore();
        SearchFilter restored = search(1);
        assertEquals(withTags(id(83), SearchFilter.NOT_SET, gone).withText("x")
            .withPeriod(Period.THIS_MONTH).withCategories(Collections.singleton(id(80)))
            .withTypes(new HashSet<>(Arrays.asList(id(81), SearchFilter.NOT_SET)))
            .withGroups(new HashSet<>(Arrays.asList(id(82), gone)))
            .withAmounts(100_000L, null, "INR"), restored);
        assertEquals("[Trip, All of it]", searchNames());
    }

    @Test
    public void sameNameAndContent_countsAsPresent() {
        mApp.fill();
        mApp.backUp();
        mApp.newPhone();
        // Another id, another spelling, and a tag that is matched by name.
        mApp.tags().insert(Collections.singletonList(new Tag(id(77), "goa")));
        mApp.addSearch(id(60), "trip", withTags(id(77)));
        mApp.restore();
        assertEquals("[trip]", searchNames());
        assertEquals(id(60), mApp.searches().get(0).id);
    }

    @Test
    public void searches_goToTheEnd_andMoreThanFiftyAreKept() {
        for (int i = 0; i < 40; i++) {
            mApp.addSearch(id(100 + i), "S" + i, SearchFilter.ALL.withText("s" + i));
        }
        mApp.backUp();
        mApp.newPhone();
        for (int i = 0; i < 40; i++) {
            mApp.addSearch(id(200 + i), "T" + i, SearchFilter.ALL.withText("t" + i));
        }
        mApp.restore();
        assertEquals(80, mApp.searches().size());
        for (int i = 0; i < 40; i++) {
            assertEquals("T" + i, mApp.searches().get(i).name);
            assertEquals("S" + i, mApp.searches().get(40 + i).name);
        }
    }

    @Test
    public void numberOfALongName_fits() {
        String fifty = "12345678901234567890123456789012345678901234567890";
        mApp.addSearch(id(50), fifty, SearchFilter.ALL.withText("a"));
        mApp.backUp();
        mApp.newPhone();
        mApp.addSearch(id(60), fifty, SearchFilter.ALL.withText("b"));
        mApp.addSearch(id(61), fifty.substring(0, 46) + " (2)", SearchFilter.ALL.withText("c"));
        mApp.restore();
        assertEquals(fifty.substring(0, 46) + " (3)", mApp.searches().get(2).name);
    }

    // The file

    private String decrypted() throws IOException {
        try (BackupCrypto.Verified backup =
                 BackupCrypto.open(() -> Files.newInputStream(mApp.file.toPath()), PASSWORD);
             ZipInputStream zip = new ZipInputStream(backup.content())) {
            assertEquals(BackupContent.DATA_FILE, zip.getNextEntry().getName());
            return new String(zip.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private void writeData(String json) throws IOException {
        try (OutputStream out = Files.newOutputStream(mApp.file.toPath());
             BackupCrypto.Writer encrypted = BackupCrypto.encrypt(
                 out, PASSWORD, 1_000, 1024, new byte[16], new byte[7])) {
            ZipOutputStream zip = new ZipOutputStream(encrypted);
            zip.putNextEntry(new ZipEntry(BackupContent.DATA_FILE));
            zip.write(json.getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
            zip.finish();
            encrypted.finish();
        }
    }

    /** Older versions refuse a higher format, and skip lists that they do not know. */
    @Test
    public void format_isNotRaised() throws IOException {
        mApp.fill();
        mApp.backUp();
        String data = decrypted();
        assertTrue(data.startsWith("{\"format\":1,"));
        assertTrue(data, data.contains("\"tags\":[{\"id\":"));
        assertTrue(data.contains("\"expenseTags\":[{\"expense\":"));
        assertTrue(data.contains("\"searches\":[{\"id\":\"" + id(50) + "\",\"name\":\"Trip\","));
    }

    @Test
    public void backupWithoutTags_restoresAsBefore() throws IOException {
        mApp.fill();
        mApp.backUp();
        String data = decrypted();
        String old = data.replaceAll(
            ",\"(tags|expenseTags|ruleTags|searches)\":\\[(\\{(\"([^\"\\\\]|\\\\.)*\"|[^}\"])*\\},?)*\\]",
            "");
        assertFalse(old, old.contains("ags\"") || old.contains("searches"));
        writeData(old);
        mApp.newPhone();
        mApp.tags().insert(Collections.singletonList(WORK));
        assertEquals(6, mApp.restore().expenses);
        assertEquals("Work", mApp.allTags());
        assertTrue(mApp.tags().allOfExpenses().isEmpty());
        assertTrue(mApp.searches().isEmpty());
        assertEquals(6, mApp.restore().alreadyPresent);
    }

    @Test
    public void backupsOfOldVersions_bringNoTags_andNothingTwice() throws IOException {
        for (String version : new String[] {"v7", "v10", "v11", "v12"}) {
            mApp.newPhone();
            mApp.fill();
            List<Object> before = Arrays.asList(
                mApp.tags().all(), mApp.tags().allOfExpenses(), mApp.searches());
            mApp.writeResource("backup-" + version + ".mebackup");
            char[] password = "invented password".toCharArray();
            assertTrue(version, mApp.restore(password).expenses > 0);
            assertEquals(version, before, Arrays.asList(
                mApp.tags().all(), mApp.tags().allOfExpenses(), mApp.searches()));
            List<Object> after = mApp.everything();
            assertEquals(version, 0, mApp.restore(password).expenses);
            assertEquals(version, after, mApp.everything());
        }
    }

    // Strange content

    private static final String EXPENSE = "{\"format\":1,\"groups\":[{\"id\":\"" + id(10)
        + "\",\"name\":\"Food\",\"created\":\"2026-03-01 08:00:00\",\"kind\":\"CUSTOM\"}],"
        + "\"expenses\":[{\"id\":\"" + id(21) + "\",\"group\":\"" + id(10) + "\",\"title\":\"Tea\","
        + "\"date\":\"2026-03-01 08:00:00\",\"amount\":5}]";

    private static String tag(UUID id, String name) {
        return "{\"id\":\"" + id + "\",\"name\":" + name + "}";
    }

    private static String link(UUID expense, UUID tag) {
        return "{\"expense\":\"" + expense + "\",\"tag\":\"" + tag + "\"}";
    }

    private void restoreOnNewPhone(String more) throws IOException {
        mApp.newPhone();
        writeData(EXPENSE + more + "}");
        assertEquals(more, 1, mApp.restore().expenses);
    }

    @Test
    public void strangeTags_areIgnored() throws IOException {
        String goodTags = ",\"tags\":[" + tag(id(1), "\"Goa\"") + "]";
        String goodLink = link(id(21), id(1));
        // Before the expenses are known, twice, of an unknown expense, and to an unknown tag.
        restoreOnNewPhone(",\"expenseTags\":[" + goodLink + "," + goodLink + ","
            + link(id(88), id(1)) + "," + link(id(21), id(88)) + "],\"ruleTags\":[{\"rule\":\""
            + id(88) + "\",\"tag\":\"" + id(1) + "\"}]" + goodTags);
        assertEquals("Goa", mApp.tagsOf(1));

        // Two of the same name, one twice, too long ones, and names that are none.
        restoreOnNewPhone(",\"tags\":[" + tag(id(1), "\"Goa\"") + "," + tag(id(2), "\" #GOA \"")
            + "," + tag(id(1), "\"Other\"") + "," + tag(id(3), "\"\"") + "," + tag(id(4), "\"a,b;c\"")
            + "," + tag(id(5), "\"1234567890123456789012345678901234567890\"") + "],\"expenseTags\":["
            + goodLink + "," + link(id(21), id(2)) + "," + link(id(21), id(3)) + ","
            + link(id(21), id(4)) + "," + link(id(21), id(5)) + "]");
        assertEquals("123456789012345678901234567890, a b c, Goa", mApp.tagsOf(1));
        assertEquals("123456789012345678901234567890, a b c, Goa", mApp.allTags());

        for (String value : new String[] {"5", "true", "null", "\"x\"", "{}", "[]", "[[]]", "{\"a\":[1]}",
            "[null]", "[5,\"x\",{}]", "[{\"id\":5,\"name\":[]}]", "[{\"id\":\"x\",\"name\":\"y\"}]"}) {
            for (String list : new String[] {"tags", "expenseTags", "ruleTags", "searches"}) {
                restoreOnNewPhone(",\"" + list + "\":" + value);
                assertEquals("", mApp.allTags());
                assertTrue(mApp.searches().isEmpty());
            }
            restoreOnNewPhone(goodTags + ",\"expenseTags\":[{\"expense\":" + value + ",\"tag\":"
                + value + "}," + goodLink + "],\"searches\":[{\"id\":" + value + ",\"name\":\"n\","
                + "\"content\":\"{}\"},{\"id\":\"" + id(50) + "\",\"name\":\"n\",\"content\":[1]}]");
            assertEquals(value, "Goa", mApp.tagsOf(1));
            assertTrue(mApp.searches().isEmpty());
        }
        for (String value : new String[] {"5", "true", "null", "{}", "[]"}) {
            restoreOnNewPhone(",\"tags\":[" + tag(id(1), value) + "],\"expenseTags\":[" + goodLink + "]");
            assertEquals(value, "", mApp.tagsOf(1));
        }
    }

    @Test
    public void damagedSearch_isKept_andDoesNotStopTheOthers() throws IOException {
        restoreOnNewPhone(",\"searches\":["
            + "{\"id\":\"" + id(50) + "\",\"name\":\"Broken\",\"content\":\"{\\\"text\"},"
            + "{\"id\":\"" + id(51) + "\",\"name\":\"  Two \\n words\",\"content\":"
            + "\"{\\\"text\\\":\\\"x\\\",\\\"later\\\":{\\\"a\\\":1}}\"},"
            + "{\"id\":\"" + id(51) + "\",\"name\":\"Same id\",\"content\":\"{}\"},"
            + "{\"id\":\"" + id(52) + "\",\"name\":\"  \",\"content\":\"{}\"}]");
        assertEquals("[Broken, Two words]", searchNames());
        assertTrue(SearchContent.read(mApp.searches().get(0).content).isDamaged);
        assertEquals("x", search(1).text());
        assertTrue("what a later version has written stays",
            mApp.searches().get(1).content.contains("later"));
    }

    /** Lists would fail with a row of more than 2 MB. */
    @Test
    public void thousandsOfTagsOnOneExpense_doNotMakeTheAppUnusable() throws IOException {
        StringBuilder tags = new StringBuilder();
        StringBuilder links = new StringBuilder();
        for (int i = 0; i < 60_000; i++) {
            tags.append(i == 0 ? "" : ",").append(tag(id(1000 + i), "\"t" + i + "\""));
            links.append(i == 0 ? "" : ",").append(link(id(21), id(1000 + i)));
        }
        restoreOnNewPhone(",\"tags\":[" + tags + "],\"expenseTags\":[" + links + "]");
        assertEquals(FileTags.MAX_PER_EXPENSE, mApp.tags().of(id(21)).size());
        assertEquals(1, Await.value(mApp.repository.getExpenses(id(10))).size());
    }
}
