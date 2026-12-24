package androidsamples.java.ManageExpenses;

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

/** An app with tags and saved searches, for the tests of files. Has the examples of the plan. */
final class FilesWithTags {
    static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 24, 12, 0);
    static final char[] PASSWORD = "invented".toCharArray();
    static final Tag GOA = new Tag(id(1), "Goa");
    static final Tag WORK = new Tag(id(2), "Work");
    static final Tag FUN = new Tag(id(3), "Fun");
    static final UUID GROUP = id(10);
    static final String[] TITLES = {"Flight", "Hotel", "Taxi", "Lunch", "Dinner", "Souvenir"};

    final Context context = ApplicationProvider.getApplicationContext();
    final File file = new File(context.getCacheDir(), "tags.file");
    ExpenseDatabase database;
    ExpenseRepository repository;

    FilesWithTags() {
        Await.startOfApp(context);
        newPhone();
    }

    static UUID id(int number) {
        return new UUID(0x4000, 0x8000_0000_0000_0000L + number);
    }

    /** @param number 1 for E1 */
    static UUID expenseId(int number) {
        return id(20 + number);
    }

    void newPhone() {
        close();
        database = ExpenseDatabase.builder(context, null).allowMainThreadQueries().build();
        repository = new ExpenseRepository(context, database, () -> NOW);
        // Else the first restore would not trust the clock, and give the trash a new date.
        context.getSharedPreferences("trash", Context.MODE_PRIVATE).edit()
            .putString("clock", NOW.toString()).putString("confirmed_clock", NOW.toString()).commit();
    }

    void close() {
        if (database != null) database.close();
    }

    ExpenseDao dao() {
        return database.expenseDao();
    }

    TagDao tags() {
        return database.tagDao();
    }

    void addGroup() {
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
    void fill() {
        addSixExpenses();
        tags().insert(Arrays.asList(GOA, WORK, FUN));
        link(1, GOA, WORK);
        link(2, GOA);
        link(3, WORK);
        link(5, GOA);
        link(6, GOA);
        addSearch(id(50), "Trip", SearchFilter.ALL.withTags(Collections.singleton(GOA.id), false));
    }

    void link(int expense, Tag... linked) {
        for (Tag tag : linked) {
            tags().insertOfExpenses(
                Collections.singletonList(new ExpenseTag(expenseId(expense), tag.id)));
        }
    }

    void addSearch(UUID id, String name, SearchFilter filter) {
        database.savedSearchDao().insert(Collections.singletonList(new SavedSearch(id, name,
            searches().size(), SearchContent.write(filter, SortOrder.NEWEST_FIRST))));
    }

    List<SavedSearch> searches() {
        return database.savedSearchDao().all();
    }

    /** The names of an expense's tags in alphabetical order, separated by commas. */
    String tagsOf(UUID expense) {
        return String.join(", ", Tags.of(tags().all()).names(tags().of(expense)));
    }

    /** As {@link #tagsOf(UUID)}, for one of the six. */
    String tagsOf(int expense) {
        return tagsOf(expenseId(expense));
    }

    /** The names of all tags, in alphabetical order. */
    String allTags() {
        StringBuilder names = new StringBuilder();
        for (Tag tag : Tags.of(tags().all()).all()) {
            names.append(names.length() == 0 ? "" : ", ").append(tag.name);
        }
        return names.toString();
    }

    /** Everything that a file could change, to compare. */
    List<Object> everything() {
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

    void write(@NonNull String text) throws IOException {
        Files.write(file.toPath(), text.getBytes(StandardCharsets.UTF_8));
    }

    /** Copies one of the files of old versions. */
    void writeResource(@NonNull String name) throws IOException {
        try (InputStream in = FilesWithTags.class.getResourceAsStream("/" + name)) {
            Files.write(file.toPath(), in.readAllBytes());
        }
    }

    String read() throws IOException {
        return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
    }

    void exportCsv() {
        check(Await.<ExpenseRepository.TransferResult>result(
            c -> repository.exportCsv(Uri.fromFile(file), c)).error);
    }

    ExpenseRepository.TransferResult importCsv() {
        ExpenseRepository.TransferResult result =
            Await.result(c -> repository.importCsv(Uri.fromFile(file), c));
        check(result.error);
        return result;
    }

    void backUp() {
        check(Await.<BackupResult>result(
            c -> repository.createBackup(Uri.fromFile(file), PASSWORD, c)).error);
    }

    BackupResult restore() {
        return restore(PASSWORD);
    }

    BackupResult restore(char[] password) {
        BackupResult result =
            Await.result(c -> repository.restoreBackup(Uri.fromFile(file), password, c));
        check(result.error);
        return result;
    }

    private static void check(Exception error) {
        if (error != null) throw new AssertionError(error);
    }
}
