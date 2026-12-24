package androidsamples.java.ManageExpenses;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.content.res.Resources;
import android.widget.TextView;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/** What the message says after several expenses were added or one was split, and after its Undo. */
@RunWith(AndroidJUnit4.class)
public class UndoRowsMessageTest {
    @Rule public final Screens screens = new Screens();

    private ExpenseRepository mRepository;
    private MainActivity mActivity;
    private Resources mTexts;
    private UUID mTrip;

    @Before
    public void open() {
        mRepository = ExpenseRepository.getInstance();
        mTrip = Screens.addGroup("Goa trip");
        mActivity = Screens.open();
        mTexts = mActivity.getResources();
    }

    private Expense expense(String title, long amount) {
        return new Expense(
            UUID.randomUUID(), mTrip, title, LocalDateTime.of(2026, 3, 1, 12, 0), amount);
    }

    /** Saves as the screens do, and lets the message come. */
    private void save(StoredExpense original, boolean isSplit, Expense... expenses) {
        List<RowsRequest.Row> rows = new ArrayList<>();
        for (Expense e : expenses) {
            rows.add(new RowsRequest.Row(e, Collections.emptyList(), false, false));
        }
        RowsRequest request = new RowsRequest(mTrip, rows, null, isSplit, original);
        Undo undo = Undo.of(Screens.screen(mActivity));
        RowsResult result = Await.result(c -> mRepository.saveRows(request, c));
        undo.offer(result.undo, isSplit);
    }

    private void assertMessage(String expected) {
        Screens.waitUntil(() -> expected.equals(Taps.message(mActivity)));
    }

    private void tapUndo() {
        assertEquals(mTexts.getString(R.string.undo),
            ((TextView) Taps.messageButton(mActivity)).getText().toString());
        Taps.messageButton(mActivity).performClick();
    }

    private StoredExpense addAndLoad(Expense e) {
        assertTrue(Await.<Boolean>result(c -> mRepository.addExpense(e, c)));
        return Await.result(c -> mRepository.loadStored(e.id, c));
    }

    private List<Expense> expenses() {
        return Await.value(mRepository.getExpenses(mTrip));
    }

    @Test
    public void severalExpenses_alsoAfterARotation() {
        save(null, false, expense("a", 1), expense("b", 2), expense("c", 3));
        String added = mTexts.getQuantityString(R.plurals.rule_expenses_added, 3, 3);
        assertMessage(added);
        mActivity = Screens.recreate();
        assertMessage(added);
        tapUndo();
        assertMessage(mTexts.getQuantityString(R.plurals.rows_undone, 3, 3));
        assertTrue(expenses().isEmpty());
        assertEquals(3, Await.value(mRepository.getTrash()).size());
    }

    @Test
    public void oneExpense() {
        save(null, false, expense("a", 1));
        assertMessage(mTexts.getQuantityString(R.plurals.rule_expenses_added, 1, 1));
        tapUndo();
        assertMessage(mTexts.getQuantityString(R.plurals.rows_undone, 1, 1));
    }

    /** SPLIT-17: then it is no split. */
    @Test
    public void newExpenseInOnePiece() {
        save(null, true, expense("a", 1));
        assertMessage(mTexts.getQuantityString(R.plurals.rule_expenses_added, 1, 1));
    }

    @Test
    public void splitOfANewExpense() {
        save(null, true, expense("a", 1), expense("b", 2));
        assertMessage(mTexts.getString(R.string.split_saved, 2));
        tapUndo();
        assertMessage(mTexts.getQuantityString(R.plurals.rows_undone, 2, 2));
    }

    @Test
    public void splitOfAnExpense() {
        StoredExpense original = addAndLoad(expense("a", 10));
        save(original, true, RowsData.firstPart(original, 6), expense("b", 3), expense("c", 1));
        assertMessage(mTexts.getString(R.string.split_saved, 3));
        tapUndo();
        assertMessage(mTexts.getString(R.string.split_undone));
        assertEquals(Collections.singletonList(original.expense), expenses());
    }

    @Test
    public void splitThatCannotBeUndone() {
        StoredExpense original = addAndLoad(expense("a", 10));
        save(original, true, RowsData.firstPart(original, 6), expense("b", 4));
        assertMessage(mTexts.getString(R.string.split_saved, 2));
        assertTrue(Await.<Boolean>result(c -> mRepository.updateExpense(
            RowsData.firstPart(original, 7), c)));
        tapUndo();
        assertMessage(mTexts.getString(R.string.split_not_undone));
        assertEquals(2, expenses().size());
        assertTrue(expenses().stream().allMatch(
            e -> Arrays.asList(7L, 4L).contains(e.amountMinor)));
    }
}
