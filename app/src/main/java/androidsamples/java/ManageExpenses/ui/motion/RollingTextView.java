package androidsamples.java.ManageExpenses.ui.motion;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.text.Layout;
import android.text.TextPaint;
import android.util.AttributeSet;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.AppCompatTextView;

/**
 * An amount on one line of which only the digits that change roll: up for more, down for less. The
 * text itself is the new one from the start, for the screen reader and for whoever asks.
 */
public class RollingTextView extends AppCompatTextView {
    private String mOld = "";
    private boolean mUp;
    private float mPart = 1;
    @Nullable private ValueAnimator mAnimator;

    public RollingTextView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
    }

    /**
     * Shows another amount.
     *
     * @param up whether it is more than before
     */
    public void roll(@NonNull String text, boolean up) {
        String old = getText().toString();
        if (old.equals(text)) return; // one that is still rolling goes on
        stop();
        setText(text);
        if (old.isEmpty() || !Motion.canBeSeen(this)) return;
        mOld = old;
        mUp = up;
        mPart = 0;
        ValueAnimator animator = ValueAnimator.ofFloat(0, 1).setDuration(Motion.CHANGE);
        animator.setInterpolator(Motion.GLIDE);
        animator.addUpdateListener(a -> {
            mPart = (float) a.getAnimatedValue();
            invalidate();
        });
        animator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(@NonNull Animator animation) {
                if (mAnimator != animation) return;
                mAnimator = null;
                mPart = 1;
                invalidate();
            }
        });
        mAnimator = animator;
        animator.start();
    }

    public boolean isRolling() {
        return mAnimator != null;
    }

    private void stop() {
        ValueAnimator animator = mAnimator;
        mAnimator = null;
        mPart = 1;
        if (animator != null) animator.cancel();
    }

    @Override
    protected void onDetachedFromWindow() {
        stop();
        super.onDetachedFromWindow();
    }

    /** The characters belong together by their place from the end: a digit more is a digit at the front. */
    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        Layout layout = getLayout();
        if (mPart >= 1 || layout == null || layout.getLineCount() != 1) {
            super.onDraw(canvas);
            return;
        }
        String text = getText().toString();
        TextPaint paint = getPaint();
        paint.setColor(getCurrentTextColor());
        int alpha = paint.getAlpha();
        float top = getTotalPaddingTop();
        float height = layout.getHeight();
        float line = top + layout.getLineBaseline(0);
        float left = getTotalPaddingLeft() - getScrollX() + layout.getLineLeft(0);
        // The old text stood at the same side, or also in the middle.
        float free = layout.getWidth() - layout.getLineWidth(0);
        float before = free >= 1 ? layout.getLineLeft(0) / free
            : layout.getParagraphDirection(0) == Layout.DIR_RIGHT_TO_LEFT ? 1 : 0;
        float oldLeft = left + (paint.measureText(text) - paint.measureText(mOld)) * before;
        float shift = mUp ? height : -height;
        canvas.save();
        canvas.clipRect(0, top, getWidth(), top + height);
        for (int back = 1; back <= Math.max(text.length(), mOld.length()); back++) {
            int now = text.length() - back;
            int old = mOld.length() - back;
            float to = left + paint.measureText(text, 0, Math.max(0, now));
            float from = oldLeft + paint.measureText(mOld, 0, Math.max(0, old));
            float x = now < 0 ? from : old < 0 ? to : from + (to - from) * mPart;
            if (now >= 0 && old >= 0 && text.charAt(now) == mOld.charAt(old)) {
                canvas.drawText(text, now, now + 1, x, line, paint);
                continue;
            }
            if (old >= 0) {
                paint.setAlpha(Math.round(alpha * (1 - mPart)));
                canvas.drawText(mOld, old, old + 1, x, line - shift * mPart, paint);
            }
            if (now >= 0) {
                paint.setAlpha(Math.round(alpha * mPart));
                canvas.drawText(text, now, now + 1, x, line + shift * (1 - mPart), paint);
            }
            paint.setAlpha(alpha);
        }
        canvas.restore();
    }
}
