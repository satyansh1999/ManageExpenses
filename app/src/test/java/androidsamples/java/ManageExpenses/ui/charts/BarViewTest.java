package androidsamples.java.ManageExpenses.ui.charts;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.GraphicsMode;

import java.util.List;

import androidsamples.java.ManageExpenses.logic.insights.ChartMath;
import androidsamples.java.ManageExpenses.testing.Screens;

/** Bars on their way from one amount to the next. */
@RunWith(AndroidJUnit4.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE) // measures what is drawn
public class BarViewTest {
    private static final int WIDTH = 400;
    private static final int RED = Color.RED;
    private static final int BLUE = Color.BLUE;
    private static final int GREEN = Color.GREEN;
    private static final ChartMath.Range RANGE = new ChartMath.Range(0, 100);
    private static final ChartMath.Range BOTH_WAYS = new ChartMath.Range(-100, 100);

    @Rule public final Screens screens = new Screens();

    private FrameLayout mContent;
    private BarView mBar;

    @Before
    public void open() {
        mContent = Screens.open().findViewById(android.R.id.content);
        mBar = add();
        Screens.watchFrames();
    }

    private BarView add() {
        BarView bar = new BarView(mContent.getContext(), null);
        mContent.addView(bar, new FrameLayout.LayoutParams(WIDTH, 20));
        Screens.pass(32);
        return bar;
    }

    private static Bitmap draw(View view) {
        view.getViewTreeObserver().dispatchOnPreDraw();
        Bitmap picture =
            Bitmap.createBitmap(view.getWidth(), view.getHeight(), Bitmap.Config.ARGB_8888);
        view.draw(new Canvas(picture));
        return picture;
    }

    /** Left and right end of what has this colour; both 0 if nothing has. */
    private int[] ends(int colour) {
        Bitmap picture = draw(mBar);
        int first = 0;
        int last = 0;
        for (int x = 0; x < picture.getWidth(); x++) {
            if (picture.getPixel(x, picture.getHeight() / 2) != colour) continue;
            if (last == 0) first = x;
            last = x + 1;
        }
        return new int[] {first, last};
    }

    private int length(int colour) {
        int[] ends = ends(colour);
        return ends[1] - ends[0];
    }

    /** The end is what a bar draws that has never shown anything else. */
    private void assertLikeANewOne(Runnable showAgain) {
        Screens.pass(1_000);
        Bitmap moved = draw(mBar);
        mContent.removeView(mBar);
        mBar = add();
        showAgain.run();
        assertTrue(moved.sameAs(draw(mBar)));
    }

    @Test
    public void amount_isThereAtOnce_thenMoves_neverTooFar() {
        mBar.showAmount(25, RANGE, RED);
        assertArrayEquals(new int[] {0, 100}, ends(RED));
        mBar.showAmount(75, RANGE, RED);
        int before = length(RED);
        assertEquals("starts where it was", 100, before, 1);
        for (int i = 0; i < 30; i++) {
            Screens.pass(16);
            int now = length(RED);
            assertTrue(before + " " + now, now >= before && now <= 300);
            before = now;
        }
        assertLikeANewOne(() -> mBar.showAmount(75, RANGE, RED));
    }

    @Test
    public void amount_growsFromTheMiddle_throughZero_andTurnsBackInTheMiddle() {
        mBar.showAmount(50, BOTH_WAYS, RED);
        assertArrayEquals(new int[] {202, 300}, ends(RED));
        mBar.showAmount(-100, BOTH_WAYS, RED);
        draw(mBar);
        Screens.pass(32);
        int onItsWay = length(RED);
        assertTrue(onItsWay < 200);
        mBar.showAmount(50, BOTH_WAYS, RED);
        assertEquals("starts where it is", onItsWay, length(RED), 1);
        assertLikeANewOne(() -> mBar.showAmount(50, BOTH_WAYS, RED));
        mBar.grow();
        assertEquals(0, length(RED), 1);
        Screens.pass(1_000);
        assertEquals(98, length(RED));
    }

    @Test
    public void pieces_areMatchedByWhatTheyAre() {
        mBar.showPieces(new long[] {50, 50}, new int[] {RED, BLUE}, List.of("red", "blue"));
        int red = length(RED);
        assertEquals(198, red);
        mBar.showPieces(new long[] {50, 25, 25}, new int[] {BLUE, GREEN, RED},
            List.of("blue", "green", "red"));
        assertEquals("not the first one, which is another now", red, length(RED), 1);
        assertEquals("grows from nothing", 0, length(GREEN), 1);
        Screens.pass(200);
        assertTrue(length(GREEN) > 0);
        mBar.showPieces(new long[] {100}, new int[] {BLUE}, List.of("blue")); // in between
        assertTrue("on its way out", length(GREEN) > 0);
        Screens.pass(1_000);
        assertEquals(0, length(GREEN));
        assertLikeANewOne(() ->
            mBar.showPieces(new long[] {100}, new int[] {BLUE}, List.of("blue")));
    }

    @Test
    public void nothingMoves_whenNobodyWouldSeeIt() {
        Screens.setAnimations(false);
        mBar.showAmount(25, RANGE, RED);
        draw(mBar);
        mBar.showAmount(75, RANGE, RED);
        assertEquals("animations are off", 300, length(RED));
        Screens.setAnimations(true);
        // As a row that a list takes away, and uses again for something else.
        ViewGroup.LayoutParams size = mBar.getLayoutParams();
        mContent.removeView(mBar);
        mBar.showAmount(25, RANGE, RED);
        mContent.addView(mBar, size);
        Screens.pass(32);
        assertEquals("it was away", 100, length(RED));
        mBar.setVisibility(View.GONE);
        mBar.showAmount(75, RANGE, RED);
        mBar.setVisibility(View.VISIBLE);
        assertEquals("it was hidden", 300, length(RED));
    }
}
