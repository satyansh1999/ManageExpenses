package androidsamples.java.ManageExpenses.ui.expenses;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.view.MenuItem;
import android.view.View;
import android.widget.TextView;

import androidx.appcompat.widget.ActionBarContextView;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.google.android.material.card.MaterialCardView;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.GraphicsMode;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.database.BuiltInLabels;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.ExpenseItem;
import androidsamples.java.ManageExpenses.data.model.TrashItem;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.data.repository.LabelChange;
import androidsamples.java.ManageExpenses.data.repository.UndoToken;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.testing.TagSheet;
import androidsamples.java.ManageExpenses.testing.Taps;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.editor.ExpenseEditorFragment;
import androidsamples.java.ManageExpenses.ui.groups.GroupsFragmentDirections;

/** Selecting expenses and changing them together. */
@RunWith(AndroidJUnit4.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class SelectionTest {
    @Rule public final Screens screens = new Screens();

    private ExpenseRepository mRepository;
    private MainActivity mActivity;
    private UUID mTrip;
    private UUID mOther;

    @Before
    public void openTrip() {
        mRepository = ExpenseRepository.getInstance();
        mOther = Screens.addGroup("Weekend");
        mTrip = Screens.addGroup("Goa trip");
        LocalDateTime day = LocalDateTime.of(2026, 2, 14, 12, 30);
        Screens.addExpense(mTrip, "Lunch", day, 1_250);
        Screens.addExpense(mTrip, "Taxi", day.minusDays(1), 34_050);
        Screens.addExpense(mTrip, "Hotel", day.minusDays(2), 1_249_999);
        mActivity = Screens.open();
        Ui.navigate(screen(), GroupsFragmentDirections.openGroup(mTrip, "Goa trip"));
        row("Hotel");
    }

    @Test
    public void longPressSelects_thenTapsToggle_andTheLastOneEndsIt() {
        row("Lunch").performLongClick();
        assertEquals("1", barTitle());
        assertTrue(isChecked("Lunch"));
        assertFalse(isChecked("Taxi"));
        assertEquals(View.GONE, mActivity.findViewById(R.id.add).getVisibility());
        row("Taxi").performClick();
        assertEquals("2", barTitle());
        row("Taxi").performClick();
        row("Lunch").performClick();
        assertNull(barTitle());
        assertEquals(View.VISIBLE, mActivity.findViewById(R.id.add).getVisibility());
        assertFalse(((MaterialCardView) row("Lunch")).isCheckable());
        row("Lunch").performClick();
        assertTrue(screen() instanceof ExpenseEditorFragment);
    }

    @Test
    public void back_endsTheSelection_andNothingElse() {
        row("Lunch").performLongClick();
        closeBar();
        assertNull(barTitle());
        assertFalse(isChecked("Lunch"));
        assertTrue(screen() instanceof ExpensesFragment);
    }

    @Test
    public void rotation_keepsTheSelection() {
        row("Lunch").performLongClick();
        row("Hotel").performClick();
        mActivity = Screens.recreate();
        assertTrue(isChecked("Lunch"));
        assertFalse(isChecked("Taxi"));
        assertTrue(isChecked("Hotel"));
        assertEquals("2", barTitle());
    }

    @Test
    public void anotherTab_hidesTheBar_andComingBackShowsItAgain() {
        row("Lunch").performLongClick();
        Ui.openTab(screen(), R.id.nav_compare, null);
        Screens.settle();
        assertNull(barTitle());
        Ui.openTab(screen(), R.id.nav_groups, null);
        assertTrue(isChecked("Lunch"));
        assertEquals("1", barTitle());
    }

    @Test
    public void categoryAndType_forAll_survivesRotation() {
        row("Lunch").performLongClick();
        tap(R.id.selection_all);
        assertEquals("3", barTitle());
        tap(R.id.selection_labels);
        tap(R.id.selection_labels);
        assertEquals(1, screen().getChildFragmentManager().getFragments().size());
        Screens.picture(mActivity, "bulk_edit");
        Fragment sheet = Taps.dialogOf(screen());
        assertFalse(sheet.requireView().findViewById(R.id.save).isEnabled());
        Taps.twice(sheet.requireView().findViewById(R.id.category));
        assertEquals(1, sheet.getChildFragmentManager().getFragments().size());
        Taps.rowIn(Taps.dialogOf(sheet).requireView(), R.id.choices, "No change");
        Screens.picture(mActivity, "bulk_edit_category");
        Taps.pick(sheet, "Travel");
        mActivity = Screens.recreate();
        sheet = Taps.dialogOf(screen());
        View root = sheet.requireView();
        Screens.waitUntil(() -> Taps.find(root, "Type: Want") != null);
        assertEquals("Category: Travel",
            ((TextView) root.findViewById(R.id.category)).getText().toString());
        Screens.picture(mActivity, "bulk_edit_chosen");
        Taps.twice(root.findViewById(R.id.save));
        assertEquals("3 expenses changed", Taps.message(mActivity));
        assertNull(barTitle());
        for (ExpenseItem item : items(mTrip)) {
            assertEquals("Travel", item.categoryName);
            assertEquals("Want", item.typeName);
        }
    }

    @Test
    public void onlyTheType_leavesTheCategory() {
        UUID food = BuiltInLabels.CATEGORIES.get(0).id;
        row("Lunch").performLongClick();
        Await.<Integer>result(done -> mRepository.setLabels(List.of(expense("Lunch").id),
            LabelChange.NONE.category(food).type(BuiltInLabels.NEED), done));
        tap(R.id.selection_labels);
        Fragment sheet = Taps.dialogOf(screen());
        sheet.requireView().findViewById(R.id.type).performClick();
        Taps.pick(sheet, "Not set");
        sheet.requireView().findViewById(R.id.save).performClick();
        assertEquals("1 expense changed", Taps.message(mActivity));
        assertEquals(food, expense("Lunch").categoryId);
        assertNull(expense("Lunch").typeId);
    }

    /** TAG-27: neither changes what the other one is for. */
    @Test
    public void tags_areTheFirstEntryOfTheMenu_andLeaveCategoryAndTypeAlone() {
        UUID food = BuiltInLabels.CATEGORIES.get(0).id;
        row("Lunch").performLongClick();
        row("Taxi").performClick();
        Await.<Integer>result(done -> mRepository.setLabels(List.of(expense("Lunch").id),
            LabelChange.NONE.category(food).type(BuiltInLabels.NEED), done));
        MenuItem tags = action(R.id.selection_tags);
        assertTrue(tags.isVisible());
        assertEquals(mActivity.getString(R.string.tags), tags.getTitle().toString());
        assertTrue(tags.getOrder() <= action(R.id.selection_move).getOrder());
        tap(R.id.selection_tags);
        tap(R.id.selection_tags);
        assertEquals(1, screen().getChildFragmentManager().getFragments().size());
        View sheet = Taps.dialogOf(screen()).requireView();
        Screens.waitUntil(() -> sheet.findViewById(R.id.tags_layout).isEnabled());
        TagSheet.type(sheet, "Goa");
        sheet.findViewById(R.id.save).performClick();
        assertEquals(mActivity.getResources().getQuantityString(R.plurals.tags_changed, 2, 2),
            Taps.message(mActivity));
        assertNull(barTitle());
        assertEquals(food, expense("Lunch").categoryId);
        assertEquals(BuiltInLabels.NEED, expense("Lunch").typeId);
        for (ExpenseItem item : items(mTrip)) {
            assertEquals(item.expense.title.equals("Hotel") ? 0 : 1, item.tagIds().size());
        }
        Await.<Integer>result(done -> mRepository.setLabels(List.of(expense("Lunch").id),
            LabelChange.NONE.category(null), done));
        for (ExpenseItem item : items(mTrip)) {
            assertEquals(item.expense.title.equals("Hotel") ? 0 : 1, item.tagIds().size());
        }
    }

    @Test
    public void move_leavesOutTheGroupTheyAreIn() {
        row("Lunch").performLongClick();
        row("Taxi").performClick();
        tap(R.id.selection_move);
        Fragment picker = Taps.dialogOf(screen());
        Taps.rowIn(picker.requireView(), R.id.choices, "Weekend");
        assertEquals(1, ((RecyclerView)
            picker.requireView().findViewById(R.id.choices)).getAdapter().getItemCount());
        Screens.picture(mActivity, "bulk_move");
        Taps.pick(screen(), "Weekend");
        assertEquals("2 expenses moved to “Weekend”", Taps.message(mActivity));
        assertEquals(1, items(mTrip).size());
        assertEquals(2, items(mOther).size());
    }

    @Test
    public void delete_asks_andUndoBringsExactlyThemBack() {
        List<ExpenseItem> before = items(mTrip);
        row("Lunch").performLongClick();
        row("Taxi").performClick();
        tap(R.id.selection_delete);
        Screens.picture(mActivity, "bulk_delete");
        Taps.confirm(screen());
        assertEquals("2 expenses deleted", Taps.message(mActivity));
        assertEquals(1, items(mTrip).size());
        assertNull(barTitle());
        Screens.picture(mActivity, "bulk_undo");
        Taps.twice(Taps.messageButton(mActivity));
        assertEquals(before, Await.value(mRepository.getExpenseItems(mTrip), l -> l.size() == 3));
    }

    /** Two parts of a split in this group, and one in the other. */
    private Expense[] addParts() {
        UUID split = UUID.randomUUID();
        LocalDateTime day = LocalDateTime.of(2026, 2, 10, 9, 0);
        Expense[] parts = {
            new Expense(UUID.randomUUID(), mTrip, "Food", day, 800_00).withSplit(split),
            new Expense(UUID.randomUUID(), mTrip, "Soap", day, 250_00).withSplit(split),
            new Expense(UUID.randomUUID(), mOther, "Gift", day, 150_00).withSplit(split)};
        for (Expense part : parts) {
            Await.<Boolean>result(done -> mRepository.addExpense(part, done));
        }
        Screens.waitUntil(() -> row("Food").findViewById(R.id.split_icon).isShown());
        return parts;
    }

    private String question(int count) {
        return mActivity.getResources().getQuantityString(
            R.plurals.delete_expenses_message, count, TrashItem.DAYS_KEPT);
    }

    /** What the question before deleting says, once it is there. */
    private String askToDelete() {
        tap(R.id.selection_delete);
        Screens.waitUntil(() -> Taps.hasDialog(screen()));
        return ((TextView) Taps.dialogOf(screen()).requireDialog()
            .findViewById(android.R.id.message)).getText().toString();
    }

    private void cancelQuestion() {
        Taps.dialogOf(screen()).dismiss();
        Screens.settle();
    }

    @Test
    public void delete_saysThatOtherPartsStay_alsoThoseInAnotherGroup() {
        Expense[] parts = addParts();
        String othersStay = " " + mActivity.getString(R.string.parts_others_stay);
        row("Lunch").performLongClick();
        assertEquals("no part", question(1), askToDelete());
        cancelQuestion();
        row("Food").performClick();
        assertEquals(question(2) + othersStay, askToDelete());
        Screens.picture(mActivity, "parts_delete");
        cancelQuestion();
        row("Soap").performClick();
        assertEquals("the third is in the other group", question(3) + othersStay, askToDelete());
        cancelQuestion();
        Await.<UndoToken>result(
            done -> mRepository.deleteExpenses(List.of(parts[2].id), done));
        assertEquals("all parts are selected", question(3), askToDelete());
    }

    @Test
    public void deleteParts_deletesOnlyThem_andUndoBringsTheLinkBack() {
        Expense[] parts = addParts();
        row("Food").performLongClick();
        assertEquals("the others are not selected with it", "1", barTitle());
        askToDelete();
        Taps.confirm(screen());
        assertEquals("1 expense deleted", Taps.message(mActivity));
        assertEquals(4, items(mTrip).size());
        assertEquals(1, items(mOther).size());
        Taps.messageButton(mActivity).performClick();
        Await.value(mRepository.getParts(parts[0].splitId), list -> list.size() == 3);
    }

    @Test
    public void delete_doubleTap_asksOnce() {
        addParts();
        row("Food").performLongClick();
        MenuItem delete = action(R.id.selection_delete);
        ((androidx.appcompat.view.menu.MenuItemImpl) delete).invoke();
        ((androidx.appcompat.view.menu.MenuItemImpl) delete).invoke();
        Screens.waitUntil(() -> Taps.hasDialog(screen()));
        Await.<Boolean>result(done -> mRepository.updateExpense(expense("Lunch"), done));
        assertEquals(1, screen().getChildFragmentManager().getFragments().size());
    }

    @Test
    public void delete_doesNotAsk_ifTheSelectionHasChangedMeanwhile() {
        addParts();
        View lunch = row("Lunch");
        row("Food").performLongClick();
        // Both before the answer about the parts can arrive.
        ((androidx.appcompat.view.menu.MenuItemImpl) action(R.id.selection_delete)).invoke();
        lunch.performClick();
        Await.<Boolean>result(done -> mRepository.updateExpense(expense("Lunch"), done));
        assertFalse(Taps.hasDialog(screen()));
        assertEquals("2", barTitle());
        assertTrue(askToDelete().startsWith(question(2)));
    }

    @Test
    public void undo_isStillOfferedAfterARotation() {
        row("Lunch").performLongClick();
        tap(R.id.selection_delete);
        Taps.confirm(screen());
        assertEquals("1 expense deleted", Taps.message(mActivity));
        mActivity = Screens.recreate();
        Taps.messageButton(mActivity).performClick();
        Await.value(mRepository.getExpenseItems(mTrip), list -> list.size() == 3);
    }

    @Test
    public void duplicate_isOfferedForOneOnly_andOpensTheEditor() {
        row("Lunch").performLongClick();
        row("Taxi").performClick();
        assertFalse(action(R.id.selection_duplicate).isVisible());
        row("Taxi").performClick();
        tap(R.id.selection_duplicate);
        Screens.waitUntil(() -> screen() instanceof ExpenseEditorFragment);
        TextView title = screen().requireView().findViewById(R.id.title);
        Screens.waitUntil(() -> title.getText().toString().equals("Lunch"));
        assertNull(barTitle());
        assertEquals("nothing saved yet", 3, items(mTrip).size());
    }

    @Test
    public void expensesThatLeaveTheList_areNoLongerSelected() {
        row("Lunch").performLongClick();
        row("Taxi").performClick();
        mRepository.moveExpenses(List.of(expense("Taxi").id), mOther, moved -> {});
        Screens.waitUntil(() -> "1".equals(barTitle()));
        mRepository.deleteExpenses(List.of(expense("Lunch").id), undo -> {});
        Screens.waitUntil(() -> barTitle() == null);
    }

    // Helpers

    private Fragment screen() {
        return Screens.screen(mActivity);
    }

    private View row(String title) {
        Screens.settle();
        return Taps.rowIn(mActivity.getWindow().getDecorView(), R.id.list, title);
    }

    private boolean isChecked(String title) {
        return ((MaterialCardView) row(title)).isChecked();
    }

    private List<ExpenseItem> items(UUID group) {
        return Await.value(mRepository.getExpenseItems(group));
    }

    private Expense expense(String title) {
        for (ExpenseItem item : items(mTrip)) {
            if (item.expense.title.equals(title)) return item.expense;
        }
        throw new AssertionError(title);
    }

    private ActionBarContextView bar() {
        Screens.settle();
        return mActivity.findViewById(androidx.appcompat.R.id.action_mode_bar);
    }

    /** Null if there is no bar. */
    private String barTitle() {
        ActionBarContextView bar = bar();
        return bar == null || bar.getVisibility() != View.VISIBLE || bar.getTitle() == null
            ? null : bar.getTitle().toString();
    }

    private void closeBar() {
        bar().findViewById(androidx.appcompat.R.id.action_mode_close_button).performClick();
        Screens.settle();
    }

    private MenuItem action(int id) {
        androidx.appcompat.widget.ActionMenuView menu = null;
        for (int i = 0; i < bar().getChildCount(); i++) {
            if (bar().getChildAt(i) instanceof androidx.appcompat.widget.ActionMenuView) {
                menu = (androidx.appcompat.widget.ActionMenuView) bar().getChildAt(i);
            }
        }
        return menu.getMenu().findItem(id);
    }

    private void tap(int id) {
        androidx.appcompat.view.menu.MenuItemImpl item =
            (androidx.appcompat.view.menu.MenuItemImpl) action(id);
        item.invoke();
        Screens.settle();
    }
}
