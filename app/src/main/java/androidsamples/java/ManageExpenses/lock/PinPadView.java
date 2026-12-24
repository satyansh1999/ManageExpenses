package androidsamples.java.ManageExpenses.lock;

import android.animation.ObjectAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.os.Bundle;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.SoundEffectConstants;
import android.view.View;
import android.widget.Button;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.ColorUtils;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat;
import androidx.customview.widget.ExploreByTouchHelper;

import com.google.android.material.color.MaterialColors;

import java.util.List;

import androidsamples.java.ManageExpenses.R;

/**
 * The keypad for the PIN: the digits 1 to 6 and a check key. It only reports the keys; the screen
 * keeps the digits in a {@link PinBuffer}.
 *
 * <p>On the lock screen the keys are invisible zones, and the same zones with outlines teach their
 * positions. In the app the keypad is visible, with a dot for each digit and a key to delete one.
 *
 * <p>TalkBack finds the keys as buttons in every mode, also the hidden ones: otherwise blind users
 * could not unlock the app. Where the zones are is no secret, the setup shows them.
 */
public class PinPadView extends View {
    /** Draws nothing. */
    static final int MODE_HIDDEN = 0;
    /** The hidden zones with outlines, for black backgrounds. */
    static final int MODE_OUTLINED = 1;
    static final int MODE_VISIBLE = 2;

    /** How long the check key must be held for {@link Listener#onCheckHeld()}. */
    public static final long HOLD_MS = 2000;

    interface Listener {
        /** '1' to '6'. */
        void onDigit(char digit);

    /** Only in {@link #MODE_VISIBLE}. */
        default void onBackspace() {}

    void onCheck();

    /** Replaces {@link #onCheck()} if the key was held. */
        default void onCheckHeld() {}
    }

    private static final int KEY_NONE = -1;
    /** The keys 0 to 5 are the digits 1 to 6. */
    private static final int DIGIT_KEYS = 6;
    private static final int KEY_CHECK = 6;
    private static final int KEY_BACKSPACE = 7;
    private static final int KEY_COUNT = 8;

    /**
     * The hidden zones: left, top, right and bottom as parts of the width and height. Taps between
     * them do nothing.
     */
    static final float[][] ZONES = {
        {0f, 0f, .3f, .3f},      // 1 top-left
        {.7f, 0f, 1f, .3f},      // 2 top-right
        {0f, .35f, .3f, .65f},   // 3 middle-left
        {.7f, .35f, 1f, .65f},   // 4 middle-right
        {0f, .7f, .3f, 1f},      // 5 bottom-left
        {.7f, .7f, 1f, 1f},      // 6 bottom-right
        {.4f, 0f, .6f, 1f},      // check strip
    };

    private int mMode = MODE_HIDDEN;
    private boolean mInteractive = true;
    @Nullable private Listener mListener;
    private int mFilledCount;

    private final RectF[] mKeyRects = new RectF[KEY_COUNT];
    private int mPressedKey = KEY_NONE;
    private boolean mHoldFired;
    private final Runnable mHoldRunnable = this::onHoldTimeout;

    private final Paint mFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path mPath = new Path();
    private final float mDp;
    private final float mMaxKeySize;

    private final PadAccessibilityHelper mA11yHelper;

    public PinPadView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        mDp = getResources().getDisplayMetrics().density;
        mMaxKeySize = getResources().getDimension(R.dimen.pin_pad_key_size);
        for (int i = 0; i < KEY_COUNT; i++) mKeyRects[i] = new RectF();
        mStrokePaint.setStyle(Paint.Style.STROKE);
        mStrokePaint.setStrokeCap(Paint.Cap.ROUND);
        mStrokePaint.setStrokeJoin(Paint.Join.ROUND);
        mTextPaint.setTextAlign(Paint.Align.CENTER);
        setClickable(true);
        setFocusable(true);
        mA11yHelper = new PadAccessibilityHelper();
        ViewCompat.setAccessibilityDelegate(this, mA11yHelper);
    }

    /** @param mode one of the MODE constants */
    void setMode(int mode) {
        mMode = mode;
        requestLayout();
        computeKeyRects(getWidth(), getHeight());
        invalidate();
        mA11yHelper.invalidateRoot();
    }

    /** @param interactive false makes it a mere picture, which needs a content description */
    void setInteractive(boolean interactive) {
        mInteractive = interactive;
        setClickable(interactive);
        setFocusable(interactive);
    }

    void setListener(@Nullable Listener listener) {
        mListener = listener;
    }

    /** The number of dots. */
    void setFilledCount(int count) {
        if (count != mFilledCount) {
            mFilledCount = count;
            invalidate();
            mA11yHelper.invalidateVirtualView(KEY_BACKSPACE);
        }
    }

    @Override
    public void setEnabled(boolean enabled) {
        super.setEnabled(enabled);
        if (!enabled) cancelPress();
        if (mMode == MODE_VISIBLE) setAlpha(enabled ? 1f : 0.38f);
    }

    /** For a wrong PIN. */
    void shake() {
        ObjectAnimator.ofFloat(this, TRANSLATION_X, 0, 12 * mDp, -12 * mDp, 6 * mDp, 0)
            .setDuration(230).start();
    }

    private float visibleKeySize(int w, int h) {
        float dotsHeight = 48 * mDp;
        float byHeight = (h - dotsHeight - 2 * 12 * mDp) / 3f;
        float byWidth = (w - 2 * 24 * mDp) / 3f;
        return Math.max(48 * mDp, Math.min(mMaxKeySize, Math.min(byHeight, byWidth)));
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        if (mMode == MODE_VISIBLE) {
            int desiredW = (int) (3 * mMaxKeySize + 2 * 24 * mDp + 32 * mDp);
            int desiredH = (int) (48 * mDp + 3 * mMaxKeySize + 2 * 12 * mDp + 16 * mDp);
            setMeasuredDimension(resolveSize(desiredW, widthMeasureSpec),
                resolveSize(desiredH, heightMeasureSpec));
        } else {
            super.onMeasure(widthMeasureSpec, heightMeasureSpec);
        }
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        computeKeyRects(w, h);
    }

    private void computeKeyRects(int w, int h) {
        if (mMode != MODE_VISIBLE) {
            for (int i = 0; i <= KEY_CHECK; i++) {
                float[] z = ZONES[i];
                mKeyRects[i].set(z[0] * w, z[1] * h, z[2] * w, z[3] * h);
            }
            mKeyRects[KEY_BACKSPACE].setEmpty();
            return;
        }
        float dotsHeight = 48 * mDp;
        float key = visibleKeySize(w, h);
        float colGap = 24 * mDp;
        float rowGap = 12 * mDp;
        float gridW = 3 * key + 2 * colGap;
        float gridH = 3 * key + 2 * rowGap;
        float left = (w - gridW) / 2f;
        float top = dotsHeight + Math.max(0, (h - dotsHeight - gridH) / 2f);
        for (int row = 0; row < 3; row++) {
            float y = top + row * (key + rowGap);
            mKeyRects[row * 2].set(left, y, left + key, y + key); // 1, 3, 5
            float rx = left + 2 * (key + colGap);
            mKeyRects[row * 2 + 1].set(rx, y, rx + key, y + key); // 2, 4, 6
        }
        float cx = left + key + colGap;
        mKeyRects[KEY_CHECK].set(cx, top, cx + key, top + gridH);
        float bs = 48 * mDp;
        float bcx = left + 2 * (key + colGap) + key / 2f;
        float bcy = dotsHeight / 2f;
        mKeyRects[KEY_BACKSPACE].set(bcx - bs / 2, bcy - bs / 2, bcx + bs / 2, bcy + bs / 2);
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        if (mMode == MODE_OUTLINED) {
            drawOutlined(canvas);
        } else if (mMode == MODE_VISIBLE) {
            drawVisible(canvas);
        }
    }

    /** White on black in every theme, because it is a picture of the lock screen. */
    private void drawOutlined(Canvas canvas) {
        float inset = 3 * mDp;
        float radius = 12 * mDp;
        mStrokePaint.setStrokeWidth(1.5f * mDp);
        mStrokePaint.setColor(Color.argb(110, 255, 255, 255));
        mTextPaint.setColor(Color.argb(150, 255, 255, 255));
        float zoneSize = Math.min(mKeyRects[0].height(), mKeyRects[0].width());
        mTextPaint.setTextSize(Math.max(12 * mDp, zoneSize * 0.25f));
        RectF r = new RectF();
        for (int i = 0; i <= KEY_CHECK; i++) {
            r.set(mKeyRects[i]);
            r.inset(inset, inset);
            if (i == mPressedKey) {
                mFillPaint.setColor(Color.argb(60, 255, 255, 255));
                canvas.drawRoundRect(r, radius, radius, mFillPaint);
            }
            canvas.drawRoundRect(r, radius, radius, mStrokePaint);
            if (i < DIGIT_KEYS) {
                drawDigit(canvas, i, r);
            } else {
                mStrokePaint.setColor(Color.argb(150, 255, 255, 255));
                drawCheckGlyph(canvas, r.centerX(), r.centerY(),
                    Math.min(r.width() * 0.5f, 20 * mDp));
                mStrokePaint.setColor(Color.argb(110, 255, 255, 255));
            }
        }
    }

    private void drawVisible(Canvas canvas) {
        int keyColor = MaterialColors.getColor(this,
            com.google.android.material.R.attr.colorSurfaceContainerHighest, Color.LTGRAY);
        int onSurface = MaterialColors.getColor(this,
            com.google.android.material.R.attr.colorOnSurface, Color.BLACK);
        int onSurfaceVariant = MaterialColors.getColor(this,
            com.google.android.material.R.attr.colorOnSurfaceVariant, Color.DKGRAY);
        int primary = MaterialColors.getColor(this,
            androidx.appcompat.R.attr.colorPrimary, Color.DKGRAY);
        int onPrimary = MaterialColors.getColor(this,
            com.google.android.material.R.attr.colorOnPrimary, Color.WHITE);
        if (ColorUtils.calculateContrast(onPrimary, primary) < 3) {
            // Not readable in this theme.
            onPrimary = MaterialColors.isColorLight(primary) ? Color.BLACK : Color.WHITE;
        }
        int pressedOverlay = MaterialColors.compositeARGBWithAlpha(onSurface, 31); // ~12%

    mTextPaint.setColor(onSurface);
        float textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 28,
            getResources().getDisplayMetrics());
        mTextPaint.setTextSize(Math.min(textSize, mKeyRects[0].height() * 0.45f));
        for (int i = 0; i < DIGIT_KEYS; i++) {
            RectF r = mKeyRects[i];
            float radius = r.width() / 2f;
            mFillPaint.setColor(keyColor);
            canvas.drawCircle(r.centerX(), r.centerY(), radius, mFillPaint);
            if (i == mPressedKey) {
                mFillPaint.setColor(pressedOverlay);
                canvas.drawCircle(r.centerX(), r.centerY(), radius, mFillPaint);
            }
            drawDigit(canvas, i, r);
        }

    // The check key is as tall as the strip of the lock screen.
        RectF c = mKeyRects[KEY_CHECK];
        float pillRadius = c.width() / 2f;
        mFillPaint.setColor(primary);
        canvas.drawRoundRect(c, pillRadius, pillRadius, mFillPaint);
        if (mPressedKey == KEY_CHECK) {
            mFillPaint.setColor(MaterialColors.compositeARGBWithAlpha(onPrimary, 41));
            canvas.drawRoundRect(c, pillRadius, pillRadius, mFillPaint);
        }
        mStrokePaint.setColor(onPrimary);
        mStrokePaint.setStrokeWidth(3 * mDp);
        drawCheckGlyph(canvas, c.centerX(), c.centerY(), Math.min(c.width() * 0.4f, 28 * mDp));

    float dotR = 5 * mDp;
        float spacing = 18 * mDp;
        int dots = Math.min(mFilledCount, PinRules.MAX_LENGTH);
        float startX = getWidth() / 2f - (dots - 1) * spacing / 2f;
        float dotY = 24 * mDp;
        mFillPaint.setColor(primary);
        for (int i = 0; i < dots; i++) {
            canvas.drawCircle(startX + i * spacing, dotY, dotR, mFillPaint);
        }

    RectF b = mKeyRects[KEY_BACKSPACE];
        if (mPressedKey == KEY_BACKSPACE) {
            mFillPaint.setColor(pressedOverlay);
            canvas.drawCircle(b.centerX(), b.centerY(), b.width() / 2f, mFillPaint);
        }
        mStrokePaint.setColor(mFilledCount > 0
            ? onSurfaceVariant : MaterialColors.compositeARGBWithAlpha(onSurfaceVariant, 97));
        mStrokePaint.setStrokeWidth(2 * mDp);
        drawBackspaceGlyph(canvas, b.centerX(), b.centerY());
    }

    private final Rect mTextBounds = new Rect();

    private void drawDigit(Canvas canvas, int key, RectF where) {
        String digit = String.valueOf((char) ('1' + key));
        mTextPaint.getTextBounds(digit, 0, 1, mTextBounds);
        canvas.drawText(digit, where.centerX(), where.centerY() + mTextBounds.height() / 2f,
            mTextPaint);
    }

    private void drawCheckGlyph(Canvas canvas, float cx, float cy, float size) {
        mPath.reset();
        mPath.moveTo(cx - size * 0.45f, cy);
        mPath.lineTo(cx - size * 0.12f, cy + size * 0.32f);
        mPath.lineTo(cx + size * 0.45f, cy - size * 0.3f);
        canvas.drawPath(mPath, mStrokePaint);
    }

    private void drawBackspaceGlyph(Canvas canvas, float cx, float cy) {
        float u = mDp;
        mPath.reset();
        mPath.moveTo(cx - 12 * u, cy);
        mPath.lineTo(cx - 5 * u, cy - 8 * u);
        mPath.lineTo(cx + 11 * u, cy - 8 * u);
        mPath.lineTo(cx + 11 * u, cy + 8 * u);
        mPath.lineTo(cx - 5 * u, cy + 8 * u);
        mPath.close();
        mPath.moveTo(cx - 1 * u, cy - 4 * u);
        mPath.lineTo(cx + 7 * u, cy + 4 * u);
        mPath.moveTo(cx - 1 * u, cy + 4 * u);
        mPath.lineTo(cx + 7 * u, cy - 4 * u);
        canvas.drawPath(mPath, mStrokePaint);
    }

    private int keyAt(float x, float y) {
        int last = mMode == MODE_VISIBLE ? KEY_BACKSPACE : KEY_CHECK;
        for (int i = 0; i <= last; i++) {
            if (mKeyRects[i].contains(x, y)) return i;
        }
        return KEY_NONE;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (!mInteractive || !isEnabled()) return false;
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                mPressedKey = keyAt(event.getX(), event.getY());
                mHoldFired = false;
                if (mPressedKey == KEY_CHECK) {
                    postDelayed(mHoldRunnable, HOLD_MS);
                }
                if (mMode != MODE_HIDDEN) invalidate();
                return true;
            case MotionEvent.ACTION_MOVE:
                if (mPressedKey != KEY_NONE && keyAt(event.getX(), event.getY()) != mPressedKey) {
                    cancelPress(); // the finger left the key
                }
                return true;
            case MotionEvent.ACTION_UP:
                removeCallbacks(mHoldRunnable);
                int key = mPressedKey;
                boolean held = mHoldFired;
                mPressedKey = KEY_NONE;
                if (mMode != MODE_HIDDEN) invalidate();
                if (key != KEY_NONE && !held) {
                    performClick();
                    dispatchKey(key);
                }
                return true;
            case MotionEvent.ACTION_CANCEL:
                cancelPress();
                return true;
            default:
                return true;
        }
    }

    /** Only here because lint expects it next to onTouchEvent, which finds the key. */
    @Override
    public boolean performClick() {
        return super.performClick();
    }

    private void cancelPress() {
        removeCallbacks(mHoldRunnable);
        if (mPressedKey != KEY_NONE) {
            mPressedKey = KEY_NONE;
            if (mMode != MODE_HIDDEN) invalidate();
        }
    }

    private void onHoldTimeout() {
        if (mPressedKey == KEY_CHECK) {
            mHoldFired = true;
            if (mListener != null) mListener.onCheckHeld();
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        cancelPress();
        super.onDetachedFromWindow();
    }

    /** For a real keyboard. */
    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (mInteractive && isEnabled()) {
            if (keyCode >= KeyEvent.KEYCODE_1 && keyCode <= KeyEvent.KEYCODE_6) {
                dispatchKey(keyCode - KeyEvent.KEYCODE_1);
                return true;
            } else if (keyCode == KeyEvent.KEYCODE_ENTER
                || keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER) {
                dispatchKey(KEY_CHECK);
                return true;
            } else if (keyCode == KeyEvent.KEYCODE_DEL && mMode == MODE_VISIBLE) {
                dispatchKey(KEY_BACKSPACE);
                return true;
            }
        }
        return super.onKeyDown(keyCode, event);
    }

    private void dispatchKey(int key) {
        if (mMode == MODE_VISIBLE) {
            performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
        }
        playSoundEffect(SoundEffectConstants.CLICK);
        if (mListener == null) return;
        if (key < DIGIT_KEYS) {
            mListener.onDigit((char) ('1' + key));
        } else if (key == KEY_CHECK) {
            mListener.onCheck();
        } else if (key == KEY_BACKSPACE) {
            mListener.onBackspace();
        }
    }

    @Override
    protected boolean dispatchHoverEvent(MotionEvent event) {
        return mA11yHelper.dispatchHoverEvent(event) || super.dispatchHoverEvent(event);
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        return mA11yHelper.dispatchKeyEvent(event) || super.dispatchKeyEvent(event);
    }

    @Override
    protected void onFocusChanged(boolean gainFocus, int direction, @Nullable Rect previous) {
        super.onFocusChanged(gainFocus, direction, previous);
        mA11yHelper.onFocusChanged(gainFocus, direction, previous);
    }

    /** Presents the keys as buttons to TalkBack. */
    private final class PadAccessibilityHelper extends ExploreByTouchHelper {
        PadAccessibilityHelper() {
            super(PinPadView.this);
        }

    @Override
        protected int getVirtualViewAt(float x, float y) {
            if (!mInteractive) return INVALID_ID;
            int key = keyAt(x, y);
            return key == KEY_NONE ? INVALID_ID : key;
        }

    @Override
        protected void getVisibleVirtualViews(List<Integer> virtualViewIds) {
            if (!mInteractive) return;
            int last = mMode == MODE_VISIBLE ? KEY_BACKSPACE : KEY_CHECK;
            for (int i = 0; i <= last; i++) virtualViewIds.add(i);
        }

    @Override
        protected void onPopulateNodeForVirtualView(int id,
                                                    @NonNull AccessibilityNodeInfoCompat node) {
            if (id < DIGIT_KEYS) {
                node.setContentDescription(String.valueOf((char) ('1' + id)));
            } else if (id == KEY_CHECK) {
                node.setContentDescription(getContext().getString(R.string.security_pad_check));
                node.setLongClickable(true);
                node.addAction(AccessibilityNodeInfoCompat.ACTION_LONG_CLICK);
            } else {
                node.setContentDescription(getContext().getString(R.string.security_pad_backspace));
                node.setEnabled(mFilledCount > 0);
            }
            node.setClassName(Button.class.getName());
            node.setClickable(true);
            node.addAction(AccessibilityNodeInfoCompat.ACTION_CLICK);
            Rect bounds = new Rect();
            mKeyRects[id].roundOut(bounds);
            if (bounds.isEmpty()) bounds.set(0, 0, 1, 1);
            node.setBoundsInParent(bounds);
        }

    @Override
        protected boolean onPerformActionForVirtualView(int id, int action,
                                                        @Nullable Bundle arguments) {
            if (!mInteractive || !isEnabled()) return false;
            if (action == AccessibilityNodeInfoCompat.ACTION_CLICK) {
                dispatchKey(id);
                return true;
            }
            if (action == AccessibilityNodeInfoCompat.ACTION_LONG_CLICK && id == KEY_CHECK) {
                if (mListener != null) mListener.onCheckHeld();
                return true;
            }
            return false;
        }
    }
}
