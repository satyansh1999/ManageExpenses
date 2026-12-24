package androidsamples.java.ManageExpenses.ui.trash;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.content.DialogInterface;
import android.os.Looper;
import android.view.View;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.Toolbar;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.NavGraphDirections;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.ExpenseGroup;
import androidsamples.java.ManageExpenses.data.model.TrashItem;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.data.repository.UndoToken;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.ui.common.Ui;

/** The trash, and "Delete all" in the settings. */
@RunWith(AndroidJUnit4.class)
public class TrashScreenTest {
    @Rule public final Screens screens = new Screens();

    private MainActivity mActivity;
    private UUID mFood;

    @Before
    public void openSettings() {
        mFood = Screens.addGroup("Food");
        mActivity = Screens.open();
        Ui.navigate(Screens.screen(mActivity), NavGraphDirections.openSettings());
        Screens.settle();
    }

    @Test
    public void showsWhatIsThere_andUntilWhen() {
        addExpense("Tea", 1250);
        UUID bus = addExpense("Bus", 300);
        deleteExpense(bus);
        deleteGroup(mFood);
        openTrash(2);
        assertRow(0, "Food", "Group with 1 expense", "₹12.50");
        assertRow(1, "Bus", "From “Food”, which is in the trash too", "₹3.00");
        String date = Ui.formatDate(mActivity, LocalDateTime.now().plusDays(30));
        assertEquals(mActivity.getString(R.string.trash_removed_after, date), textOf(0, R.id.removal));
        assertEquals("Restore Food", button(0, R.id.keep).getContentDescription().toString());
        assertEquals("Delete Bus for good",
            button(1, R.id.remove).getContentDescription().toString());
    }

    @Test
    public void restoring_saysThatTheGroupCameBackUnderANewName() {
        UUID tea = addExpense("Tea", 1250);
        deleteExpense(tea);
        deleteGroup(mFood);
        Screens.addGroup("Food");
        openTrash(2);
        button(1, R.id.keep).performClick();
        Screens.waitUntil(this::isEmpty);
        assertMessage("“Tea” is restored. Its group “Food” was in the trash too and is back as well. "
            + "The group is now called “Food (2)”, because there is another one with its old name.");
        assertEquals(2, groups().size());
    }

    @Test
    public void restoring_aDoubleTapTakesOnlyOne() {
        UUID trip = Screens.addGroup("Trip");
        deleteGroup(mFood);
        deleteGroup(trip);
        openTrash(2);
        String first = textOf(0, R.id.title);
        button(0, R.id.keep).performClick();
        button(1, R.id.keep).performClick(); // as if it had already moved under the finger
        waitForRows(1);
        assertMessage("“" + first + "” is restored.");
        assertEquals(1, groups().size());
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1));
        button(0, R.id.keep).performClick();
        Screens.waitUntil(this::isEmpty);
        assertEquals(2, groups().size());
    }

    @Test
    public void deletingForGood_asksFirst_alsoAfterRotation() {
        addExpense("Tea", 1250);
        deleteExpense(addExpense("Bus", 300));
        deleteGroup(mFood);
        openTrash(2);
        button(0, R.id.remove).performClick();
        button(1, R.id.remove).performClick();
        assertEquals("one question", 1, childDialogs());
        assertEquals("The group “Food” and its 2 expenses will be deleted. This cannot be undone.",
            question().<TextView>findViewById(android.R.id.message).getText().toString());
        mActivity = Screens.recreate();
        waitForRows(2);
        question().getButton(DialogInterface.BUTTON_POSITIVE).performClick();
        Screens.waitUntil(this::isEmpty);
        assertTrue(groups().isEmpty());
    }

    @Test
    public void emptying_asksFirst() {
        deleteExpense(addExpense("Tea", 1250));
        deleteExpense(addExpense("Bus", 300));
        openTrash(2);
        tapMenu();
        question().getButton(DialogInterface.BUTTON_NEGATIVE).performClick();
        Screens.settle();
        waitForRows(2);
        tapMenu();
        assertEquals(mActivity.getResources()
                .getQuantityString(R.plurals.trash_empty_message, 2, 2),
            question().<TextView>findViewById(android.R.id.message).getText().toString());
        question().getButton(DialogInterface.BUTTON_POSITIVE).performClick();
        Screens.waitUntil(this::isEmpty);
        assertFalse(toolbar().getMenu().findItem(R.id.empty_trash).isVisible());
        assertEquals("the group stays", 1, groups().size());
    }

    @Test
    public void deleteAll_movesEverythingToTheTrash_andUndoBringsItBack() {
        Screens.addGroup("Trip");
        addExpense("Tea", 1250);
        View row = mActivity.findViewById(R.id.delete_all);
        Screens.waitUntil(row::isEnabled);
        row.performClick();
        assertEquals(mActivity.getResources()
                .getQuantityString(R.plurals.delete_all_message, 2, 2, 30),
            question().<TextView>findViewById(android.R.id.message).getText().toString());
        question().getButton(DialogInterface.BUTTON_POSITIVE).performClick();
        // Leaving the settings does not take the message away.
        mActivity.onSupportNavigateUp();
        Screens.waitUntil(() -> message() != null);
        assertMessage("2 groups deleted");
        assertEquals(2, trash().size());
        mActivity.findViewById(com.google.android.material.R.id.snackbar_action).performClick();
        Screens.waitUntil(() -> trash().isEmpty());
        assertEquals(2, groups().size());
        assertEquals(1,
            Await.value(ExpenseRepository.getInstance().getExpenses(mFood)).size());
    }

    @Test
    public void emptyTrash_saysSo() {
        mActivity.findViewById(R.id.trash).performClick();
        Screens.waitUntil(this::isEmpty);
        assertFalse(toolbar().getMenu().findItem(R.id.empty_trash).isVisible());
    }

    // Helpers

    private UUID addExpense(String title, long amount) {
        Expense expense = new Expense(UUID.randomUUID(), mFood, title,
            LocalDateTime.of(2026, 3, 1, 10, 0), amount);
        Await.<Boolean>result(callback ->
            ExpenseRepository.getInstance().addExpense(expense, callback));
        return expense.id;
    }

    private static void deleteExpense(UUID id) {
        Await.<UndoToken>result(callback -> ExpenseRepository.getInstance()
            .deleteExpenses(Collections.singletonList(id), callback));
    }

    private static void deleteGroup(UUID id) {
        Await.<UndoToken>result(callback ->
            ExpenseRepository.getInstance().deleteGroup(id, callback));
    }

    private static List<ExpenseGroup> groups() {
        return Await.value(ExpenseRepository.getInstance().getGroups());
    }

    private static List<TrashItem> trash() {
        return Await.value(ExpenseRepository.getInstance().getTrash());
    }

    private void openTrash(int count) {
        mActivity.findViewById(R.id.trash).performClick();
        mActivity.findViewById(R.id.trash).performClick();
        waitForRows(count);
    }

    private void waitForRows(int count) {
        Screens.waitUntil(() -> {
            RecyclerView list = mActivity.findViewById(R.id.list);
            return list != null && list.getAdapter().getItemCount() == count
                && list.findViewHolderForAdapterPosition(count - 1) != null;
        });
    }

    private boolean isEmpty() {
        View empty = mActivity.findViewById(R.id.empty);
        return empty != null && empty.isShown();
    }

    private View button(int position, int id) {
        RecyclerView list = mActivity.findViewById(R.id.list);
        return list.findViewHolderForAdapterPosition(position).itemView.findViewById(id);
    }

    private String textOf(int position, int id) {
        return ((TextView) button(position, id)).getText().toString();
    }

    private void assertRow(int position, String title, String detail, String amount) {
        assertEquals(title, textOf(position, R.id.title));
        assertEquals(detail, textOf(position, R.id.detail));
        assertEquals(amount, textOf(position, R.id.amount));
    }

    private Toolbar toolbar() {
        return mActivity.findViewById(R.id.toolbar);
    }

    private void tapMenu() {
        toolbar().getMenu().performIdentifierAction(R.id.empty_trash, 0);
        toolbar().getMenu().performIdentifierAction(R.id.empty_trash, 0);
        Screens.settle();
        assertEquals(1, childDialogs());
    }

    private TextView message() {
        return mActivity.findViewById(com.google.android.material.R.id.snackbar_text);
    }

    private void assertMessage(String text) {
        Screens.settle();
        assertEquals(text, message().getText().toString());
    }

    private int childDialogs() {
        return Screens.screen(mActivity).getChildFragmentManager().getFragments().size();
    }

    private AlertDialog question() {
        Fragment screen = Screens.screen(mActivity);
        return (AlertDialog) ((DialogFragment)
            screen.getChildFragmentManager().getFragments().get(0)).requireDialog();
    }
}
