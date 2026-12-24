package androidsamples.java.ManageExpenses.ui.expenses;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.net.Uri;
import android.view.KeyEvent;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;

import androidx.core.graphics.Insets;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.GraphicsMode;

import java.io.File;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.BooleanSupplier;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.ExpenseItem;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.Finger;
import androidsamples.java.ManageExpenses.testing.PhotoTests;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.testing.TagsData;
import androidsamples.java.ManageExpenses.testing.Taps;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.editor.ExpenseEditorFragment;
import androidsamples.java.ManageExpenses.ui.groups.GroupsFragmentDirections;

/** Deleting one expense with a swipe, a key or a screen reader, and never by accident. */
@RunWith(AndroidJUnit4.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class SwipeTest {
    @Rule public final Screens screens = new Screens();

    private static final LocalDateTime DAY = LocalDateTime.of(2026, 2, 14, 12, 30);

    private ExpenseRepository mRepository;
    private TagsData mTags;
    private MainActivity mActivity;
    private UUID mTrip;

    @Before
    public void openTrip() {
        mTags = new TagsData();
        mRepository = ExpenseRepository.getInstance();
        mTrip = Screens.addGroup("Goa trip");
        for (int i = 0; i < 20; i++) add("Expense " + i, i);
        open();
    }

    private void open() {
        mActivity = Screens.open();
        Ui.navigate(screen(), GroupsFragmentDirections.openGroup(mTrip, "Goa trip"));
        Screens.watchFrames();
        waitUntil(() -> list().getChildCount() > 4);
        Screens.pass(500);
    }

    @Test
    public void farEnough_deletesThisExpense_andUndoBringsItBackCompletely() throws Exception {
        UUID split = UUID.randomUUID();
        File picture = PhotoTests.picture(
            ApplicationProvider.getApplicationContext(), "a.jpg", 40, 40, 1);
        UUID photo = addPhoto(picture);
        Expense part = new Expense(UUID.randomUUID(), mTrip, "Food", DAY.plusDays(1), 800_00)
            .withSplit(split);
        Await.<Boolean>result(done -> mRepository.addExpense(part, List.of(photo), done));
        Await.<Boolean>result(done -> mRepository.addExpense(new Expense(UUID.randomUUID(), mTrip,
            "Soap", DAY.plusDays(2), 200_00).withSplit(split), done));
        mTags.give(part.id, "Beach", "Family");
        waitForRow("Food");
        List<ExpenseItem> before = items();

        Finger.on(list(), row("Food")).move(-200, 5, 400).hold().lift();
        waitUntilGone("Food");
        assertEquals("1 expense deleted", message());
        assertEquals(21, items().size());

        undo();
        waitForRow("Food");
        assertEquals(before, items());
        Screens.pass(500);
        assertEquals(List.of(photo), Await.<List<UUID>>result(
            done -> mRepository.loadPhotoIds(part.id, done)));
        assertEquals("Soap", titles().get(0));
        assertEquals("Food", titles().get(1));
        Screens.pass(1_500);
        assertInPlace();
    }

    @Test
    public void notFarEnough_orBackAgain_deletesNothing() {
        Finger.on(list(), row("Expense 3")).move(-100, 0, 400).hold().lift();
        assertNothingDeleted();
        Finger.on(list(), row("Expense 3")).move(-250, 0, 300).move(220, 0, 300).hold().lift();
        assertNothingDeleted();
        // Far away, but on the way back when it is lifted.
        Finger.on(list(), row("Expense 3")).move(-340, 0, 300).move(160, 0, 320).lift();
        assertNothingDeleted();
        Finger.on(list(), row("Expense 3")).move(250, 0, 300).lift();
        assertNothingDeleted();
    }

    @Test
    public void aQuickSwipe_needsLess_butNotAlmostNothing() {
        Finger.on(list(), row("Expense 3")).move(-50, 0, 32).lift();
        assertNothingDeleted();
        Finger.on(list(), row("Expense 3")).move(-110, 0, 80).lift();
        waitUntilGone("Expense 3");
        assertEquals(19, items().size());
    }

    @Test
    public void whatAndroidTakesAway_andASecondFinger_deleteNothing() {
        Finger.on(list(), row("Expense 3")).move(-300, 0, 300).cancel();
        assertNothingDeleted();
        Finger.on(list(), row("Expense 3")).move(-300, 0, 300).second().lift();
        assertNothingDeleted();
    }

    @Test
    public void scrolling_deletesNothing_howeverFarAside() {
        Finger.on(list(), row("Expense 5")).move(-5, 40, 100).move(-300, 0, 300).lift();
        assertNothingDeleted();
        Finger.on(list(), row("Expense 5")).move(-60, -60, 100).move(-300, 0, 300).lift();
        assertNothingDeleted();
    }

    @Test
    public void whileSelecting_noRowCanBeSwiped() {
        row("Expense 3").performLongClick();
        Finger.on(list(), row("Expense 4")).move(-300, 0, 300).lift();
        assertNothingDeleted();
        assertFalse(press(row("Expense 4"), KeyEvent.KEYCODE_FORWARD_DEL));
        assertNull(deleteAction(row("Expense 4")));
        assertNothingDeleted();
    }

    @Test
    public void aLongPress_isNoSwipe() {
        Finger finger = Finger.on(list(), row("Expense 3"));
        Screens.pass(700);
        finger.move(-300, 0, 300).lift();
        assertNothingDeleted();
        View bar = mActivity.findViewById(androidx.appcompat.R.id.action_mode_bar);
        assertTrue(bar.isShown());
    }

    @Test
    public void whenTheListChangesMeanwhile_itIsStillTheSameExpense() {
        Finger finger = Finger.on(list(), row("Expense 3")).move(-150, 0, 300);
        add("Newer", -1);
        waitForRow("Newer");
        Screens.pass(100);
        finger.move(-100, 0, 100).lift();
        waitUntilGone("Expense 3");
        assertEquals(20, items().size());
        assertTrue(titles().contains("Expense 2"));
        assertTrue(titles().contains("Newer"));
    }

    @Test
    public void whenItIsDeletedMeanwhile_noOtherOneGoesInItsPlace() {
        Finger finger = Finger.on(list(), row("Expense 3")).move(-200, 0, 300);
        UUID id = expense("Expense 3");
        mRepository.deleteExpenses(List.of(id), done -> {});
        waitUntilGone("Expense 3");
        Screens.pass(300);
        finger.move(-60, 0, 100).lift();
        Screens.pass(1_000);
        assertEquals(19, items().size());
        assertInPlace();
    }

    @Test
    public void severalOneAfterTheOther_quickly() {
        Finger.on(list(), row("Expense 3")).move(-250, 0, 200).lift();
        Finger.on(list(), row("Expense 4")).move(-250, 0, 200).lift();
        waitUntilGone("Expense 3");
        waitUntilGone("Expense 4");
        assertEquals(18, items().size());
        assertTrue(titles().contains("Expense 5"));
        Screens.pass(1_500);
        assertInPlace();
        assertEquals("2 expenses deleted", message());
        undo();
        waitForRow("Expense 3");
        waitForRow("Expense 4");
        assertEquals("all of them", 20, items().size());
    }

    @Test
    public void withoutAnimations_itIsTheSame() {
        Screens.setAnimations(false);
        Finger.on(list(), row("Expense 3")).move(-100, 0, 300).hold().lift();
        assertInPlace();
        assertNothingDeleted();
        Finger.on(list(), row("Expense 3")).move(-250, 0, 300).lift();
        waitUntilGone("Expense 3");
        assertInPlace();
        undo();
        waitForRow("Expense 3");
        assertInPlace();
    }

    @Test
    public void theDeleteKey_andTheScreenReader_doTheSame() {
        assertTrue(press(row("Expense 3"), KeyEvent.KEYCODE_FORWARD_DEL));
        waitUntilGone("Expense 3");
        assertEquals("1 expense deleted", message());
        AccessibilityNodeInfo.AccessibilityAction action = deleteAction(row("Expense 4"));
        assertTrue(row("Expense 4").performAccessibilityAction(action.getId(), null));
        waitUntilGone("Expense 4");
        assertEquals(18, items().size());
        Screens.pass(1_000); // until the message is about this one
        undo();
        waitForRow("Expense 4");
    }

    @Test
    public void aTap_stillOpensTheExpense() {
        Finger.on(list(), row("Expense 3")).lift();
        waitUntil(() -> screen() instanceof ExpenseEditorFragment);
    }

    @Test
    public void fromRightToLeft_itGoesTheOtherWay() {
        Screens.close();
        RuntimeEnvironment.setQualifiers("+ar-ldrtl");
        open();
        Finger.on(list(), row("Expense 3")).move(-250, 0, 300).lift();
        assertNothingDeleted();
        Finger finger = Finger.on(list(), row("Expense 3")).move(250, 0, 300);
        finger.lift();
        waitUntilGone("Expense 3");
    }

    /** There Android goes back, or asks for a second swipe. */
    @Test
    public void theEdgesOfTheScreen_belongToAndroid() {
        Insets gestures = Insets.of(40, 0, 30, 0);
        assertTrue(RowSwipe.isAtEdge(39, 1_000, gestures));
        assertFalse(RowSwipe.isAtEdge(40, 1_000, gestures));
        assertFalse(RowSwipe.isAtEdge(969, 1_000, gestures));
        assertTrue(RowSwipe.isAtEdge(970, 1_000, gestures));
        assertFalse(RowSwipe.isAtEdge(0, 1_000, Insets.NONE));
    }

    // Helpers

    private void add(String title, int daysAgo) {
        mRepository.addExpense(new Expense(UUID.randomUUID(), mTrip, title,
            DAY.minusDays(daysAgo), 10_00), done -> {});
    }

    private UUID addPhoto(File file) {
        return Await.<UUID>result(
            done -> mRepository.photos().add(Uri.fromFile(file), done));
    }

    private void assertNothingDeleted() {
        Screens.pass(1_000);
        assertEquals(20, items().size());
        assertNull(Taps.snackbar(mActivity));
        assertInPlace();
    }

    /** Every row is where it belongs, and wholly there. */
    private void assertInPlace() {
        for (int i = 0; i < list().getChildCount(); i++) {
            View row = list().getChildAt(i);
            assertEquals(0, row.getTranslationX(), 0);
            assertEquals(0, row.getTranslationY(), 0);
            assertEquals(1, row.getAlpha(), 0);
            assertEquals(1, row.getScaleX(), 0);
        }
    }

    private String message() {
        waitUntil(() -> Taps.snackbar(mActivity) != null);
        return Taps.message(mActivity);
    }

    private void undo() {
        message();
        Taps.messageButton(mActivity).performClick();
    }

    private static boolean press(View row, int key) {
        row.requestFocusFromTouch();
        boolean used = row.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, key));
        row.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, key));
        return used;
    }

    private AccessibilityNodeInfo.AccessibilityAction deleteAction(View row) {
        String label = mActivity.getString(R.string.delete);
        AccessibilityNodeInfo info = row.createAccessibilityNodeInfo();
        for (AccessibilityNodeInfo.AccessibilityAction action : info.getActionList()) {
            if (label.contentEquals(String.valueOf(action.getLabel()))) return action;
        }
        return null;
    }

    private Fragment screen() {
        return Screens.screen(mActivity);
    }

    private RecyclerView list() {
        return screen().requireView().findViewById(R.id.list);
    }

    private List<ExpenseItem> items() {
        Screens.pass(16);
        return Await.value(mRepository.getExpenseItems(mTrip));
    }

    private UUID expense(String title) {
        for (ExpenseItem item : items()) {
            if (item.expense.title.equals(title)) return item.expense.id;
        }
        throw new AssertionError(title);
    }

    private List<String> titles() {
        List<String> titles = new ArrayList<>();
        for (ExpenseItem item : ((ExpenseAdapter) list().getAdapter()).getCurrentList()) {
            titles.add(item.expense.title);
        }
        return titles;
    }

    private View row(String title) {
        return list().findViewHolderForAdapterPosition(titles().indexOf(title)).itemView;
    }

    /** Nothing else happens as long as the list waits for the next frame. */
    private static void waitUntil(BooleanSupplier condition) {
        Screens.waitUntil(() -> {
            Screens.pass(16);
            return condition.getAsBoolean();
        });
    }

    private void waitForRow(String title) {
        waitUntil(() -> titles().contains(title)
            && list().findViewHolderForAdapterPosition(titles().indexOf(title)) != null);
        Screens.pass(500);
    }

    private void waitUntilGone(String title) {
        waitUntil(() -> !titles().contains(title));
        Screens.pass(32);
    }
}
