package androidsamples.java.ManageExpenses.logic.search;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.Observer;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

import androidsamples.java.ManageExpenses.data.database.BuiltInLabels;
import androidsamples.java.ManageExpenses.data.database.ExpenseDatabase;
import androidsamples.java.ManageExpenses.data.database.TagDao;
import androidsamples.java.ManageExpenses.data.model.Category;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.ExpenseGroup;
import androidsamples.java.ManageExpenses.data.model.ExpenseItem;
import androidsamples.java.ManageExpenses.data.model.ExpenseTag;
import androidsamples.java.ManageExpenses.data.model.Tag;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.data.repository.GroupResult;
import androidsamples.java.ManageExpenses.data.repository.UndoToken;
import androidsamples.java.ManageExpenses.logic.time.Period;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.Screens;

/** The tag filter and the text search in tags, with the data of the specification (example A). */
@RunWith(AndroidJUnit4.class)
public class TagFilterTest {
    private static final Category TRAVEL = category("Travel");
    private static final Category FOOD = category("Food");

    private final Context mContext = ApplicationProvider.getApplicationContext();
    private ExpenseDatabase mDatabase;
    private TagDao mTags;
    private ExpenseRepository mRepository;
    private ExpenseGroup mGroup;
    private final Tag mGoa = new Tag(UUID.randomUUID(), "Goa");
    private final Tag mWork = new Tag(UUID.randomUUID(), "Work");

    private static Category category(String name) {
        for (Category category : BuiltInLabels.CATEGORIES) if (category.name.equals(name)) return category;
        throw new AssertionError(name);
    }

    @Before
    public void open() {
        Await.startOfApp(mContext);
        mDatabase = ExpenseDatabase.builder(mContext, null).allowMainThreadQueries().build();
        mTags = mDatabase.tagDao();
        mRepository =
            new ExpenseRepository(mContext, mDatabase, () -> LocalDateTime.of(2026, 12, 24, 12, 0));
        mGroup = Await.<GroupResult>result(c -> mRepository.addCustomGroup("Home", null, null, c)).group;
        mTags.insert(List.of(mGoa, mWork));
        add("Flight", 5000, 10, 3, TRAVEL, null, mGoa, mWork);
        add("Hotel", 8000, 10, 4, TRAVEL, null, mGoa);
        add("Taxi", 400, 12, 5, TRAVEL, null, mWork);
        add("Lunch", 250, 12, 10, FOOD, "goa fish curry");
        add("Dinner", 900, 12, 11, FOOD, null, mGoa);
        Expense souvenir = add("Souvenir", 700, 10, 5, null, null, mGoa);
        Await.<UndoToken>result(c -> mRepository.deleteExpenses(Set.of(souvenir.id), c));
    }

    @After
    public void close() {
        mDatabase.close();
    }

    private Expense add(String title, long amount, int month, int day, Category category, String note,
                        Tag... tags) {
        Expense expense = new Expense(UUID.randomUUID(), mGroup.id, title,
            LocalDateTime.of(2026, month, day, 9, 0), amount * 100,
            category == null ? null : category.id, null).withNote(note);
        mDatabase.expenseDao().insertExpenses(Collections.singletonList(expense));
        List<ExpenseTag> links = new ArrayList<>();
        for (Tag tag : tags) links.add(new ExpenseTag(expense.id, tag.id));
        mTags.insertOfExpenses(links);
        return expense;
    }

    private static SearchFilter any(UUID... ids) {
        return SearchFilter.ALL.withTags(Arrays.asList(ids), false);
    }

    private static SearchFilter all(UUID... ids) {
        return SearchFilter.ALL.withTags(Arrays.asList(ids), true);
    }

    private static SearchFilter text(String text) {
        return SearchFilter.ALL.withText(text);
    }

    private void assertFinds(SearchFilter filter, long total, String... titles) {
        SearchResult result = Await.value(mRepository.search(new MutableLiveData<>(filter)));
        List<String> found = new ArrayList<>();
        for (ExpenseItem item : result.items) found.add(item.expense.title);
        Collections.sort(found);
        assertEquals(Arrays.asList(titles), found);
        assertEquals(total * 100, result.totalMinor);
    }

    @Test
    public void exampleA() {
        UUID none = SearchFilter.NOT_SET;
        assertFinds(any(mGoa.id), 13_900, "Dinner", "Flight", "Hotel");
        assertFinds(any(mGoa.id, mWork.id), 14_300, "Dinner", "Flight", "Hotel", "Taxi");
        assertFinds(all(mGoa.id, mWork.id), 5_000, "Flight");
        assertFinds(any(none), 250, "Lunch");
        assertFinds(any(none, mWork.id), 5_650, "Flight", "Lunch", "Taxi");
        assertFinds(any(mGoa.id).withCategories(List.of(FOOD.id)), 900, "Dinner");
        assertFinds(any(mGoa.id).withPeriod(Period.THIS_MONTH), 900, "Dinner");
        assertFinds(text("goa"), 14_150, "Dinner", "Flight", "Hotel", "Lunch");
        assertFinds(text("#GOA"), 13_900, "Dinner", "Flight", "Hotel");
        assertFinds(all(mGoa.id, mWork.id).withText("goa"), 5_000, "Flight");
    }

    /** FIL-7: also with amount, group and currency. */
    @Test
    public void allPartsTogether() {
        SearchFilter goa = any(mGoa.id);
        assertFinds(goa.withAmounts(5000_00L, 6000_00L), 5_000, "Flight");
        assertFinds(goa.withGroups(List.of(UUID.randomUUID())), 0);
        assertFinds(goa.withCurrencies(List.of("USD")), 0);
        assertFinds(goa.withText("goa fish"), 0);
        assertFinds(goa.withText("hotel").withGroups(List.of(mGroup.id))
            .withCurrencies(List.of("INR")).withAmounts(1L, null)
            .withDates(LocalDate.of(2026, 10, 4), LocalDate.of(2026, 10, 4)), 8_000, "Hotel");
    }

    /** FIL-10: what is deleted finds nothing, and never more than was asked. */
    @Test
    public void aDeletedTag() {
        UUID gone = UUID.randomUUID();
        assertFinds(any(gone), 0);
        assertFinds(all(gone), 0);
        assertFinds(any(gone, mWork.id), 5_400, "Flight", "Taxi");
        assertFinds(all(gone, mWork.id), 0);
        assertFinds(all(SearchFilter.NOT_SET, mWork.id), 0);
        mTags.delete(mGoa.id);
        assertFinds(any(mGoa.id), 0);
        assertFinds(any(SearchFilter.NOT_SET), 9_150, "Dinner", "Hotel", "Lunch");
        assertFinds(text("#goa"), 0);
    }

    @Test
    public void text_isInOneTagOrTitleOrNote() {
        Tag cafe = new Tag(UUID.randomUUID(), "Café tour 2026");
        Tag sharp = new Tag(UUID.randomUUID(), "C#");
        mTags.insert(List.of(cafe, sharp));
        add("Tea", 10, 12, 1, null, null, cafe, mWork);
        add("Book #1", 20, 12, 1, null, null, sharp);
        assertFinds(text("CAFE T"), 10, "Tea");
        assertFinds(text("  ## cafe"), 10, "Tea");
        assertFinds(text("tour  2026"), 10, "Tea");
        assertFinds(text("work tour"), 0);
        assertFinds(text("tea cafe"), 0);
        assertFinds(text("c#"), 20, "Book #1");
        assertFinds(text("#1"), 20, "Book #1");
        assertFinds(text("#"), 20, "Book #1"); // only in the title
        assertFinds(text(","), 0);
    }

    /** FIL-13. The tags are made with the database, as another screen would. */
    @Test
    public void anOpenSearch_followsTheTags() {
        List<SearchResult> seen = new ArrayList<>();
        LiveData<SearchResult> search = mRepository.search(new MutableLiveData<>(text("trip")));
        Observer<SearchResult> observer = seen::add;
        search.observeForever(observer);
        Screens.waitUntil(() -> !seen.isEmpty());
        assertEquals(0, seen.get(0).items.size());
        mTags.update(new Tag(mWork.id, "Work trip"));
        Screens.waitUntil(() -> seen.get(seen.size() - 1).totalMinor == 5_400_00);
        mTags.delete(mWork.id);
        Screens.waitUntil(() -> seen.get(seen.size() - 1).items.isEmpty());
        search.removeObserver(observer);
    }

    @Test
    public void anExpenseAlone_doesNotKnowItsTags() {
        Expense expense = new Expense(UUID.randomUUID(), mGroup.id, "Goa", LocalDateTime.now(), 1);
        assertTrue(text("goa").matches(expense));
        assertFalse(any(mGoa.id).matches(expense));
        assertFalse(any(SearchFilter.NOT_SET).matches(expense));
    }

    @Test
    public void anyOrAll_isADifference_onlyWithTwo() {
        assertEquals(any(mGoa.id), all(mGoa.id));
        assertNotEquals(any(mGoa.id, mWork.id), all(mGoa.id, mWork.id));
        assertFalse(any(mGoa.id).isEmpty());
    }

    /** Against the plain definition, with lists of random tags. */
    @Test
    public void randomFilters_findWhatTheyShould_once() {
        Random random = new Random(13);
        List<UUID> tags = new ArrayList<>();
        for (int i = 0; i < 6; i++) tags.add(new UUID(9, i));
        ExpenseItem plain = Await.value(mDatabase.expenseDao().observeAllItems()).get(0);
        List<ExpenseItem> items = new ArrayList<>();
        for (int i = 0; i < 300; i++) items.add(plain.withTags(some(tags, random)));
        for (int run = 0; run < 300; run++) {
            Set<UUID> chosen = some(tags, random);
            boolean all = random.nextBoolean();
            if (!all && random.nextInt(3) == 0) chosen.add(SearchFilter.NOT_SET);
            int expected = 0;
            for (ExpenseItem item : items) {
                Set<UUID> own = new HashSet<>(item.tagIds());
                boolean isRight = chosen.isEmpty();
                if (all) isRight |= own.containsAll(chosen);
                else for (UUID id : chosen) isRight |= own.contains(id);
                if (own.isEmpty() && chosen.contains(SearchFilter.NOT_SET)) isRight = true;
                if (isRight) expected++;
            }
            SearchResult result = SearchResult.of(
                SearchFilter.ALL.withTags(chosen, all), items, plain.expense.currency);
            assertEquals(expected, result.items.size());
            assertEquals(expected * plain.expense.mainMinor, result.totalMinor);
        }
    }

    private static Set<UUID> some(List<UUID> tags, Random random) {
        Set<UUID> some = new HashSet<>();
        for (int i = random.nextInt(4); i > 0; i--) some.add(tags.get(random.nextInt(tags.size())));
        return some;
    }
}
