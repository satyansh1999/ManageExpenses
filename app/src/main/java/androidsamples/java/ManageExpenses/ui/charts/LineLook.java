package androidsamples.java.ManageExpenses.ui.charts;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.view.View;

import androidx.annotation.NonNull;

import com.google.android.material.R.attr;
import com.google.android.material.color.MaterialColors;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.ui.common.CategoryLook;

/**
 * How the lines of a chart are told apart: a colour, a pattern of dashes, and a number at the end
 * that is also in the legend. Colours alone would not do for twelve lines, and not for everyone.
 */
final class LineLook {
    /** In an order in which neighbours differ most, also for people who do not see all colours. */
    private static final CategoryLook.Colour[] COLOURS = {
        CategoryLook.Colour.ORANGE, CategoryLook.Colour.TEAL, CategoryLook.Colour.BLUE,
        CategoryLook.Colour.CYAN, CategoryLook.Colour.GREEN, CategoryLook.Colour.PURPLE,
        CategoryLook.Colour.BROWN, CategoryLook.Colour.INDIGO, CategoryLook.Colour.RED,
        CategoryLook.Colour.GREY, CategoryLook.Colour.AMBER, CategoryLook.Colour.PINK};
    /** Lengths of dashes and gaps in dp. */
    private static final float[][] DASHES = {null, {8, 4}, {2, 3}, {10, 3, 2, 3}};

    private final Context mContext;
    private final float mDp;
    /** One for each of {@link #DASHES}. */
    private final DashPathEffect[] mDashes = new DashPathEffect[DASHES.length];
    private final Paint mLine = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mFill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mNumber = new Paint(Paint.ANTI_ALIAS_FLAG);
    /** Height of a number with its ring; it is wider if the number needs it. */
    final float badge;

    LineLook(@NonNull View view) {
        mContext = view.getContext();
        mDp = view.getResources().getDisplayMetrics().density;
        for (int i = 0; i < DASHES.length; i++) {
            if (DASHES[i] != null) mDashes[i] = new DashPathEffect(scaled(DASHES[i]), 0);
        }
        mLine.setStyle(Paint.Style.STROKE);
        mFill.setColor(MaterialColors.getColor(view, attr.colorSurfaceContainer));
        mNumber.setColor(MaterialColors.getColor(view, attr.colorOnSurface));
        mNumber.setTypeface(Typeface.DEFAULT_BOLD);
        mNumber.setTextAlign(Paint.Align.CENTER);
        mNumber.setTextSize(view.getResources().getDimension(R.dimen.chart_text));
        badge = Math.max(mNumber.measureText("12"), mNumber.getTextSize()) + 8 * mDp;
    }

    /**
     * For the line of a group.
     *
     * @param strength from 0 to 1, less than 1 for one that stands back
     */
    @NonNull
    Paint line(int index, double strength) {
        mLine.setColor(COLOURS[index % COLOURS.length].in(mContext));
        mLine.setAlpha(alpha(strength));
        mLine.setStrokeWidth(2.5f * mDp);
        mLine.setStrokeJoin(Paint.Join.ROUND);
        mLine.setPathEffect(mDashes[index % DASHES.length]);
        return mLine;
    }

    static int alpha(double strength) {
        return (int) Math.round(255 * strength);
    }

    private float[] scaled(float[] lengths) {
        float[] scaled = lengths.clone();
        for (int i = 0; i < scaled.length; i++) scaled[i] *= mDp;
        return scaled;
    }

    /** A thin line in the colour of the group, from the end of its line to its number. */
    @NonNull
    Paint leader(int index, double strength) {
        Paint paint = line(index, strength);
        paint.setPathEffect(null);
        paint.setStrokeWidth(mDp);
        return paint;
    }

    void drawDot(@NonNull Canvas canvas, int index, float x, float y, double strength) {
        int background = mFill.getColor();
        mFill.setAlpha(alpha(strength));
        canvas.drawCircle(x, y, 6 * mDp, mFill);
        mFill.setColor(line(index, strength).getColor());
        canvas.drawCircle(x, y, 4 * mDp, mFill);
        mFill.setColor(background);
    }

    /** The number of the group, starting with 1, around a centre. */
    void drawNumber(@NonNull Canvas canvas, int index, float x, float y, double strength) {
        float radius = badge / 2 - mDp;
        mFill.setAlpha(alpha(strength));
        canvas.drawCircle(x, y, badge / 2, mFill);
        mFill.setAlpha(255);
        Paint ring = leader(index, strength);
        ring.setStrokeWidth(2 * mDp);
        canvas.drawCircle(x, y, radius, ring);
        float middle = (mNumber.ascent() + mNumber.descent()) / 2;
        mNumber.setAlpha(alpha(strength));
        canvas.drawText(String.valueOf(index + 1), x, y - middle, mNumber);
    }
}
