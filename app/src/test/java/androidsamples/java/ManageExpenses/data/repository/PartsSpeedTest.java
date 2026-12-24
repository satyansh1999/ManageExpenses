package androidsamples.java.ManageExpenses.data.repository;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.database.Cursor;
import android.view.View;

import androidx.recyclerview.widget.RecyclerView;
import androidx.room.Room;
import androidx.sqlite.db.SimpleSQLiteQuery;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.GraphicsMode;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.database.BuiltInLabels;
import androidsamples.java.ManageExpenses.data.database.ExpenseDao;
import androidsamples.java.ManageExpenses.data.database.ExpenseDatabase;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.expenses.ExpensesFragment;
import androidsamples.java.ManageExpenses.ui.groups.GroupsFragmentDirections;

/**
 * ALL-5: a group with 2,000 expenses, 200 of them parts of splits, opens and scrolls as fast as one
 * that has no parts. For every part the list has to know whether another one is left.
 */
@RunWith(AndroidJUnit4.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class PartsSpeedTest {
    private static final int EXPENSES = 2_000;
    private static final int PARTS = 200;
    private static final LocalDateTime DAY = LocalDateTime.of(2026, 3, 1, 8, 0);
    /** What may differ by chance: the computer may be busy with something else. */
    private static final long SLACK_MILLIS = 1_000;

    @Rule public final Screens screens = new Screens();

    @Test
    public void groupWithParts_isAsFastAsOneWithout() {
        UUID plain = Screens.addGroup("Plain");
        save(plain, EXPENSES, false);
        UUID split = Screens.addGroup("Split");
        save(split, EXPENSES - PARTS, false);
        List<UUID> alone = new ArrayList<>();
        for (int i = 0; i < PARTS / 2; i++) {
            List<UUID> parts = save(split, 2, true);
            if (i % 10 == 0) alone.add(save(split, 2, true).get(0)); // the other one goes to the trash
            assertEquals(2, parts.size());
        }
        Await.<UndoToken>result(
            done -> ExpenseRepository.getInstance().deleteExpenses(alone, done));

        MainActivity activity = Screens.open();
        long bestPlain = Long.MAX_VALUE;
        long bestSplit = Long.MAX_VALUE;
        for (int run = 0; run < 3; run++) {
            bestPlain = Math.min(bestPlain, openAndScroll(activity, plain, "Plain", EXPENSES));
            bestSplit = Math.min(bestSplit,
                openAndScroll(activity, split, "Split", EXPENSES + PARTS / 20));
        }
        assertTrue(bestSplit + " ms, without parts " + bestPlain + " ms",
            bestSplit < 2 * bestPlain + SLACK_MILLIS);
    }

    /** @return how long it takes until the last row has been on the screen */
    private static long openAndScroll(MainActivity activity, UUID group, String name, int count) {
        long start = System.nanoTime();
        Ui.navigate(Screens.screen(activity), GroupsFragmentDirections.openGroup(group, name));
        Screens.waitUntil(() -> rows(activity) >= count);
        RecyclerView list = activity.findViewById(R.id.list);
        for (int i = 0; i < rows(activity); i += 50) {
            list.scrollToPosition(i);
            Screens.settle();
        }
        list.scrollToPosition(rows(activity) - 1);
        Screens.settle();
        long millis = (System.nanoTime() - start) / 1_000_000;
        View last = list.getChildAt(list.getChildCount() - 1);
        assertEquals(rows(activity) - 1, list.getChildAdapterPosition(last));
        Screens.navigation(activity).popBackStack();
        Screens.settle();
        return millis;
    }

    private static int rows(MainActivity activity) {
        RecyclerView list = activity.findViewById(R.id.list);
        return !(Screens.screen(activity) instanceof ExpensesFragment) || list == null
            || list.getAdapter() == null ? 0 : list.getAdapter().getItemCount();
    }

    private static List<UUID> save(UUID group, int count, boolean isSplit) {
        List<RowsRequest.Row> rows = new ArrayList<>();
        List<UUID> ids = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            Expense expense = new Expense(UUID.randomUUID(), group, "Expense " + i,
                DAY.minusHours(i), 1_000 + i, BuiltInLabels.CATEGORIES.get(i % 5).id, null);
            ids.add(expense.id);
            rows.add(new RowsRequest.Row(expense, Collections.emptyList(), false, false));
        }
        RowsResult result = Await.result(done -> ExpenseRepository.getInstance().saveRows(
            new RowsRequest(group, rows, null, isSplit, null), done));
        assertEquals(RowsResult.Status.SAVED, result.status);
        return ids;
    }

    /**
     * The other parts must be found by their index. Without it all expenses would be read for each
     * part, which is hard to see in a time.
     */
    @Test
    public void otherParts_areFoundByTheirIndex() {
        ExpenseDatabase database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(), ExpenseDatabase.class)
            .allowMainThreadQueries().build();
        String[] queries = {ExpenseDao.ACTIVE_ITEMS, ExpenseDao.ACTIVE_ITEMS + "AND e.split_id = 'x' "};
        for (String query : queries) {
            StringBuilder plan = new StringBuilder();
            try (Cursor rows = database.query(new SimpleSQLiteQuery("EXPLAIN QUERY PLAN " + query))) {
                while (rows.moveToNext()) {
                    plan.append(rows.getString(rows.getColumnIndexOrThrow("detail"))).append('\n');
                }
            }
            // Older versions of SQLite say "TABLE expenses AS o".
            assertTrue(plan.toString(), Pattern.compile(
                "SEARCH (TABLE expenses AS )?o USING INDEX index_expenses_split_id")
                .matcher(plan).find());
        }
        database.close();
    }
}
