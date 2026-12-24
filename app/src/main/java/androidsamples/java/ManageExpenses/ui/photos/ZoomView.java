package androidsamples.java.ManageExpenses.ui.photos;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.os.Bundle;
import android.util.AttributeSet;
import android.view.GestureDetector;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.appcompat.widget.AppCompatImageView;
import androidx.core.view.ViewCompat;

import androidsamples.java.ManageExpenses.R;

/**
 * A picture to look at closely: with two fingers, a double tap, the keys + and -, or
 * {@link #zoomBy} for buttons. Moved with a finger, the arrow keys or the actions that TalkBack and
 * Switch Access offer. In a pager, a swipe turns the page only when there is nothing more to see on
 * that side.
 */
public class ZoomView extends AppCompatImageView {
    /** How much of the view one press of an arrow key moves. */
    private static final float KEY_STEP = 0.4f;

    private final PhotoZoom mZoom = new PhotoZoom();
    private final Matrix mMatrix = new Matrix();
    private final GestureDetector mGestures;
    private final ScaleGestureDetector mPinch;
    @Nullable private Bitmap mPhoto;
    private Runnable mOnZoomed = () -> {};

    public ZoomView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        setScaleType(ScaleType.MATRIX);
        setFocusable(true);
        mGestures = new GestureDetector(context, new Gestures());
        mPinch = new ScaleGestureDetector(context,
            new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                @Override
                public boolean onScale(@NonNull ScaleGestureDetector pinch) {
                    zoomTo(mZoom.zoom() * pinch.getScaleFactor(), pinch.getFocusX(),
                        pinch.getFocusY());
                    return true;
                }
            });
    }

    void setPhoto(@Nullable Bitmap photo) {
        mPhoto = photo;
        setImageBitmap(photo);
        fit();
    }

    public boolean hasPhoto() {
        return mPhoto != null;
    }

    /** @param listener runs whenever the zoom may have changed */
    void setOnZoomed(@NonNull Runnable listener) {
        mOnZoomed = listener;
    }

    @NonNull
    public PhotoZoom zoom() {
        return mZoom;
    }

    /** Around the middle. */
    void zoomBy(float factor) {
        float zoom = mZoom.zoom() * factor;
        // Several steps in and out again must end exactly where they began.
        zoomTo(zoom < 1.05f ? 1 : zoom, getWidth() / 2f, getHeight() / 2f);
    }

    /** Shows the whole picture again. */
    void fit() {
        mZoom.setSizes(getWidth(), getHeight(), mPhoto == null ? 0 : mPhoto.getWidth(),
            mPhoto == null ? 0 : mPhoto.getHeight());
        update();
    }

    @Override
    protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        super.onSizeChanged(width, height, oldWidth, oldHeight);
        fit();
    }

    private void zoomTo(float zoom, float x, float y) {
        mZoom.zoomTo(zoom, x, y);
        update();
    }

    private void moveBy(float dx, float dy) {
        mZoom.moveBy(dx, dy);
        update();
    }

    private void update() {
        mMatrix.setScale(mZoom.scale(), mZoom.scale());
        mMatrix.postTranslate(mZoom.left(), mZoom.top());
        setImageMatrix(mMatrix);
        // Set by code only, so that TalkBack can say it.
        ViewCompat.setStateDescription(this, mZoom.isZoomed()
            ? getContext().getString(R.string.photo_zoom, Math.round(mZoom.zoom() * 100)) : null);
        mOnZoomed.run();
    }

    // Fingers

    private final class Gestures extends GestureDetector.SimpleOnGestureListener {
        @Override
        public boolean onDown(@NonNull MotionEvent e) {
            return true; // else nothing follows
        }

        @Override
        public boolean onSingleTapConfirmed(@NonNull MotionEvent e) {
            return performClick();
        }

        @Override
        public boolean onDoubleTap(@NonNull MotionEvent e) {
            zoomTo(mZoom.isZoomed() ? 1 : PhotoZoom.CLOSE, e.getX(), e.getY());
            return true;
        }

        @Override
        public boolean onScroll(@Nullable MotionEvent down, @NonNull MotionEvent e,
                                float distanceX, float distanceY) {
            if (mPinch.isInProgress()) return true;
            boolean across = Math.abs(distanceX) > Math.abs(distanceY);
            if (across && e.getPointerCount() == 1
                && !mZoom.canShowMoreAcross(distanceX > 0 ? 1 : -1)) {
                keepFromPager(false); // it turns the page
            }
            moveBy(-distanceX, -distanceY);
            return true;
        }
    }

    @SuppressLint("ClickableViewAccessibility") // A single tap does nothing.
    @Override
    public boolean onTouchEvent(@NonNull MotionEvent event) {
        if (mPhoto == null) return super.onTouchEvent(event);
        int action = event.getActionMasked();
        // The pager takes every sideways movement unless it is told not to.
        if (action == MotionEvent.ACTION_POINTER_DOWN
            || (action == MotionEvent.ACTION_DOWN && mZoom.isZoomed())) {
            keepFromPager(true);
        }
        mPinch.onTouchEvent(event);
        mGestures.onTouchEvent(event);
        return true;
    }

    private void keepFromPager(boolean keep) {
        if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(keep);
    }

    // Without fingers

    /** @return false if there is nothing more to see in that direction */
    private boolean look(int across, int down) {
        boolean can = across != 0 ? mZoom.canShowMoreAcross(across) : mZoom.canShowMoreDown(down);
        if (can) moveBy(-across * getWidth() * KEY_STEP, -down * getHeight() * KEY_STEP);
        return can;
    }

    @Override
    public boolean onKeyDown(int key, @NonNull KeyEvent event) {
        switch (key) {
            case KeyEvent.KEYCODE_DPAD_LEFT:
                if (look(-1, 0)) return true;
                break;
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                if (look(1, 0)) return true;
                break;
            case KeyEvent.KEYCODE_DPAD_UP:
                if (look(0, -1)) return true;
                break;
            case KeyEvent.KEYCODE_DPAD_DOWN:
                if (look(0, 1)) return true;
                break;
            case KeyEvent.KEYCODE_PLUS:
            case KeyEvent.KEYCODE_EQUALS: // the same key without Shift
            case KeyEvent.KEYCODE_NUMPAD_ADD:
                zoomBy(PhotoZoom.STEP);
                return true;
            case KeyEvent.KEYCODE_MINUS:
            case KeyEvent.KEYCODE_NUMPAD_SUBTRACT:
                zoomBy(1 / PhotoZoom.STEP);
                return true;
            default:
        }
        return super.onKeyDown(key, event);
    }

    @Override
    public void onInitializeAccessibilityNodeInfo(@NonNull AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        offer(info, mZoom.canShowMoreAcross(-1), android.R.id.accessibilityActionScrollLeft,
            R.string.photo_move_left);
        offer(info, mZoom.canShowMoreAcross(1), android.R.id.accessibilityActionScrollRight,
            R.string.photo_move_right);
        offer(info, mZoom.canShowMoreDown(-1), android.R.id.accessibilityActionScrollUp,
            R.string.photo_move_up);
        offer(info, mZoom.canShowMoreDown(1), android.R.id.accessibilityActionScrollDown,
            R.string.photo_move_down);
    }

    private void offer(AccessibilityNodeInfo info, boolean possible, int action,
                       @StringRes int label) {
        if (!possible) return;
        info.addAction(new AccessibilityAction(action, getContext().getString(label)));
    }

    @Override
    public boolean performAccessibilityAction(int action, @Nullable Bundle arguments) {
        if (action == android.R.id.accessibilityActionScrollLeft) return look(-1, 0);
        if (action == android.R.id.accessibilityActionScrollRight) return look(1, 0);
        if (action == android.R.id.accessibilityActionScrollUp) return look(0, -1);
        if (action == android.R.id.accessibilityActionScrollDown) return look(0, 1);
        return super.performAccessibilityAction(action, arguments);
    }
}
