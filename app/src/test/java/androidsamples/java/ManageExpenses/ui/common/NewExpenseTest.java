package androidsamples.java.ManageExpenses.ui.common;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.graphics.Rect;
import android.view.View;

import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.google.android.material.floatingactionbutton.FloatingActionButton;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.GraphicsMode;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.BooleanSupplier;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.ExpenseItem;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.testing.Finger;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.testing.Taps;
import androidsamples.java.ManageExpenses.ui.editor.ExpenseEditorFragment;
import androidsamples.java.ManageExpenses.ui.expenses.ExpenseAdapter;
import androidsamples.java.ManageExpenses.ui.groups.GroupsFragmentDirections;
import androidsamples.java.ManageExpenses.ui.motion.RollingTextView;

/** What a screen shows of an expense that was just saved: its row, the total and the + button. */
@RunWith(AndroidJUnit4.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class NewExpenseTest {
    @Rule public final Screens screens = new Screens();

    private static final LocalDateTime TODAY = LocalDate.now().atTime(12, 0);

    private ExpenseRepository mRepository;
    private MainActivity mActivity;
    private UUID mTrip;

    @Before
    public void addTrip() {
        mRepository = ExpenseRepository.getInstance();
        mTrip = Screens.addGroup("Goa trip");
    }

    private void openTrip(int count) {
        for (int i = 0; i < count; i++) {
            Screens.addExpense(mTrip, "Expense " + i, TODAY.minusDays(i), 10_00);
        }
        mActivity = Screens.open();
        Ui.navigate(screen(), GroupsFragmentDirections.openGroup(mTrip, "Goa trip"));
        Screens.watchFrames();
        waitUntil(() -> count == 0 || list().getChildCount() >= Math.min(4, count));
        Screens.pass(500);
    }

    @Test
    public void theRowComesIn_theTotalRolls_andThePlusIsATickForAMoment() {
        openTrip(5);
        save("New", 2);
        waitForRow("New");
        assertTrue(total().isRolling());
        assertEquals("₹60.00", total().getText().toString());
        View row = row("New");
        assertTrue("on its way", row.getAlpha() < 1);
        assertTrue("makes room", row("Expense 4").getTranslationY() < 0);
        assertTrue(AddTick.isShownOn(add()));
        assertEquals(mActivity.getString(R.string.new_expense), add().getContentDescription());
        Screens.pass(580);
        assertEquals(1, row.getAlpha(), 0);
        assertEquals(0, row("Expense 4").getTranslationY(), 0);
        assertTrue("the digits take their time", total().isRolling());
        Screens.pass(200);
        assertFalse(total().isRolling());
        assertTrue(AddTick.isShownOn(add()));
        Screens.pass(500);
        assertFalse(AddTick.isShownOn(add()));
    }

    @Test
    public void aTapOnTheTick_adds() {
        openTrip(3);
        save("New", 0);
        Screens.pass(100);
        assertTrue(AddTick.isShownOn(add()));
        add().performClick();
        waitUntil(() -> screen() instanceof ExpenseEditorFragment);
    }

    @Test
    public void anotherOneInThatSecond_keepsTheTick() {
        openTrip(3);
        save("New", 0);
        Screens.pass(800);
        save("Newer", 0);
        Screens.pass(800);
        assertTrue(AddTick.isShownOn(add()));
        Screens.pass(500);
        assertFalse(AddTick.isShownOn(add()));
    }

    @Test
    public void aRowOutOfSight_isBroughtIntoView() {
        openTrip(30);
        save("Old", 28);
        waitForRow("Old");
        frames(500);
        assertInView("Old");
        save("New", 0);
        waitForRow("New");
        frames(500);
        assertInView("New");
        assertTrue(total().getGlobalVisibleRect(new Rect()));
    }

    /** The button is away then, and has to come back as itself. */
    @Test
    public void whileThePlusIsHidden_orRowsAreSelected_theTickDoesNotBringItBack() {
        openTrip(30);
        Finger.on(list(), list().getChildAt(2)).move(0, -150, 400).hold().lift();
        Screens.pass(1_000);
        assertEquals(View.INVISIBLE, add().getVisibility());
        AddTick tick = new AddTick(add());
        tick.show(1);
        Screens.pass(300);
        assertEquals(View.INVISIBLE, add().getVisibility());
        Finger.on(list(), list().getChildAt(2)).move(0, 100, 400).hold().lift();
        Screens.pass(1_000);
        assertEquals(View.VISIBLE, add().getVisibility());
        assertEquals(1, add().getScaleX(), 0);
        assertFalse(AddTick.isShownOn(add()));

        list().getChildAt(1).performLongClick();
        tick.show(1);
        Screens.pass(1_500);
        assertEquals(View.GONE, add().getVisibility());
        assertFalse(AddTick.isShownOn(add()));
    }

    @Test
    public void aMessageStillLiftsTheButton() {
        openTrip(3);
        float place = add().getY();
        save("New", 0);
        Finger.on(list(), row("Expense 1")).move(-250, 0, 300).lift();
        waitUntil(() -> Taps.snackbar(mActivity) != null);
        frames(300);
        assertTrue(add().getY() < place);
        assertTrue(AddTick.isShownOn(add()));
        assertEquals(1, add().getScaleX(), 0);
        Screens.pass(1_000);
        assertFalse(AddTick.isShownOn(add()));
        assertTrue(add().getY() < place);
    }

    @Test
    public void onHome_thePlusTicksToo() {
        Screens.addExpense(mTrip, "Lunch", TODAY, 10_00);
        mActivity = Screens.open();
        Screens.watchFrames();
        waitUntil(() -> total().getText().toString().equals("₹10.00"));
        Screens.pass(500);
        save("New", 0);
        waitUntil(() -> total().getText().toString().equals("₹20.00"));
        assertTrue(total().isRolling());
        assertTrue(AddTick.isShownOn(add()));
        Screens.pass(1_300);
        assertFalse(AddTick.isShownOn(add()));
    }

    @Test
    public void theFirstExpenseOfAll_hasASmallMoment_andOnlyThat() {
        openTrip(0);
        save("First", 0);
        Screens.pass(200);
        assertTrue(Sparks.areShown());
        Screens.pass(800);
        assertFalse(Sparks.areShown());
        save("Second", 0);
        for (int i = 0; i < 20; i++) {
            Screens.pass(16);
            assertFalse(Sparks.areShown());
        }
    }

    @Test
    public void withoutAnimations_allOfItIsThereAtOnce() {
        openTrip(5);
        Screens.setAnimations(false);
        save("New", 2);
        waitForRow("New");
        Screens.pass(32);
        assertFalse(total().isRolling());
        assertEquals("₹60.00", total().getText().toString());
        assertEquals(1, row("New").getAlpha(), 0);
        assertEquals(0, row("Expense 4").getTranslationY(), 0);
        assertTrue(AddTick.isShownOn(add()));
        Screens.pass(1_100);
        assertFalse(AddTick.isShownOn(add()));
    }

    @Test
    public void whoeverHasSeenIt_orComesLater_doesNotSeeItAgain() {
        Screens.addExpense(mTrip, "Lunch", TODAY, 10_00);
        mActivity = Screens.open();
        save("New", 2);
        assertTrue(AddTick.isShownOn(add()));
        mActivity = Screens.recreate();
        assertFalse(AddTick.isShownOn(add()));
        Ui.openTab(screen(), R.id.nav_insights, null);
        Screens.settle();
        save("Newer", 2);
        Ui.openTab(screen(), R.id.nav_groups, null);
        Screens.settle();
        assertFalse(AddTick.isShownOn(add()));
    }

    // Helpers

    /** As an editor does it. */
    private void save(String title, int daysAgo) {
        Expense expense = new Expense(
            UUID.randomUUID(), mTrip, title, TODAY.minusDays(daysAgo).plusHours(1), 10_00);
        boolean[] saved = {false};
        mRepository.addExpense(expense, done -> {
            JustSaved.of(screen()).tell(Set.of(expense.id));
            saved[0] = true;
        });
        waitUntil(() -> saved[0]);
    }

    private Fragment screen() {
        return Screens.screen(mActivity);
    }

    private RecyclerView list() {
        return screen().requireView().findViewById(R.id.list);
    }

    private FloatingActionButton add() {
        return screen().requireView().findViewById(R.id.add);
    }

    private RollingTextView total() {
        return screen().requireView().findViewById(R.id.total);
    }

    private int placeOf(String title) {
        List<ExpenseItem> items = ((ExpenseAdapter) list().getAdapter()).getCurrentList();
        for (int i = 0; i < items.size(); i++) {
            if (items.get(i).expense.title.equals(title)) return i;
        }
        return -1;
    }

    private View row(String title) {
        return list().findViewHolderForAdapterPosition(placeOf(title)).itemView;
    }

    private void waitForRow(String title) {
        waitUntil(() -> placeOf(title) >= 0
            && list().findViewHolderForAdapterPosition(placeOf(title)) != null);
    }

    private void assertInView(String title) {
        View row = row(title);
        Rect seen = new Rect();
        assertTrue(row.getGlobalVisibleRect(seen));
        assertEquals(row.getHeight(), seen.height());
        int[] add = new int[2];
        add().getLocationOnScreen(add);
        assertTrue(seen.bottom <= add[1] || !add().isShown());
    }

    /** Also does what happens before a frame is drawn: Robolectric only does after a layout. */
    private void frames(int millis) {
        for (int passed = 0; passed < millis; passed += 16) {
            Screens.pass(16);
            mActivity.getWindow().getDecorView().getViewTreeObserver().dispatchOnPreDraw();
        }
    }

    private static void waitUntil(BooleanSupplier condition) {
        Screens.waitUntil(() -> {
            Screens.pass(16);
            return condition.getAsBoolean();
        });
    }
}
