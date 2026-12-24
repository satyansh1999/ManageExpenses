package androidsamples.java.ManageExpenses.ui.insights.cards;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.TextView;

import androidx.core.graphics.Insets;
import androidx.core.view.WindowInsetsCompat;
import androidx.lifecycle.ViewModelProvider;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.util.ReflectionHelpers;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.UUID;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.logic.insights.InsightsLayout;
import androidsamples.java.ManageExpenses.logic.search.SearchFilter;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.Finger;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.search.SearchViewModel;

/** What a finger does on the calendar: pull in another month, look at days, open one. */
@RunWith(AndroidJUnit4.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE) // compares what is drawn
public class CalendarTouchTest {
    private static final YearMonth NOW = YearMonth.now();

    @Rule public final Screens screens = new Screens();

    private MainActivity mActivity;
    private View mDays;

    /** Three months with an expense on each of the first two days: ₹1.00 and ₹10.00 and so on. */
    @Before
    public void openCalendar() {
        UUID group = Screens.addGroup("Home");
        for (int back = 0; back < 3; back++) {
            add(group, back, 1, 100 * (back + 1));
            add(group, back, 2, 1_000 * (back + 1));
        }
        InsightsLayout.parse("calendar").save(ApplicationProvider.getApplicationContext());
        mActivity = Screens.open();
        Ui.openTab(Screens.screen(mActivity), R.id.nav_insights, null);
        Screens.waitUntil(() -> mActivity.findViewById(R.id.charts) != null
            && mActivity.findViewById(R.id.charts).isShown());
        mDays = mActivity.findViewById(R.id.days);
        Screens.watchFrames();
    }

    private void add(UUID group, int monthsBack, int day, long amount) {
        Boolean saved = Await.result(done -> ExpenseRepository.getInstance().addExpense(
            new Expense(UUID.randomUUID(), group, "Expense",
                NOW.minusMonths(monthsBack).atDay(day).atTime(12, 0), amount, null, null), done));
        assertTrue(saved);
    }

    // Helpers

    /** The header above the days. */
    private void assertShows(String name, String amount) {
        assertEquals(name, this.<TextView>view(R.id.month).getText().toString());
        assertEquals(amount, this.<TextView>view(R.id.total).getText().toString());
    }

    private void assertShows(int monthsBack) {
        assertShows(Ui.formatMonth(NOW.minusMonths(monthsBack)),
            "₹" + 11 * (monthsBack + 1) + ".00");
    }

    private void assertShowsDay(int monthsBack, int day, String amount) {
        assertShows(Ui.formatDate(mActivity,
            NOW.minusMonths(monthsBack).atDay(day).atTime(12, 0)), amount);
    }

    private <T extends View> T view(int id) {
        return mActivity.findViewById(R.id.calendar).findViewById(id);
    }

    private void touch(int action, float x, float y) {
        long now = SystemClock.uptimeMillis();
        MotionEvent event = MotionEvent.obtain(now, now, action, x, y, 0);
        mDays.dispatchTouchEvent(event);
        event.recycle();
    }

    /** Pulls to the side by a part of the width, and does not let go. */
    private void pull(float part) {
        float from = mDays.getWidth() / 2f;
        float y = mDays.getHeight() / 2f;
        touch(MotionEvent.ACTION_DOWN, from, y);
        float slop = Math.signum(part) * (ViewConfiguration.get(mActivity).getScaledTouchSlop() + 1);
        for (int step = 0; step <= 10; step++) {
            Screens.pass(48); // slowly
            touch(MotionEvent.ACTION_MOVE, from + slop + part * mDays.getWidth() * step / 10, y);
        }
        Screens.pass(200);
        touch(MotionEvent.ACTION_MOVE, from + slop + part * mDays.getWidth(), y);
    }

    private void letGo(float part) {
        touch(MotionEvent.ACTION_UP, mDays.getWidth() * (0.5f + part), mDays.getHeight() / 2f);
    }

    private Rect cell(int day) {
        Rect cell = new Rect();
        AccessibilityNodeInfo node =
            mDays.getAccessibilityNodeProvider().createAccessibilityNodeInfo(day);
        node.getBoundsInParent(cell);
        return cell;
    }

    private void tap(int day) {
        Rect cell = cell(day);
        touch(MotionEvent.ACTION_DOWN, cell.centerX(), cell.centerY());
        touch(MotionEvent.ACTION_UP, cell.centerX(), cell.centerY());
    }

    private Bitmap draw() {
        Bitmap picture =
            Bitmap.createBitmap(mDays.getWidth(), mDays.getHeight(), Bitmap.Config.ARGB_8888);
        mDays.draw(new Canvas(picture));
        return picture;
    }

    // To another month

    @Test
    public void aSwipe_followsTheFinger_andGoesToTheMonthBeside() {
        Bitmap before = draw();
        pull(0.5f);
        assertFalse("follows the finger", before.sameAs(draw()));
        assertShows(0);
        letGo(0.5f);
        assertShows(1); // at once
        assertTrue(view(R.id.next).isEnabled());
        Screens.pass(1_000);
        Screens.waitUntil(() -> view(R.id.previous).isEnabled());
        pull(-0.5f);
        letGo(-0.5f);
        assertShows(0);
        Screens.pass(1_000);
        assertTrue("as if nothing had happened", before.sameAs(draw()));
    }

    @Test
    public void aShortOne_orOneThatIsTakenAway_goesBack() {
        Bitmap before = draw();
        pull(0.2f);
        letGo(0.2f);
        Screens.pass(1_000);
        assertShows(0);
        assertTrue(before.sameAs(draw()));
        assertFalse(hasVibrated());
        pull(0.6f);
        assertTrue("says that it is far enough", hasVibrated());
        touch(MotionEvent.ACTION_CANCEL, 0, 0);
        Screens.pass(1_000);
        assertShows(0);
        assertTrue(before.sameAs(draw()));
    }

    private boolean hasVibrated() {
        return shadowOf(mDays).lastHapticFeedbackPerformed() != -1;
    }

    @Test
    public void aQuickOne_canBeShort() {
        float x = mDays.getWidth() / 2f;
        touch(MotionEvent.ACTION_DOWN, x, 200);
        for (int i = 1; i <= 5; i++) {
            Screens.pass(16);
            touch(MotionEvent.ACTION_MOVE, x + 24 * i, 200);
        }
        touch(MotionEvent.ACTION_UP, x + 120, 200);
        assertShows(1);
    }

    @Test
    public void twoQuickOnes_goTwoMonths_alsoWhileTheFirstIsStillComing() {
        Finger.on((View) mDays.getParent(), mDays).move(80, 0, 64).lift();
        assertShows(1);
        Screens.pass(64);
        Finger.on((View) mDays.getParent(), mDays).move(80, 0, 64).lift();
        Screens.waitUntil(() -> this.<TextView>view(R.id.month).getText().toString()
            .equals(Ui.formatMonth(NOW.minusMonths(2))));
        assertShows(2);
    }

    @Test
    public void itStops_atTheFirstAndTheLastMonth_asTheArrowsDo() {
        assertFalse(view(R.id.next).isEnabled());
        Bitmap before = draw();
        pull(-0.8f);
        letGo(-0.8f);
        Screens.pass(1_000);
        assertShows(0);
        assertTrue(before.sameAs(draw()));
        for (int i = 0; i < 2; i++) {
            pull(0.8f);
            letGo(0.8f);
            Screens.pass(1_000);
            Screens.settle();
        }
        assertShows(2);
        assertFalse(view(R.id.previous).isEnabled());
        pull(0.8f);
        letGo(0.8f);
        Screens.pass(1_000);
        assertShows(2);
    }

    @Test
    public void upAndDown_andTheEdgeOfTheScreen_areNotForTheCalendar() {
        Bitmap before = draw();
        float x = mDays.getWidth() / 2f;
        touch(MotionEvent.ACTION_DOWN, x, 100);
        touch(MotionEvent.ACTION_MOVE, x + 30, 160);
        touch(MotionEvent.ACTION_MOVE, x + 300, 200); // too late
        assertTrue(before.sameAs(draw()));
        touch(MotionEvent.ACTION_UP, x + 300, 200);
        assertShows(0);

        // Robolectric has no way to say how wide the edge for gestures is. Here it is everywhere.
        ReflectionHelpers.setField(
            ReflectionHelpers.<Object>callInstanceMethod(View.class, mDays, "getViewRootImpl"),
            "mLastWindowInsets", new WindowInsetsCompat.Builder().setInsets(
                WindowInsetsCompat.Type.systemGestures(),
                Insets.of(mDays.getRootView().getWidth(), 0, 0, 0)).build().toWindowInsets());
        pull(0.8f);
        assertTrue(before.sameAs(draw()));
        letGo(0.8f);
        assertShows(0);
    }

    @Test
    public void theArrows_workInTheMiddleOfAMovement() {
        view(R.id.previous).performClick();
        assertShows(1);
        Screens.pass(48);
        view(R.id.previous).performClick();
        Screens.waitUntil(() -> this.<TextView>view(R.id.month).getText().toString()
            .equals(Ui.formatMonth(NOW.minusMonths(2))));
        Screens.pass(48);
        view(R.id.next).performClick();
        assertShows(1);
    }

    @Test
    public void withoutAnimations_theMonthIsThereAtOnce() {
        Screens.setAnimations(false);
        Bitmap before = draw();
        view(R.id.previous).performClick();
        Bitmap other = draw();
        assertFalse(before.sameAs(other));
        Screens.pass(1_000);
        assertTrue(other.sameAs(draw()));
    }

    // Days

    @Test
    public void aFingerThatStays_looksAtOneDayAfterTheOther() {
        touch(MotionEvent.ACTION_DOWN, cell(2).centerX(), cell(2).centerY());
        Screens.pass(ViewConfiguration.getLongPressTimeout() + 50);
        assertShowsDay(0, 2, "₹10.00");
        assertTrue(hasVibrated());
        touch(MotionEvent.ACTION_MOVE, cell(9).centerX(), cell(9).centerY());
        assertShowsDay(0, 9, "₹0.00");
        touch(MotionEvent.ACTION_UP, cell(9).centerX(), cell(9).centerY());
        assertShows(0); // and it has opened nothing
        assertEquals(R.id.insights, current());
    }

    @Test
    public void aTap_opensTheDay_andBackLeadsToTheMonth() {
        tap(2);
        assertFalse("a tap needs none", hasVibrated());
        Screens.waitUntil(() -> current() != R.id.insights);
        LocalDate day = NOW.atDay(2);
        assertEquals(SearchFilter.ALL.withDates(day, day),
            new ViewModelProvider(Screens.screen(mActivity)).get(SearchViewModel.class).getFilter());
    }

    private int current() {
        return Screens.navigation(mActivity).getCurrentDestination().getId();
    }
}
