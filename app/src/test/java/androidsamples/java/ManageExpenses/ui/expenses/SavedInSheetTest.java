package androidsamples.java.ManageExpenses.ui.expenses;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.view.View;
import android.widget.TextView;

import androidx.recyclerview.widget.RecyclerView;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.google.android.material.floatingactionbutton.FloatingActionButton;

import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.util.ReflectionHelpers;

import java.time.LocalDateTime;
import java.util.UUID;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.ui.common.AddTick;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.editor.ExpenseEditorFragment;
import androidsamples.java.ManageExpenses.ui.groups.GroupsFragmentDirections;
import androidsamples.java.ManageExpenses.ui.motion.Motion;

/** From the real editor to the list: the sheet goes into + while the list and + show the news. */
@RunWith(AndroidJUnit4.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class SavedInSheetTest {
    @Rule public final Screens screens = new Screens();

    private MainActivity mActivity;

    @Test
    public void afterSaving_theRowIsLit_andThePlusIsATickBelowThePictureAndAfterIt() {
        UUID trip = Screens.addGroup("Goa trip");
        for (int i = 0; i < 3; i++) {
            Screens.addExpense(trip, "Old " + i, LocalDateTime.now().minusDays(i + 1), 10_00);
        }
        mActivity = Screens.open();
        Ui.navigate(Screens.screen(mActivity),
            GroupsFragmentDirections.openGroup(trip, "Goa trip"));
        Screens.watchFrames();
        waitUntilRows(3);
        add().performClick();
        Screens.pass(Motion.SCREEN + 100);
        type(R.id.amount, "12+3");
        type(R.id.title, "Lunch");
        sheet().findViewById(R.id.save).performClick();

        Screens.waitUntil(() -> {
            Screens.pass(16);
            return !(Screens.screen(mActivity) instanceof ExpenseEditorFragment);
        });
        assertTrue("the sheet is on its way", isPictureThere());
        assertTrue(AddTick.isShownOn(add()));
        waitUntilRows(4);
        Screens.waitUntil(() -> {
            Screens.pass(16);
            return firstRow() != null && firstRow().isLit();
        });
        assertEquals("Lunch", firstRow().binding.title.getText().toString());

        Screens.pass(Motion.CHANGE);
        assertFalse(isPictureThere());
        assertTrue("seen once the picture is gone", AddTick.isShownOn(add()));
        assertEquals(1, add().getAlpha(), 0);
        assertEquals(1, add().getScaleX(), 0);
        Screens.pass(2_000);
        assertFalse(AddTick.isShownOn(add()));
        assertFalse(firstRow().isLit());
    }

    private void waitUntilRows(int count) {
        Screens.waitUntil(() -> {
            Screens.pass(16);
            return list() != null && list().getAdapter() != null
                && ((ExpenseAdapter) list().getAdapter()).getCurrentList().size() == count;
        });
    }

    private RecyclerView list() {
        return mActivity.findViewById(R.id.list);
    }

    private ExpenseAdapter.Holder firstRow() {
        return (ExpenseAdapter.Holder) list().findViewHolderForAdapterPosition(0);
    }

    private FloatingActionButton add() {
        return mActivity.findViewById(R.id.add);
    }

    private View sheet() {
        return Screens.screen(mActivity).requireView();
    }

    private void type(int id, String text) {
        ((TextView) sheet().findViewById(id)).setText(text);
    }

    private boolean isPictureThere() {
        View content = mActivity.findViewById(android.R.id.content);
        return !ReflectionHelpers.<Boolean>callInstanceMethod(content.getOverlay(), "isEmpty");
    }
}
