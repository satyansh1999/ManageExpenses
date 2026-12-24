package androidsamples.java.ManageExpenses.testing;

import android.os.SystemClock;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.View;

import androidx.annotation.NonNull;

/** One finger on a view. Places are in pixels in that view, distances in dp. */
public final class Finger {
    private final View mView;
    private final float mDensity;
    private final long mDown;
    private float mX;
    private float mY;

    private Finger(View view, float x, float y) {
        mView = view;
        mDensity = view.getResources().getDisplayMetrics().density;
        mDown = SystemClock.uptimeMillis();
        mX = x;
        mY = y;
        send(MotionEvent.ACTION_DOWN);
    }

    /** Puts it on the middle of a child, for example a row of a list. */
    @NonNull
    public static Finger on(@NonNull View list, @NonNull View child) {
        return new Finger(list, child.getX() + child.getWidth() / 2f,
            child.getY() + child.getHeight() / 2f);
    }

    /** In steps of 16 milliseconds. */
    @NonNull
    public Finger move(float x, float y, int millis) {
        int steps = Math.max(1, millis / 16);
        for (int i = 0; i < steps; i++) {
            Screens.pass(16);
            mX += x * mDensity / steps;
            mY += y * mDensity / steps;
            send(MotionEvent.ACTION_MOVE);
        }
        return this;
    }

    /** Stays where it is for so long that no speed is left. */
    @NonNull
    public Finger hold() {
        for (int i = 0; i < 10; i++) {
            Screens.pass(16);
            send(MotionEvent.ACTION_MOVE);
        }
        return this;
    }

    public void lift() {
        send(MotionEvent.ACTION_UP);
    }

    /** Android takes the gesture away. */
    public void cancel() {
        send(MotionEvent.ACTION_CANCEL);
    }

    /** Another finger comes down below this one, and is lifted again. */
    @NonNull
    public Finger second() {
        sendTwo(MotionEvent.ACTION_POINTER_DOWN);
        sendTwo(MotionEvent.ACTION_POINTER_UP);
        return this;
    }

    private void sendTwo(int action) {
        MotionEvent.PointerProperties[] fingers = new MotionEvent.PointerProperties[2];
        MotionEvent.PointerCoords[] places = new MotionEvent.PointerCoords[2];
        for (int i = 0; i < 2; i++) {
            fingers[i] = new MotionEvent.PointerProperties();
            fingers[i].id = i;
            fingers[i].toolType = MotionEvent.TOOL_TYPE_FINGER;
            places[i] = new MotionEvent.PointerCoords();
            places[i].x = mX;
            places[i].y = mY + i * 80 * mDensity;
        }
        send(MotionEvent.obtain(mDown, SystemClock.uptimeMillis(),
            action | 1 << MotionEvent.ACTION_POINTER_INDEX_SHIFT, 2, fingers, places, 0, 0, 1, 1,
            0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0));
    }

    private void send(int action) {
        MotionEvent event =
            MotionEvent.obtain(mDown, SystemClock.uptimeMillis(), action, mX, mY, 0);
        event.setSource(InputDevice.SOURCE_TOUCHSCREEN);
        send(event);
    }

    private void send(MotionEvent event) {
        mView.dispatchTouchEvent(event);
        event.recycle();
    }
}
