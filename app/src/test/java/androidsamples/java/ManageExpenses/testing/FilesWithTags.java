package androidsamples.java.ManageExpenses.testing;

import android.content.Context;
import android.net.Uri;

import androidx.annotation.NonNull;
import androidx.test.core.app.ApplicationProvider;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

import androidsamples.java.ManageExpenses.data.backup.BackupResult;
import androidsamples.java.ManageExpenses.data.database.ExpenseDao;
import androidsamples.java.ManageExpenses.data.database.ExpenseDatabase;
import androidsamples.java.ManageExpenses.data.database.TagDao;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.ExpenseGroup;
import androidsamples.java.ManageExpenses.data.model.ExpenseTag;
import androidsamples.java.ManageExpenses.data.model.SavedSearch;
import androidsamples.java.ManageExpenses.data.model.Tag;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.logic.search.SearchContent;
import androidsamples.java.ManageExpenses.logic.search.SearchFilter;
import androidsamples.java.ManageExpenses.logic.search.SortOrder;
import androidsamples.java.ManageExpenses.logic.tags.Tags;

/** An app with tags and saved searches, for the tests of files. Has the examples of the plan. */
public final class FilesWithTags {
    public static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 24, 12, 0);
    public static final char[] PASSWORD = "invented".toCharArray();
    public static final Tag GOA = new Tag(id(1), "Goa");
    public static final Tag WORK = new Tag(id(2), "Work");
    public static final Tag FUN = new Tag(id(3), "Fun");
    public static final UUID GROUP = id(10);
    public static final String[] TITLES = {"Flight", "Hotel", "Taxi", "Lunch", "Dinner", "Souvenir"};

    public final Context context = ApplicationProvider.getApplicationContext();
    public final File file = new File(context.getCacheDir(), "tags.file");
    public ExpenseDatabase database;
    public ExpenseRepository repository;

    public FilesWithTags() {
        Await.startOfApp(context);
        newPhone();
    }

    public static UUID id(int number) {
        return new UUID(0x4000, 0x8000_0000_0000_0000L + number);
    }

    /** @param number 1 for E1 */
    public static UUID expenseId(int number) {
        return id(20 + number);
    }

    public void newPhone() {
        close();
        database = ExpenseDatabase.builder(context, null).allowMainThreadQueries().build();
        repository = new ExpenseRepository(context, database, () -> NOW);
        // Else the first restore would not trust the clock, and give the trash a new date.
        context.getSharedPreferences("trash", Context.MODE_PRIVATE).edit()
            .putString("clock", NOW.toString()).putString("confirmed_clock", NOW.toString()).commit();
    }

    public void close() {
        if (database != null) database.close();
    }

    public ExpenseDao dao() {
        return database.expenseDao();
    }

    public TagDao tags() {
        return database.tagDao();
    }

    public void addGroup() {
        dao().insertGroup(new ExpenseGroup(GROUP, "Trips", NOW.minusDays(90)));
    }

    /** The six expenses, without their tags; the last one is in the trash. */
    void addSixExpenses() {
        addGroup();
        long[] amounts = {500_000, 800_000, 40_000, 25_000, 90_000, 70_000};
        LocalDate[] days = {LocalDate.of(2026, 10, 3), LocalDate.of(2026, 10, 4),
            LocalDate.of(2026, 12, 5), LocalDate.of(2026, 12, 10), LocalDate.of(2026, 12, 11),
            LocalDate.of(2026, 10, 5)};
        for (int i = 0; i < TITLES.length; i++) {
            dao().insertExpenses(Collections.singletonList(new Expense(expenseId(i + 1), GROUP,
                TITLES[i], days[i].atTime(9, 0), amounts[i])));
        }
        dao().trashExpenses(Collections.singletonList(expenseId(6)), NOW.minusDays(1));
    }

    /** The app of the examples, with a saved search for Goa. */
    public void fill() {
        addSixExpenses();
        tags().insert(Arrays.asList(GOA, WORK, FUN));
        link(1, GOA, WORK);
        link(2, GOA);
        link(3, WORK);
        link(5, GOA);
        link(6, GOA);
        addSearch(id(50), "Trip", SearchFilter.ALL.withTags(Collections.singleton(GOA.id), false));
    }

    public void link(int expense, Tag... linked) {
        for (Tag tag : linked) {
            tags().insertOfExpenses(
                Collections.singletonList(new ExpenseTag(expenseId(expense), tag.id)));
        }
    }

    public void addSearch(UUID id, String name, SearchFilter filter) {
        database.savedSearchDao().insert(Collections.singletonList(new SavedSearch(id, name,
            searches().size(), SearchContent.write(filter, SortOrder.NEWEST_FIRST))));
    }

    public List<SavedSearch> searches() {
        return database.savedSearchDao().all();
    }

    /** The names of an expense's tags in alphabetical order, separated by commas. */
    public String tagsOf(UUID expense) {
        return String.join(", ", Tags.of(tags().all()).names(tags().of(expense)));
    }

    /** As {@link #tagsOf(UUID)}, for one of the six. */
    public String tagsOf(int expense) {
        return tagsOf(expenseId(expense));
    }

    /** The names of all tags, in alphabetical order. */
    public String allTags() {
        StringBuilder names = new StringBuilder();
        for (Tag tag : Tags.of(tags().all()).all()) {
            names.append(names.length() == 0 ? "" : ", ").append(tag.name);
        }
        return names.toString();
    }

    /** Everything that a file could change, to compare. */
    public List<Object> everything() {
        Map<UUID, Object> expenses = new TreeMap<>();
        for (Expense e : dao().allExpensesAndTrash()) expenses.put(e.id, e);
        Map<UUID, Object> groups = new TreeMap<>();
        for (ExpenseGroup g : dao().allGroupsAndTrash()) groups.put(g.id, g);
        return Arrays.asList(expenses, groups, dao().allCategories(), dao().allTypes(),
            database.recurringDao().allRules(), Tags.of(tags().all()).all(),
            tags().allOfExpenses(), tags().allOfRules(), searches(),
            database.currencyDao().rates());
    }

    // Files

    public void write(@NonNull String text) throws IOException {
        Files.write(file.toPath(), text.getBytes(StandardCharsets.UTF_8));
    }

    /** Copies one of the files of old versions. */
    public void writeResource(@NonNull String name) throws IOException {
        try (InputStream in = FilesWithTags.class.getResourceAsStream("/" + name)) {
            Files.write(file.toPath(), in.readAllBytes());
        }
    }

    public String read() throws IOException {
        return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
    }

    public void exportCsv() {
        check(Await.<ExpenseRepository.TransferResult>result(
            c -> repository.exportCsv(Uri.fromFile(file), c)).error);
    }

    public ExpenseRepository.TransferResult importCsv() {
        ExpenseRepository.TransferResult result =
            Await.result(c -> repository.importCsv(Uri.fromFile(file), c));
        check(result.error);
        return result;
    }

    public void backUp() {
        check(Await.<BackupResult>result(
            c -> repository.createBackup(Uri.fromFile(file), PASSWORD, c)).error);
    }

    public BackupResult restore() {
        return restore(PASSWORD);
    }

    public BackupResult restore(char[] password) {
        BackupResult result =
            Await.result(c -> repository.restoreBackup(Uri.fromFile(file), password, c));
        check(result.error);
        return result;
    }

    private static void check(Exception error) {
        if (error != null) throw new AssertionError(error);
    }
}
