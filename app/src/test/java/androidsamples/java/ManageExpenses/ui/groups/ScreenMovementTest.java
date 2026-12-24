package androidsamples.java.ManageExpenses.ui.groups;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.drawable.ColorDrawable;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;

import androidx.activity.BackEventCompat;
import androidx.activity.OnBackPressedDispatcher;
import androidx.annotation.IdRes;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.time.YearMonth;
import java.util.UUID;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.data.repository.GroupResult;
import androidsamples.java.ManageExpenses.logic.time.Months;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.testing.Taps;

/** From one screen to another and back, looked at on the way, and what a tap does meanwhile. */
@RunWith(AndroidJUnit4.class)
public class ScreenMovementTest {
    @Rule public final Screens screens = new Screens();

    private MainActivity mActivity;
    private UUID mGoa;

    @Before
    public void open() {
        mGoa = Screens.addGroup("Goa trip");
        Screens.addGroup("Pune trip");
        mActivity = Screens.open();
        card("Goa trip");
    }

    @Test
    public void card_growsIntoItsScreen_andBack() {
        Rect card = placeOf(card("Goa trip"));
        View list = top();
        Screens.watchFrames();
        card("Goa trip").performClick();
        Screens.pass(32);
        assertAt(R.id.expenses);
        View screen = top();
        assertEquals("begins at the card, however long it took to make the screen",
            card.top, screen.getTranslationY(), 0);
        assertEquals("only its surface at first", 255, alphaInFront(screen));
        Screens.pass(160);
        assertTrue("the list fades", list.getAlpha() < 1);
        assertTrue("" + screen.getTranslationY(), screen.getTranslationY() > 0);
        assertTrue(screen.getTranslationY() < card.top);
        assertTrue(screen.getClipToOutline());
        Screens.pass(500);
        assertAtRest(screen);

        back();
        Screens.pass(200);
        assertAt(R.id.groups);
        assertTrue(card("Goa trip").isShown());
        assertTrue(screen.getTranslationY() > 0 && screen.getScaleX() < 1);
        assertTrue("" + alphaInFront(screen), alphaInFront(screen) > 0);
        Screens.pass(500);
        assertAtRest(top());
        assertTrue(card("Goa trip").isShown());
    }

    @Test
    public void withoutTheCard_theScreenFades() {
        Screens.watchFrames();
        card("Goa trip").performClick();
        Screens.pass(500);
        OpenSections.setOpen(mActivity, null, false); // the section of the custom groups
        View screen = top();
        back();
        Screens.pass(100);
        assertEquals(1, screen.getScaleX(), 0);
        assertTrue(screen.getAlpha() > 0 && screen.getAlpha() < 1);
        Screens.pass(500);
        assertAtRest(top());
    }

    @Test
    public void deletedGroup_doesNotGoIntoItsCard() {
        Screens.watchFrames();
        card("Goa trip").performClick();
        Screens.pass(500);
        View screen = top();
        ExpenseRepository.getInstance().deleteGroup(mGoa, undo -> {});
        Screens.waitUntil(() -> current() == R.id.groups);
        Screens.pass(100);
        assertFalse(screen.getClipToOutline());
        Screens.pass(500);
        assertAtRest(top());
    }

    @Test
    public void months_moveSideways_andBackIsPlain() {
        addMonth(YearMonth.now().minusMonths(1));
        addMonth(YearMonth.now());
        card(Months.format(YearMonth.now())).performClick();
        Screens.settle();
        View arrow = mActivity.findViewById(R.id.previous_month);
        Screens.waitUntil(arrow::isEnabled);
        Screens.watchFrames();
        arrow.performClick();
        Screens.pass(64);
        View screen = top();
        assertTrue("from the left", screen.getTranslationX() < 0);
        Screens.pass(500);
        assertAtRest(screen);
        back();
        Screens.pass(100);
        assertAt(R.id.groups);
        assertEquals(0, screen.getTranslationX(), 0);
        assertFalse("not into the card of either month", screen.getClipToOutline());
        assertTrue(screen.getAlpha() < 1);
        Screens.pass(500);
        assertAtRest(top());
    }

    @Test
    public void tapOnAnotherCard_whileTheScreenCloses_opensIt() {
        Screens.watchFrames();
        card("Goa trip").performClick();
        Screens.pass(500);
        back();
        Screens.pass(64);
        Rect card = placeOf(card("Pune trip"));
        tap(card.centerX(), card.centerY());
        Screens.pass(16);
        assertAt(R.id.expenses);
        Screens.pass(500);
        assertAtRest(top());
        assertEquals("Pune trip", mActivity.getSupportActionBar().getTitle());
    }

    @Test
    public void quickTapsAndBack_whileTheCardOpens() {
        Screens.watchFrames();
        card("Goa trip").performClick();
        card("Pune trip").performClick();
        Screens.pass(48);
        assertAt(R.id.expenses);
        back();
        Screens.pass(16);
        assertAt(R.id.groups);
        Screens.pass(500);
        assertAtRest(top());
        card("Pune trip").performClick();
        Screens.pass(500);
        assertAtRest(top());
        assertEquals("Pune trip", mActivity.getSupportActionBar().getTitle());
    }

    @Test
    public void withoutAnimations_allIsThereAtOnce() {
        Screens.setAnimations(false);
        Screens.watchFrames();
        card("Goa trip").performClick();
        Screens.pass(16);
        assertAtRest(top());
        assertAt(R.id.expenses);
        back();
        Screens.pass(16);
        assertAtRest(top());
        assertAt(R.id.groups);
    }

    @Test
    public void rotationAndRestart_inTheMiddle() {
        Screens.watchFrames();
        card("Goa trip").performClick();
        Screens.pass(48);
        mActivity = Screens.recreate();
        Screens.pass(500);
        assertAt(R.id.expenses);
        assertAtRest(top());
        back();
        Screens.pass(48);
        mActivity = Screens.recreate();
        Screens.pass(500);
        assertAt(R.id.groups);
        assertAtRest(top());

        card("Goa trip").performClick();
        Screens.pass(48);
        mActivity = Screens.restart();
        Screens.pass(500);
        assertAt(R.id.expenses);
        assertAtRest(top());
        back(); // the groups have to be read again
        Screens.pass(500);
        assertAtRest(top());
        assertTrue(card("Goa trip").isShown());
    }

    @Test
    public void backGesture_showsWhereItLeads_andCanBeGivenUp() {
        card("Goa trip").performClick();
        Screens.settle();
        View screen = top();
        Screens.watchFrames();
        OnBackPressedDispatcher back = mActivity.getOnBackPressedDispatcher();
        back.dispatchOnBackStarted(at(0));
        Screens.pass(32);
        back.dispatchOnBackProgressed(at(0.5f));
        Screens.pass(16);
        assertTrue(screen.getScaleX() < 1);
        assertTrue(card("Goa trip").isShown());
        assertEquals("not left yet", "Goa trip", mActivity.getSupportActionBar().getTitle());
        back.dispatchOnBackCancelled();
        Screens.pass(500);
        assertAt(R.id.expenses);
        assertAtRest(top());
        assertEquals(screen, top());

        back.dispatchOnBackStarted(at(0));
        Screens.pass(32);
        back.dispatchOnBackProgressed(at(0.5f));
        Screens.pass(16);
        back.onBackPressed();
        Screens.pass(500);
        assertAt(R.id.groups);
        assertAtRest(top());
    }

    @Test
    public void rotationAndRestart_inTheMiddleOfTheBackGesture() {
        for (boolean restarts : new boolean[] {false, true}) {
            card("Goa trip").performClick();
            Screens.settle();
            Screens.watchFrames();
            OnBackPressedDispatcher back = mActivity.getOnBackPressedDispatcher();
            back.dispatchOnBackStarted(at(0));
            Screens.pass(32);
            back.dispatchOnBackProgressed(at(0.5f));
            Screens.pass(16);
            mActivity = restarts ? Screens.restart() : Screens.recreate();
            Screens.pass(500);
            assertAt(R.id.expenses);
            assertAtRest(top());
            back();
            Screens.pass(500);
            assertAt(R.id.groups);
        }
    }

    @Test
    public void backGesture_leadsOutOfTheSettings() {
        mActivity.<androidx.appcompat.widget.Toolbar>findViewById(R.id.toolbar)
            .getMenu().performIdentifierAction(R.id.settings, 0);
        Screens.settle();
        View settings = top();
        Screens.watchFrames();
        OnBackPressedDispatcher back = mActivity.getOnBackPressedDispatcher();
        back.dispatchOnBackStarted(at(0));
        Screens.pass(32);
        back.dispatchOnBackProgressed(at(0.8f));
        Screens.pass(16);
        assertTrue(settings.getTranslationX() > 0);
        back.dispatchOnBackCancelled();
        Screens.pass(500);
        assertAt(R.id.settings_screen);
        assertAtRest(settings);

        back.dispatchOnBackStarted(at(0));
        Screens.pass(32);
        back.dispatchOnBackProgressed(at(0.8f));
        Screens.pass(16);
        back.onBackPressed();
        Screens.pass(500);
        assertAt(R.id.groups);
        assertAtRest(top());
    }

    @Test
    public void tabs_fade_andAQuickSecondTapWins() {
        Screens.watchFrames();
        mActivity.findViewById(R.id.nav_compare).performClick();
        Screens.pass(100);
        assertEquals(0, top().getTranslationX(), 0);
        assertTrue(top().getAlpha() < 1);
        mActivity.findViewById(R.id.nav_search).performClick();
        Screens.pass(500);
        assertAt(R.id.search);
        assertAtRest(top());
    }

    // Helpers

    private static void addMonth(YearMonth month) {
        Await.<GroupResult>result(
            done -> ExpenseRepository.getInstance().addMonthGroup(month, done));
    }

    private static BackEventCompat at(float progress) {
        return new BackEventCompat(0, 300, progress, BackEventCompat.EDGE_LEFT);
    }

    private void back() {
        mActivity.getOnBackPressedDispatcher().onBackPressed();
    }

    private View card(String name) {
        return Taps.rowIn(mActivity.getWindow().getDecorView(), R.id.list, name);
    }

    private ViewGroup container() {
        ViewGroup host = mActivity.findViewById(R.id.nav_host);
        return (ViewGroup) host.getChildAt(0);
    }

    private View top() {
        return container().getChildAt(container().getChildCount() - 1);
    }

    private Rect placeOf(View view) {
        Rect place = new Rect(0, 0, view.getWidth(), view.getHeight());
        container().offsetDescendantRectToMyCoords(view, place);
        return place;
    }

    private void tap(int x, int y) {
        View host = (View) container().getParent();
        long now = SystemClock.uptimeMillis();
        MotionEvent down = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, x, y, 0);
        host.dispatchTouchEvent(down);
        MotionEvent up = MotionEvent.obtain(now, now + 10, MotionEvent.ACTION_UP, x, y, 0);
        host.dispatchTouchEvent(up);
    }

    private void assertAtRest(View screen) {
        assertEquals("one screen is left", 1, container().getChildCount());
        assertEquals(1, screen.getAlpha(), 0);
        assertEquals(1, screen.getScaleX(), 0);
        assertEquals(0, screen.getTranslationX(), 0);
        assertEquals(0, screen.getTranslationY(), 0);
        assertFalse(screen.getClipToOutline());
        assertNull(screen.getBackground());
        assertNull(screen.getForeground());
    }

    /** Of the surface that hides the texts of a screen while it moves. */
    private static int alphaInFront(View screen) {
        return Color.alpha(((ColorDrawable) screen.getForeground()).getColor());
    }

    private int current() {
        return Screens.navigation(mActivity).getCurrentDestination().getId();
    }

    private void assertAt(@IdRes int screen) {
        assertEquals(mActivity.getResources().getResourceEntryName(screen),
            mActivity.getResources().getResourceEntryName(current()));
    }
}
