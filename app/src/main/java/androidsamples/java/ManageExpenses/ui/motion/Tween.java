package androidsamples.java.ManageExpenses.ui.motion;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Numbers that a view draws, such as the heights of bars, on their way from the old ones to the new:
 * <pre>
 * Tween mHeights = new Tween(this); // in the view, which is drawn again for each step
 * mHeights.to(heights);             // when they change
 * double[] now = mHeights.now();    // in onDraw
 * </pre>
 * A second change starts from where the numbers are at that moment. They never go too far. If nobody
 * would see it, or animations are off, the new numbers are there at once.
 */
public final class Tween {
    private final View mView;
    private double[] mFrom = {};
    private double[] mTo = {};
    private double[] mNow = {};
    @Nullable private ValueAnimator mAnimator;

    /** @param view draws the numbers */
    public Tween(@NonNull View view) {
        mView = view;
        view.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(@NonNull View v) {}

            @Override
            public void onViewDetachedFromWindow(@NonNull View v) {
                end();
            }
        });
    }

    /** What to draw now. Do not change it. */
    @NonNull
    public double[] now() {
        return mNow;
    }

    /** Where the numbers are going, or are. Do not change it. */
    @NonNull
    public double[] target() {
        return mTo;
    }

    public boolean isMoving() {
        return mAnimator != null;
    }

    /** Without a movement, for example because the size of the view has changed. */
    public void set(@NonNull double... numbers) {
        stop();
        mTo = numbers.clone();
        mNow = mTo;
        mView.invalidate();
    }

    /**
     * Moves to these numbers. If there are more or fewer than before, they are there at once: only the
     * view knows which belong together, so it has to {@link #set} the same ones in the new order first.
     */
    public void to(@NonNull double... numbers) {
        if (java.util.Arrays.equals(numbers, mTo)) return;
        if (numbers.length != mNow.length || !Motion.canBeSeen(mView)) {
            set(numbers);
            return;
        }
        double[] from = mNow.clone();
        stop();
        mFrom = from;
        mTo = numbers.clone();
        mNow = from;
        ValueAnimator animator = ValueAnimator.ofFloat(0, 1).setDuration(Motion.CHART);
        animator.setInterpolator(Motion.GLIDE);
        animator.addUpdateListener(a -> step((float) a.getAnimatedValue()));
        animator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(@NonNull Animator animation) {
                if (mAnimator != animation) return;
                mAnimator = null;
                mNow = mTo;
                mView.invalidate();
            }
        });
        mAnimator = animator;
        animator.start();
    }

    /** Goes to the end at once. */
    public void end() {
        if (mAnimator != null) mAnimator.end();
    }

    private void step(float part) {
        double[] now = new double[mTo.length];
        for (int i = 0; i < now.length; i++) now[i] = mFrom[i] + (mTo[i] - mFrom[i]) * part;
        mNow = now;
        mView.invalidate();
    }

    private void stop() {
        ValueAnimator animator = mAnimator;
        mAnimator = null;
        if (animator != null) animator.cancel();
    }
}
