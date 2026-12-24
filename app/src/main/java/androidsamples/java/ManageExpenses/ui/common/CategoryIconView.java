package androidsamples.java.ManageExpenses.ui.common;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.util.AttributeSet;

import androidx.annotation.ColorInt;
import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.AppCompatImageView;
import androidx.core.graphics.ColorUtils;

import com.google.android.material.R.attr;
import com.google.android.material.color.MaterialColors;

import androidsamples.java.ManageExpenses.R;

/**
 * The icon of a category in a circle of its colour. Give it a width and height of 40dp in a row;
 * the icon takes 55% of it. TalkBack skips it: the name of the category must be there as text, or
 * be set as the content description, which makes TalkBack read it.
 */
public class CategoryIconView extends AppCompatImageView {
    /** How much of the colour the circle has; the rest is the background showing through. */
    public static final float CIRCLE_LIGHT = 0.14f;
    public static final float CIRCLE_DARK = 0.18f;

    private final GradientDrawable mCircle = new GradientDrawable();
    @DrawableRes private int mIcon;
    @ColorInt private int mColour;
    private boolean mSelected;

    public CategoryIconView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        mCircle.setShape(GradientDrawable.OVAL);
        setBackground(mCircle);
        setScaleType(ScaleType.FIT_CENTER);
        if (getContentDescription() == null) {
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }
        showNotSet();
    }

    public void show(@NonNull CategoryLook.Icon icon, @NonNull CategoryLook.Colour colour) {
        mIcon = icon.drawable;
        mColour = colour.in(getContext());
        update();
    }

    /** For an expense without a category. */
    public void showNotSet() {
        mIcon = R.drawable.ic_not_set;
        mColour = MaterialColors.getColor(this, attr.colorOnSurfaceVariant);
        update();
    }

    /** For a type, which has a colour but no icon. */
    public void showType(@NonNull CategoryLook.Colour colour) {
        mIcon = R.drawable.ic_dot;
        mColour = colour.in(getContext());
        update();
    }

    /** For anything else in a list with such icons, for example a group. */
    public void showPlain(@DrawableRes int icon) {
        mIcon = icon;
        mColour = MaterialColors.getColor(this, attr.colorOnSurfaceVariant);
        update();
    }

    /** Shows a tick instead of the icon while the row is selected. */
    public void setRowSelected(boolean selected) {
        mSelected = selected;
        update();
    }

    private void update() {
        if (mSelected) {
            setImageResource(R.drawable.ic_check);
            setImageTintList(ColorStateList.valueOf(
                MaterialColors.getColor(this, attr.colorOnPrimary)));
            mCircle.setColor(MaterialColors.getColor(this, androidx.appcompat.R.attr.colorPrimary));
        } else {
            boolean light = getResources().getBoolean(R.bool.light_bars);
            setImageResource(mIcon);
            setImageTintList(ColorStateList.valueOf(mColour));
            mCircle.setColor(ColorUtils.setAlphaComponent(
                mColour, Math.round(255 * (light ? CIRCLE_LIGHT : CIRCLE_DARK))));
        }
    }

    @Override
    protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        super.onSizeChanged(width, height, oldWidth, oldHeight);
        int space = Math.round(Math.min(width, height) * 0.225f);
        setPadding(space, space, space, space);
    }
}
