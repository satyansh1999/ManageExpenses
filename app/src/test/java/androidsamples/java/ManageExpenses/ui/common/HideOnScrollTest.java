package androidsamples.java.ManageExpenses.ui.common;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.os.Looper;
import android.os.SystemClock;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.View;
import android.view.accessibility.AccessibilityManager;

import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.GraphicsMode;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.UUID;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.data.repository.UndoToken;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.LockTests;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.ui.editor.ExpenseEditorFragment;
import androidsamples.java.ManageExpenses.ui.groups.GroupsFragmentDirections;

/** The + button makes way while a list scrolls down, and only then. */
@RunWith(AndroidJUnit4.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class HideOnScrollTest {
    @Rule public final Screens screens = new Screens();

    private static final LocalDateTime DATE = LocalDateTime.of(2026, 3, 1, 9, 0);

    private MainActivity mActivity;
    private UUID mTrip;

    @Before
    public void addRows() {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(true);
        mTrip = Screens.addGroup("Goa trip");
        for (int i = 0; i < 30; i++) {
            Screens.addExpense(mTrip, i < 28 ? "Expense " + i : "Lunch " + i,
                DATE.plusHours(i), 100 + i);
        }
    }

    @After
    public void leaveTouchMode() {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false);
    }

    @Test
    public void inAGroup_itHidesOnTheWayDown_andReturnsOnTheWayUp() {
        openGroup();
        assertShown();
        drag(-200);
        assertHidden();
        Screens.picture(mActivity, "scrolled_group");
        drag(-100);
        assertHidden();
        drag(60);
        assertShown();
        assertEquals(1, button().getScaleX(), 0);
        assertEquals(1, button().getAlpha(), 0);
        button().performClick();
        Screens.waitUntil(() -> screen() instanceof ExpenseEditorFragment);
    }

    @Test
    public void atTheEnd_itIsBack() {
        openGroup();
        drag(-200);
        assertHidden();
        while (list().canScrollVertically(1)) drag(-400);
        drag(-50);
        assertShown();
        drag(150);
        while (list().canScrollVertically(-1)) drag(400);
        drag(50);
        assertShown();
    }

    @Test
    public void onHome_itHidesToo() {
        for (int i = 0; i < 25; i++) Screens.addGroup("Group " + i);
        mActivity = Screens.open();
        Screens.waitUntil(() -> list().getAdapter().getItemCount() > 20
            && list().getChildCount() > 3);
        assertShown();
        drag(-200);
        assertHidden();
        Screens.picture(mActivity, "scrolled_home");
        drag(60);
        assertShown();
    }

    /** What a filter leaves may not scroll at all, and the button would never come back. */
    @Test
    public void whenLittleIsLeft_itIsBack() {
        openGroup();
        drag(-200);
        assertHidden();
        for (Expense expense : Await.value(ExpenseRepository.getInstance().getExpenses(mTrip))) {
            if (expense.title.startsWith("Expense")) {
                Await.<UndoToken>result(done -> ExpenseRepository.getInstance().deleteExpenses(
                    Collections.singletonList(expense.id), done));
            }
        }
        Screens.waitUntil(() -> list().getAdapter().getItemCount() < 5);
        animate();
        assertShown();
    }

    @Test
    public void whileRowsAreSelected_itStaysAway() {
        openGroup();
        list().getChildAt(1).performLongClick();
        animate();
        assertEquals(View.GONE, button().getVisibility());
        drag(-200);
        drag(60);
        assertEquals(View.GONE, button().getVisibility());
        mActivity.findViewById(androidx.appcompat.R.id.action_mode_close_button).performClick();
        animate();
        assertShown();
    }

    @Test
    public void withAScreenReader_itStays_alsoWhenThatIsTurnedOnLater() {
        AccessibilityManager manager =
            LockTests.app().getSystemService(AccessibilityManager.class);
        shadowOf(manager).setTouchExplorationEnabled(true);
        openGroup();
        drag(-200);
        assertShown();
        shadowOf(manager).setTouchExplorationEnabled(false);
        drag(-200);
        assertHidden();
        shadowOf(manager).setTouchExplorationEnabled(true);
        animate();
        assertShown();
        shadowOf(manager).setTouchExplorationEnabled(false);
    }

    @Test
    public void afterARotation_itIsThere() {
        openGroup();
        drag(-200);
        assertHidden();
        mActivity = Screens.recreate();
        Screens.waitUntil(() -> list().getChildCount() > 3);
        assertTrue(button().isShown());
    }

    // Helpers

    private void openGroup() {
        mActivity = Screens.open();
        Ui.navigate(screen(), GroupsFragmentDirections.openGroup(mTrip, "Goa trip"));
        Screens.waitUntil(() -> list() != null && list().getChildCount() > 3);
    }

    private Fragment screen() {
        return Screens.screen(mActivity);
    }

    private RecyclerView list() {
        return screen().requireView().findViewById(R.id.list);
    }

    private View button() {
        return screen().requireView().findViewById(R.id.add);
    }

    /** A slow finger, without a fling. @param dp up is negative */
    private void drag(int dp) {
        RecyclerView list = list();
        float density = list.getResources().getDisplayMetrics().density;
        float x = list.getWidth() / 2f;
        float y = list.getHeight() / 2f;
        long down = SystemClock.uptimeMillis();
        touch(list, down, MotionEvent.ACTION_DOWN, x, y);
        for (int i = 1; i <= 20; i++) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50));
            touch(list, down, MotionEvent.ACTION_MOVE, x, y + dp * density * i / 20);
        }
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(500));
        touch(list, down, MotionEvent.ACTION_UP, x, y + dp * density);
        animate();
    }

    private static void touch(View view, long down, int action, float x, float y) {
        MotionEvent event =
            MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, x, y, 0);
        event.setSource(InputDevice.SOURCE_TOUCHSCREEN);
        view.dispatchTouchEvent(event);
        event.recycle();
    }

    private static void animate() {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1));
    }

    private void assertShown() {
        assertEquals(View.VISIBLE, button().getVisibility());
        assertEquals(1, button().getAlpha(), 0);
    }

    private void assertHidden() {
        assertEquals(View.INVISIBLE, button().getVisibility());
    }
}
