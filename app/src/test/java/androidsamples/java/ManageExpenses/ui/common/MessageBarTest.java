package androidsamples.java.ManageExpenses.ui.common;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.graphics.Rect;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.GraphicsMode;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.ScreenScan;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.testing.Taps;
import androidsamples.java.ManageExpenses.ui.expenses.ExpensesFragment;
import androidsamples.java.ManageExpenses.ui.groups.GroupsFragment;
import androidsamples.java.ManageExpenses.ui.theme.ColourTheme;
import androidsamples.java.ManageExpenses.ui.theme.ThemePrefs;

/** Where the message after a deletion is, and the ways to close it. */
@RunWith(AndroidJUnit4.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class MessageBarTest {
    @Rule public final Screens screens = new Screens();

    private ExpenseRepository mRepository;
    private MainActivity mActivity;
    private UUID mTrip;

    @Before
    public void addExpenses() {
        mRepository = ExpenseRepository.getInstance();
        mTrip = Screens.addGroup("Goa trip");
        for (String title : new String[] {"Lunch", "Taxi", "Hotel"}) {
            Await.<Boolean>result(done -> mRepository.addExpense(new Expense(UUID.randomUUID(),
                mTrip, title, LocalDateTime.of(2026, 3, 1, 12, 0), 1_250), done));
        }
    }

    @Test
    public void itIsAtTheBottom_belowTheAddButton() {
        openTrip();
        int place = place(add()).top;
        deleteOne();
        assertLifted();
        assertTrue(place(add()).top < place);
        mActivity.findViewById(R.id.message_close).performClick();
        waitUntilClosed();
        Screens.waitUntil(() -> place(add()).top == place);
        assertEquals("nothing is brought back", 2, count());
    }

    @Test
    public void anotherScreen_hasRoomForItToo() {
        openTrip();
        deleteOne();
        mActivity.getOnBackPressedDispatcher().onBackPressed();
        Screens.waitUntil(() -> Screens.screen(mActivity) instanceof GroupsFragment);
        assertLifted();
        Ui.dismissMessage(mActivity);
        waitUntilClosed();
        Screens.waitUntil(() -> add().getTranslationY() == 0);
    }

    @Test
    public void afterUndo_theAddButtonIsBack() {
        openTrip();
        deleteOne();
        Taps.messageButton(mActivity).performClick();
        waitUntilClosed();
        Screens.waitUntil(() -> count() == 3 && add().getTranslationY() == 0);
    }

    @Test
    public void aNextMessage_keepsTheAddButtonAbove() {
        openTrip();
        deleteOne();
        deleteOne();
        Screens.waitUntil(() -> count() == 1);
        assertLifted();
    }

    @Test
    public void aSwipe_closesIt_toBothSides() {
        openTrip();
        for (int direction : new int[] {-1, 1}) {
            deleteOne();
            assertLifted();
            swipe(direction);
            waitUntilClosed();
            Screens.waitUntil(() -> add().getTranslationY() == 0);
        }
        assertEquals(1, count());
    }

    @Test
    public void aMessageWithOk_hasNoSecondWayToSayIt() {
        openTrip();
        Ui.showLastingMessage(mActivity, "Done", () -> {});
        Taps.message(mActivity);
        assertNull(mActivity.findViewById(R.id.message_close));
        Taps.messageButton(mActivity).performClick();
        waitUntilClosed();
    }

    // Pictures

    @Test
    public void light() {
        pictures("light");
    }

    @Test
    public void dark() {
        Screens.use(ColourTheme.NAVY, ThemePrefs.Mode.DARK);
        pictures("dark");
    }

    @Test
    public void largeFont() {
        RuntimeEnvironment.setFontScale(2);
        pictures("large_font");
    }

    @Test
    public void landscape() {
        RuntimeEnvironment.setQualifiers(Screens.LANDSCAPE);
        pictures("landscape");
    }

    private void pictures(String name) {
        openTrip();
        deleteOne();
        assertLifted();
        Screens.picture(mActivity, "delete_message_" + name);
        ScreenScan scan = new ScreenScan();
        scan.setTheme(name);
        scan.scan(mActivity, "delete message");
        scan.assertNoProblems();
    }

    // Helpers

    private void openTrip() {
        mActivity = Screens.open();
        Taps.rowIn(mActivity.getWindow().getDecorView(), R.id.list, "Goa trip").performClick();
        Screens.waitUntil(() -> Screens.screen(mActivity) instanceof ExpensesFragment);
        Screens.waitUntil(() -> add().isShown() && add().getHeight() > 0);
    }

    private void deleteOne() {
        UUID id = Await.value(mRepository.getExpenses(mTrip)).get(0).id;
        mRepository.deleteExpenses(List.of(id), Undo.of(Screens.screen(mActivity))::offer);
        assertEquals("1 expense deleted", Taps.message(mActivity));
    }

    private int count() {
        return Await.value(mRepository.getExpenses(mTrip)).size();
    }

    private View add() {
        return mActivity.findViewById(R.id.add);
    }

    private View bar() {
        return (View) Taps.snackbar(mActivity).getParent().getParent();
    }

    private static Rect place(View view) {
        int[] at = new int[2];
        view.getLocationInWindow(at);
        return new Rect(at[0], at[1], at[0] + view.getWidth(), at[1] + view.getHeight());
    }

    /** The message is at the bottom of the screen, and the button completely above it. */
    private void assertLifted() {
        Screens.waitUntil(() -> bar().getHeight() > 0 && add().getTranslationY() < 0
            && place(add()).bottom <= place(bar()).top);
        int gap = place(mActivity.findViewById(R.id.content)).bottom - place(bar()).bottom;
        float dp = mActivity.getResources().getDisplayMetrics().density;
        assertTrue("gap " + gap, gap >= 0 && gap <= 16 * dp);
        assertTrue(place(add()).top >= place(mActivity.findViewById(R.id.content)).top);
        Rect undo = place(Taps.messageButton(mActivity));
        Rect close = place(mActivity.findViewById(R.id.message_close));
        assertTrue(undo + " " + close, undo.right <= close.left && close.right <= place(bar()).right);
        assertTrue(place(Taps.snackbar(mActivity)).right <= undo.left
            || place(Taps.snackbar(mActivity)).bottom <= undo.top);
    }

    private void waitUntilClosed() {
        Screens.waitUntil(() -> Taps.snackbar(mActivity) == null);
    }

    private void swipe(int direction) {
        View content = mActivity.findViewById(R.id.content);
        float y = bar().getTop() + bar().getHeight() / 2f;
        float x = content.getWidth() / 2f;
        long start = SystemClock.uptimeMillis();
        touch(content, start, 0, MotionEvent.ACTION_DOWN, x, y);
        for (int i = 1; i <= 8; i++) {
            touch(content, start, i * 10, MotionEvent.ACTION_MOVE,
                x + direction * i * content.getWidth() / 10f, y);
        }
        touch(content, start, 90, MotionEvent.ACTION_UP,
            x + direction * 0.8f * content.getWidth(), y);
        Screens.settle();
    }

    private static void touch(View view, long start, int after, int action, float x, float y) {
        MotionEvent event = MotionEvent.obtain(start, start + after, action, x, y, 0);
        view.dispatchTouchEvent(event);
        event.recycle();
    }
}
