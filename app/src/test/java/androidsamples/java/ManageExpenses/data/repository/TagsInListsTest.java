package androidsamples.java.ManageExpenses.data.repository;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.Observer;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import androidsamples.java.ManageExpenses.data.database.ExpenseDao;
import androidsamples.java.ManageExpenses.data.database.ExpenseDatabase;
import androidsamples.java.ManageExpenses.data.database.SavedSearchDao;
import androidsamples.java.ManageExpenses.data.database.TagDao;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.ExpenseGroup;
import androidsamples.java.ManageExpenses.data.model.ExpenseItem;
import androidsamples.java.ManageExpenses.data.model.ExpenseTag;
import androidsamples.java.ManageExpenses.data.model.ImportRow;
import androidsamples.java.ManageExpenses.data.model.RecurringRule;
import androidsamples.java.ManageExpenses.data.model.RuleTag;
import androidsamples.java.ManageExpenses.data.model.SavedSearch;
import androidsamples.java.ManageExpenses.data.model.StoredExpense;
import androidsamples.java.ManageExpenses.data.model.Tag;
import androidsamples.java.ManageExpenses.data.model.TagItem;
import androidsamples.java.ManageExpenses.logic.search.SearchFilter;
import androidsamples.java.ManageExpenses.logic.search.SearchResult;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.RowsData;
import androidsamples.java.ManageExpenses.testing.Screens;

/** Tags in the lists of expenses, and the queries about them, with the data of the specification. */
@RunWith(AndroidJUnit4.class)
public class TagsInListsTest {
    private final Context mContext = ApplicationProvider.getApplicationContext();
    private ExpenseDatabase mDatabase;
    private ExpenseDao mDao;
    private TagDao mTags;
    private ExpenseRepository mRepository;
    private ExpenseGroup mGroup;
    private final Tag mGoa = new Tag(UUID.randomUUID(), "Goa");
    private final Tag mWork = new Tag(UUID.randomUUID(), "Work");
    private final Tag mGym = new Tag(UUID.randomUUID(), "Gym");
    private Expense mFlight;
    private Expense mHotel;
    private Expense mTaxi;
    private Expense mLunch;
    private Expense mDinner;
    private Expense mSouvenir;

    @Before
    public void open() {
        Await.startOfApp(mContext);
        mDatabase = ExpenseDatabase.builder(mContext, null).allowMainThreadQueries().build();
        mDao = mDatabase.expenseDao();
        mTags = mDatabase.tagDao();
        mRepository =
            new ExpenseRepository(mContext, mDatabase, () -> LocalDateTime.of(2026, 12, 24, 12, 0));
        mGroup = Await.<GroupResult>result(c -> mRepository.addCustomGroup("All", null, null, c)).group;
        mTags.insert(Arrays.asList(mWork, mGym, mGoa));
        mFlight = expense("Flight", 5000, 10, 3, mGoa, mWork);
        mHotel = expense("Hotel", 8000, 10, 4, mGoa);
        mTaxi = expense("Taxi", 400, 12, 5, mWork);
        mLunch = expense("Lunch", 250, 12, 10);
        mDinner = expense("Dinner", 900, 12, 11, mGoa);
        mSouvenir = expense("Souvenir", 700, 10, 5, mGoa);
        Await.<UndoToken>result(c -> mRepository.deleteExpenses(Set.of(mSouvenir.id), c));
    }

    @After
    public void close() {
        mDatabase.close();
    }

    private Expense expense(String title, long amount, int month, int day, Tag... tags) {
        Expense expense = new Expense(UUID.randomUUID(), mGroup.id, title,
            LocalDateTime.of(2026, month, day, 9, 0), amount * 100);
        mDao.insertExpenses(Collections.singletonList(expense));
        List<ExpenseTag> links = new ArrayList<>();
        for (Tag tag : tags) links.add(new ExpenseTag(expense.id, tag.id));
        mTags.insertOfExpenses(links);
        return expense;
    }

    private static Set<UUID> ids(Tag... tags) {
        return Arrays.stream(tags).map(tag -> tag.id).collect(Collectors.toSet());
    }

    private static ExpenseItem find(List<ExpenseItem> items, Expense expense) {
        for (ExpenseItem item : items) if (item.expense.id.equals(expense.id)) return item;
        throw new AssertionError("not there: " + expense.title);
    }

    /** One row for each expense, so nothing is added up twice. */
    @Test
    public void everyExpenseOnce_withItsTags() {
        for (LiveData<List<ExpenseItem>> list : Arrays.asList(mDao.observeAllItems(),
            mRepository.getExpenseItems(mGroup.id))) {
            List<ExpenseItem> items = Await.value(list);
            assertEquals(5, items.size());
            assertEquals(ids(mGoa, mWork), Set.copyOf(find(items, mFlight).tagIds()));
            assertEquals(List.of(mGoa.id), find(items, mHotel).tagIds());
            assertTrue(find(items, mLunch).tagIds().isEmpty());
        }
        assertEquals(14_550_00, (long) Await.value(mRepository.getOverallTotal()));
        SearchResult all = Await.value(mRepository.search(
            new androidx.lifecycle.MutableLiveData<>(SearchFilter.ALL)));
        assertEquals(5, all.items.size());
        assertEquals(14_550_00, all.totalMinor);
    }

    @Test
    public void orderOfTheTags_isNoDifference() {
        ExpenseItem item = find(Await.value(mDao.observeAllItems()), mFlight);
        List<UUID> there = Arrays.asList(mGoa.id, mWork.id);
        List<UUID> back = Arrays.asList(mWork.id, mGoa.id);
        assertEquals(item.withTags(there), item.withTags(back));
        assertEquals(item.withTags(there).tagIds(), item.withTags(back).tagIds());
        assertEquals(item, item.withTags(back));
        assertNotEquals(item, item.withTags(List.of(mGoa.id)));
        assertNotEquals(item, item.withTags(Collections.emptyList()));
    }

    /** FIL-13: open lists follow a change of the tags, also if a tag is deleted. */
    @Test
    public void openLists_followTheTags() {
        List<List<ExpenseItem>> seen = new ArrayList<>();
        LiveData<List<ExpenseItem>> list = mRepository.getExpenseItems(mGroup.id);
        Observer<List<ExpenseItem>> observer = seen::add;
        list.observeForever(observer);
        Screens.waitUntil(() -> !seen.isEmpty());
        mTags.insertOfExpenses(List.of(new ExpenseTag(mLunch.id, mGym.id)));
        Screens.waitUntil(() -> !find(last(seen), mLunch).tagIds().isEmpty());
        mTags.delete(mGoa.id);
        Screens.waitUntil(() -> find(last(seen), mHotel).tagIds().isEmpty());
        assertEquals(List.of(mWork.id), find(last(seen), mFlight).tagIds());
        list.removeObserver(observer);
    }

    private static <T> T last(List<T> list) {
        return list.get(list.size() - 1);
    }

    @Test
    public void tagItems_countWithoutTheTrash_alphabetical() {
        assertEquals(Arrays.asList(new TagItem(mGoa, 3), new TagItem(mGym, 0), new TagItem(mWork, 2)),
            Await.value(mRepository.getTagItems()));
        assertEquals(Arrays.asList(mGoa, mGym, mWork), Await.value(mRepository.getTags()).all());
        assertEquals(3, mTags.countActive(mGoa.id));
        assertEquals(4, mTags.countExpenses(mGoa.id));
        Await.<UndoToken>result(c -> mRepository.deleteGroup(mGroup.id, c));
        assertEquals("the group is in the trash", 0, mTags.countActive(mGoa.id));
        assertEquals(new TagItem(mGoa, 0), Await.value(mRepository.getTagItems()).get(0));
    }

    /** Example D, and more expenses than fit in one statement. */
    @Test
    public void countTagsAmong() {
        assertEquals(Map.of(mGoa.id, 2, mWork.id, 1), among(Arrays.asList(
            mFlight.id, mHotel.id, mLunch.id, mSouvenir.id, mFlight.id, UUID.randomUUID())));
        assertTrue(among(List.of(mLunch.id)).isEmpty());
        List<UUID> many = new ArrayList<>();
        List<Expense> expenses = new ArrayList<>();
        List<ExpenseTag> links = new ArrayList<>();
        for (int i = 0; i < 1201; i++) {
            Expense e = new Expense(UUID.randomUUID(), mGroup.id, "x", mTaxi.date, 1);
            expenses.add(e);
            links.add(new ExpenseTag(e.id, mGym.id));
            many.add(e.id);
        }
        mDao.insertExpenses(expenses);
        mTags.insertOfExpenses(links);
        assertEquals(Map.of(mGym.id, 1201), among(many));
    }

    private Map<UUID, Integer> among(Collection<UUID> ids) {
        return Await.<Map<UUID, Integer>>result(c -> mRepository.countTagsAmong(ids, c));
    }

    @Test
    public void tagsOfOneExpense_andOfARule() {
        assertEquals(ids(mGoa, mWork), Set.copyOf(
            Await.<List<UUID>>result(c -> mRepository.loadTagIds(mFlight.id, c))));
        RecurringRule rule = RecurringRule.create("Rent", 5, null, null, null, null,
            RecurringRule.Unit.MONTH, 1, mTaxi.date.toLocalDate().plusYears(1), null);
        mDatabase.recurringDao().insertRule(rule);
        mTags.insertOfRules(List.of(new RuleTag(rule.id, mGym.id), new RuleTag(rule.id, mGym.id)));
        assertEquals(List.of(mGym.id),
            Await.<List<UUID>>result(c -> mRepository.loadTagIdsOfRule(rule.id, c)));
        assertEquals(1, mTags.countRules(mGym.id));
    }

    /** Example C, with the trash and the future left out. */
    @Test
    public void suggestTags() {
        assertEquals("[Work, Goa]", suggest("", "taxi"));
        assertEquals("[Goa, Work]", suggest("", "Bus"));
        assertEquals("[Goa, Work]", suggest("", ""));
        assertEquals("[Goa, Gym]", suggest("g", "taxi"));
        assertEquals("[Goa, Work]", suggest("o", ""));
        assertEquals("[Work]", suggest("", "", mGoa.id));
        assertEquals("only in the trash", "[Goa, Work]", suggest("", "Souvenir"));

        expense("Next year", 1, 12, 25, mGym); // tomorrow
        assertEquals("[Goa, Work]", suggest("", ""));
        assertEquals("the title counts, whatever its date", "[Gym, Goa, Work]", suggest("", "next year"));
        expense("Today", 1, 12, 24, mWork);
        assertEquals("[Work, Goa]", suggest("", ""));
    }

    private String suggest(String typed, String title, UUID... chosen) {
        return Await.<List<Tag>>result(
            c -> mRepository.suggestTags(typed, title, Arrays.asList(chosen), c)).toString();
    }

    /** The two steps of a merge, for example E. */
    @Test
    public void copyOnExpenses_givesEachTheOtherOnce_alsoInTheTrash() {
        RecurringRule rule = RecurringRule.create("Rent", 5, null, null, null, null,
            RecurringRule.Unit.MONTH, 1, mTaxi.date.toLocalDate().plusYears(1), null);
        mDatabase.recurringDao().insertRule(rule);
        mTags.insertOfRules(List.of(new RuleTag(rule.id, mGoa.id), new RuleTag(rule.id, mWork.id)));
        mTags.copyOnExpenses(mGoa.id, mWork.id);
        mTags.copyOnRules(mGoa.id, mWork.id);
        mTags.delete(mGoa.id);
        assertEquals(4, mTags.countActive(mWork.id));
        assertEquals(5, mTags.countExpenses(mWork.id));
        assertEquals(List.of(mWork.id), mTags.of(mFlight.id));
        assertEquals(List.of(mWork.id), mTags.of(mSouvenir.id));
        assertEquals(List.of(mWork.id), mTags.ofRule(rule.id));
    }

    /** TAG-21: tags are no part of an expense, so what is there already cannot lose them. */
    @Test
    public void changesOfAnExpense_leaveItsTags() {
        Await.<Boolean>result(c -> mRepository.updateExpense(
            new Expense(mFlight.id, mGroup.id, "Plane", mFlight.date, 1), c));
        Await.<Boolean>result(c -> mRepository.addExpense(
            new Expense(mFlight.id, mGroup.id, "Plane again", mFlight.date, 1), c));
        Await.<Integer>result(c -> mRepository.setLabels(
            List.of(mFlight.id), LabelChange.NONE.category(null), c));
        Await.<Boolean>result(c -> mRepository.changeCurrency("USD", "80", c));
        UndoToken token = Await.result(c -> mRepository.deleteAll(c));
        Await.<Boolean>result(c -> mRepository.undo(token, c));
        ExpenseItem flight = find(Await.value(mDao.observeAllItems()), mFlight);
        assertEquals("Plane again", flight.expense.title);
        assertEquals(ids(mGoa, mWork), Set.copyOf(flight.tagIds()));
    }

    /** The first part is the expense itself, so the tags stay with it. New parts have none yet. */
    @Test
    public void split_andItsUndo_leaveTheTagsOfTheExpense() {
        StoredExpense original =
            Await.<StoredExpense>result(c -> mRepository.loadStored(mFlight.id, c));
        Expense seat = RowsData.part(original, "Seat", 100_000);
        RowsUndo undo = Await.<RowsResult>result(c -> mRepository.saveRows(RowsData.splitOf(original,
            null, RowsData.row(RowsData.firstPart(original, 400_000)), RowsData.row(seat)), c)).undo;

        List<ExpenseItem> items = Await.value(mRepository.getExpenseItems(mGroup.id));
        assertEquals(ids(mGoa, mWork), Set.copyOf(find(items, mFlight).tagIds()));
        assertEquals(List.of(), find(items, seat).tagIds());

        assertTrue(Await.<Boolean>result(c -> mRepository.undoRows(undo, c)));
        items = Await.value(mRepository.getExpenseItems(mGroup.id));
        assertEquals(ids(mGoa, mWork), Set.copyOf(find(items, mFlight).tagIds()));
        assertEquals(mFlight, find(items, mFlight).expense);
    }

    @Test
    public void savedSearches_inTheirOrder() {
        SavedSearch second = new SavedSearch(UUID.randomUUID(), "A", 2, "{}");
        SavedSearch first = new SavedSearch(UUID.randomUUID(), "B", 1, "{\"text\":\"goa\"}");
        SavedSearchDao dao = mDatabase.savedSearchDao();
        dao.insert(Arrays.asList(second, first));
        assertEquals(Arrays.asList(first, second), Await.value(mRepository.getSavedSearches()));
        assertEquals(first, dao.find(first.id));
        assertEquals(1, dao.delete(first.id));
        assertEquals(List.of(second), dao.all());
        assertEquals("a #b", SavedSearch.cleanName("  a \u00A0 #b "));
        assertEquals(SavedSearch.nameKey("GOA  trip"), SavedSearch.nameKey("goa trip "));
    }

    /** A row to fix keeps the text of its tags, as it is in the file. */
    @Test
    public void rowToFix_keepsItsTags() {
        ImportRow row = new ImportRow(7, 3, "raw", ImportRow.Reason.DATE, "g", "d", "1.00", "t", null,
            "c", "y", null, "n", "GBP", "1.2", "USD", "Goa; #Work");
        mDao.insertImportRows(List.of(row, new ImportRow(8, 4, "old", ImportRow.Reason.DATE, null, null,
            null, null, null, null, null, null)));
        ImportRow stored = mDao.findImportRow(7);
        assertEquals("Goa; #Work", stored.tags);
        assertEquals("USD", stored.rateCurrency);
        assertEquals("Goa; #Work", stored.withExpenseId(UUID.randomUUID()).tags);
        assertNull(mDao.findImportRow(8).tags);
    }
}
