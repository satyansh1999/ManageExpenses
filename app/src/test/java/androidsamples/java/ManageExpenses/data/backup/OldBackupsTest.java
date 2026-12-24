package androidsamples.java.ManageExpenses.data.backup;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.net.Uri;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

import androidsamples.java.ManageExpenses.data.database.BuiltInLabels;
import androidsamples.java.ManageExpenses.data.database.ExpenseDao;
import androidsamples.java.ManageExpenses.data.database.ExpenseDatabase;
import androidsamples.java.ManageExpenses.data.model.Category;
import androidsamples.java.ManageExpenses.data.model.CurrencyRate;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.ExpenseGroup;
import androidsamples.java.ManageExpenses.data.model.ExpensePhoto;
import androidsamples.java.ManageExpenses.data.model.ExpenseTag;
import androidsamples.java.ManageExpenses.data.model.RecurringOccurrence;
import androidsamples.java.ManageExpenses.data.model.RecurringRule;
import androidsamples.java.ManageExpenses.data.model.RuleTag;
import androidsamples.java.ManageExpenses.data.model.SavedSearch;
import androidsamples.java.ManageExpenses.data.model.SpendType;
import androidsamples.java.ManageExpenses.data.model.Tag;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.logic.money.Rates;
import androidsamples.java.ManageExpenses.logic.search.SearchContent;
import androidsamples.java.ManageExpenses.logic.search.SearchFilter;
import androidsamples.java.ManageExpenses.logic.search.SortOrder;
import androidsamples.java.ManageExpenses.logic.time.Period;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.ui.theme.ColourTheme;
import androidsamples.java.ManageExpenses.ui.theme.ThemePrefs;

/**
 * Promise to the user: encrypted backups made by old versions can always be restored. Never change
 * the files in {@code src/test/resources}; if one of these tests fails, the restore is wrong.
 *
 * <p>{@code backup-v7.mebackup} was written by the code of v7.1.0 and {@code backup-v10.mebackup} by
 * that of v10.0.0, whose format is the same as in v8 and v9. {@code backup-v11.mebackup}, by that of
 * v11.0.0, also has settings. The data is invented: {@link #contentOfV7}, {@link #contentOfV10},
 * {@link #contentOfV11} and {@link #SETTINGS_OF_V11} have all of it.
 *
 * <p>{@code backup-v12.mebackup} was written by the code of v12.0.0, and so was what is new in it:
 * a method that is no longer here stored {@link #withCurrencies} and an expense of 100 dollars with
 * one photo, split that and added two others with {@code saveRows}, moved and deleted a part, stored
 * {@link #SETTINGS_OF_V12} and called {@code createBackup}. {@link #contentOfV12} has the result.
 *
 * <p>{@code backup-v13.mebackup} was made by the code of v13.0.0 in the same way, with tags on all that
 * can have them, and two saved searches: {@link #contentOfV13}, {@link #TAGS}, {@link #TAGS_OF_EXPENSES},
 * {@link #TAGS_OF_RULES} and {@link #searchesOfV13}.
 */
@RunWith(AndroidJUnit4.class)
public class OldBackupsTest {
    private static final char[] PASSWORD = "invented password".toCharArray();
    private static final LocalDateTime MADE = LocalDateTime.of(2026, 3, 15, 12, 0);
    private static final String[] SETTINGS_FILES = {ThemePrefs.FILE, AutoBackup.PREFS_NAME};

    private final Context mContext = ApplicationProvider.getApplicationContext();
    private ExpenseDatabase mDatabase;
    private ExpenseRepository mRepository;

    @Before
    public void open() {
        Await.startOfApp(mContext);
        mDatabase = ExpenseDatabase.builder(mContext, null).allowMainThreadQueries().build();
        mRepository = new ExpenseRepository(mContext, mDatabase, () -> MADE);
    }

    @After
    public void close() {
        mDatabase.close();
    }

    @Test
    public void v7() throws IOException {
        check("backup-v7.mebackup", contentOfV7(), Rates.NEW_APP);
    }

    @Test
    public void v10() throws IOException {
        check("backup-v10.mebackup", contentOfV10(), RATES);
    }

    @Test
    public void v11() throws IOException {
        checkWithSettings("backup-v11.mebackup", contentOfV11(), SETTINGS_OF_V11);
    }

    /** With the links between parts, also of one in the trash and one in another group. */
    @Test
    public void v12() throws IOException {
        checkWithSettings("backup-v12.mebackup", contentOfV12(), SETTINGS_OF_V12);
        assertEquals(3, mDatabase.expenseDao().allExpenses().stream()
            .filter(e -> SPLIT.equals(e.splitId)).count());
    }

    /** With tags, also in the trash and of recurring expenses, one unused tag, and saved searches. */
    @Test
    public void v13() throws IOException {
        checkWithSettings("backup-v13.mebackup", contentOfV13(), SETTINGS_OF_V13);
        assertSame(TAGS, mDatabase.tagDao().all());
        assertSame(TAGS_OF_EXPENSES, mDatabase.tagDao().allOfExpenses());
        assertSame(TAGS_OF_RULES, mDatabase.tagDao().allOfRules());
        List<SavedSearch> searches = mDatabase.savedSearchDao().all();
        assertEquals(2, searches.size());
        for (int i = 0; i < searches.size(); i++) {
            SavedSearch expected = searchesOfV13().get(i);
            assertEquals(expected.id, searches.get(i).id);
            assertEquals(expected.name, searches.get(i).name);
            // A later version may write the same search in another way.
            SearchContent content = SearchContent.read(searches.get(i).content);
            assertFalse(content.isDamaged);
            assertEquals(SearchContent.read(expected.content), content);
        }
    }

    /** Also brings the settings to a phone where nothing was set. */
    private void checkWithSettings(String name, Content expected,
                                   Map<String, Object> expectedSettings) throws IOException {
        for (String prefs : SettingsBackup.LEFT_OUT.keySet()) {
            mContext.getSharedPreferences(prefs, Context.MODE_PRIVATE).edit().clear().commit();
        }
        File file = fileOf(name);
        BackupResult result = restore(file);
        assertTrue(result.settingsTakenOver);
        assertRestored(expected, RATES, result);
        Map<String, Object> stored = new TreeMap<>();
        for (String prefs : SETTINGS_FILES) {
            stored.putAll(mContext.getSharedPreferences(prefs, Context.MODE_PRIVATE).getAll());
        }
        // A later version may store more, but these stay what they were.
        expectedSettings.forEach((key, value) -> assertEquals(key, value, stored.get(key)));

        List<Object> settings = settings();
        BackupResult again = restore(file);
        assertFalse(again.settingsTakenOver);
        assertEquals(0, again.expenses + again.photos + again.rules);
        assertEquals(expected.expenses.size(), again.alreadyPresent);
        assertRestored(expected, RATES, result);
        assertEquals(settings, settings());
    }

    /** Everything is there afterwards, and no setting has changed. */
    private void check(String name, Content expected, Rates rates) throws IOException {
        // One that is set and one that is not.
        ThemePrefs.setColourTheme(mContext, ColourTheme.NORD);
        List<Object> settings = settings();
        File file = fileOf(name);
        BackupResult result = restore(file);
        assertFalse(result.settingsTakenOver);
        assertEquals(settings, settings());
        assertRestored(expected, rates, result);

        BackupResult again = restore(file);
        assertEquals(0, again.expenses + again.photos + again.rules);
        assertEquals(expected.expenses.size(), again.alreadyPresent);
        assertEquals(settings, settings());
    }

    private File fileOf(String resource) throws IOException {
        File file = new File(mContext.getCacheDir(), resource);
        try (InputStream in = getClass().getClassLoader().getResourceAsStream(resource)) {
            Files.write(file.toPath(), in.readAllBytes());
        }
        return file;
    }

    /** The app, which was empty before, has all of it and nothing else. */
    private void assertRestored(Content expected, Rates rates, BackupResult result)
        throws IOException {
        assertEquals(expected.expenses.size(), result.expenses);
        assertEquals(expected.photos.size(), result.photos);
        assertEquals(expected.rules.size(), result.rules);
        ExpenseDao dao = mDatabase.expenseDao();
        List<SpendType> types = new ArrayList<>(BuiltInLabels.TYPES);
        types.add(new SpendType(expected.type.id, expected.type.name, expected.type.colour,
            BuiltInLabels.TYPES.size()));
        assertEquals(types, dao.allTypes());
        Category own = expected.category;
        List<Category> categories = new ArrayList<>(BuiltInLabels.CATEGORIES);
        categories.add(new Category(own.id, own.name, own.icon, own.colour, own.usualTypeId,
            BuiltInLabels.CATEGORIES.size()));
        assertEquals(categories, dao.allCategories());
        assertSame(expected.groups, dao.allGroupsAndTrash());
        assertSame(expected.expenses, dao.allExpensesAndTrash());
        assertSame(expected.photos, mDatabase.photoDao().all());
        assertSame(expected.rules, mDatabase.recurringDao().allRules());
        assertEquals(Collections.singletonList(expected.occurrence),
            mDatabase.recurringDao().allOccurrences());
        assertEquals(rates, mDatabase.currencyDao().rates());
        for (ExpensePhoto photo : expected.photos) {
            assertArrayEquals(expected.picture(photo),
                Files.readAllBytes(mRepository.photos().file(photo.id).toPath()));
        }
    }

    private BackupResult restore(File file) {
        BackupResult result = Await.result(
            c -> mRepository.restoreBackup(Uri.fromFile(file), PASSWORD, c));
        assertNull(result.error);
        return result;
    }

    /** All that a restore could change, apart from the copy of the currency. */
    private List<Object> settings() {
        List<Object> all = new ArrayList<>();
        for (String name : SETTINGS_FILES) {
            Map<String, Object> values = new TreeMap<>(
                mContext.getSharedPreferences(name, Context.MODE_PRIVATE).getAll());
            values.remove("currency");
            all.add(values);
        }
        return all;
    }

    /** In any order. */
    private static void assertSame(List<?> expected, List<?> actual) {
        assertEquals(expected.size(), actual.size());
        assertEquals(new HashSet<>(expected), new HashSet<>(actual));
    }

    private static UUID id(int version, int number) {
        return UUID.fromString(String.format("0000%04d-0000-4000-8000-%012d", version, number));
    }

    /** What is in the backup of a version, with every kind of thing that it can have. */
    private static final class Content {
        final SpendType type;
        final Category category;
        final List<ExpenseGroup> groups = new ArrayList<>();
        final List<Expense> expenses = new ArrayList<>();
        final List<ExpensePhoto> photos = new ArrayList<>();
        final List<RecurringRule> rules = new ArrayList<>();
        final RecurringOccurrence occurrence;
        /** The photos that are copies, and of which one. */
        final Map<UUID, UUID> copies = new HashMap<>();

        Content(int version) {
            LocalDateTime day = LocalDateTime.of(2026, 3, 1, 8, 30);
            LocalDateTime trashed = LocalDateTime.of(2026, 3, 14, 9, 0);
            type = new SpendType(id(version, 1), "Hobby", "blue", 7);
            category = new Category(id(version, 2), "Pottery \u20ac", "home", "red", type.id, 30);
            groups.add(new ExpenseGroup(id(version, 10), "Mar 2026", day, ExpenseGroup.Kind.MONTH,
                YearMonth.of(2026, 3), null, null, null));
            groups.add(new ExpenseGroup(id(version, 11), "Lake trip", day.plusHours(1),
                ExpenseGroup.Kind.CUSTOM, null, LocalDate.of(2026, 2, 1), LocalDate.of(2026, 2, 9),
                null));
            groups.add(new ExpenseGroup(id(version, 12), "Old things", day.plusHours(2),
                ExpenseGroup.Kind.CUSTOM, null, null, null, trashed));
            UUID food = BuiltInLabels.CATEGORIES.get(0).id;
            UUID need = BuiltInLabels.TYPES.get(0).id;
            add(id(version, 20), 0, "Clay \"fine\"", day, 125_050, category.id, type.id, null,
                "for the bowls\nand cups \ud83c\udffa");
            add(id(version, 21), 0, "Clay sent back", day.plusDays(1), -25_050, category.id, null, null,
                null);
            add(id(version, 22), 0, "Bread", day.plusDays(2), 4_000, food, need, trashed, null);
            add(id(version, 23), 1, "Boat", day.minusDays(25), 90_000, null, type.id, null, null);
            add(id(version, 24), 2, "Lamp", day, 7_700, null, null, null, null);
            add(id(version, 25), 1, "Cabin", day.minusDays(28), 300_000, null, need, null, "two nights");
            photos.add(new ExpensePhoto(id(version, 30), id(version, 20), 0));
            photos.add(new ExpensePhoto(id(version, 31), id(version, 23), 0));
            rules.add(new RecurringRule(id(version, 40), "Cabin", 300_000, null, need, "two nights",
                groups.get(1).id, RecurringRule.Unit.MONTH, 1, LocalDate.of(2026, 2, 1),
                LocalDate.of(2026, 2, 28), LocalDate.of(2026, 2, 1), false, day, Rates.RUPEE));
            rules.add(new RecurringRule(id(version, 41), "Course", 50_000, category.id, null, null, null,
                RecurringRule.Unit.WEEK, 2, LocalDate.of(2026, 1, 5), null, LocalDate.of(2026, 1, 5),
                true, day, Rates.RUPEE));
            occurrence = new RecurringOccurrence(
                rules.get(0).id, LocalDate.of(2026, 2, 1), id(version, 25));
        }

        private void add(UUID id, int group, String title, LocalDateTime date, long amount,
                         UUID category, UUID type, LocalDateTime trashedAt, String note) {
            expenses.add(new Expense(id, groups.get(group).id, title, date, amount, category, type,
                trashedAt, note));
        }

        /** The bytes that stand for a picture. */
        byte[] picture(ExpensePhoto photo) {
            return bytesOf(copies.getOrDefault(photo.id, photo.id));
        }

        /** Gives an expense a copy of a receipt, with the id that the app chooses for it. */
        private void addCopy(UUID receipt, UUID expense, int position) {
            UUID copy = UUID.nameUUIDFromBytes(
                (expense + "/" + receipt).getBytes(StandardCharsets.UTF_8));
            photos.add(new ExpensePhoto(copy, expense, position));
            copies.put(copy, receipt);
        }
    }

    private static byte[] bytesOf(UUID photo) {
        return photo.toString().getBytes(StandardCharsets.US_ASCII);
    }

    private static Content contentOfV7() {
        return new Content(7);
    }

    private static final Rates RATES = Rates.of(Arrays.asList(
        new CurrencyRate("INR", "1", true), new CurrencyRate("USD", "84.5", false),
        new CurrencyRate("EUR", "91.25", false)));

    /** Also has other currencies. */
    private static Content contentOfV10() {
        return withCurrencies(10);
    }

    /** The same kinds of things as in v10. */
    private static Content contentOfV11() {
        return withCurrencies(11);
    }

    private static final UUID SPLIT = id(12, 60);

    /**
     * Also has an expense of 100 dollars, at another rate than the latest one, that was split into
     * four: the first two have the receipt, the third one is in the trash with it and a photo of its
     * own, the fourth one was moved. Two ordinary expenses share another receipt.
     */
    private static Content contentOfV12() {
        Content content = withCurrencies(12);
        UUID month = content.groups.get(0).id;
        UUID trip = content.groups.get(1).id;
        UUID food = BuiltInLabels.CATEGORIES.get(0).id;
        UUID need = BuiltInLabels.TYPES.get(0).id;
        LocalDateTime day = LocalDateTime.of(2026, 2, 6, 19, 30);
        content.expenses.add(new Expense(id(12, 28), trip, "Harbour tour", day, 5_000,
            content.category.id, null, null, "all of us", "USD", "83.25", "INR", 416_250, SPLIT));
        content.expenses.add(new Expense(id(12, 29), trip, "Dinner on board", day.plusSeconds(1),
            2_560, food, need, null, "with\ncoffee", "USD", "83.25", "INR", 213_120, SPLIT));
        content.expenses.add(new Expense(id(12, 50), trip, "Tips", day.plusSeconds(2), 1_440, null,
            null, MADE, null, "USD", "83.25", "INR", 119_880, SPLIT));
        content.expenses.add(new Expense(id(12, 51), month, "Postcards", day.plusSeconds(3), 1_000,
            null, content.type.id, null, null, "USD", "83.25", "INR", 83_250, SPLIT));
        content.photos.add(new ExpensePhoto(id(12, 32), id(12, 28), 0));
        content.addCopy(id(12, 32), id(12, 29), 0);
        content.photos.add(new ExpensePhoto(id(12, 33), id(12, 50), 0));
        content.addCopy(id(12, 32), id(12, 50), 1);

        LocalDateTime later = LocalDateTime.of(2026, 3, 8, 11, 0);
        content.expenses.add(new Expense(id(12, 52), month, "Rice", later, 12_000, food, need, null,
            null));
        content.expenses.add(new Expense(id(12, 53), month, "Soap", later.plusSeconds(1), 4_500,
            null, null, null, null));
        content.addCopy(id(12, 34), id(12, 52), 0);
        content.addCopy(id(12, 34), id(12, 53), 0);
        return content;
    }

    /** Also has an expense of 100 dollars that was split into two. */
    private static Content contentOfV13() {
        Content content = withCurrencies(13);
        UUID trip = content.groups.get(1).id;
        LocalDateTime day = LocalDateTime.of(2026, 2, 6, 19, 30);
        content.expenses.add(new Expense(id(13, 28), trip, "Harbour tour", day, 6_000,
            content.category.id, null, null, null, "USD", "83.25", "INR", 499_500, id(13, 60)));
        content.expenses.add(new Expense(id(13, 29), trip, "Dinner on board", day.plusSeconds(1),
            4_000, null, null, null, null, "USD", "83.25", "INR", 333_000, id(13, 60)));
        return content;
    }

    private static final List<Tag> TAGS = Arrays.asList(new Tag(id(13, 70), "Goa 2026"),
        new Tag(id(13, 71), "Caf\u00e9"), new Tag(id(13, 72), "exactly thirty characters long"),
        new Tag(id(13, 73), "Unused \ud83c\udf55"));

    /** Among them one in the trash (22), one in a group in the trash (24), and both parts. */
    private static final List<ExpenseTag> TAGS_OF_EXPENSES = Arrays.asList(
        tagged(20, 70), tagged(20, 71), tagged(20, 72), tagged(22, 71), tagged(24, 72),
        tagged(25, 70), tagged(26, 70), tagged(28, 70), tagged(29, 70), tagged(29, 71));

    /** One that has ended, and one that is paused. */
    private static final List<RuleTag> TAGS_OF_RULES = Arrays.asList(
        new RuleTag(id(13, 40), id(13, 70)), new RuleTag(id(13, 41), id(13, 71)),
        new RuleTag(id(13, 41), id(13, 72)));

    private static ExpenseTag tagged(int expense, int tag) {
        return new ExpenseTag(id(13, expense), id(13, tag));
    }

    /** In the order of the user. */
    private static List<SavedSearch> searchesOfV13() {
        return Arrays.asList(
            new SavedSearch(id(13, 81), "Goa this month", 0, SearchContent.write(
                goaThisMonth(), SortOrder.LARGEST_FIRST)),
            new SavedSearch(id(13, 80), "All else, \"2026\"", 1, SearchContent.write(SearchFilter.ALL
                .withText("caf\u00e9").withDates(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31))
                .withTypes(Arrays.asList(id(13, 1), SearchFilter.NOT_SET))
                .withCurrencies(Arrays.asList("INR", "USD"))
                .withTags(Arrays.asList(id(13, 71), SearchFilter.NOT_SET), false),
                SortOrder.NEWEST_FIRST)));
    }

    private static SearchFilter goaThisMonth() {
        return SearchFilter.ALL.withPeriod(Period.THIS_MONTH).withAmounts(100_000L, null, "INR")
            .withGroups(Collections.singleton(id(13, 11)))
            .withCategories(Collections.singleton(id(13, 2)))
            .withTags(Arrays.asList(id(13, 70), id(13, 71)), true);
    }

    private static final Map<String, Object> SETTINGS_OF_V11 = settingsOf(11);
    private static final Map<String, Object> SETTINGS_OF_V12 = settingsOf(12);
    private static final Map<String, Object> SETTINGS_OF_V13 = settingsOf(13);

    /** As the app stores them: with its own category and two of its groups. */
    private static Map<String, Object> settingsOf(int version) {
        return Map.ofEntries(
            Map.entry("mode", "dark"),
            Map.entry("colour_theme", "dracula"),
            Map.entry("home_total", "since"),
            Map.entry("home_total_from", "2026-01-15"),
            Map.entry("insights_sections", "types,estimate,months"),
            Map.entry("insights_span", "dates"),
            Map.entry("insights_from", "2025-10-01"),
            Map.entry("insights_until", "2026-03-31"),
            Map.entry("insights_categories", id(version, 2) + "," + SearchFilter.NOT_SET),
            Map.entry("insights_combined", true),
            Map.entry("insights_shares", true),
            Map.entry("insights_week_span", "all"),
            Map.entry("insights_without_recurring", true),
            Map.entry("insights_biggest_without_recurring", false),
            Map.entry("insights_grid_span", "dates"),
            Map.entry("insights_grid_from", "2026-02-01"),
            Map.entry("insights_grid_until", "2026-02-28"),
            Map.entry("insights_grid_without_recurring", false),
            Map.entry("insights_no_spend_without_recurring", false),
            Map.entry("compare_groups", id(version, 10) + "," + id(version, 11)),
            Map.entry("compare_view", "categories"),
            Map.entry("frequency", "weekly"),
            Map.entry("keep", 10));
    }

    private static Content withCurrencies(int version) {
        Content content = new Content(version);
        UUID trip = content.groups.get(1).id;
        LocalDateTime day = LocalDateTime.of(2026, 2, 5, 10, 0);
        content.expenses.add(new Expense(id(version, 26), trip, "Map", day, 1_200, null, null, null,
            null, "USD", "84.5", "INR", 101_400));
        content.expenses.add(new Expense(id(version, 27), trip, "Cheese", day, 800, null, null, null,
            null, "EUR", "90", "INR", 72_000));
        content.rules.add(new RecurringRule(id(version, 42), "Web space", 600, null, null, null, null,
            RecurringRule.Unit.YEAR, 1, LocalDate.of(2026, 1, 1), null, LocalDate.of(2026, 1, 1),
            true, MADE, "USD"));
        return content;
    }
}
