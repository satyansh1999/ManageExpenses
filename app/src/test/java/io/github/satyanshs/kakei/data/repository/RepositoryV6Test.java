package io.github.satyanshs.kakei.data.repository;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.database.Cursor;
import android.net.Uri;

import androidx.annotation.Nullable;
import androidx.lifecycle.MutableLiveData;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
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
import java.util.UUID;

import io.github.satyanshs.kakei.R;
import io.github.satyanshs.kakei.data.database.BuiltInLabels;
import io.github.satyanshs.kakei.data.database.ExpenseDao;
import io.github.satyanshs.kakei.data.database.ExpenseDatabase;
import io.github.satyanshs.kakei.data.model.Category;
import io.github.satyanshs.kakei.data.model.Expense;
import io.github.satyanshs.kakei.data.model.ExpenseGroup;
import io.github.satyanshs.kakei.data.model.ExpenseItem;
import io.github.satyanshs.kakei.data.model.GroupSummary;
import io.github.satyanshs.kakei.data.model.ImportRow;
import io.github.satyanshs.kakei.data.model.SpendType;
import io.github.satyanshs.kakei.data.model.TitleSuggestion;
import io.github.satyanshs.kakei.data.model.TrashItem;
import io.github.satyanshs.kakei.logic.insights.Comparison;
import io.github.satyanshs.kakei.logic.search.SearchFilter;
import io.github.satyanshs.kakei.logic.search.SearchResult;
import io.github.satyanshs.kakei.testing.Await;
import io.github.satyanshs.kakei.testing.Screens;

/** What v6 added to the repository: kinds of groups, bulk changes, trash, labels, import rows. */
@RunWith(AndroidJUnit4.class)
public class RepositoryV6Test {
    private static final LocalDateTime DAY = LocalDateTime.of(2026, 3, 1, 8, 0);
    private static final UUID FOOD = BuiltInLabels.CATEGORIES.get(0).id;
    private static final UUID TRAVEL = BuiltInLabels.CATEGORIES.get(2).id;
    private static final String V4 = "Group,Date,Amount,Description\n";
    private static final String V5 = "Group,Date,Amount,Description,ID\n";
    private static final String DATE = "\"Sun, Mar 01, 2026 08:00:00\"";

    private final Context mContext = ApplicationProvider.getApplicationContext();
    private final File mFile = new File(mContext.getCacheDir(), "v6-test.csv");
    private LocalDateTime mNow = LocalDateTime.of(2026, 3, 15, 12, 0);
    private ExpenseDatabase mDatabase;
    private ExpenseDao mDao;
    private ExpenseRepository mRepository;

    @Before
    public void open() {
        mDatabase = ExpenseDatabase.builder(mContext, null).allowMainThreadQueries().build();
        mDao = mDatabase.expenseDao();
        mRepository = new ExpenseRepository(mContext, mDatabase, () -> mNow);
    }

    @After
    public void close() {
        mDatabase.close();
        mFile.delete();
    }

    private ExpenseGroup group(String name) {
        ExpenseGroup group = new ExpenseGroup(UUID.randomUUID(), name, DAY);
        mDao.insertGroup(group);
        return group;
    }

    private Expense expense(ExpenseGroup group, String title, long amount) {
        Expense expense = new Expense(UUID.randomUUID(), group.id, title, DAY, amount);
        mDao.insertExpenses(Collections.singletonList(expense));
        return expense;
    }

    private GroupResult addMonth(int year, int month) {
        return Await.result(c -> mRepository.addMonthGroup(YearMonth.of(year, month), c));
    }

    private UndoToken delete(Expense... expenses) {
        List<UUID> ids = new ArrayList<>();
        for (Expense expense : expenses) ids.add(expense.id);
        return Await.result(c -> mRepository.deleteExpenses(ids, c));
    }

    private UndoToken delete(ExpenseGroup group) {
        return Await.result(c -> mRepository.deleteGroup(group.id, c));
    }

    private boolean undo(UndoToken token) {
        return Await.<Boolean>result(c -> mRepository.undo(token, c));
    }

    private List<TrashItem> trash() {
        return Await.value(mRepository.getTrash());
    }

    private TrashItem trashed(UUID id) {
        for (TrashItem item : trash()) if (item.id.equals(id)) return item;
        throw new AssertionError("not in the trash");
    }

    private RestoreResult restore(UUID id) {
        TrashItem item = trashed(id);
        return Await.result(c -> mRepository.restore(item, c));
    }

    private ExpenseRepository.TransferResult importText(String text) throws Exception {
        Files.write(mFile.toPath(), text.getBytes(StandardCharsets.UTF_8));
        return Await.result(c -> mRepository.importCsv(Uri.fromFile(mFile), c));
    }

    private void assertImport(String text, int added, int present, int unreadable) throws Exception {
        ExpenseRepository.TransferResult result = importText(text);
        if (result.error != null) throw new AssertionError(result.error);
        assertEquals("added", added, result.expenses);
        assertEquals("present", present, result.alreadyPresent);
        assertEquals("unreadable", unreadable, result.unreadable);
    }

    private String exportText() throws Exception {
        ExpenseRepository.TransferResult result =
            Await.result(c -> mRepository.exportCsv(Uri.fromFile(mFile), c));
        assertNull(result.error);
        return new String(Files.readAllBytes(mFile.toPath()), StandardCharsets.UTF_8);
    }

    /** All rows of all tables, to compare states. */
    private List<List<?>> everything() {
        return Arrays.asList(new HashSet<>(mDao.allGroupsAndTrash()).stream()
                .sorted((a, b) -> a.id.compareTo(b.id)).collect(java.util.stream.Collectors.toList()),
            mDao.allExpensesAndTrash().stream()
                .sorted((a, b) -> a.id.compareTo(b.id)).collect(java.util.stream.Collectors.toList()),
            mDao.allCategories(), mDao.allTypes());
    }

    // Groups

    @Test
    public void monthGroups() {
        GroupResult march = addMonth(2026, 3);
        assertTrue(march.isSaved());
        assertEquals("Mar 2026", march.group.name);
        assertEquals(march.group, mDao.findGroup(march.group.id));
        GroupResult again = addMonth(2026, 3);
        assertEquals(GroupResult.Status.MONTH_TAKEN, again.status);
        assertEquals(march.group, again.group);
        // Taken under another name too.
        mDao.insertGroup(ExpenseGroup.month(UUID.randomUUID(), "april 26", DAY, YearMonth.of(2026, 4)));
        assertEquals(GroupResult.Status.MONTH_TAKEN, addMonth(2026, 4).status);
        group("May 2026");
        assertEquals(GroupResult.Status.NAME_TAKEN, addMonth(2026, 5).status);
        assertEquals(3, mDao.allGroups().size());
    }

    @Test
    public void customGroups() {
        LocalDate start = LocalDate.of(2026, 1, 5);
        GroupResult trip = Await.result(
            c -> mRepository.addCustomGroup("  Goa ", start, start, c));
        assertEquals(ExpenseGroup.custom(trip.group.id, "Goa", mNow, start, start), trip.group);
        assertEquals(trip.group, mDao.findGroup(trip.group.id));
        assertEquals(GroupResult.Status.END_BEFORE_START, Await.<GroupResult>result(
            c -> mRepository.addCustomGroup("Rome", start, start.minusDays(1), c)).status);
        assertEquals(GroupResult.Status.NAME_MISSING, Await.<GroupResult>result(
            c -> mRepository.addCustomGroup(" ", null, null, c)).status);
        assertEquals(GroupResult.Status.NAME_TAKEN, Await.<GroupResult>result(
            c -> mRepository.addCustomGroup("Goa", null, null, c)).status);
    }

    @Test
    public void switchingTheKindKeepsTheExpenses() {
        ExpenseGroup trip = group("Goa");
        Expense taxi = expense(trip, "Taxi", 5);
        GroupResult month = Await.result(
            c -> mRepository.changeToMonthGroup(trip.id, YearMonth.of(2026, 2), c));
        assertEquals(ExpenseGroup.month(trip.id, "Feb 2026", DAY, YearMonth.of(2026, 2)), month.group);
        GroupResult custom = Await.result(
            c -> mRepository.changeToCustomGroup(trip.id, "Goa", null, null, c));
        assertEquals(trip, custom.group);
        assertEquals(trip, mDao.findGroup(trip.id));
        assertEquals(taxi, mDao.findExpense(taxi.id));
        assertEquals(GroupResult.Status.GONE, Await.<GroupResult>result(
            c -> mRepository.changeToMonthGroup(UUID.randomUUID(), YearMonth.of(2026, 2), c)).status);
    }

    @Test
    public void monthNamesStayAsWritten() {
        ExpenseGroup march = group("March 2026");
        Await.result(c -> mRepository.changeToMonthGroup(march.id, YearMonth.of(2026, 3), cast(c)));
        Await.result(c -> mRepository.changeToMonthGroup(march.id, YearMonth.of(2026, 3), cast(c)));
        assertEquals("March 2026", mDao.findGroup(march.id).name);
        Await.result(c -> mRepository.changeToMonthGroup(march.id, YearMonth.of(2026, 4), cast(c)));
        assertEquals("Apr 2026", mDao.findGroup(march.id).name);
    }

    /** For calls whose result does not matter. */
    @SuppressWarnings("unchecked")
    private static <T> ExpenseRepository.Callback<T> cast(ExpenseRepository.Callback<?> callback) {
        return (ExpenseRepository.Callback<T>) callback;
    }

    @Test
    public void totals() {
        ExpenseGroup jan = addMonth(2026, 1).group;
        ExpenseGroup mar = addMonth(2026, 3).group;
        ExpenseGroup old = group("Old");
        ExpenseGroup gone = group("Gone");
        Expense tea = expense(mar, "Tea", 500);
        expense(mar, "Bus", 250);
        expense(old, "Refund", -100);
        expense(gone, "x", 9999);
        Expense deleted = expense(old, "y", 7777);
        Await.result(c -> mRepository.setLabels(Collections.singleton(tea.id),
            LabelChange.NONE.category(FOOD), cast(c)));
        delete(gone);
        delete(deleted);
        assertEquals(Arrays.asList(new GroupSummary(mar, 750, 2, 1, 0), new GroupSummary(jan, 0, 0, 0, 0),
            new GroupSummary(old, -100, 1, 1, 0)), Await.value(mRepository.getGroupSummaries()));
        assertEquals(new GroupSummary(mar, 750, 2, 1, 0), Await.value(mRepository.getGroupSummary(mar.id)));
        assertNull(Await.value(mRepository.getGroupSummary(gone.id)));
        assertNull(Await.value(mRepository.getGroup(gone.id)));
        assertEquals(650L, (long) Await.value(mRepository.getOverallTotal()));
    }

    // Expenses

    @Test
    public void addingTwiceAddsOnce() {
        ExpenseGroup food = group("Food");
        Expense tea = new Expense(UUID.randomUUID(), food.id, "Tea", DAY, 5, FOOD, BuiltInLabels.NEED);
        for (int i = 0; i < 2; i++) {
            assertTrue(Await.<Boolean>result(c -> mRepository.addExpense(tea, c)));
        }
        assertEquals(Collections.singletonList(tea), mDao.allExpenses());
        ExpenseItem item = Await.value(mRepository.getExpenseItems(food.id)).get(0);
        assertEquals(new ExpenseItem(tea, "Food", "Food", "food", "orange", "Need", "blue"), item);
    }

    @Test
    public void goneGroupsAndLabels() {
        ExpenseGroup food = group("Food");
        ExpenseGroup gone = group("Gone");
        Expense tea = expense(food, "Tea", 5);
        delete(gone);
        Expense moved = new Expense(tea.id, gone.id, "Tea", DAY, 5);
        assertFalse(Await.<Boolean>result(c -> mRepository.updateExpense(moved, c)));
        assertFalse(Await.<Boolean>result(
            c -> mRepository.addExpense(moved.copy(UUID.randomUUID(), DAY), c)));
        assertFalse(Await.<Boolean>result(
            c -> mRepository.moveExpenses(Collections.singleton(tea.id), gone.id, c)));
        assertEquals(tea, mDao.findExpense(tea.id));
        // A category that was deleted while the editor was open.
        Expense labelled = tea.withLabels(UUID.randomUUID(), BuiltInLabels.WANT);
        assertTrue(Await.<Boolean>result(c -> mRepository.updateExpense(labelled, c)));
        assertEquals(tea.withLabels(null, BuiltInLabels.WANT), mDao.findExpense(tea.id));
        // An expense that was deleted while the editor was open.
        delete(tea);
        assertFalse(Await.<Boolean>result(c -> mRepository.updateExpense(tea, c)));
        assertNull(mDao.findExpense(tea.id));
    }

    @Test
    public void duplicate() {
        ExpenseGroup feb = addMonth(2026, 2).group;
        Expense tea = new Expense(UUID.randomUUID(), feb.id, "Tea", DAY, 5, FOOD, BuiltInLabels.NEED);
        mDao.insertExpenses(Collections.singletonList(tea));
        Expense copy = Await.result(c -> mRepository.loadDuplicate(tea.id, c));
        assertNotEquals(tea.id, copy.id);
        assertEquals(tea.copy(copy.id, LocalDateTime.of(2026, 2, 28, 12, 0)), copy);
        assertEquals("not saved yet", 1, mDao.allExpenses().size());
        assertNull(Await.<Expense>result(c -> mRepository.loadDuplicate(UUID.randomUUID(), c)));
    }

    /** More than the 999 ids that SQLite takes in one statement on old versions of Android. */
    @Test
    public void bulkChanges() {
        ExpenseGroup food = group("Food");
        ExpenseGroup trip = group("Trip");
        List<Expense> expenses = new ArrayList<>();
        List<UUID> ids = new ArrayList<>();
        for (int i = 0; i < 2345; i++) {
            Expense expense = new Expense(UUID.randomUUID(), food.id, "x", DAY, i);
            expenses.add(expense);
            ids.add(expense.id);
        }
        mDao.insertExpenses(expenses);
        Expense other = expense(food, "other", 1);

        assertEquals(2345, (int) Await.<Integer>result(c -> mRepository.setLabels(ids,
            LabelChange.NONE.category(FOOD).type(BuiltInLabels.WANT), c)));
        Await.result(c -> mRepository.setLabels(ids, LabelChange.NONE.type(null), cast(c)));
        assertEquals(expenses.get(9).withLabels(FOOD, null), mDao.findExpense(ids.get(9)));
        assertEquals(other, mDao.findExpense(other.id));

        assertTrue(Await.<Boolean>result(c -> mRepository.moveExpenses(ids, trip.id, c)));
        assertEquals(2345, Await.value(mRepository.getExpenses(trip.id)).size());
        List<List<?>> before = everything();
        UndoToken token = Await.result(c -> mRepository.deleteExpenses(ids, c));
        assertEquals(2345, token.expenseCount());
        assertEquals(Collections.singletonList(other), mDao.allExpenses());
        assertTrue(undo(token));
        assertEquals(before, everything());
    }

    // Undo and trash

    @Test
    public void undoRestoresExactlyWhatWasThere() {
        ExpenseGroup food = group("Food");
        Expense tea = expense(food, "Tea", 5);
        Expense early = expense(food, "Deleted earlier", 5);
        delete(early);
        mNow = mNow.plusDays(1);
        List<List<?>> before = everything();
        assertTrue(undo(delete(tea)));
        assertEquals(before, everything());
        assertTrue(undo(delete(food)));
        assertEquals("the other one is still in the trash", before, everything());
        UndoToken all = Await.result(mRepository::deleteAll);
        assertTrue(mDao.allGroups().isEmpty() && mDao.allExpenses().isEmpty());
        assertTrue(undo(all));
        assertEquals(before, everything());
        assertFalse("a second tap does nothing", undo(all));
        assertEquals(before, everything());
        assertTrue(delete(early).isEmpty());
    }

    @Test
    public void trashShowsGroupsAndSingleExpenses() {
        ExpenseGroup food = group("Food");
        expense(food, "Tea", 500);
        expense(food, "Bus", 250);
        Expense early = expense(food, "Early", 7);
        delete(early);
        mNow = mNow.plusHours(1);
        delete(food);
        assertEquals(Arrays.asList(
            new TrashItem(food.id, true, "Food", null, false, mNow, 750, 2, 3, null),
            new TrashItem(early.id, false, "Early", "Food", true, mNow.minusHours(1), 7, 0, 0, "INR")), trash());
        assertEquals(mNow.plusDays(30), trash().get(0).removalDate());
    }

    @Test
    public void restoringAnExpenseBringsBackItsGroup() {
        ExpenseGroup food = group("Food");
        Expense tea = expense(food, "Tea", 5);
        Expense bus = expense(food, "Bus", 5);
        delete(bus);
        delete(food);
        group("Food"); // the name is taken in the meantime
        RestoreResult result = restore(bus.id);
        assertTrue(result.restored);
        assertEquals("Food (2)", result.newGroupName);
        assertEquals(food.restoredAs("Food (2)"), result.groupBroughtBack);
        assertEquals(new HashSet<>(Arrays.asList(tea, bus)), new HashSet<>(mDao.allExpenses()));
        assertTrue(trash().isEmpty());
    }

    @Test
    public void restoringOneByOne() {
        ExpenseGroup food = group("Food");
        Expense tea = expense(food, "Tea", 5);
        Expense bus = expense(food, "Bus", 5);
        delete(tea, bus);
        TrashItem item = trashed(tea.id);
        assertNull(restore(tea.id).groupBroughtBack);
        assertEquals(Collections.singletonList(tea), mDao.allExpenses());
        assertFalse(Await.<RestoreResult>result(c -> mRepository.restore(item, c)).restored);
        // Three groups of one name.
        delete(food);
        ExpenseGroup second = group("Food");
        delete(second);
        group("Food");
        assertEquals("Food (2)", restore(food.id).newGroupName);
        assertEquals("Food (3)", restore(second.id).newGroupName);
    }

    @Test
    public void deletingForGood() {
        ExpenseGroup food = group("Food");
        ExpenseGroup trip = group("Trip");
        Expense tea = expense(food, "Tea", 5);
        Expense bus = expense(food, "Bus", 5);
        Expense taxi = expense(trip, "Taxi", 5);
        delete(tea);
        TrashItem item = trashed(tea.id);
        assertTrue(Await.<Boolean>result(c -> mRepository.deleteForGood(item, c)));
        assertNull(mDao.findExpenseOrTrash(tea.id));
        assertFalse(Await.<Boolean>result(c -> mRepository.deleteForGood(item, c)));
        // Not if it was restored on another screen.
        delete(bus);
        TrashItem stale = trashed(bus.id);
        restore(bus.id);
        assertFalse(Await.<Boolean>result(c -> mRepository.deleteForGood(stale, c)));
        delete(food);
        delete(taxi);
        assertTrue(Await.<Boolean>result(mRepository::emptyTrash));
        assertTrue(trash().isEmpty());
        assertEquals(Collections.singletonList(trip), mDao.allGroupsAndTrash());
        assertTrue(mDao.allExpensesAndTrash().isEmpty());
    }

    private void purge() {
        mRepository.purgeTrash();
        Await.result(c -> mRepository.loadExpense(UUID.randomUUID(), cast(c))); // it has no callback
    }

    /** Starts the app after some days. */
    private void startAfterDays(int days) {
        mNow = mNow.plusDays(days);
        purge();
    }

    @Test
    public void purgesWhatWasDueAtAnEarlierStart() {
        ExpenseGroup food = group("Food");
        ExpenseGroup trip = group("Trip");
        Expense tea = expense(food, "Tea", 5);
        Expense taxi = expense(trip, "Taxi", 5);
        Expense stays = expense(food, "Stays", 5);
        delete(tea);
        mNow = mNow.plusDays(1);
        delete(trip);
        startAfterDays(29); // tea is due, but this start alone does not count
        startAfterDays(0);
        assertEquals(2, trash().size());
        startAfterDays(1);
        assertNull(mDao.findExpenseOrTrash(tea.id));
        assertNotNull(mDao.findExpenseOrTrash(taxi.id));
        startAfterDays(1);
        assertTrue(trash().isEmpty());
        assertEquals(Collections.singletonList(food), mDao.allGroupsAndTrash());
        assertEquals(Collections.singletonList(stays), mDao.allExpensesAndTrash());
    }

    /** The app is used every ten days only: that is enough for the trash to be emptied. */
    @Test
    public void purgesWithFewStarts() {
        delete(expense(group("Food"), "Tea", 5));
        for (int i = 0; i < 3; i++) startAfterDays(10);
        assertEquals(1, trash().size());
        startAfterDays(10);
        assertTrue(trash().isEmpty());
    }

    @Test
    public void purgeSparesAnExpenseDeletedAfterItsGroup() {
        ExpenseGroup food = group("Food");
        Expense tea = expense(food, "Tea", 5);
        delete(tea);
        mNow = mNow.minusHours(20); // travelled to another time zone
        delete(food);
        mNow = mNow.plusDays(30).plusHours(10);
        purge();
        startAfterDays(1);
        assertNotNull(mDao.findExpenseOrTrash(tea.id));
        startAfterDays(1);
        assertTrue(mDao.allGroupsAndTrash().isEmpty());
    }

    /** Wrong clocks, each for several starts within a day. The trash gets its full time after it. */
    @Test
    public void aWrongClockNeverShortensTheTime() {
        LocalDateTime right = mNow;
        for (LocalDateTime wrong : new LocalDateTime[] {LocalDateTime.of(1970, 1, 1, 0, 5),
            right.minusDays(45), right.plusDays(20), right.plusDays(400)}) {
            mNow = right;
            ExpenseGroup food = group("Food");
            Expense before = expense(food, "Before", 5);
            Expense during = expense(food, "During", 5);
            ExpenseGroup trip = group("Trip");
            delete(before);
            startAfterDays(15);
            mNow = wrong.plusDays(15);
            for (int i = 0; i < 3; i++) purge();
            delete(during);
            delete(trip);
            mNow = right.plusDays(15);
            purge();
            for (TrashItem item : trash()) {
                assertEquals("shows the new date", mNow.plusDays(30), item.removalDate());
            }
            for (int day = 1; day <= 30; day++) startAfterDays(1);
            assertEquals(wrong.toString(), 3, trash().size());
            startAfterDays(1);
            assertTrue(trash().isEmpty());
            mDao.trashGroup(food.id, mNow);
            mDao.deleteAllTrashedGroups();
        }
    }

    /** After a long time without the app nobody knows whether the clock is right. */
    @Test
    public void aLongPauseStartsTheTimeAgain() {
        delete(expense(group("Food"), "Tea", 5));
        startAfterDays(200);
        startAfterDays(1);
        assertEquals(1, trash().size());
        assertEquals(mNow.plusDays(29), trash().get(0).removalDate());
        startAfterDays(29);
        startAfterDays(1);
        assertTrue(trash().isEmpty());
    }

    // Categories and types

    @Test
    public void categories() {
        assertEquals(BuiltInLabels.CATEGORIES, Await.value(mRepository.getCategories()));
        assertEquals(LabelResult.NAME_TAKEN, Await.<LabelResult>result(
            c -> mRepository.addCategory(" fOOD ", "food", "red", null, true, c)));
        assertEquals(LabelResult.NAME_MISSING, Await.<LabelResult>result(
            c -> mRepository.addCategory(" ", "food", "red", null, true, c)));
        assertEquals(LabelResult.SAVED, Await.<LabelResult>result(
            c -> mRepository.addCategory("\u00C9cole ", "book", "red", BuiltInLabels.WANT, true, c)));
        assertEquals("not only for a to z", LabelResult.NAME_TAKEN, Await.<LabelResult>result(
            c -> mRepository.addCategory("\u00E9COLE", "book", "red", null, true, c)));
        List<Category> all = Await.value(mRepository.getCategories());
        Category school = all.get(all.size() - 1);
        assertEquals(new Category(school.id, "\u00C9cole", "book", "red", BuiltInLabels.WANT, 12), school);

        Category renamed = new Category(school.id, "\u00E9cole", "star", "blue", null, 12);
        assertEquals(LabelResult.SAVED,
            Await.<LabelResult>result(c -> mRepository.updateCategory(renamed, c)));
        assertTrue(mDao.allCategories().contains(renamed));
        assertEquals(LabelResult.NAME_TAKEN, Await.<LabelResult>result(c -> mRepository.updateCategory(
            new Category(school.id, "Food", "star", "blue", null, 12), c)));
        assertEquals(LabelResult.GONE, Await.<LabelResult>result(c -> mRepository.updateCategory(
            new Category(UUID.randomUUID(), "New", "star", "blue", null, 12), c)));
    }

    @Test
    public void deletingLabelsMakesExpensesNotSet() {
        ExpenseGroup food = group("Food");
        Expense tea = expense(food, "Tea", 5).withLabels(FOOD, BuiltInLabels.NEED);
        Expense bus = expense(food, "Bus", 5).withLabels(TRAVEL, BuiltInLabels.NEED);
        Expense old = expense(food, "In the trash", 5).withLabels(FOOD, null);
        mDao.updateExpenses(Arrays.asList(tea, bus, old));
        delete(old);
        assertEquals(2, (int) Await.<Integer>result(c -> mRepository.countExpensesWithCategory(FOOD, c)));
        assertEquals(1, (int) Await.<Integer>result(c -> mRepository.countInTrash(FOOD, c)));
        assertEquals(2, (int) Await.<Integer>result(c -> mRepository.deleteCategory(FOOD, c)));
        assertEquals(tea.withLabels(null, BuiltInLabels.NEED), mDao.findExpense(tea.id));
        assertNull(mDao.findExpenseOrTrash(old.id).categoryId);
        assertEquals(2, (int) Await.<Integer>result(
            c -> mRepository.countExpensesWithType(BuiltInLabels.NEED, c)));
        assertEquals(2, (int) Await.<Integer>result(
            c -> mRepository.deleteType(BuiltInLabels.NEED, c)));
        assertEquals(bus.withLabels(TRAVEL, null), mDao.findExpense(bus.id));
        for (Category category : mDao.allCategories()) {
            assertNotEquals(BuiltInLabels.NEED, category.usualTypeId);
        }
    }

    @Test
    public void types() {
        assertEquals(LabelResult.NAME_TAKEN,
            Await.<LabelResult>result(c -> mRepository.addType("need", "red", c)));
        assertEquals(LabelResult.SAVED,
            Await.<LabelResult>result(c -> mRepository.addType("Luxury", "red", c)));
        List<SpendType> all = Await.value(mRepository.getTypes());
        assertEquals("Luxury", all.get(3).name);
        assertEquals(LabelResult.SAVED, Await.<LabelResult>result(
            c -> mRepository.updateType(new SpendType(BuiltInLabels.NEED, "Must", "blue", 0), c)));
        assertEquals("Must", mDao.allTypes().get(0).name);
    }

    // Search, suggestions, comparison

    @Test
    public void searchFollowsFilterAndData() {
        ExpenseGroup food = group("Food");
        expense(food, "Tea", 5);
        Expense iced = expense(food, "Iced t\u00E9a", 7);
        delete(expense(food, "Tea in the trash", 9));
        MutableLiveData<SearchFilter> filter = new MutableLiveData<>(SearchFilter.ALL.withText("tea"));
        androidx.lifecycle.LiveData<SearchResult> results = mRepository.search(filter);
        List<SearchResult> seen = new ArrayList<>();
        results.observeForever(seen::add);
        Screens.waitUntil(() -> !seen.isEmpty());
        assertEquals(2, seen.get(0).items.size());
        assertEquals(12, seen.get(0).totalMinor);
        filter.setValue(SearchFilter.ALL.withText("iced"));
        Screens.waitUntil(() -> seen.get(seen.size() - 1).items.size() == 1);
        delete(iced);
        Screens.waitUntil(() -> seen.get(seen.size() - 1).items.isEmpty());
    }

    @Test
    public void suggestTitles() {
        ExpenseGroup food = group("Food");
        expense(food, "Tea", 5);
        delete(expense(food, "Team event", 5));
        List<TitleSuggestion> found = Await.result(c -> mRepository.suggestTitles("te", 5, c));
        assertEquals("[Tea]", found.toString());
    }

    /** Only what is not in the trash, neither itself nor with its group. */
    @Test
    public void usualCategories_areTheMostFrequentOnes_ofTheLatestExpenses() {
        ExpenseGroup home = group("Home");
        ExpenseGroup gone = group("Gone");
        UUID rent = BuiltInLabels.CATEGORIES.get(3).id;
        labelled(home, DAY.minusYears(1), rent, 5); // older than a hundred others
        labelled(home, DAY, FOOD, 60);
        labelled(home, DAY.plusDays(1), TRAVEL, 60);
        labelled(home, DAY, null, 10);
        assertEquals("the later one first", List.of(TRAVEL, FOOD), usual(6));
        assertEquals(List.of(TRAVEL), usual(1));
        labelled(gone, DAY.plusDays(2), rent, 90);
        assertEquals(List.of(rent, TRAVEL), usual(6));
        delete(gone);
        delete(Await.value(mRepository.getExpenses(home.id)).stream()
            .filter(e -> TRAVEL.equals(e.categoryId)).toArray(Expense[]::new));
        assertEquals(List.of(FOOD, rent), usual(6));
    }

    private List<UUID> usual(int limit) {
        return Await.result(c -> mRepository.loadUsualCategories(limit, c));
    }

    private void labelled(ExpenseGroup group, LocalDateTime date, @Nullable UUID category, int count) {
        for (int i = 0; i < count; i++) {
            Await.<Boolean>result(c -> mRepository.addExpense(new Expense(
                UUID.randomUUID(), group.id, "Tea", date, 100, category, null), c));
        }
    }

    @Test
    public void compareFollowsChoiceAndData() {
        ExpenseGroup feb = addMonth(2026, 2).group;
        ExpenseGroup mar = addMonth(2026, 3).group;
        expense(mar, "Tea", 5);
        MutableLiveData<List<UUID>> choice = new MutableLiveData<>(Arrays.asList(mar.id, feb.id));
        List<Comparison> seen = new ArrayList<>();
        MutableLiveData<SearchFilter> byDay = new MutableLiveData<>(SearchFilter.ALL);
        mRepository.compare(choice, byDay).observeForever(seen::add);
        Screens.waitUntil(() -> !seen.isEmpty());
        assertEquals(Arrays.asList(feb, mar), seen.get(0).groups);
        assertEquals(5, seen.get(0).totals[1]);
        assertEquals("until today", 15, seen.get(0).cumulative.get(1).length);
        byDay.setValue(SearchFilter.ALL.withCategories(Collections.singleton(FOOD)));
        Screens.waitUntil(() -> !seen.get(seen.size() - 1).hasExpensesByDay);
        assertEquals("only the lines by day", 5, seen.get(seen.size() - 1).totals[1]);
        delete(feb);
        Screens.waitUntil(() -> seen.get(seen.size() - 1).groups.size() == 1);
        choice.setValue(Collections.emptyList());
        Screens.waitUntil(() -> seen.get(seen.size() - 1).groups.isEmpty());
    }

    // Export and import

    @Test
    public void exportLeavesOutTheTrashAndRestoresTheRest() throws Exception {
        ExpenseGroup feb = addMonth(2026, 2).group;
        ExpenseGroup trip = Await.<GroupResult>result(c -> mRepository.addCustomGroup("Goa",
            LocalDate.of(2026, 2, 1), LocalDate.of(2026, 2, 9), c)).group;
        ExpenseGroup custom = group("Jan 2026"); // named like a month, but the user made it custom
        ExpenseGroup gone = group("Gone");
        expense(gone, "x", 1);
        Expense tea = expense(feb, "Tea", 5).withLabels(FOOD, BuiltInLabels.WANT);
        mDao.updateExpense(tea);
        Expense plain = expense(trip, "_", 0);
        delete(gone);
        delete(expense(feb, "deleted", 1));
        String text = exportText();
        assertFalse(text.contains("Gone") || text.contains("deleted"));

        mDatabase.close();
        open();
        assertImport(text, 2, 0, 0);
        assertEquals(new HashSet<>(Arrays.asList(feb, trip, custom)), new HashSet<>(mDao.allGroups()));
        assertEquals(new HashSet<>(Arrays.asList(tea, plain)), new HashSet<>(mDao.allExpenses()));
        assertEquals(BuiltInLabels.CATEGORIES, mDao.allCategories());
        assertImport(text, 0, 2, 0);
    }

    @Test
    public void importCreatesUnknownLabels() throws Exception {
        Await.result(c -> mRepository.deleteCategory(TRAVEL, cast(c)));
        String header = "Group,Date,Amount,Description,ID,Category,Type,Kind,From,To\n";
        assertImport(header
            + "Food," + DATE + ",1.00,a,,travel,Luxury,,,\n"
            + "Food," + DATE + ",1.00,b,, FOOD ,need,,,\n"
            + "Food," + DATE + ",1.00,c,,Hobby,luxury,,,\n", 3, 0, 0);
        List<Category> categories = mDao.allCategories();
        assertEquals(13, categories.size());
        assertEquals("with its old id", new Category(TRAVEL, "travel", "travel", "cyan",
            BuiltInLabels.WANT, 12), categories.get(11));
        assertEquals("Hobby", categories.get(12).name);
        assertEquals("Luxury", mDao.allTypes().get(3).name);
        assertEquals(4, mDao.allTypes().size());
        for (Expense expense : mDao.allExpenses()) {
            if (expense.title.equals("b")) {
                assertEquals(FOOD, expense.categoryId);
                assertEquals(BuiltInLabels.NEED, expense.typeId);
            }
        }
    }

    @Test
    public void importBringsBackExpensesFromTheTrash() throws Exception {
        ExpenseGroup food = group("Food");
        Expense tea = expense(food, "Tea", 500);
        Expense bus = expense(food, "Bus", 500);
        String text = exportText();
        delete(tea);
        assertImport(text, 1, 1, 0);
        assertEquals(new HashSet<>(Arrays.asList(tea, bus)), new HashSet<>(mDao.allExpenses()));
        assertTrue(trash().isEmpty());
        // Without ids, by content.
        String row = "Food," + DATE + ",5.00,Tea\n";
        delete(tea);
        assertImport(V4 + row, 1, 0, 0);
        assertImport(V4 + row, 0, 1, 0);
        assertImport(V4 + row + row, 1, 1, 0);
        assertEquals(3, mDao.allExpensesAndTrash().size());
    }

    /** Only what is in the file comes back; the rest of the group stays in the trash. */
    @Test
    public void importBringsBackAGroupWithoutItsOtherExpenses() throws Exception {
        for (boolean withIds : new boolean[] {true, false}) {
            ExpenseGroup food = group("Food");
            Expense tea = expense(food, "Tea", 500);
            Expense other = expense(food, "Other", 500);
            delete(food);
            assertImport(withIds ? V5 + "Food," + DATE + ",5.00,Tea," + tea.id + "\n"
                : V4 + "Food," + DATE + ",5.00,Tea\n", 1, 0, 0);
            assertEquals(Collections.singletonList(food), mDao.allGroupsAndTrash());
            assertEquals(Collections.singletonList(tea), mDao.allExpenses());
            assertEquals(new TrashItem(other.id, false, "Other", "Food", false, mNow, 500, 0, 0, "INR"),
                trash().get(0));
            delete(food);
            Await.result(c -> mRepository.emptyTrash(cast(c)));
        }
    }

    /** The user deleted a group and began a new one of the same name before importing. */
    @Test
    public void importPrefersTheGroupThatIsNotInTheTrash() throws Exception {
        ExpenseGroup food = group("Food");
        Expense tea = expense(food, "Tea", 500);
        Expense bus = expense(food, "Bus", 500);
        String text = exportText();
        delete(food);
        ExpenseGroup current = group("Food");
        assertImport(text, 2, 0, 0);
        assertEquals(Collections.singletonList(current), mDao.allGroups());
        assertEquals(new HashSet<>(Arrays.asList(tea.restoredTo(current.id), bus.restoredTo(current.id))),
            new HashSet<>(mDao.allExpenses()));
        assertImport(text, 0, 2, 0);
        assertImport(V4 + "Food," + DATE + ",5.00,Tea\n", 0, 1, 0);
        assertEquals(2, mDao.allExpensesAndTrash().size());
    }

    // Rows that could not be read

    private List<ImportRow> importRows() {
        return Await.value(mRepository.getImportRows());
    }

    private boolean add(ImportRow row, String group, long amount) {
        return Await.<Boolean>result(c -> mRepository.addImportRow(row, group,
            row.title, DAY, amount, c));
    }

    @Test
    public void unreadableRowsWaitForTheUser() throws Exception {
        String text = V4 + "Food," + DATE + ",1.00,ok\n"
            + "Mar 2026,someday,5.00,Tea\n\n"
            + "Food," + DATE + ",abc,\"a,\nb\"\n"
            + "junk\n";
        assertImport(text, 1, 0, 3);
        List<ImportRow> rows = importRows();
        assertEquals(3, rows.size());
        ImportRow tea = rows.get(0);
        assertEquals(3, tea.lineNumber);
        assertEquals("Mar 2026,someday,5.00,Tea", tea.rawText);
        assertEquals(ImportRow.Reason.DATE, tea.reason);
        assertEquals(500L, (long) tea.readAmount());
        assertNull(tea.readDate());
        assertEquals(5, rows.get(1).lineNumber);
        assertEquals("a,\nb", rows.get(1).title);
        assertEquals(DAY, rows.get(1).readDate());
        assertEquals(ImportRow.Reason.AMOUNT, rows.get(1).reason);
        assertEquals(7, rows.get(2).lineNumber);
        assertEquals(ImportRow.Reason.COLUMNS, rows.get(2).reason);

        assertImport(text, 0, 1, 3);
        assertEquals("not listed twice", 3, importRows().size());

        assertTrue(add(tea, tea.groupName, 500));
        assertFalse("double tap", add(tea, tea.groupName, 500));
        ExpenseGroup march = mDao.findGroupByName("Mar 2026");
        assertEquals(YearMonth.of(2026, 3), march.month);
        assertEquals(1, Await.value(mRepository.getExpenses(march.id)).size());
        assertEquals(2, importRows().size());

        assertImport(text, 0, 2, 2);
        assertEquals("a corrected row is not asked for again", 2, importRows().size());
        assertTrue(Await.<Boolean>result(c -> mRepository.dismissImportRow(rows.get(2), c)));
        assertEquals(1, (int) Await.<Integer>result(mRepository::dismissAllImportRows));
        assertTrue(importRows().isEmpty());
        assertEquals(2, mDao.allExpenses().size());
    }

    /** The user decided to add it, even if there is an equal one. */
    @Test
    public void correctedRowIsAddedNextToAnEqualExpense() throws Exception {
        ExpenseGroup food = group("Food");
        expense(food, "Tea", 500);
        assertImport(V4 + "Food,someday,5.00,Tea\n", 0, 0, 1);
        assertTrue(add(importRows().get(0), "Food", 500));
        assertEquals(2, mDao.allExpenses().size());
    }

    @Test
    public void correctedRowNeverMakesASecondExpenseOfOneId() throws Exception {
        ExpenseGroup food = group("Food");
        Expense tea = expense(food, "Tea", 500);
        String bad = V5 + "Food,someday,5.00,Tea," + tea.id + "\n";
        assertImport(bad, 0, 1, 0);
        delete(tea);
        assertImport(bad, 0, 0, 1);
        assertTrue(add(importRows().get(0), "Food", 700));
        assertEquals(Collections.singletonList(new Expense(tea.id, food.id, "Tea", DAY, 700)),
            mDao.allExpensesAndTrash());

        // A good copy of the row arrives first: nothing is left to correct.
        UUID id = UUID.randomUUID();
        assertImport(V5 + "Food,someday,5.00,Bus," + id + "\n", 0, 0, 1);
        assertImport(V5 + "Food," + DATE + ",5.00,Bus," + id + "\n", 1, 0, 0);
        assertTrue(importRows().isEmpty());
    }

    @Test
    public void correctedRowInTheTrashIsNotAddedTwice() throws Exception {
        String text = V4 + "Food,someday,5.00,Tea\n";
        assertImport(text, 0, 0, 1);
        add(importRows().get(0), "Food", 500);
        delete(mDao.allExpenses().get(0));
        assertImport(text, 0, 0, 1);
        assertTrue(add(importRows().get(0), "Food", 500));
        assertEquals(1, mDao.allExpensesAndTrash().size());
        assertEquals(1, mDao.allExpenses().size());
    }

    /** A database row of several megabytes could not be loaded any more. */
    @Test
    public void hugeUnreadableRowIsCut() throws Exception {
        char[] junk = new char[3_000_000];
        Arrays.fill(junk, 'x');
        assertImport(V4 + new String(junk) + "\n", 0, 0, 1);
        assertImport(V4 + new String(junk) + "\n", 0, 0, 1);
        assertEquals(1, importRows().size());
        assertEquals(5000, importRows().get(0).rawText.length());
    }

    private String fixture(String name) throws Exception {
        return new String(Files.readAllBytes(new File("src/test/resources/" + name).toPath()),
            StandardCharsets.UTF_8);
    }

    /** The same data: v4 with times, v3 without. Each has a damaged row at the end. */
    @Test
    public void exportOfV3AfterThatOfV4_addsNothing() throws Exception {
        assertImport(fixture("export-v4.csv"), 38, 0, 1);
        List<Expense> before = mDao.allExpenses();
        for (int i = 0; i < 2; i++) {
            assertEquals(0, importText(fixture("export-v3.csv")).expenses);
            assertEquals(before, mDao.allExpenses());
        }
        // Out of the trash they come with their times.
        Await.<UndoToken>result(mRepository::deleteAll);
        assertEquals(37, importText(fixture("export-v3.csv")).expenses);
        assertTrue(before.containsAll(mDao.allExpenses()));
        assertEquals(38, mDao.allExpensesAndTrash().size());
    }

    /**
     * Rows with a time do not stand for an expense at 00:00:00, so most of v4 is added; see
     * DATA_FORMAT.md. After that both files are complete.
     */
    @Test
    public void exportOfV4AfterThatOfV3_addsRowsWithATime() throws Exception {
        String v3 = fixture("export-v3.csv");
        String v4 = fixture("export-v4.csv");
        assertEquals(37, importText(v3).expenses);
        assertEquals(0, importText(v3).expenses);
        assertEquals(35, importText(v4).expenses);
        assertEquals(0, importText(v3).expenses);
        assertEquals(0, importText(v4).expenses);
        assertEquals(72, mDao.allExpensesAndTrash().size());
    }

    /** One of two equal expenses is in the trash. Those in use count first. */
    @Test
    public void rowsWithoutATimeAndTheTrash() throws Exception {
        ExpenseGroup food = group("Food");
        Expense first = expense(food, "Tea", 500);
        Expense second = expense(food, "Tea", 500);
        String row = "Food,Sun, Mar 01, 2026,5.0,Tea\n";
        delete(second);
        assertImport(row, 0, 1, 0);
        assertEquals(Collections.singletonList(first), mDao.allExpenses());
        assertImport(row + row, 1, 1, 0);
        assertEquals(new HashSet<>(Arrays.asList(first, second)), new HashSet<>(mDao.allExpenses()));
        assertImport(row + row + row, 1, 2, 0);
        assertEquals(3, mDao.allExpensesAndTrash().size());
    }

    /** The row waits while its expense comes back: nothing is left to correct. */
    @Test
    public void rowsAreSettledWhenTheirExpenseComesBack() throws Exception {
        ExpenseGroup food = group("Food");
        Expense tea = expense(food, "Tea", 500);
        String bad = V5 + "Food,someday,9.00,Bus," + tea.id + "\n";
        for (int way = 0; way < 4; way++) {
            UndoToken token = way == 2 ? delete(food) : delete(tea);
            assertImport(bad, 0, 0, 1);
            if (way == 0) assertTrue(undo(token));
            else if (way == 1) assertTrue(restore(tea.id).restored);
            else if (way == 2) assertTrue(restore(food.id).restored);
            else assertTrue(Await.<Boolean>result(c -> mRepository.addExpense(tea, c)));
            assertTrue("way " + way, importRows().isEmpty());
            assertEquals(Collections.singletonList(tea), mDao.allExpenses());
        }
    }

    /** Rows of a list from before rows were settled everywhere. */
    @Test
    public void correctedRowWithTheIdOfAnActiveExpense() throws Exception {
        Expense tea = expense(group("Food"), "Tea", 500);
        for (int i = 0; i < 2; i++) {
            mDao.insertImportRows(Collections.singletonList(new ImportRow(0, 2, "row " + i,
                ImportRow.Reason.DATE, "Food", "someday", "5.00", "Tea", tea.id, "", "", null)));
        }
        List<ImportRow> rows = importRows();
        assertTrue("the same expense", add(rows.get(0), "Food", 500));
        assertEquals(Collections.singletonList(tea), mDao.allExpensesAndTrash());
        assertTrue("another one", add(rows.get(1), "Food", 900));
        assertEquals(2, mDao.allExpenses().size());
        assertTrue(mDao.allExpenses().contains(tea));
    }

    @Test
    public void addingAgain_changesTheExpense() {
        ExpenseGroup food = group("Food");
        Expense tea = expense(food, "Tea", 500);
        Expense coffee = new Expense(tea.id, group("Trip").id, "Coffee", DAY, 700);
        assertTrue(Await.<Boolean>result(c -> mRepository.addExpense(coffee, c)));
        assertEquals(Collections.singletonList(coffee), mDao.allExpensesAndTrash());
        delete(coffee);
        assertTrue(Await.<Boolean>result(c -> mRepository.addExpense(tea, c)));
        assertEquals(Collections.singletonList(tea), mDao.allExpenses());
    }

    /** Text that is too long to load again. All text that a list loads together has to fit. */
    @Test
    public void textThatIsTooLong_isUnreadable() throws Exception {
        String longest = new String(new char[100_000]).replace('\0', '\u0928'); // 3 bytes each
        String tooLong = longest + "x";
        String head = "Group,Date,Amount,Description,ID,Category,Type\n";
        assertImport(head + longest + "," + DATE + ",1.00," + longest + ",," + longest + ","
            + longest + "\n", 1, 0, 0);
        UUID group = mDao.allGroups().get(0).id;
        assertEquals(longest, Await.value(mRepository.getExpenseItems(group)).get(0).typeName);
        assertImport(head + tooLong + "," + DATE + ",1.00,a,,,\nFood," + DATE + ",1.00,a,," + tooLong
            + ",\nFood," + DATE + ",1.00," + tooLong + ",,,\nFood," + DATE + ",1.00,ok,,,\n", 1, 0, 3);
        assertImport("Food,Sun, Mar 01, 2026,1.0,fine\nTrip,Sun, Mar 01, 2026,2.5," + tooLong + "\n",
            1, 0, 1);
        assertEquals(4, importRows().size());
        for (ImportRow row : importRows()) {
            assertEquals(ImportRow.Reason.TOO_LONG, row.reason);
            assertNotNull(row.readDate());
        }
        ImportRow v3 = importRows().get(3);
        assertEquals("Trip", v3.groupName);
        assertEquals(250L, (long) v3.readAmount());
    }

    // Failures

    private void fillStorage(boolean full) {
        long pages;
        try (Cursor c = mDatabase.query("PRAGMA page_count", null)) {
            c.moveToFirst();
            pages = c.getLong(0);
        }
        try (Cursor c = mDatabase.query("PRAGMA max_page_count = " + (full ? pages : 1_000_000), null)) {
            c.moveToFirst();
        }
    }

    @Test
    public void fullStorageIsReportedAndChangesNothing() throws Exception {
        ExpenseGroup food = group("Food");
        Expense tea = expense(food, "Tea", 5);
        List<List<?>> before = everything();
        String title = new String(new char[100_000]).replace('\0', 'x');
        Expense big = new Expense(UUID.randomUUID(), food.id, title, DAY, 5);
        fillStorage(true);

        Exception error = Await.error(c -> mRepository.addExpense(big, cast(c)));
        assertEquals(R.string.save_failed_storage_full, ExpenseRepository.describeFailure(error));
        assertEquals(error, mRepository.getFailure().getValue());
        mRepository.failureShown();
        assertNull(mRepository.getFailure().getValue());
        assertNotNull(Await.error(c -> mRepository.updateExpense(
            new Expense(tea.id, food.id, title, DAY, 5), cast(c))));
        ExpenseRepository.TransferResult result =
            importText(V4 + "New," + DATE + ",1.00,fine\nNew," + DATE + ",1.00," + title + "\n");
        assertEquals(R.string.save_failed_storage_full,
            ExpenseRepository.describeFailure(result.error));
        assertEquals(before, everything());

        fillStorage(false);
        assertTrue(Await.<Boolean>result(c -> mRepository.addExpense(big, c)));
        assertEquals(2, mDao.allExpenses().size());
    }

    @Test
    public void otherFailures() {
        ExpenseGroup food = group("Food");
        mDatabase.getOpenHelper().getWritableDatabase().execSQL("CREATE TRIGGER fail BEFORE UPDATE "
            + "ON expense_groups BEGIN SELECT RAISE(ABORT, 'test'); END");
        Exception error = Await.error(c -> mRepository.deleteGroup(food.id, cast(c)));
        assertEquals(R.string.save_failed, ExpenseRepository.describeFailure(error));
        assertEquals(Collections.singletonList(food), mDao.allGroups());
    }
}
