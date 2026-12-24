package androidsamples.java.ManageExpenses.data.repository;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.database.Cursor;

import androidx.lifecycle.MutableLiveData;
import androidx.sqlite.db.SimpleSQLiteQuery;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

import androidsamples.java.ManageExpenses.data.database.BuiltInLabels;
import androidsamples.java.ManageExpenses.data.database.ExpenseDao;
import androidsamples.java.ManageExpenses.data.database.ExpenseDatabase;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.ExpenseGroup;
import androidsamples.java.ManageExpenses.data.model.ExpenseItem;
import androidsamples.java.ManageExpenses.data.model.ExpenseTag;
import androidsamples.java.ManageExpenses.data.model.Tag;
import androidsamples.java.ManageExpenses.logic.money.Rates;
import androidsamples.java.ManageExpenses.logic.search.SearchFacts;
import androidsamples.java.ManageExpenses.logic.search.SearchFilter;
import androidsamples.java.ManageExpenses.logic.search.SearchResult;
import androidsamples.java.ManageExpenses.logic.tags.Tags;
import androidsamples.java.ManageExpenses.testing.Await;

/**
 * FIL-14: with 20,000 expenses, 200 tags and three of them on each expense, a search among the
 * expenses that have been read takes at most 100 ms more than without any tags.
 */
@RunWith(AndroidJUnit4.class)
public class TagSpeedTest {
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 24, 12, 0);
    private static final int EXPENSES = 20_000;
    private static final int TAGS = 200;
    private static final int TAGS_OF_EACH = 3;
    private static final int RUNS = 3;
    private static final long MAX_MORE_MILLIS = 100;
    /** What may differ by chance while the database is read: the computer may be busy. */
    private static final long SLACK_MILLIS = 1_000;

    private final Context mContext = ApplicationProvider.getApplicationContext();
    private final List<Tag> mTags = new ArrayList<>();
    private ExpenseDatabase mPlain;
    private ExpenseDatabase mTagged;

    @Before
    public void fill() {
        Await.startOfApp(mContext);
        for (int i = 0; i < TAGS; i++) mTags.add(new Tag(UUID.randomUUID(), "Tag number " + i));
        mPlain = database(false);
        mTagged = database(true);
    }

    private ExpenseDatabase database(boolean withTags) {
        ExpenseDatabase database =
            ExpenseDatabase.builder(mContext, null).allowMainThreadQueries().build();
        ExpenseGroup group = Await.<GroupResult>result(done -> repository(database)
            .addCustomGroup("Home", null, null, done)).group;
        Random random = new Random(13);
        List<Expense> expenses = new ArrayList<>();
        List<ExpenseTag> links = new ArrayList<>();
        for (int i = 0; i < EXPENSES; i++) {
            Expense expense = new Expense(UUID.randomUUID(), group.id, "Expense " + i,
                NOW.minusHours(i), 1_000 + i, BuiltInLabels.CATEGORIES.get(i % 5).id, null);
            expenses.add(expense);
            Set<Integer> chosen = new HashSet<>();
            while (chosen.size() < TAGS_OF_EACH) chosen.add(random.nextInt(TAGS));
            for (int tag : chosen) links.add(new ExpenseTag(expense.id, mTags.get(tag).id));
        }
        database.expenseDao().insertExpenses(expenses);
        if (withTags) {
            database.tagDao().insert(mTags);
            database.tagDao().insertOfExpenses(links);
        }
        return database;
    }

    private ExpenseRepository repository(ExpenseDatabase database) {
        return new ExpenseRepository(mContext, database, () -> NOW);
    }

    @After
    public void close() {
        mPlain.close();
        mTagged.close();
    }

    /** What happens with every letter that is typed and every filter that is set. */
    @Test
    public void search_takesHardlyLonger() {
        Set<UUID> all = new HashSet<>();
        for (Tag tag : mTags) all.add(tag.id);
        SearchFilter text = SearchFilter.ALL.withText("7");
        SearchFilter[] withTags = {
            text, // which now looks at the names of tags as well
            text.withTags(all, false),
            text.withTags(List.of(mTags.get(0).id, mTags.get(1).id), true)};
        SearchFacts noFacts = new SearchFacts(NOW.toLocalDate(), Rates.NEW_APP);
        SearchFacts facts = new SearchFacts(NOW.toLocalDate(), Rates.NEW_APP, Tags.of(mTags));
        long plain = Long.MAX_VALUE;
        long[] tagged = {Long.MAX_VALUE, Long.MAX_VALUE, Long.MAX_VALUE};
        for (int run = 0; run < RUNS; run++) { // the computer may be busy with something else
            List<ExpenseItem> without = load(mPlain);
            plain = Math.min(plain, search(text, without, noFacts));
            for (int i = 0; i < withTags.length; i++) {
                List<ExpenseItem> with = load(mTagged); // new ones, which have not read their ids yet
                tagged[i] = Math.min(tagged[i], search(withTags[i], with, facts));
            }
        }
        for (long millis : tagged) {
            assertTrue(millis + " ms, without tags " + plain + " ms",
                millis <= plain + MAX_MORE_MILLIS);
        }
    }

    /**
     * What happens once in the background, when the tab is opened, and after each change of an expense.
     * This does take longer than {@link #MAX_MORE_MILLIS}: with three tags on each expense about twice
     * as long as without any. It must not become much more than that.
     */
    @Test
    public void readingAllExpenses_takesAboutTwiceAsLong() {
        long plain = Long.MAX_VALUE;
        long tagged = Long.MAX_VALUE;
        for (int run = 0; run < RUNS; run++) {
            plain = Math.min(plain, open(mPlain));
            tagged = Math.min(tagged, open(mTagged));
        }
        assertTrue(tagged + " ms, without tags " + plain + " ms",
            tagged < 2 * plain + SLACK_MILLIS);
    }

    private static List<ExpenseItem> load(ExpenseDatabase database) {
        List<ExpenseItem> items = Await.value(database.expenseDao().observeAllItems());
        assertEquals(EXPENSES, items.size());
        return items;
    }

    private static long search(SearchFilter filter, List<ExpenseItem> items, SearchFacts facts) {
        long start = System.nanoTime();
        SearchResult result = SearchResult.of(filter, items, Rates.RUPEE, facts);
        long millis = (System.nanoTime() - start) / 1_000_000;
        assertTrue(!result.items.isEmpty() || filter.needsAllTags());
        return millis;
    }

    private long open(ExpenseDatabase database) {
        ExpenseRepository repository = repository(database);
        long start = System.nanoTime();
        SearchResult result =
            Await.value(repository.search(new MutableLiveData<>(SearchFilter.ALL.withText("e"))));
        long millis = (System.nanoTime() - start) / 1_000_000;
        assertEquals(EXPENSES, result.items.size());
        return millis;
    }

    /** Without the index all links would be read for each expense. */
    @Test
    public void tagsOfAnExpense_areFoundByTheirIndex() {
        StringBuilder plan = new StringBuilder();
        try (Cursor rows = mTagged.query(
            new SimpleSQLiteQuery("EXPLAIN QUERY PLAN " + ExpenseDao.ACTIVE_ITEMS))) {
            while (rows.moveToNext()) {
                plan.append(rows.getString(rows.getColumnIndexOrThrow("detail"))).append('\n');
            }
        }
        // Older versions of SQLite say "TABLE expense_tags AS x".
        assertTrue(plan.toString(), Pattern.compile("SEARCH (TABLE expense_tags AS )?x "
            + "USING (COVERING )?INDEX \\S+ \\(expense_id=\\?\\)").matcher(plan).find());
    }
}
