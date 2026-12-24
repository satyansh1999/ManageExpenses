package androidsamples.java.ManageExpenses.ui.theme;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.AttrRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.R.attr;
import com.google.android.material.color.MaterialColors;

/** A small preview of a colour theme: its background with two lines of text and three accents. */
public class ThemeSwatchView extends View {
    private static final int[] ACCENTS = {androidx.appcompat.R.attr.colorPrimary,
        attr.colorSecondary, attr.colorPrimaryContainer};

    private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float mDp = getResources().getDisplayMetrics().density;
    private Context mThemed;

    public ThemeSwatchView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        mThemed = context;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO); // the row has the name
    }

    /** @param themed a context with the colour theme, see {@link ThemePrefs#themed} */
    void setColours(@NonNull Context themed) {
        mThemed = themed;
        invalidate();
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        float width = getWidth();
        float height = getHeight();
        float half = mDp / 2;
        float corner = 12 * mDp;
        use(attr.colorSurface);
        canvas.drawRoundRect(half, half, width - half, height - half, corner, corner, mPaint);
        mPaint.setStyle(Paint.Style.STROKE);
        mPaint.setStrokeWidth(mDp);
        use(attr.colorOutlineVariant);
        canvas.drawRoundRect(half, half, width - half, height - half, corner, corner, mPaint);
        mPaint.setStyle(Paint.Style.FILL);

        float margin = 10 * mDp;
        float line = 4 * mDp;
        use(attr.colorOnSurface);
        canvas.drawRoundRect(margin, margin, width * 0.75f, margin + line, line, line, mPaint);
        use(attr.colorOnSurfaceVariant);
        canvas.drawRoundRect(
            margin, margin + 2 * line, width * 0.55f, margin + 3 * line, line, line, mPaint);

        float radius = 6 * mDp;
        float x = margin + radius;
        for (int role : ACCENTS) {
            use(role);
            canvas.drawCircle(x, height - 8 * mDp - radius, radius, mPaint);
            x += 2 * radius + 4 * mDp;
        }
    }

    private void use(@AttrRes int role) {
        mPaint.setColor(MaterialColors.getColor(mThemed, role, Color.TRANSPARENT));
    }
}
