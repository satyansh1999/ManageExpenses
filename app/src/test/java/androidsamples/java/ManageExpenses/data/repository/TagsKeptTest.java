package androidsamples.java.ManageExpenses.data.repository;

import static androidsamples.java.ManageExpenses.testing.RowsData.expense;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.net.Uri;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import androidsamples.java.ManageExpenses.data.backup.BackupResult;
import androidsamples.java.ManageExpenses.data.database.BuiltInLabels;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.ExpenseGroup;
import androidsamples.java.ManageExpenses.data.model.ImportRow;
import androidsamples.java.ManageExpenses.data.model.RecurringRule;
import androidsamples.java.ManageExpenses.data.model.SavedSearch;
import androidsamples.java.ManageExpenses.data.model.TagItem;
import androidsamples.java.ManageExpenses.data.model.TrashItem;
import androidsamples.java.ManageExpenses.logic.search.SearchContent;
import androidsamples.java.ManageExpenses.logic.search.SearchFilter;
import androidsamples.java.ManageExpenses.logic.search.SortOrder;
import androidsamples.java.ManageExpenses.logic.tags.TagInput;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.RowsData;

/**
 * Whatever changes an expense keeps its tags, unless it is told to change them (TAG-20, 21, 39 and
 * 40). The counterpart of {@link LinkKeptTest}.
 */
@RunWith(AndroidJUnit4.class)
public class TagsKeptTest {
    private static final char[] PASSWORD = "correct horse".toCharArray();

    @Rule public final RowsData data = new RowsData();
    private File mFile;
    private Expense mHotel;
    private Expense mTaxi;
    private Expense mLunch;

    @Before
    public void add() {
        mFile = new File(data.context.getCacheDir(), "tags-kept");
        mHotel = data.addTagged(expense(data.food, "Hotel", 800).withCurrency("USD", "80", "INR")
            .withLabels(RowsData.GROCERIES, BuiltInLabels.NEED), "Goa", "Work").expense;
        mTaxi = data.addTagged(expense(data.food, "Taxi", 400), "Work").expense;
        mLunch = data.addTagged(expense(data.food, "Lunch", 250)).expense;
    }

    @After
    public void delete() {
        mFile.delete();
    }

    /** After every way of changing them: each has its own tags, and no tag has come or gone. */
    private void assertTagsKept() {
        assertEquals(Arrays.asList("Goa", "Work"), data.tagsOf(mHotel.id));
        assertEquals(Collections.singletonList("Work"), data.tagsOf(mTaxi.id));
        assertTrue(data.tagsOf(mLunch.id).isEmpty());
        assertEquals(Arrays.asList("Goa", "Work"), data.allTags());
    }

    private List<UUID> all() {
        return Arrays.asList(mHotel.id, mTaxi.id, mLunch.id);
    }

    private void trash(Expense... expenses) {
        for (Expense e : expenses) data.delete(e.id);
    }

    /** With the methods that know no tags: those for quick adding, among others. */
    @Test
    public void savingWithoutTags() {
        for (Expense e : Arrays.asList(mHotel, mTaxi, mLunch)) {
            assertTrue(Await.<Boolean>result(c -> data.repository.updateExpense(e.withNote("1"), c)));
            assertTrue(Await.<Boolean>result(c -> data.repository.updateExpense(
                e.withNote("2").restoredTo(data.trip), Collections.emptyList(), c)));
            assertEquals(data.trip, data.stored(e.id).expense.groupId);
            assertTagsKept();
            assertTrue(Await.<Boolean>result(c -> data.repository.addExpense(e.withNote("3"), c)));
            assertTrue(Await.<Boolean>result(c -> data.repository.addExpense(
                e.withNote("4"), Collections.emptyList(), c)));
            Await.<ExpenseGroup>result(c -> data.repository.addExpenseToMonth(
                e.withNote("5"), Collections.emptyList(), c));
            assertEquals("5", data.stored(e.id).expense.note);
            assertTagsKept();
        }
    }

    @Test
    public void quickAdding_givesNoTags() {
        Expense quick = expense(data.food, "Hotel", 1);
        Await.<ExpenseGroup>result(
            c -> data.repository.addExpenseToMonth(quick, Collections.emptyList(), c));
        assertTrue(data.tagsOf(quick.id).isEmpty());
        assertTagsKept();
    }

    /** The editor of a duplicate gets the tags of the expense itself, and saves both. */
    @Test
    public void duplicate() {
        Expense copy = Await.result(c -> data.repository.loadDuplicate(mHotel.id, c));
        List<UUID> tags = Await.result(c -> data.repository.loadTagIds(mHotel.id, c));
        assertTrue(Await.<Boolean>result(c -> data.repository.addExpense(
            copy, Collections.emptyList(), TagInput.existing(tags), c)));
        assertEquals(Arrays.asList("Goa", "Work"), data.tagsOf(copy.id));
        assertTagsKept();
    }

    @Test
    public void labelsOfSeveral_moving_andDeletedLabels() {
        Await.<Integer>result(c -> data.repository.setLabels(
            all(), LabelChange.NONE.category(null).type(BuiltInLabels.WANT), c));
        assertTagsKept();
        assertTrue(Await.<Boolean>result(c -> data.repository.moveExpenses(all(), data.trip, c)));
        assertTagsKept();
        Await.<Integer>result(c -> data.repository.deleteCategory(RowsData.GROCERIES, c));
        Await.<Integer>result(c -> data.repository.deleteType(BuiltInLabels.WANT, c));
        assertNull(data.stored(mHotel.id).expense.typeId);
        assertTagsKept();
    }

    @Test
    public void mainCurrencyChanged_andBack() {
        assertTrue(Await.<Boolean>result(c -> data.repository.changeCurrency("USD", "85", c)));
        assertTagsKept();
        assertTrue(Await.<Boolean>result(c -> data.repository.changeCurrency("INR", null, c)));
        assertTagsKept();
    }

    @Test
    public void trash_undo_andRestore() {
        UndoToken token = Await.result(c -> data.repository.deleteExpenses(all(), c));
        assertTagsKept();
        assertTrue(Await.<Boolean>result(c -> data.repository.undo(token, c)));
        assertTagsKept();
        trash(mHotel, mLunch);
        for (TrashItem item : Await.value(data.repository.getTrash())) {
            assertTrue(Await.<RestoreResult>result(c -> data.repository.restore(item, c)).restored);
        }
        assertTagsKept();
        Await.<UndoToken>result(c -> data.repository.deleteGroup(data.food, c));
        TrashItem group = Await.value(data.repository.getTrash()).get(0);
        assertTrue(Await.<RestoreResult>result(c -> data.repository.restore(group, c)).restored);
        assertTagsKept();
        assertNotNull(data.dao.findExpense(mHotel.id));
    }

    /** TAG-40: tags and saved searches stay, with the number 0. */
    @Test
    public void deleteAll_andEmptyTrash() {
        SavedSearch search = new SavedSearch(UUID.randomUUID(), "Goa", 0, SearchContent.write(
            SearchFilter.ALL.withTags(Collections.singleton(data.tag("Goa")), false),
            SortOrder.NEWEST_FIRST));
        data.database.savedSearchDao().insert(Collections.singletonList(search));
        UndoToken token = Await.result(data.repository::deleteAll);
        assertTagsKept();
        assertTrue(Await.<Boolean>result(c -> data.repository.undo(token, c)));
        assertTagsKept();
        Await.<UndoToken>result(data.repository::deleteAll);
        assertTrue(Await.<Boolean>result(data.repository::emptyTrash));
        assertTrue(data.dao.allExpensesAndTrash().isEmpty());
        assertTrue(data.database.tagDao().allOfExpenses().isEmpty());
        assertEquals(Arrays.asList("Goa", "Work"), data.allTags());
        for (TagItem item : Await.value(data.repository.getTagItems())) {
            assertEquals(0, item.expenseCount);
        }
        assertEquals(
            Collections.singletonList(search), Await.value(data.repository.getSavedSearches()));
    }

    /** What is added by a rule, and every change of the rule, leaves the first expense as it is. */
    @Test
    public void recurringRuleMadeFromIt_andChanged() {
        RecurringRule rule = Await.result(c -> data.repository.loadNewRuleFrom(mHotel.id, c));
        Await.<RecurringResult>result(
            c -> data.repository.addRuleFrom(mHotel.id, rule, Collections.emptyList(), c));
        assertTagsKept();
        Await.<RecurringResult>result(c -> data.repository.updateRule(rule, c));
        Await.<RecurringResult>result(c -> data.repository.setRulePaused(rule.id, true, c));
        assertTrue(Await.<Boolean>result(c -> data.repository.deleteRule(rule.id, c)));
        assertTagsKept();
    }

    // Files

    @Test
    public void csvImport_overWhatIsThere_andOverTheTrash() throws Exception {
        Uri uri = Uri.fromFile(mFile);
        assertNull(Await.<ExpenseRepository.TransferResult>result(
            c -> data.repository.exportCsv(uri, c)).error);
        assertEquals(0, Await.<ExpenseRepository.TransferResult>result(
            c -> data.repository.importCsv(uri, c)).expenses);
        assertTagsKept();
        trash(mHotel, mLunch);
        assertEquals(2, Await.<ExpenseRepository.TransferResult>result(
            c -> data.repository.importCsv(uri, c)).expenses);
        assertNotNull(data.dao.findExpense(mHotel.id));
        assertTagsKept();
    }

    @Test
    public void rowToFix_ofAnExpenseInTheTrash() throws Exception {
        trash(mHotel);
        Files.write(mFile.toPath(), ("Group,Date,Amount,Description,ID\nFood,someday,5.00,Hotel,"
            + mHotel.id + "\n").getBytes(StandardCharsets.UTF_8));
        Await.<ExpenseRepository.TransferResult>result(
            c -> data.repository.importCsv(Uri.fromFile(mFile), c));
        ImportRow row = Await.value(data.repository.getImportRows()).get(0);
        assertTrue(Await.<Boolean>result(c -> data.repository.addImportRow(
            row, "Food", "Hotel fixed", LocalDate.of(2026, 3, 2).atStartOfDay(), 1234, c)));
        assertEquals("Hotel fixed", data.stored(mHotel.id).expense.title);
        assertTagsKept();
    }

    @Test
    public void restoreOfABackup_overTheTrash() {
        Uri uri = Uri.fromFile(mFile);
        assertNull(Await.<BackupResult>result(
            c -> data.repository.createBackup(uri, PASSWORD, c)).error);
        trash(mHotel, mLunch);
        assertEquals(2, Await.<BackupResult>result(
            c -> data.repository.restoreBackup(uri, PASSWORD, c)).expenses);
        assertTagsKept();
    }
}
