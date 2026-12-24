package androidsamples.java.ManageExpenses.ui.photos;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.graphics.Bitmap;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

/** Fingers and keys on a large photo. {@link PhotoZoomTest} tests where it goes. */
@RunWith(AndroidJUnit4.class)
public class ZoomViewTest {
    /** Stands for the pager. */
    private static class Pager extends FrameLayout {
        /** Null until the photo has said something. */
        Boolean mayTurnPage;

        Pager() {
            super(ApplicationProvider.getApplicationContext());
        }

        @Override
        public void requestDisallowInterceptTouchEvent(boolean disallow) {
            mayTurnPage = !disallow;
        }
    }

    private Pager mPager;
    private ZoomView mView;
    private long mDown;

    @Before
    public void show() {
        mPager = new Pager();
        mView = new ZoomView(mPager.getContext(), null);
        mPager.addView(mView);
        mPager.measure(exactly(400), exactly(800));
        mPager.layout(0, 0, 400, 800);
        mView.setPhoto(Bitmap.createBitmap(400, 800, Bitmap.Config.ARGB_8888));
    }

    private static int exactly(int size) {
        return View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY);
    }

    @Test
    public void doubleTap_zoomsToThatPoint_andBack() {
        doubleTap(400, 0);
        assertEquals(PhotoZoom.CLOSE, mView.zoom().zoom(), 0.01f);
        assertFalse(mView.zoom().canShowMoreAcross(1));
        assertFalse(mView.zoom().canShowMoreDown(-1));
        assertTrue(mView.zoom().canShowMoreAcross(-1));
        SystemClock.sleep(1_000);
        doubleTap(200, 200);
        assertFalse(mView.zoom().isZoomed());
    }

    @Test
    public void swipe_belongsToThePager_unlessThereIsMoreToSee() {
        drag(300, 100);
        assertTrue(mPager.mayTurnPage == null || mPager.mayTurnPage);

        mView.zoomBy(3); // in the middle
        float left = mView.zoom().left();
        drag(300, 200);
        assertFalse(mPager.mayTurnPage);
        assertTrue(mView.zoom().left() < left);
        drag(350, 0);
        drag(350, 0); // the right edge is reached
        drag(350, 0);
        assertFalse(mView.zoom().canShowMoreAcross(1));
        assertTrue(mPager.mayTurnPage);
        drag(100, 200);
        assertFalse("back is possible", mPager.mayTurnPage);
    }

    @Test
    public void secondFinger_keepsThePagerAway() {
        touch(MotionEvent.ACTION_DOWN, 200, 400);
        assertNull(mPager.mayTurnPage);
        MotionEvent.PointerProperties[] fingers = {
            new MotionEvent.PointerProperties(), new MotionEvent.PointerProperties()};
        MotionEvent.PointerCoords[] places = {
            new MotionEvent.PointerCoords(), new MotionEvent.PointerCoords()};
        fingers[1].id = 1;
        MotionEvent second = MotionEvent.obtain(mDown, mDown + 10, MotionEvent.ACTION_POINTER_DOWN
            | 1 << MotionEvent.ACTION_POINTER_INDEX_SHIFT, 2, fingers, places, 0, 0, 1, 1, 0, 0, 0, 0);
        mView.onTouchEvent(second);
        assertFalse(mPager.mayTurnPage);
    }

    @Test
    public void keys_zoomAndMove() {
        assertFalse("the focus may move on", press(KeyEvent.KEYCODE_DPAD_RIGHT));
        assertTrue(press(KeyEvent.KEYCODE_PLUS));
        assertTrue(press(KeyEvent.KEYCODE_PLUS));
        float left = mView.zoom().left();
        assertTrue(press(KeyEvent.KEYCODE_DPAD_RIGHT));
        assertTrue(mView.zoom().left() < left);
        for (int i = 0; i < 5; i++) press(KeyEvent.KEYCODE_DPAD_RIGHT);
        assertFalse(press(KeyEvent.KEYCODE_DPAD_RIGHT));
        assertTrue(press(KeyEvent.KEYCODE_DPAD_DOWN));
        assertTrue(press(KeyEvent.KEYCODE_MINUS));
        assertTrue(press(KeyEvent.KEYCODE_MINUS));
        assertFalse(mView.zoom().isZoomed());
        assertFalse(press(KeyEvent.KEYCODE_DPAD_UP));
    }

    private boolean press(int key) {
        return mView.onKeyDown(key, new KeyEvent(KeyEvent.ACTION_DOWN, key));
    }

    private void doubleTap(float x, float y) {
        for (int i = 0; i < 2; i++) {
            touch(MotionEvent.ACTION_DOWN, x, y);
            SystemClock.sleep(20);
            touch(MotionEvent.ACTION_UP, x, y);
            SystemClock.sleep(80);
        }
    }

    private void drag(float from, float to) {
        SystemClock.sleep(1_000);
        touch(MotionEvent.ACTION_DOWN, from, 400);
        for (int i = 1; i <= 10; i++) {
            SystemClock.sleep(16);
            touch(MotionEvent.ACTION_MOVE, from + (to - from) * i / 10, 400);
        }
        touch(MotionEvent.ACTION_UP, to, 400);
    }

    private void touch(int action, float x, float y) {
        long now = SystemClock.uptimeMillis();
        if (action == MotionEvent.ACTION_DOWN) mDown = now;
        MotionEvent event = MotionEvent.obtain(mDown, now, action, x, y, 0);
        mView.onTouchEvent(event);
        event.recycle();
    }
}
