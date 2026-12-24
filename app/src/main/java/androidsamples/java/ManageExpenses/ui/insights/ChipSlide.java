package androidsamples.java.ManageExpenses.ui.insights;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;

import androidsamples.java.ManageExpenses.ui.motion.Motion;

/**
 * Lets the colour of the checked chip slide from one to the other. While it does, it is drawn behind
 * the chips, and the checked one has none of its own. The chips themselves have their new state from
 * the start.
 */
final class ChipSlide extends Drawable {
    private final ChipGroup mChips;
    private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF mFrom = new RectF();
    private final RectF mNow = new RectF();
    @Nullable private Chip mChecked;
    /** The own colours of the checked chip, while it does not have them. */
    @Nullable private ColorStateList mColours;
    @Nullable private ValueAnimator mAnimator;

    ChipSlide(@NonNull ChipGroup chips) {
        mChips = chips;
        chips.setBackground(this);
        chips.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(@NonNull View v) {}

            @Override
            public void onViewDetachedFromWindow(@NonNull View v) {
                stop();
            }
        });
    }

    /** Checks a chip. The first time, or if nobody would see it, nothing slides. */
    void check(@NonNull Chip chip) {
        mChips.check(chip.getId());
        Chip before = mChecked;
        if (before == chip) return;
        boolean wasMoving = mAnimator != null;
        stop();
        mChecked = chip;
        if (before == null || !Motion.canBeSeen(mChips)) return;
        if (wasMoving) mFrom.set(mNow);
        else place(before, mFrom);
        mNow.set(mFrom);
        mColours = chip.getChipBackgroundColor();
        if (mColours == null) return;
        mPaint.setColor(mColours.getColorForState(
            new int[] {android.R.attr.state_enabled, android.R.attr.state_checked},
            mColours.getDefaultColor()));
        chip.setChipBackgroundColor(ColorStateList.valueOf(Color.TRANSPARENT));
        ValueAnimator animator = ValueAnimator.ofFloat(0, 1).setDuration(Motion.CHANGE);
        animator.setInterpolator(Motion.GLIDE);
        RectF to = new RectF();
        animator.addUpdateListener(a -> {
            float part = (float) a.getAnimatedValue();
            place(chip, to); // its width can still change, for the check mark or another text
            mNow.set(between(mFrom.left, to.left, part), between(mFrom.top, to.top, part),
                between(mFrom.right, to.right, part), between(mFrom.bottom, to.bottom, part));
            invalidateSelf();
        });
        animator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(@NonNull Animator animation) {
                if (mAnimator == animation) stop();
            }
        });
        mAnimator = animator;
        animator.start();
    }

    private void stop() {
        ValueAnimator animator = mAnimator;
        mAnimator = null;
        if (animator != null) animator.cancel();
        if (mColours != null && mChecked != null) mChecked.setChipBackgroundColor(mColours);
        mColours = null;
        invalidateSelf();
    }

    /**
     * Where the coloured part of a chip is; the rest of its height is only for the finger. Does not
     * ask for the bounds of its drawable, which are empty until the next frame after a change.
     */
    private static void place(Chip chip, RectF place) {
        float middle = (chip.getTop() + chip.getBottom()) / 2f;
        float half = chip.getChipDrawable().getIntrinsicHeight() / 2f;
        place.set(chip.getLeft(), middle - half, chip.getRight(), middle + half);
    }

    private static float between(float from, float to, float part) {
        return from + (to - from) * part;
    }

    @Override
    public void draw(@NonNull Canvas canvas) {
        if (mAnimator == null) return;
        float corner = Math.min(mNow.height() / 2,
            mChecked == null ? 0 : mChecked.getChipCornerRadius());
        canvas.drawRoundRect(mNow, corner, corner, mPaint);
    }

    @Override
    public void setAlpha(int alpha) {}

    @Override
    public void setColorFilter(@Nullable ColorFilter filter) {}

    @SuppressWarnings("deprecation") // still abstract
    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
