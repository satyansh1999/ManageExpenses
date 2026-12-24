package androidsamples.java.ManageExpenses.ui.common;

import android.animation.TimeInterpolator;
import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;

import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.VisibleForTesting;
import androidx.appcompat.content.res.AppCompatResources;
import androidx.appcompat.graphics.drawable.DrawableWrapperCompat;

import com.google.android.material.floatingactionbutton.FloatingActionButton;

import java.util.Objects;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.ui.motion.Motion;

/**
 * Turns the + button into a tick for a moment, once something was saved. It stays the same button:
 * a tap adds, and a screen reader still calls it that. Only the icon moves, because the button
 * itself may be on its way at the same time, in {@link HideOnScrollBehavior} or above a message.
 */
public final class AddTick {
    private static final int SHOWN = 1_000;

    private final FloatingActionButton mAdd;
    private final Runnable mBack = () -> show(R.drawable.ic_add, 0.8f, 0);
    @Nullable private ValueAnimator mAnimator;

    /** Create it in {@code onViewCreated}. */
    public AddTick(@NonNull FloatingActionButton add) {
        mAdd = add;
    }

    /** @param saved how many expenses. The first ones of all get a little more */
    public void show(int saved) {
        mAdd.removeCallbacks(mBack);
        show(R.drawable.ic_check, 0.7f, -30);
        mAdd.postDelayed(mBack, SHOWN);
        // Also counts the trash: who has deleted one has seen this before.
        ExpenseRepository.getInstance().countAllExpenses(all -> {
            if (all <= saved) Sparks.around(mAdd);
        });
    }

    private void show(@DrawableRes int id, float size, float turn) {
        if (mAnimator != null) mAnimator.cancel();
        Icon icon = new Icon(Objects.requireNonNull(
            AppCompatResources.getDrawable(mAdd.getContext(), id)).mutate(), id);
        mAdd.setImageDrawable(icon);
        if (!Motion.canBeSeen(mAdd)) return;
        mAnimator = ValueAnimator.ofFloat(0, 1).setDuration(Motion.CHANGE);
        TimeInterpolator spring = Motion.SPRING;
        mAnimator.setInterpolator(spring);
        icon.place(size, turn);
        mAnimator.addUpdateListener(a -> {
            float part = (float) a.getAnimatedValue();
            icon.place(size + (1 - size) * part, turn * (1 - part));
        });
        mAnimator.start();
    }

    @VisibleForTesting
    public static boolean isShownOn(@NonNull FloatingActionButton add) {
        return add.getDrawable() instanceof Icon
            && ((Icon) add.getDrawable()).id == R.drawable.ic_check;
    }

    /** An icon that is smaller or larger for a while, and turned. */
    private static final class Icon extends DrawableWrapperCompat {
        final int id;
        private float mSize = 1;
        private float mTurn;

        Icon(Drawable icon, int id) {
            super(icon);
            this.id = id;
        }

        void place(float size, float turn) {
            mSize = size;
            mTurn = turn;
            invalidateSelf();
        }

        @Override
        public void draw(@NonNull Canvas canvas) {
            Rect place = getBounds();
            canvas.save();
            canvas.rotate(mTurn, place.exactCenterX(), place.exactCenterY());
            canvas.scale(mSize, mSize, place.exactCenterX(), place.exactCenterY());
            super.draw(canvas);
            canvas.restore();
        }
    }
}
