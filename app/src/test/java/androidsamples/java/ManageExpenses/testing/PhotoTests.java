package androidsamples.java.ManageExpenses.testing;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;

import androidx.exifinterface.media.ExifInterface;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;

import androidsamples.java.ManageExpenses.R;

/** Pictures for the tests of photos and backups. */
public final class PhotoTests {
    private PhotoTests() {}

    /**
     * A picture whose top left quarter is red, the top right one green, the bottom left one blue and
     * the bottom right one yellow.
     *
     * @param orientation of {@link ExifInterface}; with another one, the pixels are stored turned
     */
    public static File picture(Context context, String name, int width, int height, int orientation)
        throws IOException {
        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Paint paint = new Paint();
        int[] colours = {Color.RED, Color.GREEN, Color.BLUE, Color.YELLOW};
        for (int i = 0; i < 4; i++) {
            paint.setColor(colours[i]);
            float left = i % 2 * width / 2f;
            float top = i / 2 * height / 2f;
            canvas.drawRect(left, top, left + width / 2f, top + height / 2f, paint);
        }
        File file = new File(context.getCacheDir(), name);
        try (FileOutputStream out = new FileOutputStream(file)) {
            bitmap.compress(Bitmap.CompressFormat.JPEG, 95, out);
        }
        ExifInterface exif = new ExifInterface(file);
        exif.setAttribute(ExifInterface.TAG_ORIENTATION, String.valueOf(orientation));
        exif.setLatLong(52.5, 13.4);
        exif.setAttribute(ExifInterface.TAG_MODEL, "SecretPhone");
        exif.setAttribute(ExifInterface.TAG_DATETIME, "2026:03:01 08:00:00");
        exif.saveAttributes();
        return file;
    }

    /** The colours of the four quarters, in the order of {@link #picture}: R, G, B or Y. */
    public static String quarters(Bitmap bitmap) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < 4; i++) {
            int colour = bitmap.getPixel(bitmap.getWidth() * (1 + i % 2 * 2) / 4,
                bitmap.getHeight() * (1 + i / 2 * 2) / 4);
            boolean red = Color.red(colour) > 128;
            boolean green = Color.green(colour) > 128;
            text.append(red && green ? 'Y' : red ? 'R' : green ? 'G' : 'B');
        }
        return text.toString();
    }
}
