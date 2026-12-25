package io.github.satyanshs.kakei.data.backup;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;

import androidx.annotation.NonNull;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PipedInputStream;
import java.io.PipedOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import io.github.satyanshs.kakei.R;
import io.github.satyanshs.kakei.data.backup.BackupException.Reason;
import io.github.satyanshs.kakei.data.database.BuiltInLabels;
import io.github.satyanshs.kakei.data.database.ExpenseDao;
import io.github.satyanshs.kakei.data.database.ExpenseDatabase;
import io.github.satyanshs.kakei.data.model.Category;
import io.github.satyanshs.kakei.data.model.Expense;
import io.github.satyanshs.kakei.data.model.ExpenseGroup;
import io.github.satyanshs.kakei.data.model.ExpenseItem;
import io.github.satyanshs.kakei.data.model.ExpensePhoto;
import io.github.satyanshs.kakei.data.model.RecurringRule;
import io.github.satyanshs.kakei.data.model.RecurringRule.Unit;
import io.github.satyanshs.kakei.data.model.SpendType;
import io.github.satyanshs.kakei.data.model.TrashItem;
import io.github.satyanshs.kakei.data.repository.ExpenseRepository;
import io.github.satyanshs.kakei.data.repository.LabelResult;
import io.github.satyanshs.kakei.data.repository.RecurringResult;
import io.github.satyanshs.kakei.data.repository.RestoreResult;
import io.github.satyanshs.kakei.lock.PinManager;
import io.github.satyanshs.kakei.logic.insights.CompareChoice;
import io.github.satyanshs.kakei.logic.insights.InsightsChoice;
import io.github.satyanshs.kakei.logic.insights.InsightsLayout;
import io.github.satyanshs.kakei.logic.money.AppCurrency;
import io.github.satyanshs.kakei.logic.money.Money;
import io.github.satyanshs.kakei.logic.money.Rates;
import io.github.satyanshs.kakei.logic.search.SearchFilter;
import io.github.satyanshs.kakei.logic.text.Texts;
import io.github.satyanshs.kakei.testing.Await;
import io.github.satyanshs.kakei.ui.groups.HomeTotal;
import io.github.satyanshs.kakei.ui.theme.ColourTheme;
import io.github.satyanshs.kakei.ui.theme.ThemePrefs;

/** Encrypted backups: writing, checking and restoring them, and everything that can go wrong. */
@RunWith(AndroidJUnit4.class)
public class BackupTest {
    private static final LocalDateTime DAY = LocalDateTime.of(2026, 3, 1, 8, 0, 0, 123);
    private static final char[] PASSWORD = "correct horse \u20ac".toCharArray();

    private final Context mContext = ApplicationProvider.getApplicationContext();
    private final File mFile = new File(mContext.getCacheDir(), "test.kakei");
    private LocalDateTime mNow = LocalDateTime.of(2026, 3, 15, 12, 0);
    private ExpenseDatabase mDatabase;
    private ExpenseRepository mRepository;

    @Before
    public void open() {
        Await.startOfApp(mContext);
        newPhone();
    }

    @After
    public void close() {
        mDatabase.close();
    }

    /** An app without data, as after installing it. */
    private void newPhone() {
        if (mDatabase != null) mDatabase.close();
        File[] photos = photoDirectory().listFiles();
        if (photos != null) for (File photo : photos) assertTrue(photo.delete());
        mDatabase = ExpenseDatabase.builder(mContext, null).allowMainThreadQueries().build();
        mRepository = new ExpenseRepository(mContext, mDatabase, () -> mNow);
    }

    private File photoDirectory() {
        return new File(mContext.getFilesDir(), "photos");
    }

    private ExpenseDao dao() {
        return mDatabase.expenseDao();
    }

    /** Everything in the database and all photos, to compare. */
    private List<Object> everything() throws IOException {
        Map<String, Integer> files = new TreeMap<>();
        File[] photos = photoDirectory().listFiles();
        if (photos != null) {
            for (File photo : photos) {
                files.put(photo.getName(), Arrays.hashCode(Files.readAllBytes(photo.toPath())));
            }
        }
        List<Expense> expenses = dao().allExpensesAndTrash();
        expenses.sort((a, b) -> a.id.compareTo(b.id));
        List<ExpenseGroup> groups = dao().allGroupsAndTrash();
        groups.sort((a, b) -> a.id.compareTo(b.id));
        return Arrays.asList(dao().allTypes(), dao().allCategories(), groups, expenses,
            mDatabase.photoDao().all(), mDatabase.recurringDao().allRules(),
            mDatabase.recurringDao().allOccurrences(), files);
    }

    private ExpenseGroup addGroup(String name) {
        ExpenseGroup group = new ExpenseGroup(UUID.randomUUID(), name, DAY);
        dao().insertGroup(group);
        return group;
    }

    private Expense addExpense(ExpenseGroup group, String title, long amount) {
        Expense expense = new Expense(UUID.randomUUID(), group.id, title, DAY, amount);
        dao().insertExpenses(Collections.singletonList(expense));
        return expense;
    }

    private UUID addPhoto(Expense expense, int position, byte... content) throws IOException {
        UUID id = UUID.randomUUID();
        photoDirectory().mkdirs();
        Files.write(mRepository.photos().file(id).toPath(), content);
        mDatabase.photoDao().insert(
            Collections.singletonList(new ExpensePhoto(id, expense.id, position)));
        return id;
    }

    private void trash(Expense expense) {
        dao().trashExpenses(Collections.singletonList(expense.id), mNow.minusDays(1));
    }

    private void trash(ExpenseGroup group) {
        dao().trashGroup(group.id, mNow.minusDays(1));
    }

    private BackupResult backUp() {
        return Await.result(c -> mRepository.createBackup(Uri.fromFile(mFile), PASSWORD, c));
    }

    private BackupResult restore(char[] password) {
        return Await.result(c -> mRepository.restoreBackup(Uri.fromFile(mFile), password, c));
    }

    private BackupResult restore() {
        BackupResult result = restore(PASSWORD);
        if (result.error != null) throw new AssertionError(result.error);
        return result;
    }

    private void assertRestoreFails(Reason reason, int text) throws IOException {
        List<Object> before = everything();
        BackupResult result = restore(PASSWORD);
        assertNotNull("must fail", result.error);
        assertEquals(reason, ((BackupException) result.error).reason);
        assertEquals(text, BackupResult.describeRestoreFailure(result.error));
        assertEquals(before, everything());
        assertFalse(new File(mContext.getFilesDir(), "restore").exists());
    }

    /** Fills the app with one of everything. */
    private void fill() throws IOException {
        UUID petrol = UUID.randomUUID();
        dao().insertType(new SpendType(petrol, "Own type", "blue", 7));
        UUID car = UUID.randomUUID();
        dao().insertCategory(new Category(car, "Car \u20ac", "car", "red", petrol, 30));
        ExpenseGroup trip = new ExpenseGroup(UUID.randomUUID(), "Trip", DAY, ExpenseGroup.Kind.CUSTOM,
            null, LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 9), null);
        ExpenseGroup month = new ExpenseGroup(UUID.randomUUID(), "Mar 2026", DAY,
            ExpenseGroup.Kind.MONTH, YearMonth.of(2026, 3), null, null, null);
        dao().insertGroup(trip);
        dao().insertGroup(month);
        ExpenseGroup old = addGroup("Old");
        Expense fuel = new Expense(UUID.randomUUID(), trip.id, "Fuel \"\\\n\ud83d\ude97", DAY,
            Money.MAX_STORED_MINOR, car, petrol, null, "note\n\u2028\u0001");
        dao().insertExpenses(Collections.singletonList(fuel));
        Expense refund = addExpense(month, "Refund", -Money.MAX_STORED_MINOR);
        Expense gone = addExpense(month, "Gone", 5);
        addExpense(old, "With its group", 6);
        trash(gone);
        trash(old);
        addPhoto(fuel, 0, (byte) 1, (byte) 2);
        addPhoto(fuel, 1);
        addPhoto(gone, 0, new byte[200_000]);
        RecurringRule rent = RecurringRule.create("Rent", 120_000, car, petrol, "flat", trip.id,
            Unit.MONTH, 1, LocalDate.of(2026, 2, 1), LocalDate.of(2027, 1, 1));
        assertEquals(2, Await.<RecurringResult>result(c -> mRepository.addRule(rent, c)).added);
        RecurringRule bus = RecurringRule.create("Bus", 5, null, null, null, null, Unit.DAY, 999,
            LocalDate.of(2026, 1, 1), null);
        Await.<RecurringResult>result(c -> mRepository.addRule(bus, c));
        Await.<RecurringResult>result(c -> mRepository.setRulePaused(bus.id, true, c));
        assertFalse(refund.hasNote());
    }

    @Test
    public void everything_comesBackOnANewPhone() throws IOException {
        fill();
        List<Object> before = everything();
        BackupResult written = backUp();
        assertNull(written.error);
        assertEquals(dao().allExpensesAndTrash().size(), written.expenses);
        assertEquals(3, written.photos);
        assertEquals(2, written.rules);
        assertEquals(before, everything());

        newPhone();
        BackupResult restored = restore();
        assertEquals(before, withPositionsOf(before, everything()));
        assertEquals(written.expenses, restored.expenses);
        assertEquals(3, restored.photos);
        assertEquals(2, restored.rules);
        assertEquals(0, restored.alreadyPresent);

        // Again: nothing is added or changed.
        List<Object> after = everything();
        BackupResult again = restore();
        assertEquals(0, again.expenses + again.photos + again.rules);
        assertEquals(written.expenses, again.alreadyPresent);
        assertEquals(after, everything());
    }

    /** New labels go to the end of the list, so their positions may differ. All else must not. */
    private static List<Object> withPositionsOf(List<Object> before, List<Object> after) {
        List<Object> result = new ArrayList<>(after);
        @SuppressWarnings("unchecked") List<SpendType> types = (List<SpendType>) after.get(0);
        @SuppressWarnings("unchecked") List<SpendType> old = (List<SpendType>) before.get(0);
        List<SpendType> moved = new ArrayList<>();
        for (int i = 0; i < types.size(); i++) {
            SpendType t = types.get(i);
            moved.add(new SpendType(t.id, t.name, t.colour, old.get(i).position));
        }
        result.set(0, moved);
        @SuppressWarnings("unchecked") List<Category> categories = (List<Category>) after.get(1);
        @SuppressWarnings("unchecked") List<Category> oldOnes = (List<Category>) before.get(1);
        List<Category> movedOnes = new ArrayList<>();
        for (int i = 0; i < categories.size(); i++) {
            Category c = categories.get(i);
            movedOnes.add(new Category(c.id, c.name, c.icon, c.colour, c.usualTypeId,
                oldOnes.get(i).position));
        }
        result.set(1, movedOnes);
        return result;
    }

    @Test
    public void emptyApp() throws IOException {
        assertNull(backUp().error);
        List<Object> before = everything();
        assertEquals(0, restore().expenses);
        assertEquals(before, everything());
    }

    @Test
    public void theFileHidesItsContent() throws IOException {
        addExpense(addGroup("Secret group"), "Secret title", 1);
        backUp();
        String file = new String(Files.readAllBytes(mFile.toPath()), StandardCharsets.ISO_8859_1);
        assertFalse(file.contains("Secret"));
        assertFalse(file.contains(BackupContent.DATA_FILE));
        assertTrue(Await.<Boolean>result(
            c -> mRepository.isEncryptedBackup(Uri.fromFile(mFile), c)));
        Files.write(mFile.toPath(), "Group,Date".getBytes(StandardCharsets.UTF_8));
        assertFalse(Await.<Boolean>result(
            c -> mRepository.isEncryptedBackup(Uri.fromFile(mFile), c)));
        Files.write(mFile.toPath(), new byte[0]);
        assertFalse(Await.<Boolean>result(
            c -> mRepository.isEncryptedBackup(Uri.fromFile(mFile), c)));
    }

    // What is in the app already

    @Test
    public void whatTheAppHas_staysAsItIs() throws IOException {
        ExpenseGroup food = addGroup("Food");
        Expense tea = addExpense(food, "Tea", 100);
        UUID photo = addPhoto(tea, 0, (byte) 1);
        backUp();
        Expense changed = new Expense(tea.id, food.id, "Green tea", DAY, 200).withNote("mine");
        dao().updateExpense(changed);
        dao().updateGroup(new ExpenseGroup(food.id, "Meals", DAY));
        Files.write(mRepository.photos().file(photo).toPath(), new byte[] {9});
        List<Object> before = everything();
        assertEquals(1, restore().alreadyPresent);
        assertEquals(before, everything());
    }

    @Test
    public void trashInTheApp_isTakenOut_onlyIfItWasNotTrashInTheBackup() {
        ExpenseGroup food = addGroup("Food");
        ExpenseGroup fun = addGroup("Fun");
        Expense tea = addExpense(food, "Tea", 1);
        Expense bus = addExpense(food, "Bus", 2);
        Expense cinema = addExpense(fun, "Cinema", 3);
        trash(bus);
        backUp();
        trash(tea);
        trash(fun);
        BackupResult result = restore();
        assertEquals(2, result.expenses);
        assertEquals(1, result.alreadyPresent);
        assertNull(dao().findExpenseOrTrash(tea.id).trashedAt);
        assertNotNull(dao().findExpenseOrTrash(bus.id).trashedAt);
        assertNotNull(dao().findGroup(fun.id));
        assertNotNull(dao().findExpense(cinema.id));
    }

    @Test
    public void sameNames_areJoined() throws IOException {
        ExpenseGroup food = addGroup("Food");
        UUID own = UUID.randomUUID();
        dao().insertType(new SpendType(own, "Hobby", "blue", 9));
        UUID pets = UUID.randomUUID();
        dao().insertCategory(new Category(pets, "Animals", "pets", "red", own, 30));
        Expense dog = new Expense(UUID.randomUUID(), food.id, "Dog", DAY, 1, pets, own);
        dao().insertExpenses(Collections.singletonList(dog));
        backUp();

        newPhone();
        ExpenseGroup other = addGroup("Food");
        UUID otherType = UUID.randomUUID();
        dao().insertType(new SpendType(otherType, "HOBBY", "red", 9));
        UUID otherCategory = UUID.randomUUID();
        dao().insertCategory(new Category(otherCategory, "animals", "home", "blue", null, 30));
        restore();
        assertEquals(1, dao().allGroups().size());
        Expense restored = dao().findExpense(dog.id);
        assertEquals(other.id, restored.groupId);
        assertEquals(otherCategory, restored.categoryId);
        assertEquals(otherType, restored.typeId);
        for (Category category : dao().allCategories()) {
            if (category.id.equals(otherCategory)) assertEquals("home", category.icon);
        }
    }

    @Test
    public void changedBuiltInLabels_comeBackOnlyInAnEmptyApp() {
        Category food = BuiltInLabels.CATEGORIES.get(0);
        dao().updateCategory(new Category(food.id, "Eating", food.icon, "red", null, food.position));
        backUp();
        newPhone();
        restore();
        assertEquals("Eating", dao().allCategories().get(0).name);

        newPhone();
        addGroup("Something");
        restore();
        assertEquals(food, dao().allCategories().get(0));
    }

    /** Also what a backup from before version 16 says, which is nothing. */
    @Test
    public void whatIsFlexible_comesBack() throws IOException {
        UUID group = addGroup("Food").id;
        List<Expense> expenses = Arrays.asList(
            new Expense(UUID.randomUUID(), group, "a", DAY, 1).withFlexible(true),
            new Expense(UUID.randomUUID(), group, "b", DAY, 1).withFlexible(false),
            new Expense(UUID.randomUUID(), group, "c", DAY, 1));
        dao().insertExpenses(expenses);
        Category food = dao().allCategories().get(0);
        dao().updateCategory(new Category(food.id, food.name, food.icon, food.colour,
            food.usualTypeId, food.position, false));
        List<Object> before = everything();
        backUp();
        newPhone();
        restore();
        assertEquals(before, everything());
        assertFalse(dao().allCategories().get(0).flexible);
    }

    @Test
    public void theOrderOfLabels_comesBack_unlessTheAppHasItsOwn() throws IOException {
        List<UUID> order = new ArrayList<>();
        for (Category c : BuiltInLabels.CATEGORIES) order.add(0, c.id);
        Await.<LabelResult>result(c -> mRepository.addCategory("Pets", "pet", "pink", null, true, c));
        order.add(0, dao().allCategories().get(12).id);
        Await.<Boolean>result(c -> mRepository.orderCategories(order, c));
        Await.<Boolean>result(c -> mRepository.orderTypes(
            Collections.singletonList(BuiltInLabels.SAVINGS), c));
        List<Object> before = everything();
        backUp();
        newPhone();
        restore();
        assertEquals(before, everything());

        newPhone();
        Await.<Boolean>result(c -> mRepository.orderCategories(
            Collections.singletonList(BuiltInLabels.CATEGORIES.get(5).id), c));
        restore();
        assertEquals("Shopping", dao().allCategories().get(0).name);
        assertEquals("a new one goes to the end", "Pets", dao().allCategories().get(12).name);
    }

    /** The built-in category whose name it got had been deleted, but a new phone has it again. */
    @Test
    public void builtInLabelsWithTheNameOfADeletedOne_keepItOnANewPhone() {
        Category first = BuiltInLabels.CATEGORIES.get(0);
        Category second = BuiltInLabels.CATEGORIES.get(1);
        dao().deleteCategory(second.id);
        dao().updateCategory(new Category(
            first.id, second.name, first.icon, "red", null, first.position));
        SpendType need = BuiltInLabels.TYPES.get(0);
        SpendType want = BuiltInLabels.TYPES.get(1);
        dao().deleteType(want.id);
        dao().updateType(new SpendType(need.id, want.name, "pink", need.position));
        Expense e = new Expense(
            UUID.randomUUID(), addGroup("Food").id, "x", DAY, 1, first.id, need.id);
        dao().insertExpenses(Collections.singletonList(e));
        backUp();
        newPhone();
        restore();
        ExpenseItem item = Await.value(mRepository.getExpenseItems(e.groupId)).get(0);
        assertEquals(second.name, item.categoryName);
        assertEquals(want.name, item.typeName);
        List<String> names = new ArrayList<>();
        for (Category c : dao().allCategories()) names.add(Texts.nameKey(c.name));
        for (SpendType t : dao().allTypes()) names.add("type " + Texts.nameKey(t.name));
        assertEquals("each name once", names.size(), new HashSet<>(names).size());
    }

    /** Two built-in ones with swapped names, and an own one with the old name of a third. */
    @Test
    public void swappedNamesOfBuiltInLabels_surviveANewPhone() throws IOException {
        Category food = BuiltInLabels.CATEGORIES.get(0);
        Category groceries = BuiltInLabels.CATEGORIES.get(1);
        Category travel = BuiltInLabels.CATEGORIES.get(2);
        dao().updateCategory(new Category(food.id, groceries.name, groceries.icon, "red", null, 0));
        dao().updateCategory(new Category(groceries.id, food.name, food.icon, "pink", null, 1));
        dao().updateCategory(new Category(travel.id, "Trips", travel.icon, "blue", null, 2));
        Category own = new Category(UUID.randomUUID(), travel.name, "other", "grey", null, 12);
        dao().insertCategories(Collections.singletonList(own));
        backUp();
        List<Object> before = everything();
        newPhone();
        restore();
        assertEquals(before, everything());
    }

    @Test
    public void oldTrash_isNotDeletedAtOnce() {
        ExpenseGroup food = addGroup("Food");
        Expense tea = addExpense(food, "Tea", 1);
        trash(tea);
        backUp();
        newPhone();
        mNow = mNow.plusYears(1);
        restore();
        mRepository.purgeTrash();
        Await.value(mRepository.getTrash());
        assertEquals(mNow, dao().findExpenseOrTrash(tea.id).trashedAt);
    }

    @Test
    public void photos_atMostFive_andOnlyWithTheirFile() throws IOException {
        ExpenseGroup food = addGroup("Food");
        Expense tea = addExpense(food, "Tea", 1);
        UUID first = addPhoto(tea, 0, (byte) 1);
        addPhoto(tea, 1, (byte) 2);
        UUID lost = addPhoto(tea, 2, (byte) 3);
        assertTrue(mRepository.photos().file(lost).delete());
        BackupResult written = backUp();
        assertNull(written.error);
        assertEquals(2, written.photos);
        assertEquals(1, written.photosMissing);

        mDatabase.photoDao().deleteOf(tea.id);
        for (int i = 0; i < 4; i++) addPhoto(tea, i, (byte) (10 + i));
        BackupResult result = restore();
        assertEquals(1, result.photos);
        assertEquals(1, result.photosTooMany);
        assertEquals(1, result.photosMissing);
        List<ExpensePhoto> photos = mDatabase.photoDao().of(tea.id);
        assertEquals(5, photos.size());
        assertEquals("after the ones that are there", first, photos.get(4).id);
    }

    /** Android's own backup brings the database to a new phone, but not the photos. */
    @Test
    public void photosWhoseFilesAreMissing_comeBack() throws IOException {
        Expense tea = addExpense(addGroup("Food"), "Tea", 1);
        UUID lost = addPhoto(tea, 0, (byte) 1, (byte) 2);
        UUID there = addPhoto(tea, 1, (byte) 3);
        backUp();
        List<Object> before = everything();
        assertTrue(mRepository.photos().file(lost).delete());
        Files.write(mRepository.photos().file(there).toPath(), new byte[] {3});

        BackupResult result = restore();
        assertEquals(before, everything());
        assertEquals(1, result.photos);
        assertEquals(1, result.alreadyPresent);
        assertEquals("nothing is missing any more", 0, restore().photos);
    }

    @Test
    public void recurringExpenses_areNotAddedTwice() {
        RecurringRule rent = RecurringRule.create("Rent", 100, null, null, null, null, Unit.MONTH, 1,
            LocalDate.of(2026, 1, 1), null);
        Await.<RecurringResult>result(c -> mRepository.addRule(rent, c));
        Expense february = dao().allExpenses().get(1);
        trash(february);
        Await.<Boolean>result(mRepository::emptyTrash);
        assertEquals(2, dao().allExpenses().size());
        backUp();

        newPhone();
        mNow = LocalDateTime.of(2026, 4, 2, 9, 0);
        restore();
        assertEquals("April was added, February was not", 3, dao().allExpensesAndTrash().size());
        assertNull(dao().findExpenseOrTrash(february.id));
        restore();
        assertEquals(3, dao().allExpensesAndTrash().size());
    }

    // The link between the parts of a split

    private static final UUID SPLIT = UUID.fromString("0a1b2c3d-4e5f-4a6b-8c7d-9e0f1a2b3c4d");
    private static final String SPLIT_TEXT = "0a1b2c3d4e5f4a6b8c7d9e0f1a2b3c4d";

    private Expense addPart(ExpenseGroup group, String title, long amount, UUID split) {
        Expense part =
            new Expense(UUID.randomUUID(), group.id, title, DAY, amount).withSplit(split);
        dao().insertExpenses(Collections.singletonList(part));
        return stored(part);
    }

    private Expense stored(Expense expense) {
        return dao().findExpenseOrTrash(expense.id);
    }

    private long total() {
        return dao().allExpenses().stream().mapToLong(e -> e.mainMinor).sum();
    }

    /** The parts outside the trash that the app shows with the icon. */
    private int partsWithIcon(UUID split) {
        return (int) Await.value(mRepository.getParts(split)).stream().filter(e -> e.isSplit).count();
    }

    @Test
    public void links_comeBack_alsoInTheTrash() throws IOException {
        UUID other = UUID.randomUUID();
        ExpenseGroup food = addGroup("Food");
        ExpenseGroup trip = addGroup("Trip");
        ExpenseGroup gone = addGroup("Gone");
        Expense plain = addExpense(food, "Tea", 100);
        Expense milk = addPart(food, "Milk", 45_050, SPLIT);
        Expense soap = addPart(food, "Soap", 700, SPLIT);
        Expense moved = addPart(trip, "Towel", -900, SPLIT);
        Expense withGroup = addPart(gone, "Lamp", 1_000, SPLIT);
        Expense map = new Expense(UUID.randomUUID(), trip.id, "Map", DAY, 333, null, null, null, "n",
            "USD", "84.5", "INR", 28_139).withSplit(other);
        Expense guide = new Expense(UUID.randomUUID(), trip.id, "Guide", DAY, 666, null, null, null,
            null, "USD", "84.5", "INR", 56_277).withSplit(other);
        dao().insertExpenses(Arrays.asList(map, guide));
        addPhoto(milk, 0, (byte) 1);
        trash(soap);
        trash(guide);
        trash(gone);
        List<Object> before = everything();
        long total = total();
        backUp();
        String content = decrypted();
        assertEquals("only parts have the name", 7, content.split("\"split\":", -1).length);
        assertEquals(5, content.split("\"split\":\"" + SPLIT_TEXT + "\"", -1).length);

        newPhone();
        assertEquals(7, restore().expenses);
        assertEquals("every value of every expense", before, everything());
        assertEquals(total, total());
        assertNull(stored(plain).splitId);
        for (Expense part : Arrays.asList(milk, soap, moved, withGroup)) {
            assertEquals(part.title, SPLIT, stored(part).splitId);
        }
        assertNotNull(stored(soap).trashedAt);
        assertEquals(2, partsWithIcon(SPLIT));
        assertEquals("the other one is in the trash", 0, partsWithIcon(other));
        TrashItem inTrash = Await.value(mRepository.getTrash()).stream()
            .filter(item -> item.id.equals(guide.id)).findFirst().get();
        Await.<RestoreResult>result(c -> mRepository.restore(inTrash, c));
        assertEquals(2, partsWithIcon(other));
    }

    /** v7 reads format 1, and v8 to v11 read format 2. */
    @Test
    public void links_doNotRaiseTheFormat() throws IOException {
        ExpenseGroup food = addGroup("Food");
        addPart(food, "Milk", 1, SPLIT);
        addPart(food, "Soap", 2, SPLIT);
        backUp();
        assertTrue(decrypted().startsWith("{\"format\":1,"));
        dao().insertExpenses(Collections.singletonList(new Expense(UUID.randomUUID(), food.id, "Map",
            DAY, 1_000, null, null, null, null, "USD", "84.5", "INR", 84_500).withSplit(SPLIT)));
        backUp();
        assertTrue(decrypted().startsWith("{\"format\":2,"));
    }

    @Test
    public void links_comeBack_inAnAppWithAnotherMainCurrency() {
        Expense milk = addPart(addGroup("Food"), "Milk", 8_000, SPLIT);
        backUp();
        newPhone();
        Await.<Boolean>result(c -> mRepository.saveRate("USD", "80", c));
        Await.<Boolean>result(c -> mRepository.changeCurrency("USD", null, c));
        restore();
        assertEquals(SPLIT, stored(milk).splitId);
        assertEquals(8_000, stored(milk).amountMinor);
        assertEquals(100, stored(milk).mainMinor);
    }

    @Test
    public void restoringTwice_addsNothing() throws Exception {
        mRepository.purgeTrashNow(); // notes the time, or the first restore would date the trash anew
        ExpenseGroup food = addGroup("Food");
        addPart(food, "Milk", 80_000, SPLIT);
        addPart(food, "Soap", 40_000, SPLIT);
        trash(addPart(food, "Rice", 7, SPLIT));
        List<Object> before = everything();
        backUp();
        assertEquals("where it was made", 3, restore().alreadyPresent);
        assertEquals(before, everything());

        newPhone();
        assertEquals(3, restore().expenses);
        assertEquals(before, everything());
        for (int i = 0; i < 2; i++) {
            BackupResult again = restore();
            assertEquals(0, again.expenses);
            assertEquals(3, again.alreadyPresent);
            assertEquals(before, everything());
        }
    }

    @Test
    public void expenseThatIsThere_getsNoLink() throws IOException {
        ExpenseGroup food = addGroup("Food");
        Expense milk = addPart(food, "Milk", 80_000, SPLIT);
        Expense soap = addPart(food, "Soap", 40_000, SPLIT);
        Expense rice = addPart(food, "Rice", 7, SPLIT);
        Expense salt = addPart(food, "Salt", 8, SPLIT);
        backUp();
        UUID own = UUID.randomUUID();
        Expense undivided = new Expense(milk.id, food.id, "All of it", milk.date, 120_000);
        dao().updateExpense(undivided);
        dao().updateExpense(soap.withSplit(own));
        dao().updateExpense(rice.withSplit(null));
        trash(salt);
        Await.<Boolean>result(mRepository::emptyTrash);
        trash(rice);

        BackupResult result = restore();
        assertEquals("one is new, one was in the trash", 2, result.expenses);
        assertEquals(2, result.alreadyPresent);
        assertEquals(undivided, stored(milk));
        assertEquals(soap.withSplit(own), stored(soap));
        assertEquals("out of the trash, but as it was", rice.withSplit(null), stored(rice));
        assertEquals("only the new one has it", salt, stored(salt));
        assertEquals("a lone part looks like any expense", 0, partsWithIcon(SPLIT));
        List<Object> after = everything();
        assertEquals(4, restore().alreadyPresent);
        assertEquals(after, everything());
    }

    /** Examples E4 and E11 of the specification. */
    @Test
    public void oldBackupAfterASplit_changesNothing() throws IOException {
        ExpenseGroup food = addGroup("Food");
        UUID groceries = BuiltInLabels.CATEGORIES.get(0).id;
        UUID health = BuiltInLabels.CATEGORIES.get(1).id;
        RecurringRule rule = RecurringRule.create("BigBasket", 120_000, groceries, null, "Dec",
            food.id, Unit.MONTH, 1, LocalDate.of(2026, 3, 1), null);
        Await.<RecurringResult>result(c -> mRepository.addRule(rule, c));
        Expense whole = dao().allExpenses().get(0);
        addPhoto(whole, 0, (byte) 1);
        addPhoto(whole, 1, (byte) 2);
        List<Object> undivided = everything();
        backUp();
        byte[] old = Files.readAllBytes(mFile.toPath());

        Expense first = new Expense(whole.id, food.id, whole.title, whole.date, 80_000, groceries, null,
            null, "Dec").withSplit(SPLIT);
        Expense second = new Expense(UUID.randomUUID(), food.id, whole.title, whole.date, 40_000,
            health, null).withSplit(SPLIT);
        dao().updateExpense(first);
        dao().insertExpenses(Collections.singletonList(second));
        List<Object> split = everything();
        BackupResult result = restore();
        assertEquals(0, result.expenses + result.photos + result.rules);
        assertEquals(1, result.alreadyPresent);
        assertEquals(split, everything());
        assertEquals(120_000, total());

        backUp();
        newPhone();
        assertEquals(2, restore().expenses);
        assertEquals(split, everything());
        assertEquals(120_000, total());
        assertEquals(2, partsWithIcon(SPLIT));

        Files.write(mFile.toPath(), old);
        assertEquals("the old one also changes nothing there", 0, restore().expenses);
        assertEquals(split, everything());
        newPhone();
        restore();
        assertEquals(undivided, everything());
    }

    @Test
    public void strangeLink_isIgnored() throws IOException {
        writeFile(BackupContent.DATA_FILE, "{\"format\":1," + GROUP + "," + expense("5") + "}");
        restore();
        List<Object> withoutLink = everything();
        char[] long_ = new char[300_000];
        Arrays.fill(long_, 'a');
        for (String value : new String[] {"5", "-1", "1.5", "1e999", "true", "null", "{}", "[]",
            "{\"id\":\"" + SPLIT_TEXT + "\"}", "[\"" + SPLIT_TEXT + "\"]", "[[{\"a\":[null]}]]",
            "\"\"", "\" \"", "\"x\"", "\"null\"", "\"" + SPLIT_TEXT + "0\"",
            "\"" + SPLIT_TEXT.substring(1) + "\"", "\"" + SPLIT_TEXT.replace('a', 'g') + "\"",
            "\"0a1b2c3d-4e5f4a6b8c7d9e0f1a2b3c4d\"", "\"\\u0000\"",
            "\"" + new String(long_) + "\""}) {
            String name = value.substring(0, Math.min(value.length(), 50));
            newPhone();
            writeFile(BackupContent.DATA_FILE, "{\"format\":1," + GROUP + ","
                + expense("5,\"split\":" + value) + "}");
            assertEquals(name, 1, restore().expenses);
            assertEquals(name, withoutLink, everything());
        }
        for (String value : new String[] {SPLIT_TEXT, SPLIT_TEXT.toUpperCase(), SPLIT.toString()}) {
            newPhone();
            writeFile(BackupContent.DATA_FILE, "{\"format\":1," + GROUP + ","
                + expense("5,\"split\":\"" + value + "\"") + "}");
            restore();
            assertEquals(value, SPLIT, dao().allExpenses().get(0).splitId);
        }
    }

    // Files that cannot be used

    @Test
    public void wrongPassword() throws IOException {
        fill();
        backUp();
        newPhone();
        List<Object> before = everything();
        BackupResult result = restore("wrong".toCharArray());
        assertTrue(result.isWrongPassword());
        assertEquals(R.string.restore_wrong_password,
            BackupResult.describeRestoreFailure(result.error));
        assertEquals(before, everything());
        assertFalse(backUp().isWrongPassword());
    }

    @Test
    public void damagedFiles_changeNothing() throws IOException {
        fill();
        backUp();
        byte[] good = Files.readAllBytes(mFile.toPath());
        newPhone();
        Files.write(mFile.toPath(), Arrays.copyOf(good, good.length - 1));
        assertRestoreFails(Reason.DAMAGED, R.string.restore_damaged);
        byte[] changed = good.clone();
        changed[good.length - 40] ^= 1; // near the end, after everything else could be read
        Files.write(mFile.toPath(), changed);
        assertRestoreFails(Reason.DAMAGED, R.string.restore_damaged);
        Files.write(mFile.toPath(), "Group,Date,Amount".getBytes(StandardCharsets.UTF_8));
        assertRestoreFails(Reason.NOT_A_BACKUP, R.string.restore_not_a_backup);
        Files.write(mFile.toPath(), good);
        restore();
    }

    @Test
    public void missingFile() {
        assertTrue(!mFile.exists() || mFile.delete());
        BackupResult result = restore(PASSWORD);
        assertEquals(R.string.restore_failed, BackupResult.describeRestoreFailure(result.error));
    }

    /** Encrypts a content that this version of the app would not write. */
    private void writeFile(String... namesAndContents) throws IOException {
        try (OutputStream out = Files.newOutputStream(mFile.toPath());
             BackupCrypto.Writer encrypted = BackupCrypto.encrypt(
                 out, PASSWORD, 1_000, 1024, new byte[16], new byte[7])) {
            ZipOutputStream zip = new ZipOutputStream(encrypted);
            for (int i = 0; i < namesAndContents.length; i += 2) {
                zip.putNextEntry(new ZipEntry(namesAndContents[i]));
                zip.write(namesAndContents[i + 1].getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
            zip.finish();
            encrypted.finish();
        }
    }

    private static final String ID = "00000000-0000-0000-0000-00000000000";
    private static final String GROUP = "\"groups\":[{\"id\":\"" + ID + "1\",\"name\":\"Food\","
        + "\"created\":\"2026-03-01 08:00:00\",\"kind\":\"CUSTOM\"}]";

    private static String expense(String amount) {
        return "\"expenses\":[{\"id\":\"" + ID + "2\",\"group\":\"" + ID + "1\",\"title\":\"Tea\","
            + "\"date\":\"2026-03-01 08:00:00\",\"amount\":" + amount + "}]";
    }

    @Test
    public void contentsThatAreWrong() throws IOException {
        String[] wrong = {
            "", "[]", "{}", "{\"format\":0}", "{\"format\":1", "{\"format\":1," + expense("5") + "}",
            "{\"format\":1," + GROUP + "," + expense("\"much\"") + "}",
            "{\"format\":1,\"groups\":[{\"id\":\"" + ID + "1\"}]}",
            "{\"format\":1,\"rules\":[{\"id\":\"" + ID + "3\",\"title\":\"x\",\"amount\":1,"
                + "\"unit\":\"DAY\",\"every\":0,\"start\":\"2026-01-01\",\"activeFrom\":\"2026-01-01\","
                + "\"paused\":false,\"created\":\"2026-03-01 08:00:00\"}]}"};
        for (String data : wrong) {
            writeFile(BackupContent.DATA_FILE, data);
            assertRestoreFails(Reason.DAMAGED, R.string.restore_damaged);
        }
        writeFile("other.txt", "{\"format\":1}");
        assertRestoreFails(Reason.DAMAGED, R.string.restore_damaged);
        writeFile(BackupContent.DATA_FILE, "{\"format\":3,\"groups\":\"different\"}");
        assertRestoreFails(Reason.UNSUPPORTED_VERSION, R.string.restore_newer_version);
    }

    private static String rule(String start, String activeFrom) {
        return "\"rules\":[{\"id\":\"" + ID + "3\",\"title\":\"x\",\"amount\":1,"
            + "\"unit\":\"DAY\",\"every\":1,\"start\":\"" + start + "\",\"activeFrom\":\""
            + activeFrom + "\",\"paused\":false,\"created\":\"2026-03-01 08:00:00\"}]";
    }

    /** Whoever knows the password can put them there. They would make every start of the app fail. */
    @Test
    public void numbersThatTheAppCannotHandle_areRefused() throws IOException {
        String max = String.valueOf(Long.MAX_VALUE);
        String more = String.valueOf(Money.MAX_STORED_MINOR + 1);
        String[] wrong = {
            "{\"format\":1," + GROUP + "," + expense(max) + "}",
            "{\"format\":1," + GROUP + "," + expense(more) + "}",
            "{\"format\":1," + GROUP + "," + expense("-" + more) + "}",
            "{\"format\":1," + rule("0001-01-01", "0001-01-01") + "}",
            "{\"format\":1," + rule("+999999999-12-31", "2026-01-01") + "}",
            "{\"format\":1," + rule("2026-01-01", "+999999999-12-31") + "}"};
        for (String data : wrong) {
            writeFile(BackupContent.DATA_FILE, data);
            assertRestoreFails(Reason.DAMAGED, R.string.restore_damaged);
        }
        writeFile(BackupContent.DATA_FILE, "{\"format\":1," + GROUP + ","
            + expense(String.valueOf(-Money.MAX_STORED_MINOR)) + "}");
        assertEquals(1, restore().expenses);
    }

    /** A row of more than 2 MB can be written, but never read again. */
    @Test
    public void hugeTexts_doNotMakeTheAppUnusable() throws IOException {
        char[] x = new char[3_000_000];
        Arrays.fill(x, 'x');
        writeFile(BackupContent.DATA_FILE, "{\"format\":1," + GROUP.replace("Food", new String(x))
            + "," + expense("5").replace("Tea", new String(x)) + "}");
        restore();
        assertEquals(1, Await.value(mRepository.getGroupSummaries()).size());
        assertEquals(1, dao().allExpensesAndTrash().size());
    }

    @Test
    public void unknownAdditions_areSkipped() throws IOException {
        writeFile(BackupContent.DATA_FILE, "{\"format\":1,\"new\":[{\"a\":[1]}]," + GROUP + ","
                + expense("5,\"place\":{\"x\":1},\"old\":null") + "}", "new/file.bin", "x");
        assertEquals(1, restore().expenses);
        assertEquals(5, dao().allExpenses().get(0).amountMinor);
    }

    @Test
    public void namesInTheFile_leadNowhereElse() throws IOException {
        writeFile(BackupContent.DATA_FILE, "{\"format\":1," + GROUP + "," + expense("5")
                + ",\"photos\":[{\"id\":\"" + ID + "4\",\"expense\":\"" + ID + "2\",\"position\":0}]}",
            "../evil.jpg", "x", "photos/../../evil.jpg", "x", "photos/" + ID + "4.jpg", "photo");
        assertEquals(1, restore().photos);
        assertFalse(new File(mContext.getFilesDir(), "evil.jpg").exists());
        assertFalse(new File(mContext.getFilesDir().getParentFile(), "evil.jpg").exists());
        assertEquals(1, photoDirectory().list().length);
    }

    // Settings. What each value may be is in SettingsBackupTest.

    private SharedPreferences prefs(String file) {
        return mContext.getSharedPreferences(file, Context.MODE_PRIVATE);
    }

    /** All files with settings, to compare. */
    private List<Object> settings() {
        return Arrays.asList(new TreeMap<>(prefs(ThemePrefs.FILE).getAll()),
            new TreeMap<>(prefs(AutoBackup.PREFS_NAME).getAll()),
            new TreeMap<>(prefs(PinManager.PREFS_NAME).getAll()));
    }

    /** As {@link #newPhone}, and nothing has been set. */
    private void newPhoneWithoutSettings() {
        newPhone();
        for (String file : SettingsBackup.LEFT_OUT.keySet()) prefs(file).edit().clear().commit();
    }

    private void restoreFails(char[] password, int text) throws IOException {
        List<Object> before = everything();
        List<Object> settings = settings();
        BackupResult result = restore(password);
        assertEquals(text, BackupResult.describeRestoreFailure(result.error));
        assertFalse(result.settingsTakenOver);
        assertEquals(before, everything());
        assertEquals(settings, settings());
    }

    /**
     * Without telling AppCompat, which would create activities again that tests of other classes have
     * left open, on a main thread that no longer exists.
     */
    private void storeMode(ThemePrefs.Mode mode) {
        mContext.getSharedPreferences(ThemePrefs.FILE, Context.MODE_PRIVATE).edit()
            .putString(ThemePrefs.KEY_MODE, mode.key).commit();
    }

    @Test
    public void settings_comeBackOnANewPhone() throws IOException {
        UUID trip = addGroup("Trip").id;
        UUID food = addGroup("Food").id;
        Category pets = new Category(UUID.randomUUID(), "Pets", "pets", "red", null, 30);
        dao().insertCategory(pets);
        storeMode(ThemePrefs.Mode.DARK);
        ThemePrefs.setColourTheme(mContext, ColourTheme.DRACULA);
        HomeTotal.of(HomeTotal.Kind.THIS_YEAR).save(mContext);
        InsightsLayout.parse("types,estimate,months").save(mContext);
        InsightsChoice choice = new InsightsChoice();
        choice.categories = Arrays.asList(pets.id, SearchFilter.NOT_SET);
        choice.save(mContext);
        CompareChoice.setGroups(mContext, Arrays.asList(trip, food));
        CompareChoice.setView(mContext, CompareChoice.View.CATEGORIES);
        prefs(AutoBackup.PREFS_NAME).edit()
            .putString("frequency", "weekly").putInt("keep", 10).commit();
        List<Object> before = settings();
        backUp();
        assertEquals("a backup changes none", before, settings());

        newPhoneWithoutSettings();
        assertTrue(restore().settingsTakenOver);
        assertEquals(before, settings());
        assertFalse("nothing is left to do", restore().settingsTakenOver);
        assertEquals(before, settings());
    }

    @Test
    public void settingsOfAPhoneInUse_stay_andOnlyMissingOnesAreAdded() {
        storeMode(ThemePrefs.Mode.DARK);
        ThemePrefs.setColourTheme(mContext, ColourTheme.DRACULA);
        backUp();
        newPhoneWithoutSettings();
        addExpense(addGroup("Mine"), "Tea", 5);
        ThemePrefs.setColourTheme(mContext, ColourTheme.NORD);
        assertTrue(restore().settingsTakenOver);
        assertEquals(ColourTheme.NORD, ThemePrefs.colourTheme(mContext));
        assertEquals(ThemePrefs.Mode.DARK, ThemePrefs.mode(mContext));
        List<Object> after = settings();
        assertFalse(restore().settingsTakenOver);
        assertEquals(after, settings());
    }

    /** What the user chose has another id on this phone, but the same name. */
    @Test
    public void chosenCategoriesAndGroups_areFollowedToThoseOfTheApp() {
        ExpenseGroup trip = addGroup("Trip");
        ExpenseGroup food = addGroup("Food");
        ExpenseGroup gone = addGroup("Gone");
        UUID pets = UUID.randomUUID();
        dao().insertCategory(new Category(pets, "Pets", "pets", "red", null, 30));
        InsightsChoice choice = new InsightsChoice();
        choice.categories = Arrays.asList(UUID.randomUUID(), pets);
        choice.save(mContext);
        CompareChoice.setGroups(mContext, Arrays.asList(food.id, gone.id, trip.id));
        mDatabase.runInTransaction(() -> dao().trashGroup(gone.id, mNow.minusDays(1)));
        Await.<Boolean>result(mRepository::emptyTrash);
        backUp();

        newPhoneWithoutSettings();
        ExpenseGroup otherTrip = addGroup("Trip");
        UUID otherPets = UUID.randomUUID();
        dao().insertCategory(new Category(otherPets, "PETS", "home", "blue", null, 30));
        assertTrue(restore().settingsTakenOver);
        assertEquals(Collections.singletonList(otherPets), InsightsChoice.load(mContext).categories);
        assertEquals(Arrays.asList(food.id, otherTrip.id), CompareChoice.groups(mContext));
    }

    private static String backupWith(String settings) {
        return "{\"format\":1," + (settings.isEmpty() ? "" : "\"settings\":" + settings + ",") + GROUP
            + "," + expense("5") + "}";
    }

    /** Good, bad or no settings: the data is the same, and the restore is a success. */
    @Test
    public void settings_makeNoDifferenceToTheData() throws IOException {
        List<Object> expected = null;
        for (String settings : new String[] {"", "{\"colour_theme\":\"nord\",\"backup_keep\":7}", "{}",
            "null", "[]", "5", "\"dark\"", "{\"mode\":{\"a\":{\"b\":{\"c\":[{}]}}}}",
            "{\"colour_theme\":\"\",\"backup_keep\":1e999,\"home_total\":{\"home_total\":\"since\"},"
                + "\"compare\":{\"compare_groups\":\"x\"},\"insights_sections\":{},"
                + "\"insights_choices\":{\"insights_shares\":\"yes\"}}"}) {
            newPhoneWithoutSettings();
            writeFile(BackupContent.DATA_FILE, backupWith(settings));
            BackupResult result = restore();
            assertEquals(settings, 1, result.expenses);
            assertEquals(settings, settings.contains("nord"), result.settingsTakenOver);
            if (expected == null) expected = everything();
            assertEquals(settings, expected, everything());
        }
    }

    /** They come after the data. If they cannot be taken over, the data is in all the same. */
    @Test
    public void settingsThatFail_leaveTheRestoreASuccess() throws IOException {
        writeFile(BackupContent.DATA_FILE,
            backupWith("{\"colour_theme\":\"nord\",\"backup_keep\":7}"));
        newPhoneWithoutSettings();
        AutoBackup real = AutoBackup.getInstance();
        AutoBackup.setInstance(null);
        try {
            assertTrue(restore().settingsTakenOver);
        } finally {
            AutoBackup.setInstance(real);
        }
        assertEquals(ColourTheme.NORD, ThemePrefs.colourTheme(mContext));
        assertFalse(prefs(AutoBackup.PREFS_NAME).contains("keep"));
        assertEquals(1, dao().allExpenses().size());
    }

    @Test
    public void failedRestore_changesNoSettings() throws IOException {
        ThemePrefs.setColourTheme(mContext, ColourTheme.DRACULA);
        CompareChoice.setView(mContext, CompareChoice.View.TYPES);
        prefs(AutoBackup.PREFS_NAME).edit().putInt("keep", 10).commit();
        addExpense(addGroup("Food"), "Tea", 1);
        backUp();
        byte[] good = Files.readAllBytes(mFile.toPath());
        newPhoneWithoutSettings();
        storeMode(ThemePrefs.Mode.LIGHT);
        restoreFails("wrong".toCharArray(), R.string.restore_wrong_password);
        Files.write(mFile.toPath(), Arrays.copyOf(good, good.length - 1));
        restoreFails(PASSWORD, R.string.restore_damaged);

        // Damaged after the settings, and a currency that nothing connects with that of the app.
        writeFile(BackupContent.DATA_FILE, "{\"format\":1,\"settings\":{\"colour_theme\":\"nord\"},"
            + expense("5") + "}");
        restoreFails(PASSWORD, R.string.restore_damaged);
        writeFile(BackupContent.DATA_FILE, "{\"format\":2,\"settings\":{\"colour_theme\":\"nord\"},"
            + "\"currencies\":[{\"code\":\"USD\",\"rate\":\"1\",\"main\":true}]," + GROUP + ","
            + expense("5,\"currency\":\"USD\"") + "}");
        addExpense(addGroup("Mine"), "Bus", 2);
        restoreFails(PASSWORD, R.string.rate_missing);
    }

    @Test
    public void mainCurrency_staysWithThePhone_butTheThemeComesOver() throws IOException {
        addExpense(addGroup("Mine"), "Bus", 700);
        writeFile(BackupContent.DATA_FILE, "{\"format\":2,\"settings\":{\"colour_theme\":\"nord\","
            + "\"currency\":\"USD\"},\"currencies\":[{\"code\":\"USD\",\"rate\":\"1\",\"main\":true},"
            + "{\"code\":\"INR\",\"rate\":\"0.0125\",\"main\":false}]," + GROUP + ","
            + expense("5,\"currency\":\"USD\"") + "}");
        assertTrue(restore().settingsTakenOver);
        assertEquals(Rates.RUPEE, mDatabase.currencyDao().rates().main);
        assertEquals(Rates.RUPEE, AppCurrency.get(mContext));
        assertEquals(ColourTheme.NORD, ThemePrefs.colourTheme(mContext));
        long total = 0;
        for (Expense expense : dao().allExpenses()) total += expense.mainMinor;
        assertEquals(700 + 400, total);
    }

    /** What is in the file, as somebody sees it who knows the password. */
    private String decrypted() throws IOException {
        try (BackupCrypto.Verified backup =
                 BackupCrypto.open(() -> Files.newInputStream(mFile.toPath()), PASSWORD);
             ZipInputStream zip = new ZipInputStream(backup.content())) {
            assertEquals(BackupContent.DATA_FILE, zip.getNextEntry().getName());
            return new String(zip.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    @Test
    public void nothingAboutLockAndFolder_isInTheFile() throws IOException {
        SharedPreferences.Editor lock = prefs(PinManager.PREFS_NAME).edit();
        for (String key : new String[] {"pin.record", "answer.question", "answer.record"}) {
            lock.putString(key, "v1:secret of " + key);
        }
        for (String key : new String[] {"pin.fails", "pin.lastFail", "answer.bootRef"}) {
            lock.putLong(key, 987_654_321);
        }
        lock.commit();
        SharedPreferences.Editor auto = prefs(AutoBackup.PREFS_NAME).edit().putBoolean("enabled", true)
            .putBoolean("encrypted", true).putString("frequency", "monthly").putInt("keep", 12);
        for (String key : new String[] {
            "folder", "folder_name", "password", "last_success", "problem", "problem_at", "files"}) {
            auto.putString(key, "secret of " + key);
        }
        auto.commit();
        prefs(ThemePrefs.FILE).edit().putBoolean("open_2026", true).putString("currency", "CHF")
            .putString("mode", "dark").commit();
        prefs("trash").edit().putString("clock", "2026-03-15T11:59").commit();
        addGroup("Food");
        assertNull(backUp().error);

        String content = decrypted();
        assertTrue(content, content.endsWith("\"settings\":{\"mode\":\"dark\","
            + "\"backup_frequency\":\"monthly\",\"backup_keep\":12}}"));
        assertTrue(content.startsWith("{\"format\":1,"));
        for (String secret : new String[] {"secret", "987654321", "pin.", "answer", "lock",
            "enabled", "folder", "password", "encrypted", "files", "open_", "CHF", "2026-03-15T11"}) {
            assertFalse(secret, content.contains(secret));
        }
    }

    @Test
    public void withoutAnySettings_theFileIsAsBefore() throws IOException {
        for (String file : SettingsBackup.LEFT_OUT.keySet()) prefs(file).edit().clear().commit();
        backUp();
        assertFalse(decrypted().contains("settings"));
        assertFalse(restore().settingsTakenOver);
    }

    // Failures in between

    @Test
    public void restoreThatFailsWhileMovingPhotos_leavesNothing() throws IOException {
        Expense tea = addExpense(addGroup("Food"), "Tea", 1);
        for (int i = 0; i < 5; i++) addPhoto(tea, i, (byte) i);
        List<ExpensePhoto> photos = mDatabase.photoDao().all();
        backUp();
        newPhone();
        // A directory in the place of the fourth photo, which cannot be replaced by a file.
        File obstacle = mRepository.photos().file(photos.get(3).id);
        assertTrue(new File(obstacle, "x").mkdirs());
        BackupResult result = restore(PASSWORD);
        assertEquals(R.string.restore_failed, BackupResult.describeRestoreFailure(result.error));
        assertEquals(0, result.photos);
        assertTrue(dao().allGroupsAndTrash().isEmpty());
        assertTrue(mDatabase.photoDao().all().isEmpty());
        for (File file : photoDirectory().listFiles()) assertTrue(file.isDirectory());
        assertFalse(new File(mContext.getFilesDir(), "restore").exists());

        assertTrue(new File(obstacle, "x").delete() && obstacle.delete());
        assertEquals(5, restore().photos);
    }

    @Test
    public void leftoversOfARestore_areDeletedAtTheNextStart() throws IOException {
        File directory = new File(mContext.getFilesDir(), "restore");
        assertTrue(directory.mkdirs());
        Files.write(new File(directory, "x").toPath(), new byte[5]);
        mRepository.backupJob().deleteLeftovers();
        assertFalse(directory.exists());
        mRepository.backupJob().deleteLeftovers();
    }

    /** A file in memory that can go wrong in several ways. */
    private static class Target implements BackupTarget {
        byte[] content = new byte[0];
        boolean deleted;
        ByteArrayOutputStream out;

        @NonNull
        @Override
        public OutputStream openOutput() throws IOException {
            out = new ByteArrayOutputStream() {
                @Override
                public void close() {
                    content = toByteArray();
                }
            };
            return out;
        }

        @NonNull
        @Override
        public InputStream openInput() throws IOException {
            return new ByteArrayInputStream(content);
        }

        @Override
        public void delete() {
            deleted = true;
        }
    }

    private BackupResult write(Target target) {
        return BackupResult.of(() -> mRepository.backupJob().write(target, PASSWORD, mNow));
    }

    @Test
    public void writing_isCheckedAndCleanedUp() throws IOException {
        fill();
        Target good = new Target();
        assertNull(write(good).error);
        assertFalse(good.deleted);

        Target full = new Target() {
            @NonNull
            @Override
            public OutputStream openOutput() {
                return new OutputStream() {
                    private int mSpace = 100_000;

                    @Override
                    public void write(int b) throws IOException {
                        if (mSpace-- == 0) throw new IOException("write failed: ENOSPC");
                    }
                };
            }
        };
        assertNotNull(write(full).error);
        assertTrue(full.deleted);

        Target losesTheEnd = new Target() {
            @NonNull
            @Override
            public InputStream openInput() {
                return new ByteArrayInputStream(content, 0, content.length - 1);
            }
        };
        BackupResult result = write(losesTheEnd);
        assertEquals(R.string.backup_check_failed,
            BackupResult.describeWriteFailure(result.error));
        assertTrue(losesTheEnd.deleted);

        // An older backup with the same password is complete, but it is not the one just written.
        Target stale = new Target() {
            @NonNull
            @Override
            public InputStream openInput() {
                return new ByteArrayInputStream(good.content);
            }
        };
        assertEquals(R.string.backup_check_failed,
            BackupResult.describeWriteFailure(write(stale).error));
    }

    /** More photos than there is memory go through, in both directions. */
    @Test
    public void photosAreNeverAllInMemory() throws Exception {
        File photo = new File(mContext.getCacheDir(), "large.jpg");
        Files.write(photo.toPath(), new byte[8 * 1024 * 1024]);
        BackupContent.Data data = new BackupContent.Data();
        long count = Runtime.getRuntime().maxMemory() / photo.length() + 1;
        for (int i = 0; i < count; i++) {
            data.photos.add(new ExpensePhoto(UUID.randomUUID(), UUID.randomUUID(), 0));
        }
        PipedInputStream in = new PipedInputStream(1 << 20);
        PipedOutputStream out = new PipedOutputStream(in);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Thread writer = new Thread(() -> {
            try (OutputStream closed = out) {
                assertEquals(0, BackupContent.write(closed, data, id -> photo, mNow));
            } catch (Throwable e) {
                failure.set(e);
            }
        });
        writer.start();
        BackupContent.Reader reader = new BackupContent.Reader(in);
        assertEquals(count, reader.readData().photos.size());
        UUID last = data.photos.get((int) count - 1).id;
        File directory = new File(mContext.getCacheDir(), "copies");
        assertTrue(directory.mkdirs());
        Map<UUID, File> copies =
            reader.readPhotos(Collections.singletonList(last), directory);
        writer.join();
        assertNull(failure.get());
        assertEquals(photo.length(), copies.get(last).length());
    }

    @Test
    public void editingGoesOnDuringABackup() throws Exception {
        ExpenseGroup food = addGroup("Food");
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch goOn = new CountDownLatch(1);
        Target slow = new Target() {
            @NonNull
            @Override
            public OutputStream openOutput() throws IOException {
                started.countDown();
                try {
                    assertTrue(goOn.await(20, TimeUnit.SECONDS));
                } catch (InterruptedException e) {
                    throw new IOException(e);
                }
                return super.openOutput();
            }
        };
        mRepository.backupExecutor().execute(() -> write(slow));
        assertTrue(started.await(10, TimeUnit.SECONDS));
        Expense tea = new Expense(UUID.randomUUID(), food.id, "Tea", DAY, 1);
        assertTrue(Await.<Boolean>result(c -> mRepository.addExpense(tea, c)));
        goOn.countDown();
        mRepository.backupExecutor().submit(() -> {}).get();
        assertFalse(slow.deleted);
    }
}
