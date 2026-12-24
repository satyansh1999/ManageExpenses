package androidsamples.java.ManageExpenses.ui.photos;

/**
 * Where a zoomed picture lies in its view. Pure Java. At zoom 1 the whole picture is visible, as
 * large as it can be. The picture cannot be moved away from the edges of the view: where it is
 * smaller than the view, it stays in the middle.
 */
public final class PhotoZoom {
    static final float MAX = 8;
    /** For the buttons and keys. */
    public static final float STEP = 1.6f;
    /** For a double tap. Enough to read the small print of a receipt. */
    static final float CLOSE = 3;

    private float mViewWidth;
    private float mViewHeight;
    private float mWidth;
    private float mHeight;
    private float mZoom = 1;
    private float mLeft;
    private float mTop;

    /** Shows the whole picture. Sizes of 0 are allowed before the view or picture is there. */
    void setSizes(float viewWidth, float viewHeight, float width, float height) {
        mViewWidth = viewWidth;
        mViewHeight = viewHeight;
        mWidth = width;
        mHeight = height;
        reset();
    }

    boolean isReady() {
        return mViewWidth > 0 && mViewHeight > 0 && mWidth > 0 && mHeight > 0;
    }

    void reset() {
        mZoom = 1;
        mLeft = 0;
        mTop = 0;
        stayInside();
    }

    public float zoom() {
        return mZoom;
    }

    public boolean isZoomed() {
        return mZoom > 1;
    }

    /** Pixels of the view for one of the picture. */
    float scale() {
        return isReady() ? mZoom * Math.min(mViewWidth / mWidth, mViewHeight / mHeight) : 1;
    }

    float left() {
        return mLeft;
    }

    float top() {
        return mTop;
    }

    /** Changes the zoom and keeps the point of the picture at (x, y) where it is, if possible. */
    void zoomTo(float zoom, float x, float y) {
        if (!isReady()) return;
        float before = scale();
        mZoom = Math.max(1, Math.min(MAX, zoom));
        float factor = scale() / before;
        mLeft = x - (x - mLeft) * factor;
        mTop = y - (y - mTop) * factor;
        stayInside();
    }

    /** Moves the picture; positive is to the right and down. */
    void moveBy(float dx, float dy) {
        mLeft += dx;
        mTop += dy;
        stayInside();
    }

    /** Whether there is more to see. @param direction negative for left, positive for right */
    public boolean canShowMoreAcross(int direction) {
        return hasMore(mLeft, mWidth * scale(), mViewWidth, direction);
    }

    /** The same up and down. @param direction negative for up, positive for down */
    boolean canShowMoreDown(int direction) {
        return hasMore(mTop, mHeight * scale(), mViewHeight, direction);
    }

    private boolean hasMore(float start, float length, float room, int direction) {
        // Half a pixel is a rounding error.
        return isReady() && (direction < 0 ? start < -0.5f : start + length > room + 0.5f);
    }

    private void stayInside() {
        mLeft = inside(mLeft, mWidth * scale(), mViewWidth);
        mTop = inside(mTop, mHeight * scale(), mViewHeight);
    }

    private static float inside(float start, float length, float room) {
        if (length <= room) return (room - length) / 2;
        return Math.max(room - length, Math.min(0, start));
    }
}
