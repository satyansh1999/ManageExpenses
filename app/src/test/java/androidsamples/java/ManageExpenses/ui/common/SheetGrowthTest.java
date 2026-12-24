package androidsamples.java.ManageExpenses.ui.common;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import android.view.View;
import android.view.Window;
import android.widget.TextView;

import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.Fragment;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.util.ReflectionHelpers;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.UUID;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.NavGraphDirections;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.ui.motion.Motion;

/** The sheet that comes out of + and goes back into it, which must not keep anybody waiting. */
@RunWith(AndroidJUnit4.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class SheetGrowthTest {
    /** A few frames, less than any movement takes. */
    private static final int MOMENT = 100;

    @Rule public final Screens screens = new Screens();

    private MainActivity mActivity;
    private UUID mTrip;

    @Before
    public void openApp() {
        mTrip = Screens.addGroup("Goa trip");
        mActivity = Screens.open();
        Screens.settle();
    }

    @Test
    public void fromTheButton_onlyTheOutlineGrows() {
        Screens.watchFrames();
        plus().performClick();
        Screens.pass(MOMENT);
        View sheet = sheet();
        assertTrue(sheet.getClipToOutline());
        assertEquals("nothing else slides", 0, window().getAttributes().windowAnimations);
        assertTrue(view(R.id.amount).hasFocus());
        type(R.id.amount, "12"); // while it still grows
        assertTrue(view(R.id.save).isEnabled());
        Screens.pass(Motion.SCREEN);
        assertEquals(0, ((DialogFragment) screen()).requireView().getTranslationY(), 0);
        assertFalse(sheet.getClipToOutline());
        assertNotEquals(0, window().getAttributes().windowAnimations);
        assertEquals("12", Screens.textOf(view(R.id.amount)));
    }

    @Test
    public void fromARow_itSlidesUpAsBefore() {
        UUID id = UUID.randomUUID();
        Await.<Boolean>result(done -> ExpenseRepository.getInstance().addExpense(
            new Expense(id, mTrip, "Lunch", LocalDateTime.now(), 100),
            Collections.emptyList(), Collections.emptyList(), done));
        Screens.watchFrames();
        Ui.navigate(screen(), NavGraphDirections.editExpense(mTrip).setExpenseId(id));
        Screens.pass(MOMENT);
        assertNotEquals(0, window().getAttributes().windowAnimations);
        view(R.id.cancel).performClick();
        assertNothingMoves();
    }

    @Test
    public void afterClosing_onlyAPictureIsLeft() {
        Screens.watchFrames();
        openSheet();
        view(R.id.cancel).performClick();
        assertFalse(screen() instanceof EditorSheet);
        Screens.pass(MOMENT);
        assertTrue(isPictureThere());
        plus().performClick(); // does not wait
        Screens.pass(MOMENT);
        assertTrue(screen() instanceof EditorSheet);
        Screens.pass(Motion.SCREEN);
        view(R.id.cancel).performClick();
        Screens.pass(Motion.SCREEN);
        assertNothingMoves();
    }

    @Test
    public void closedWhileItGrows_itGoesBack() {
        Screens.watchFrames();
        plus().performClick();
        Screens.pass(MOMENT);
        view(R.id.cancel).performClick();
        assertFalse(screen() instanceof EditorSheet);
        assertTrue(isPictureThere());
        Screens.pass(Motion.SCREEN);
        assertNothingMoves();
    }

    @Test
    public void withoutAnimations_itIsThereAndGoneAtOnce() {
        Screens.watchFrames();
        Screens.setAnimations(false);
        plus().performClick();
        Screens.pass(16);
        assertNotEquals(0, window().getAttributes().windowAnimations);
        view(R.id.cancel).performClick();
        assertNothingMoves();
    }

    @Test
    public void afterARotation_nothingGrowsAgain() {
        plus().performClick();
        Screens.settle();
        mActivity = Screens.recreate();
        Screens.settle();
        Screens.watchFrames();
        assertNotEquals(0, window().getAttributes().windowAnimations);
        view(R.id.cancel).performClick();
        assertTrue("it still belongs to the button", isPictureThere());
    }

    private void openSheet() {
        plus().performClick();
        Screens.pass(MOMENT + Motion.SCREEN);
        assertTrue(screen() instanceof EditorSheet);
    }

    private View plus() {
        return mActivity.findViewById(R.id.add);
    }

    private Fragment screen() {
        return Screens.screen(mActivity);
    }

    private Window window() {
        return ((DialogFragment) screen()).requireDialog().getWindow();
    }

    private View sheet() {
        return window().findViewById(com.google.android.material.R.id.design_bottom_sheet);
    }

    private View view(int id) {
        return screen().requireView().findViewById(id);
    }

    private void type(int id, String text) {
        ((TextView) view(id)).setText(text);
    }

    private boolean isPictureThere() {
        View content = mActivity.findViewById(android.R.id.content);
        return !ReflectionHelpers.<Boolean>callInstanceMethod(content.getOverlay(), "isEmpty");
    }

    private void assertNothingMoves() {
        assertFalse(isPictureThere());
    }
}
