package androidsamples.java.ManageExpenses.testing;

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

import androidsamples.java.ManageExpenses.data.database.BuiltInLabels;
import androidsamples.java.ManageExpenses.data.database.ExpenseDao;
import androidsamples.java.ManageExpenses.data.database.ExpenseDatabase;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.StoredExpense;
import androidsamples.java.ManageExpenses.data.model.Tag;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.data.repository.GroupResult;
import androidsamples.java.ManageExpenses.data.repository.PhotoStore;
import androidsamples.java.ManageExpenses.data.repository.RowsRequest;
import androidsamples.java.ManageExpenses.data.repository.RowsResult;
import androidsamples.java.ManageExpenses.data.repository.RowsUndo;
import androidsamples.java.ManageExpenses.data.repository.UndoToken;
import androidsamples.java.ManageExpenses.logic.tags.TagInput;
import androidsamples.java.ManageExpenses.logic.tags.Tags;

/**
 * An empty app for the tests of {@link ExpenseRepository#saveRows}, with two groups, dollars at 84.5
 * and a clock of its own. It can compare everything that is stored, the files of photos included.
 */
public final class RowsData extends ExternalResource {
    public static final LocalDateTime DAY = LocalDateTime.of(2026, 3, 1, 8, 0);
    public static final UUID GROCERIES = BuiltInLabels.CATEGORIES.get(0).id;
    public static final UUID HEALTH = BuiltInLabels.CATEGORIES.get(1).id;

    public final Context context = ApplicationProvider.getApplicationContext();
    public LocalDateTime now = LocalDateTime.of(2026, 3, 15, 12, 0);
    public ExpenseDatabase database;
    public ExpenseDao dao;
    public ExpenseRepository repository;
    public UUID food;
    public UUID trip;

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

    public void saveRate(String currency, String rate) {
        assertTrue(Await.<Boolean>result(c -> repository.saveRate(currency, rate, c)));
    }

    public String latestRate(String currency) {
        return database.currencyDao().rates().of(currency);
    }

    // Making requests

    public static Expense expense(UUID group, String title, long amount) {
        return new Expense(UUID.randomUUID(), group, title, DAY, amount);
    }

    public static Expense dollars(UUID group, String title, long amount, @Nullable String rate) {
        return expense(group, title, amount).withCurrency("USD", rate, rate == null ? null : "INR");
    }

    public static RowsRequest.Row row(Expense expense, UUID... photos) {
        return new RowsRequest.Row(expense, Arrays.asList(photos), false, false);
    }

    public static RowsRequest.Row typedRate(Expense expense) {
        return new RowsRequest.Row(expense, Collections.emptyList(), false, true);
    }

    public static RowsRequest.Row withReceipt(Expense expense, UUID... photos) {
        return new RowsRequest.Row(expense, Arrays.asList(photos), true, false);
    }

    public RowsRequest plain(@Nullable UUID receipt, RowsRequest.Row... rows) {
        return new RowsRequest(food, Arrays.asList(rows), receipt, false, null);
    }

    public RowsRequest splitOfNew(RowsRequest.Row... rows) {
        return new RowsRequest(food, Arrays.asList(rows), null, true, null);
    }

    public static RowsRequest splitOf(StoredExpense original, @Nullable UUID receipt,
                                      RowsRequest.Row... rows) {
        return new RowsRequest(
            original.expense.groupId, Arrays.asList(rows), receipt, true, original);
    }

    /** The first part, as the screen builds it: it knows neither link nor rate. */
    public static Expense firstPart(StoredExpense original, long amount) {
        Expense e = original.expense;
        return new Expense(e.id, e.groupId, e.title, e.date, amount, e.categoryId, e.typeId, null,
            e.note == null ? "" : e.note).withCurrency(e.currency, null, null);
    }

    public static Expense part(StoredExpense original, String title, long amount) {
        return expense(original.expense.groupId, title, amount)
            .withCurrency(original.expense.currency, null, null);
    }

    // Tags

    /** What an editor hands over after these names were typed. */
    public static List<TagInput> named(String... names) {
        List<TagInput> inputs = new ArrayList<>();
        for (String name : names) inputs.add(TagInput.named(name));
        return inputs;
    }

    public static RowsRequest.Row row(Expense expense, List<TagInput> tags, UUID... photos) {
        return new RowsRequest.Row(expense, Arrays.asList(photos), false, false, tags);
    }

    /** Adds an expense, as the editor does, with tags that are new or not. */
    public StoredExpense addTagged(Expense expense, String... names) {
        assertTrue(Await.<Boolean>result(c -> repository.addExpense(
            expense, Collections.emptyList(), named(names), c)));
        return stored(expense.id);
    }

    /** The names of the tags of an expense, also in the trash, in alphabetical order. */
    public List<String> tagsOf(UUID expense) {
        return tags().names(database.tagDao().of(expense));
    }

    public Tags tags() {
        return Tags.of(database.tagDao().all());
    }

    public UUID tag(String name) {
        return tags().named(name).id;
    }

    /** The names of all tags of the app, in alphabetical order. */
    public List<String> allTags() {
        List<String> names = new ArrayList<>();
        for (Tag tag : tags().all()) names.add(tag.name);
        return names;
    }

    // Calling the repository

    /** Adds an ordinary expense, as the editor does. */
    public StoredExpense add(Expense expense, UUID... photos) {
        assertTrue(Await.<Boolean>result(
            c -> repository.addExpense(expense, Arrays.asList(photos), c)));
        return stored(expense.id);
    }

    public StoredExpense stored(UUID id) {
        return Await.result(c -> repository.loadStored(id, c));
    }

    public RowsResult answer(RowsRequest request) {
        return Await.result(c -> repository.saveRows(request, c));
    }

    /** Saves, and expects that it works. */
    public RowsUndo save(RowsRequest request) {
        RowsResult result = answer(request);
        assertEquals(RowsResult.Status.SAVED, result.status);
        assertNotNull(result.undo);
        return result.undo;
    }

    public Exception failure(RowsRequest request) {
        return Await.error(c -> repository.saveRows(request, as(c)));
    }

    public boolean undo(RowsUndo undo) {
        return Await.<Boolean>result(c -> repository.undoRows(undo, c));
    }

    public void delete(UUID... ids) {
        Await.<UndoToken>result(c -> repository.deleteExpenses(Arrays.asList(ids), c));
    }

    @SuppressWarnings("unchecked")
    public static <T> ExpenseRepository.Callback<T> as(ExpenseRepository.Callback<Object> c) {
        return (ExpenseRepository.Callback<T>) (ExpenseRepository.Callback<?>) c;
    }

    /** The total of a group, in hundredths. */
    public long total(UUID group) {
        return dao.allExpenses().stream().filter(e -> e.groupId.equals(group))
            .mapToLong(e -> e.mainMinor).sum();
    }

    public boolean isInTrash(UUID id) {
        return dao.findExpense(id) == null && dao.findExpenseOrTrash(id) != null;
    }

    // Photos

    /** A photo that no expense has yet, as after {@link PhotoStore#add}. */
    public UUID photo(String content) {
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
    public List<String> photosOf(UUID expense) {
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
    public List<File> photoFiles() {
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
    public Map<String, List<String>> everything() {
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

    public void sql(String text) {
        database.getOpenHelper().getWritableDatabase().execSQL(text);
    }

    /** Lets a write to the database fail until {@link #repair}, for example "INSERT ON expenses". */
    public void failBefore(String write) {
        sql("CREATE TRIGGER fail BEFORE " + write + " BEGIN SELECT RAISE(ABORT, 'test'); END");
    }

    public void repair() {
        sql("DROP TRIGGER fail");
    }
}
