package androidsamples.java.ManageExpenses.ui.common;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.VisibleForTesting;

import androidsamples.java.ManageExpenses.ui.motion.Motion;

/** Coloured dots that fly from a button in all directions, once, for a rare moment. */
final class Sparks extends Drawable {
    private static final int MILLIS = 700;
    private static final int COUNT = 14;
    /** From the middle of the button, in dp. */
    private static final int NEAR = 28;
    private static final int FAR = 96;
    private static final int RADIUS = 5;

    private static int sShown;

    private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final View mButton;
    private final int[] mColours;
    private final float mDensity;
    private float mPart;

    private Sparks(View button) {
        mButton = button;
        mDensity = button.getResources().getDisplayMetrics().density;
        CategoryLook.Colour[] colours = CategoryLook.Colour.values();
        mColours = new int[COUNT];
        for (int i = 0; i < COUNT; i++) {
            mColours[i] = colours[i % colours.length].in(button.getContext());
        }
    }

    /** Does nothing if nobody would see it. */
    static void around(@NonNull View button) {
        if (!Motion.canBeSeen(button)) return;
        ViewGroup parent = (ViewGroup) button.getParent();
        Sparks sparks = new Sparks(button);
        sparks.setBounds(0, 0, parent.getWidth(), parent.getHeight());
        parent.getOverlay().add(sparks);
        sShown++;
        ValueAnimator animator = ValueAnimator.ofFloat(0, 1).setDuration(MILLIS);
        animator.setInterpolator(Motion.GLIDE);
        animator.addUpdateListener(a -> {
            sparks.mPart = (float) a.getAnimatedValue();
            sparks.invalidateSelf();
        });
        animator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(@NonNull Animator animation) {
                parent.getOverlay().remove(sparks);
                sShown--;
            }
        });
        animator.start();
    }

    @VisibleForTesting
    static boolean areShown() {
        return sShown > 0;
    }

    @Override
    public void draw(@NonNull Canvas canvas) {
        float x = mButton.getX() + mButton.getWidth() / 2f;
        float y = mButton.getY() + mButton.getHeight() / 2f;
        for (int i = 0; i < COUNT; i++) {
            double angle = 2 * Math.PI * i / COUNT;
            // Every other one stays closer, so that they are no ring.
            float far = i % 2 == 0 ? FAR : 0.7f * FAR;
            float distance = (NEAR + (far - NEAR) * mPart) * mDensity;
            mPaint.setColor(mColours[i]);
            mPaint.setAlpha(Math.round(255 * Math.min(1, 2 * (1 - mPart))));
            canvas.drawCircle(x + (float) Math.cos(angle) * distance,
                y + (float) Math.sin(angle) * distance,
                RADIUS * mDensity * (1 - mPart / 2), mPaint);
        }
    }

    @Override
    public void setAlpha(int alpha) {}

    @Override
    public void setColorFilter(@Nullable ColorFilter filter) {}

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
