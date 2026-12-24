package androidsamples.java.ManageExpenses.ui.motion;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.GraphicsMode;

import java.util.concurrent.atomic.AtomicInteger;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.testing.Screens;

/** Moving numbers, rolling digits and what happens only once, with animations on and off. */
@RunWith(AndroidJUnit4.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE) // draws the digits
public class MotionTest {
    @Rule public final Screens screens = new Screens();

    private FrameLayout mContent;
    private View mView;

    @Before
    public void open() {
        MainActivity activity = Screens.open();
        mContent = activity.findViewById(android.R.id.content);
        mView = add(new View(activity));
    }

    private <T extends View> T add(T view) {
        mContent.addView(view, new FrameLayout.LayoutParams(400, 100));
        Screens.settle();
        return view;
    }

    @Test
    public void numbersMove_neverTooFar_andEndExactly() {
        Screens.watchFrames();
        Tween tween = new Tween(mView);
        tween.set(0, 100);
        tween.to(1_234_567_890_12.0, 50);
        double before = 0;
        for (int i = 0; i < 60 && tween.isMoving(); i++) {
            Screens.pass(16);
            assertTrue(tween.now()[0] >= before && tween.now()[0] <= 1_234_567_890_12.0);
            assertTrue(tween.now()[1] <= 100 && tween.now()[1] >= 50);
            before = tween.now()[0];
        }
        assertFalse(tween.isMoving());
        assertArrayEquals(new double[] {1_234_567_890_12.0, 50}, tween.now(), 0);
    }

    @Test
    public void aSecondChange_startsWhereTheNumbersAre() {
        Screens.watchFrames();
        Tween tween = new Tween(mView);
        tween.set(0);
        tween.to(100);
        Screens.pass(64);
        double now = tween.now()[0];
        assertTrue("" + now, now > 0 && now < 100);
        tween.to(0);
        assertEquals(now, tween.now()[0], 0);
        Screens.pass(1_000);
        assertEquals(0, tween.now()[0], 0);
    }

    @Test
    public void numbersAreThereAtOnce_ifNobodyWouldSeeThemMove() {
        Screens.setAnimations(false);
        Tween tween = new Tween(mView);
        tween.set(0);
        tween.to(100);
        assertEquals("animations are off", 100, tween.now()[0], 0);
        Screens.setAnimations(true);
        Screens.watchFrames();
        mView.setVisibility(View.GONE);
        tween.to(50);
        assertEquals("the view is hidden", 50, tween.now()[0], 0);
        mView.setVisibility(View.VISIBLE);
        tween.to(1, 2);
        assertArrayEquals("other numbers", new double[] {1, 2}, tween.now(), 0);
        tween.to(3, 4);
        assertTrue(tween.isMoving());
        ((ViewGroup) mView.getParent()).removeView(mView);
        assertArrayEquals("the view has gone", new double[] {3, 4}, tween.now(), 0);
    }

    @Test
    public void digitsRoll_butTheTextIsRightAtOnce() {
        RollingTextView text = add(new RollingTextView(mContent.getContext(), null));
        text.roll("₹12,610.00", true);
        assertFalse("nothing was there before", text.isRolling());
        Screens.watchFrames();
        for (String next : new String[] {"₹12,850.00", "₹9.00", "", "₹1,00,000.00"}) {
            text.roll(next, true);
            assertEquals(next, text.getText().toString());
            Screens.pass(80);
            Screens.picture(mContent, 360, "rolling");
        }
        text.roll("₹1.00", false);
        assertTrue(text.isRolling());
        Screens.pass(1_000);
        assertFalse(text.isRolling());
        Screens.setAnimations(false);
        text.roll("₹2.00", true);
        assertFalse(text.isRolling());
    }

    @Test
    public void anEntrance_happensOnce_whenItComesIntoView() {
        Screens.watchFrames();
        AtomicInteger count = new AtomicInteger();
        mView.setVisibility(View.GONE);
        Entrance.onFirstSight(mView, "a", count::incrementAndGet);
        draw();
        assertEquals(0, count.get());
        mView.setVisibility(View.VISIBLE);
        draw();
        assertEquals(1, count.get());
        View again = add(new View(mContent.getContext()));
        Entrance.onFirstSight(again, "a", count::incrementAndGet);
        draw();
        assertEquals(1, count.get());
    }

    private void draw() {
        Screens.settle();
        mContent.getViewTreeObserver().dispatchOnPreDraw();
    }
}
