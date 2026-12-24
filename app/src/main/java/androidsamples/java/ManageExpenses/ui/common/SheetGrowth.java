package androidsamples.java.ManageExpenses.ui.common;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.view.Window;
import android.view.animation.LinearInterpolator;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.OneShotPreDrawListener;
import androidx.core.view.ViewCompat;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.android.material.shape.MaterialShapeDrawable;

import java.util.Objects;

import androidsamples.java.ManageExpenses.ui.motion.Motion;

/**
 * Lets a sheet grow out of the button that has opened it, and shrink back into it. Only the outline
 * of the sheet moves: everything in it has its place from the start, so typing need not wait.
 *
 * <p>What shrinks is a picture on the screen below. The sheet itself is gone by then, and nobody has
 * to wait for the end either.
 */
final class SheetGrowth {
    /** How much of the way the sheet still has the colour of the button. */
    private static final float COLOURED = 0.6f;
    /** In dp, how far what is in the sheet comes up. */
    private static final int RISE = 14;

    private final Window mWindow;
    private final View mSheet;
    /** With which the window comes and goes if the sheet does not grow. */
    private final int mUsualAnimation;
    /** From 0, the button, to 1, the whole sheet. */
    private float mPart = 1;
    @Nullable private ValueAnimator mGrowing;

    /** @param dialog must have its view already */
    SheetGrowth(@NonNull BottomSheetDialog dialog) {
        mWindow = Objects.requireNonNull(dialog.getWindow());
        mSheet = Objects.requireNonNull(
            dialog.findViewById(com.google.android.material.R.id.design_bottom_sheet));
        mUsualAnimation = mWindow.getAttributes().windowAnimations;
    }

    /** Call this right before the dialog is shown. */
    void grow(@NonNull View button, @NonNull View content) {
        if (!Motion.canBeSeen(button)) return;
        mWindow.setWindowAnimations(0);
        mPart = 0;
        ViewOutlineProvider usualOutline = mSheet.getOutlineProvider();
        boolean usuallyClips = mSheet.getClipToOutline();
        mSheet.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                RectF now = between(placeIn(button, view), whole(view), mPart);
                Rect place = new Rect();
                now.round(place);
                outline.setRoundRect(place, radius(button));
            }
        });
        mSheet.setClipToOutline(true);
        ColorDrawable colour = new ColorDrawable(colourOf(button));
        mSheet.getOverlay().add(colour);

        ValueAnimator animator = ValueAnimator.ofFloat(0, 1).setDuration(Motion.SCREEN);
        animator.setInterpolator(new LinearInterpolator()); // two others below
        float rise = RISE * mSheet.getResources().getDisplayMetrics().density;
        content.setTranslationY(rise);
        animator.addUpdateListener(a -> {
            float time = a.getAnimatedFraction();
            mPart = Motion.GLIDE.getInterpolation(time);
            colour.setBounds(0, 0, mSheet.getWidth(), mSheet.getHeight());
            colour.setAlpha(Math.round(255 * Math.max(0, 1 - mPart / COLOURED)));
            content.setTranslationY(rise * (1 - Motion.SPRING.getInterpolation(time)));
            mSheet.invalidateOutline();
        });
        animator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(@NonNull Animator animation) {
                mGrowing = null;
                mPart = 1;
                mSheet.getOverlay().remove(colour);
                mSheet.setClipToOutline(usuallyClips);
                mSheet.setOutlineProvider(usualOutline);
                content.setTranslationY(0);
                mWindow.setWindowAnimations(mUsualAnimation);
            }
        });
        mGrowing = animator;
        // Not before the sheet has been laid out, which takes a while and would swallow the start.
        OneShotPreDrawListener.add(mSheet, () -> {
            colour.setBounds(0, 0, mSheet.getWidth(), mSheet.getHeight());
            if (mGrowing == animator) animator.start(); // or it has been closed already
        });
    }

    /**
     * Call this right before the dialog closes. Also while the sheet is still growing: it then goes back
     * from where it is.
     */
    void shrink(@NonNull View button) {
        View screen = button.getRootView().findViewById(android.R.id.content);
        if (screen == null || !Motion.canBeSeen(button) || mSheet.getWidth() == 0
            || mSheet.getHeight() == 0) return;
        float from = mPart;
        RectF sheet = placeIn(mSheet, screen);
        Bitmap look = Bitmap.createBitmap(
            mSheet.getWidth(), mSheet.getHeight(), Bitmap.Config.ARGB_8888);
        mSheet.draw(new Canvas(look));
        if (mGrowing != null) mGrowing.end();
        mWindow.setWindowAnimations(0);

        Picture picture = new Picture(look, sheet, screen, button, from);
        picture.setBounds(0, 0, screen.getWidth(), screen.getHeight());
        // Not on the outermost view: the app lock covers this one, and all that is in it.
        screen.getOverlay().add(picture);
        ValueAnimator animator = ValueAnimator.ofFloat(0, 1).setDuration(Motion.CHANGE);
        animator.setInterpolator(new LinearInterpolator()); // another one in the picture
        animator.addUpdateListener(a -> picture.setTime(a.getAnimatedFraction()));
        animator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(@NonNull Animator animation) {
                screen.getOverlay().remove(picture);
            }
        });
        animator.start();
    }

    /** The sheet, with more below it, so that only its upper corners are round. */
    private RectF whole(View sheet) {
        return new RectF(0, 0, sheet.getWidth(), sheet.getHeight() + cornerOf(sheet));
    }

    private float radius(View button) {
        return cornerOf(button) + (cornerOf(mSheet) - cornerOf(button)) * mPart;
    }

    private static float cornerOf(View view) {
        if (view instanceof FloatingActionButton) {
            return Objects.requireNonNull(((FloatingActionButton) view).getShapeAppearanceModel())
                .getTopLeftCornerSize()
                .getCornerSize(new RectF(0, 0, view.getWidth(), view.getHeight()));
        }
        return view.getBackground() instanceof MaterialShapeDrawable
            ? ((MaterialShapeDrawable) view.getBackground()).getTopLeftCornerResolvedSize() : 0;
    }

    private static int colourOf(View button) {
        ColorStateList tint = ViewCompat.getBackgroundTintList(button);
        int usual = MaterialColors.getColor(
            button, com.google.android.material.R.attr.colorPrimaryContainer);
        // The default of the list is the colour of a disabled button.
        return tint == null ? usual : tint.getColorForState(button.getDrawableState(), usual);
    }

    /** Where a view is, seen from another one, which may be in another window. */
    private static RectF placeIn(View view, View other) {
        int[] place = new int[2];
        int[] origin = new int[2];
        view.getLocationOnScreen(place);
        other.getLocationOnScreen(origin);
        float left = place[0] - origin[0];
        float top = place[1] - origin[1];
        return new RectF(left, top, left + view.getWidth(), top + view.getHeight());
    }

    private static RectF between(RectF from, RectF to, float part) {
        return new RectF(from.left + (to.left - from.left) * part,
            from.top + (to.top - from.top) * part,
            from.right + (to.right - from.right) * part,
            from.bottom + (to.bottom - from.bottom) * part);
    }

    /** What the sheet looked like, on its way into the button. */
    private static final class Picture extends Drawable {
        private final Bitmap mLook;
        private final RectF mSheet;
        private final View mScreen;
        /** Moves itself, for example when the keyboard goes and the tabs come back. */
        private final View mButton;
        private final float mFrom;
        private final float mCorner;
        private final int mColour;
        private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Path mShape = new Path();
        private float mTime;

        Picture(Bitmap look, RectF sheet, View screen, View button, float from) {
            mLook = look;
            mSheet = sheet;
            mScreen = screen;
            mButton = button;
            mFrom = from;
            mCorner = cornerOf(button);
            mColour = colourOf(button);
        }

        void setTime(float time) {
            mTime = time;
            invalidateSelf();
        }

        @Override
        public void draw(@NonNull Canvas canvas) {
            float part = mFrom * (1 - Motion.GLIDE.getInterpolation(mTime));
            RectF now = between(placeIn(mButton, mScreen), mSheet, part);
            // Lets the button itself appear in the end.
            float seen = Math.min(1, (1 - mTime) * 3);
            mShape.rewind();
            mShape.addRoundRect(now, mCorner, mCorner, Path.Direction.CW);
            int all = canvas.save();
            canvas.clipPath(mShape);
            mPaint.setColor(mColour);
            mPaint.setAlpha(Math.round(255 * seen * Math.min(1, (1 - part) / (1 - COLOURED))));
            int colour = mPaint.getColor();
            mPaint.setAlpha(Math.round(255 * seen));
            canvas.drawBitmap(mLook, mSheet.left, mSheet.top, mPaint);
            mPaint.setColor(colour);
            canvas.drawRect(now, mPaint);
            canvas.restoreToCount(all);
        }

        @Override
        public void setAlpha(int alpha) {}

        @Override
        public void setColorFilter(@Nullable ColorFilter filter) {}

        @SuppressWarnings("deprecation") // must be there for old versions of Android
        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }
}
