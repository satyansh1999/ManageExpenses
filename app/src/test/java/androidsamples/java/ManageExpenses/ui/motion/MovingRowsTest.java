package androidsamples.java.ManageExpenses.ui.motion;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.ArrayList;
import java.util.List;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.testing.Screens;

/** Rows that stay with their thing and move to its new place. */
@RunWith(AndroidJUnit4.class)
public class MovingRowsTest {
    private static final int HEIGHT = 50;

    @Rule public final Screens screens = new Screens();

    private LinearLayout mParent;
    private MovingRows<View> mRows;
    private final List<Boolean> mJoined = new ArrayList<>();

    @Before
    public void open() {
        MainActivity activity = Screens.open();
        mParent = new LinearLayout(activity);
        mParent.setOrientation(LinearLayout.VERTICAL);
        activity.<FrameLayout>findViewById(android.R.id.content).addView(mParent);
        mRows = new MovingRows<>(mParent, view -> new View[] {view});
        show("a", "b", "c");
    }

    private List<View> show(String... keys) {
        List<View> rows = mRows.show(List.of(keys), joins -> {
            mJoined.add(joins);
            View row = new View(mParent.getContext());
            row.setFocusableInTouchMode(true);
            mParent.addView(row, new LinearLayout.LayoutParams(400, HEIGHT));
            return row;
        });
        Screens.pass(16);
        for (int i = 0; i < rows.size(); i++) {
            assertSame("the order is right at once", rows.get(i), mParent.getChildAt(i));
        }
        assertEquals(rows.size(), mParent.getChildCount());
        return rows;
    }

    @Test
    public void aRowKeepsItsThing_itsFocus_andMovesFromWhereItWas() {
        Screens.watchFrames();
        List<View> before = show("a", "b", "c");
        assertEquals("nothing has changed", 0, before.get(2).getTranslationY(), 0);
        before.get(2).requestFocus();
        List<View> after = show("c", "d", "a");
        assertSame(before.get(2), after.get(0));
        assertSame(before.get(0), after.get(2));
        assertTrue(after.get(0).isFocused());
        assertEquals("starts at its old place", 2 * HEIGHT, after.get(0).getY(), 30);
        assertEquals(0, after.get(1).getAlpha(), 0.4);
        assertEquals("joined a list that was there", List.of(false, false, false, true), mJoined);

        Screens.pass(64);
        float onItsWay = after.get(0).getY();
        assertTrue("" + onItsWay, onItsWay > 0 && onItsWay < 2 * HEIGHT);
        after = show("a", "c", "d"); // in the middle of the movement
        assertEquals("goes on from there", onItsWay, after.get(1).getY(), 30);
        Screens.pass(1_000);
        for (int i = 0; i < 3; i++) {
            assertEquals(i * HEIGHT, after.get(i).getY(), 0);
            assertEquals(1, after.get(i).getAlpha(), 0);
        }
    }

    @Test
    public void withoutAnimations_everythingIsThereAtOnce() {
        Screens.setAnimations(false);
        Screens.watchFrames();
        List<View> after = show("d", "c", "a");
        for (int i = 0; i < 3; i++) {
            assertEquals(i * HEIGHT, after.get(i).getY(), 0);
            assertEquals(1, after.get(i).getAlpha(), 0);
        }
        View gone = after.get(0);
        show("a");
        assertFalse(gone.isAttachedToWindow());
        assertNotSame("made anew", gone, show("d").get(0));
    }
}
