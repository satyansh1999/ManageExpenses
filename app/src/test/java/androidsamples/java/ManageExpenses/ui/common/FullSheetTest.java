package androidsamples.java.ManageExpenses.ui.common;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.graphics.Rect;
import android.view.View;
import android.widget.TextView;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.GraphicsMode;

import java.util.concurrent.atomic.AtomicInteger;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.lock.AppLock;
import androidsamples.java.ManageExpenses.testing.FakeSecurityClock;
import androidsamples.java.ManageExpenses.testing.LockTests;
import androidsamples.java.ManageExpenses.testing.RowsSheet;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.ui.theme.ColourTheme;
import androidsamples.java.ManageExpenses.ui.theme.ThemePrefs;

/** A sheet that covers the whole screen, and a message with a button inside a sheet. */
@RunWith(AndroidJUnit4.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class FullSheetTest {
    private static final int SNACKBAR = com.google.android.material.R.id.snackbar_text;
    private static final int BUTTON = com.google.android.material.R.id.snackbar_action;
    private static final int SHEET = com.google.android.material.R.id.design_bottom_sheet;

    @Rule public final Screens screens = new Screens();

    private MainActivity mActivity;

    @Before
    public void fillScreen() {
        RowsSheet.sFillsScreen = true;
    }

    @After
    public void forgetRows() {
        RowsSheet.sFillsScreen = false;
        RowsSheet.sRows.clear();
    }

    @Test
    public void fullSheet_coversTheScreen_withRoomForTheBars() {
        for (String name : new String[] {"light", "dark", "large_font", "landscape", "wide"}) {
            Screens.close();
            RuntimeEnvironment.setQualifiers(name.equals("landscape") ? Screens.LANDSCAPE
                : name.equals("wide") ? "w800dp-h1200dp-port-xhdpi" : Screens.PHONE);
            RuntimeEnvironment.setFontScale(name.equals("large_font") ? 2 : 1);
            Screens.use(ColourTheme.NAVY,
                name.equals("dark") ? ThemePrefs.Mode.DARK : ThemePrefs.Mode.LIGHT);
            mActivity = Screens.open();
            RowsSheet.open(mActivity, 1);
            assertFills(name, 24);
            Screens.picture(mActivity, "full_sheet_" + name);
            assertFills(name, name.equals("landscape") ? 200 : 300); // the keyboard
            Screens.picture(mActivity, "full_sheet_keyboard_" + name);
        }
    }

    /** @param below height in dp of what covers the lower end of the window */
    private void assertFills(String name, int below) {
        View window = window();
        sheet().showBars(below);
        Screens.settle();
        View sheet = window.findViewById(SHEET);
        assertEquals(name, new Rect(0, 0, window.getWidth(), window.getHeight()), place(sheet));
        Rect content = place(sheet().requireView());
        assertEquals(name, dp(24), content.top);
        assertEquals(name, window.getHeight() - dp(below), content.bottom);
        assertTrue("the buttons are at the lower end",
            content.bottom - place(view(R.id.buttons)).bottom < dp(4));
    }

    @Test
    public void otherSheets_areAsHighAsTheirContent() {
        RowsSheet.sFillsScreen = false;
        mActivity = Screens.open();
        RowsSheet.open(mActivity, 1);
        assertTrue(window().findViewById(SHEET).getHeight() < window().getHeight() * 3 / 4);
    }

    @Test
    public void message_isInsideTheSheet_aboveItsButtons() {
        for (String name : new String[] {"light", "dark", "large_font", "landscape"}) {
            Screens.close();
            RuntimeEnvironment.setQualifiers(
                name.equals("landscape") ? Screens.LANDSCAPE : Screens.PHONE);
            RuntimeEnvironment.setFontScale(name.equals("large_font") ? 2 : 1);
            Screens.use(ColourTheme.NAVY,
                name.equals("dark") ? ThemePrefs.Mode.DARK : ThemePrefs.Mode.LIGHT);
            mActivity = Screens.open();
            RowsSheet.open(mActivity, 1);
            AtomicInteger undone = new AtomicInteger();
            AtomicInteger gone = new AtomicInteger();
            show(undone, gone);
            Screens.waitUntil(() -> window().findViewById(SNACKBAR) != null);
            Screens.settle();
            assertNull("not behind it", mActivity.findViewById(SNACKBAR));
            Rect text = place(window().findViewById(SNACKBAR));
            assertTrue(name, text.height() > 0 && text.bottom <= place(view(R.id.buttons)).top);
            assertNotNull(window().findViewById(R.id.message_close));
            Screens.picture(mActivity, "sheet_message_" + name);
            window().findViewById(BUTTON).performClick();
            Screens.waitUntil(() -> window().findViewById(SNACKBAR) == null);
            assertEquals(1, undone.get());
            assertEquals(1, gone.get());
        }
    }

    @Test
    public void message_goesWithTheSheet() {
        mActivity = Screens.open();
        RowsSheet.open(mActivity, 1);
        AtomicInteger gone = new AtomicInteger();
        show(new AtomicInteger(), gone);
        Screens.waitUntil(() -> window().findViewById(SNACKBAR) != null);
        sheet().dismiss();
        Screens.waitUntil(() -> gone.get() == 1);
        assertNull(mActivity.findViewById(SNACKBAR));
    }

    @Test
    public void message_waitsUntilTheAppIsUnlocked() {
        FakeSecurityClock clock = new FakeSecurityClock();
        LockTests.startProcess(clock);
        LockTests.turnOn();
        AppLock.unlock();
        mActivity = Screens.open();
        RowsSheet.open(mActivity, 1);
        Screens.leaveAndReturn(() -> clock.advance(60_000));
        assertTrue(AppLock.isLocked());
        show(new AtomicInteger(), new AtomicInteger());
        Screens.settle();
        assertNull(window().findViewById(SNACKBAR));
        AppLock.unlock();
        Screens.waitUntil(() -> window().findViewById(SNACKBAR) != null);
        assertEquals("Expense 2 removed",
            ((TextView) window().findViewById(SNACKBAR)).getText().toString());

        // If the sheet has closed meanwhile, there is nothing to undo.
        Screens.leaveAndReturn(() -> clock.advance(60_000));
        assertTrue(AppLock.isLocked());
        show(new AtomicInteger(), new AtomicInteger());
        sheet().dismiss();
        Screens.settle();
        AppLock.unlock();
        Screens.settle();
        assertFalse(Screens.screen(mActivity) instanceof RowsSheet);
        assertNull(mActivity.findViewById(SNACKBAR));
    }

    private void show(AtomicInteger undone, AtomicInteger gone) {
        Ui.showMessage(sheet(), "Expense 2 removed", 8_000, R.string.undo,
            undone::incrementAndGet, gone::incrementAndGet);
    }

    private RowsSheet sheet() {
        return (RowsSheet) Screens.screen(mActivity);
    }

    private View view(int id) {
        return sheet().requireView().findViewById(id);
    }

    private View window() {
        return sheet().requireDialog().getWindow().getDecorView();
    }

    private static Rect place(View view) {
        int[] corner = new int[2];
        view.getLocationInWindow(corner);
        return new Rect(corner[0], corner[1], corner[0] + view.getWidth(),
            corner[1] + view.getHeight());
    }

    private int dp(int value) {
        return Math.round(value * mActivity.getResources().getDisplayMetrics().density);
    }
}
