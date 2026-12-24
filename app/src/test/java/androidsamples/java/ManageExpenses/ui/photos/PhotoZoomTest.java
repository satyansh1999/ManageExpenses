package androidsamples.java.ManageExpenses.ui.photos;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Before;
import org.junit.Test;

public class PhotoZoomTest {
    private static final float D = 0.01f;

    private final PhotoZoom mZoom = new PhotoZoom();

    /** A wide picture in a tall view: as wide as the view, in the middle of its height. */
    @Before
    public void show() {
        mZoom.setSizes(400, 800, 2000, 1000);
    }

    @Test
    public void startsWithTheWholePicture() {
        assertEquals(0.2f, mZoom.scale(), D);
        assertPlace(0, 300);
        assertFalse(mZoom.isZoomed());
        for (int side : new int[] {-1, 1}) {
            assertFalse(mZoom.canShowMoreAcross(side));
            assertFalse(mZoom.canShowMoreDown(side));
        }
    }

    @Test
    public void smallPictures_areEnlarged() {
        mZoom.setSizes(400, 800, 100, 100);
        assertEquals(4, mZoom.scale(), D);
        assertPlace(0, 200);
    }

    @Test
    public void zoom_keepsThePointUnderTheFinger() {
        mZoom.zoomTo(4, 100, 400);
        assertEquals(0.8f, mZoom.scale(), D);
        assertPlace(100 - 100 * 4, 0); // as high as the view now
        assertTrue(mZoom.canShowMoreAcross(-1));
        assertTrue(mZoom.canShowMoreAcross(1));
        assertFalse(mZoom.canShowMoreDown(1));
        mZoom.zoomTo(1, 100, 400);
        assertPlace(0, 300);
    }

    @Test
    public void zoom_hasLimits() {
        mZoom.zoomTo(100, 200, 400);
        assertEquals(PhotoZoom.MAX, mZoom.zoom(), D);
        mZoom.zoomTo(0.1f, 0, 0);
        assertEquals(1, mZoom.zoom(), D);
        assertPlace(0, 300);
    }

    @Test
    public void movesOnlyAsFarAsThereIsMoreToSee() {
        mZoom.zoomTo(8, 0, 400); // 3200 x 1600
        assertPlace(0, -400);
        assertFalse(mZoom.canShowMoreAcross(-1));
        mZoom.moveBy(500, 5000);
        assertPlace(0, 0);
        assertFalse(mZoom.canShowMoreDown(-1));
        assertTrue(mZoom.canShowMoreDown(1));
        mZoom.moveBy(-10_000, -10_000);
        assertPlace(400 - 3200, 800 - 1600);
        assertFalse(mZoom.canShowMoreAcross(1));
        assertTrue(mZoom.canShowMoreAcross(-1));
    }

    @Test
    public void withoutSizes_nothingHappens() {
        PhotoZoom zoom = new PhotoZoom();
        zoom.setSizes(0, 0, 100, 100);
        zoom.zoomTo(3, 5, 5);
        zoom.moveBy(1, 1);
        assertEquals(1, zoom.zoom(), 0);
        assertFalse(zoom.canShowMoreAcross(1));
        assertEquals(1, zoom.scale(), 0);
    }

    private void assertPlace(float left, float top) {
        assertEquals(left, mZoom.left(), D);
        assertEquals(top, mZoom.top(), D);
    }
}
