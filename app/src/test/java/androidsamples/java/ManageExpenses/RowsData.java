package androidsamples.java.ManageExpenses;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.database.Cursor;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.test.core.app.ApplicationProvider;

import org.junit.rules.ExternalResource;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

/**
 * An empty app for the tests of {@link ExpenseRepository#saveRows}, with two groups, dollars at 84.5
 * and a clock of its own. It can compare everything that is stored, the files of photos included.
 */
final class RowsData extends ExternalResource {
    static final LocalDateTime DAY = LocalDateTime.of(2026, 3, 1, 8, 0);
    static final UUID GROCERIES = BuiltInLabels.CATEGORIES.get(0).id;
    static final UUID HEALTH = BuiltInLabels.CATEGORIES.get(1).id;

    final Context context = ApplicationProvider.getApplicationContext();
    LocalDateTime now = LocalDateTime.of(2026, 3, 15, 12, 0);
    ExpenseDatabase database;
    ExpenseDao dao;
    ExpenseRepository repository;
    UUID food;
    UUID trip;

    @Override
    protected void before() {
        Await.startOfApp(context);
        for (File file : photoFiles()) assertTrue(file.delete());
        database = ExpenseDatabase.builder(context, null).allowMainThreadQueries().build();
        dao = database.expenseDao();
        repository = new ExpenseRepository(context, database, () -> now);
        food = group("Food");
        trip = group("Trip");
        saveRate("USD", "84.5");
    }

    @Override
    protected void after() {
        database.close();
        for (File file : photoFiles()) file.delete();
    }

    UUID group(String name) {
        return Await.<GroupResult>result(
            c -> repository.addCustomGroup(name, null, null, c)).group.id;
    }

    void saveRate(String currency, String rate) {
        assertTrue(Await.<Boolean>result(c -> repository.saveRate(currency, rate, c)));
    }

    String latestRate(String currency) {
        return database.currencyDao().rates().of(currency);
    }

    // Making requests

    static Expense expense(UUID group, String title, long amount) {
        return new Expense(UUID.randomUUID(), group, title, DAY, amount);
    }

    static Expense dollars(UUID group, String title, long amount, @Nullable String rate) {
        return expense(group, title, amount).withCurrency("USD", rate, rate == null ? null : "INR");
    }

    static RowsRequest.Row row(Expense expense, UUID... photos) {
        return new RowsRequest.Row(expense, Arrays.asList(photos), false, false);
    }

    static RowsRequest.Row typedRate(Expense expense) {
        return new RowsRequest.Row(expense, Collections.emptyList(), false, true);
    }

    static RowsRequest.Row withReceipt(Expense expense, UUID... photos) {
        return new RowsRequest.Row(expense, Arrays.asList(photos), true, false);
    }

    RowsRequest plain(@Nullable UUID receipt, RowsRequest.Row... rows) {
        return new RowsRequest(food, Arrays.asList(rows), receipt, false, null);
    }

    RowsRequest splitOfNew(RowsRequest.Row... rows) {
        return new RowsRequest(food, Arrays.asList(rows), null, true, null);
    }

    static RowsRequest splitOf(StoredExpense original, @Nullable UUID receipt,
                               RowsRequest.Row... rows) {
        return new RowsRequest(
            original.expense.groupId, Arrays.asList(rows), receipt, true, original);
    }

    /** The first part, as the screen builds it: it knows neither link nor rate. */
    static Expense firstPart(StoredExpense original, long amount) {
        Expense e = original.expense;
        return new Expense(e.id, e.groupId, e.title, e.date, amount, e.categoryId, e.typeId, null,
            e.note == null ? "" : e.note).withCurrency(e.currency, null, null);
    }

    static Expense part(StoredExpense original, String title, long amount) {
        return expense(original.expense.groupId, title, amount)
            .withCurrency(original.expense.currency, null, null);
    }

    // Tags

    /** What an editor hands over after these names were typed. */
    static List<TagInput> named(String... names) {
        List<TagInput> inputs = new ArrayList<>();
        for (String name : names) inputs.add(TagInput.named(name));
        return inputs;
    }

    static RowsRequest.Row row(Expense expense, List<TagInput> tags, UUID... photos) {
        return new RowsRequest.Row(expense, Arrays.asList(photos), false, false, tags);
    }

    /** Adds an expense, as the editor does, with tags that are new or not. */
    StoredExpense addTagged(Expense expense, String... names) {
        assertTrue(Await.<Boolean>result(c -> repository.addExpense(
            expense, Collections.emptyList(), named(names), c)));
        return stored(expense.id);
    }

    /** The names of the tags of an expense, also in the trash, in alphabetical order. */
    List<String> tagsOf(UUID expense) {
        return tags().names(database.tagDao().of(expense));
    }

    Tags tags() {
        return Tags.of(database.tagDao().all());
    }

    UUID tag(String name) {
        return tags().named(name).id;
    }

    /** The names of all tags of the app, in alphabetical order. */
    List<String> allTags() {
        List<String> names = new ArrayList<>();
        for (Tag tag : tags().all()) names.add(tag.name);
        return names;
    }

    // Calling the repository

    /** Adds an ordinary expense, as the editor does. */
    StoredExpense add(Expense expense, UUID... photos) {
        assertTrue(Await.<Boolean>result(
            c -> repository.addExpense(expense, Arrays.asList(photos), c)));
        return stored(expense.id);
    }

    StoredExpense stored(UUID id) {
        return Await.result(c -> repository.loadStored(id, c));
    }

    RowsResult answer(RowsRequest request) {
        return Await.result(c -> repository.saveRows(request, c));
    }

    /** Saves, and expects that it works. */
    RowsUndo save(RowsRequest request) {
        RowsResult result = answer(request);
        assertEquals(RowsResult.Status.SAVED, result.status);
        assertNotNull(result.undo);
        return result.undo;
    }

    Exception failure(RowsRequest request) {
        return Await.error(c -> repository.saveRows(request, as(c)));
    }

    boolean undo(RowsUndo undo) {
        return Await.<Boolean>result(c -> repository.undoRows(undo, c));
    }

    void delete(UUID... ids) {
        Await.<UndoToken>result(c -> repository.deleteExpenses(Arrays.asList(ids), c));
    }

    @SuppressWarnings("unchecked")
    static <T> ExpenseRepository.Callback<T> as(ExpenseRepository.Callback<Object> c) {
        return (ExpenseRepository.Callback<T>) (ExpenseRepository.Callback<?>) c;
    }

    /** The total of a group, in hundredths. */
    long total(UUID group) {
        return dao.allExpenses().stream().filter(e -> e.groupId.equals(group))
            .mapToLong(e -> e.mainMinor).sum();
    }

    boolean isInTrash(UUID id) {
        return dao.findExpense(id) == null && dao.findExpenseOrTrash(id) != null;
    }

    // Photos

    /** A photo that no expense has yet, as after {@link PhotoStore#add}. */
    UUID photo(String content) {
        UUID id = UUID.randomUUID();
        File file = repository.photos().file(id);
        file.getParentFile().mkdirs();
        try {
            Files.write(file.toPath(), content.getBytes());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        repository.photos().keep(Collections.singletonList(id));
        return id;
    }

    /** What is in the photos of an expense, in their order. */
    List<String> photosOf(UUID expense) {
        List<String> contents = new ArrayList<>();
        for (UUID id : repository.photos().idsOf(expense)) {
            contents.add(content(repository.photos().file(id)));
        }
        return contents;
    }

    private static String content(File file) {
        try {
            return new String(Files.readAllBytes(file.toPath()));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @NonNull
    List<File> photoFiles() {
        List<File> files = new ArrayList<>();
        for (File directory : new File[] {new File(context.getFilesDir(), "photos"),
            new File(context.getCacheDir(), "new_photos")}) {
            File[] found = directory.listFiles();
            if (found != null) files.addAll(Arrays.asList(found));
        }
        return files;
    }

    // Comparing

    /** Every value of every table, by the name of the table, and all files of photos. */
    Map<String, List<String>> everything() {
        Map<String, List<String>> all = new TreeMap<>();
        for (String table : query("SELECT name FROM sqlite_master WHERE type = 'table'")) {
            all.put(table, query("SELECT * FROM `" + table + "`"));
        }
        assertTrue(all.keySet().toString(), all.containsKey("expenses")
            && all.containsKey("expense_photos") && all.containsKey("currencies"));
        List<String> files = new ArrayList<>();
        for (File file : photoFiles()) files.add(file.getPath() + ": " + content(file));
        Collections.sort(files);
        all.put("files", files);
        return all;
    }

    private List<String> query(String sql) {
        List<String> rows = new ArrayList<>();
        try (Cursor cursor = database.getOpenHelper().getWritableDatabase().query(sql)) {
            while (cursor.moveToNext()) {
                StringBuilder row = new StringBuilder();
                for (int i = 0; i < cursor.getColumnCount(); i++) {
                    row.append(i == 0 ? "" : " | ").append(cursor.getString(i));
                }
                rows.add(row.toString());
            }
        }
        Collections.sort(rows);
        return rows;
    }

    void sql(String text) {
        database.getOpenHelper().getWritableDatabase().execSQL(text);
    }

    /** Lets a write to the database fail until {@link #repair}, for example "INSERT ON expenses". */
    void failBefore(String write) {
        sql("CREATE TRIGGER fail BEFORE " + write + " BEGIN SELECT RAISE(ABORT, 'test'); END");
    }

    void repair() {
        sql("DROP TRIGGER fail");
    }
}
