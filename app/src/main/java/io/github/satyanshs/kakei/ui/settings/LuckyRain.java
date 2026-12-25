package io.github.satyanshs.kakei.ui.settings;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.LinearInterpolator;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.Random;

import io.github.satyanshs.kakei.R;
import io.github.satyanshs.kakei.logic.money.AppCurrency;
import io.github.satyanshs.kakei.logic.money.Currencies;
import io.github.satyanshs.kakei.ui.common.Ui;
import io.github.satyanshs.kakei.ui.motion.Motion;

/**
 * A small surprise: after some quick taps on the version, coins and hearts fall over the screen and a
 * kind note appears. Without animations there is only the note.
 */
final class LuckyRain extends Drawable {
    static final int TAPS = 7;
    /** Between two taps. After a longer pause the count starts again. */
    private static final int MAX_PAUSE = 1_000;
    private static final int MILLIS = 3_500;
    /** Longer than the rain, to read it in peace. */
    private static final int NOTE_MILLIS = 10_000;
    private static final int COUNT = 36;
    private static final int GOLD = 0xFFFFC93C;
    private static final int DARK_GOLD = 0xFFB97A00;
    private static final int ROSE = 0xFFFF5C7A;

    /** One coin or heart. The numbers are parts of the width, the height or the time. */
    private static final class Drop {
        final float x;
        final float start;
        final float duration;
        final float sway;
        final float radius;
        final boolean isHeart;

        Drop(Random random, int number) {
            x = random.nextFloat();
            start = 0.45f * random.nextFloat();
            duration = 0.4f + 0.15f * random.nextFloat();
            sway = 0.04f * (random.nextFloat() - 0.5f);
            radius = 10 + 7 * random.nextFloat(); // dp
            isHeart = number % 3 == 0;
        }
    }

    private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path mHeart = new Path();
    private final Drop[] mDrops = new Drop[COUNT];
    private final String mSymbol;
    private final float mDensity;
    private float mTime;

    private LuckyRain(View screen) {
        mDensity = screen.getResources().getDisplayMetrics().density;
        mSymbol = Currencies.symbol(screen.getContext(), AppCurrency.get(screen.getContext())).trim();
        Random random = new Random();
        for (int i = 0; i < COUNT; i++) mDrops[i] = new Drop(random, i);
        mPaint.setTextAlign(Paint.Align.CENTER);
        // With a radius of 1, like the coins.
        mHeart.moveTo(0, 0.9f);
        mHeart.cubicTo(-1.7f, -0.2f, -0.8f, -1.4f, 0, -0.5f);
        mHeart.cubicTo(0.8f, -1.4f, 1.7f, -0.2f, 0, 0.9f);
        mHeart.close();
    }

    /** Makes a view keep the surprise. */
    static void hideBehind(@NonNull View view, @NonNull Activity activity) {
        long[] lastTap = {0};
        int[] taps = {0};
        view.setOnClickListener(v -> {
            long now = SystemClock.uptimeMillis();
            taps[0] = now - lastTap[0] > MAX_PAUSE ? 1 : taps[0] + 1;
            lastTap[0] = now;
            if (taps[0] < TAPS) return;
            taps[0] = 0;
            v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            String[] notes = v.getResources().getStringArray(R.array.lucky_notes);
            Ui.showMessage(activity, notes[new Random().nextInt(notes.length)], NOTE_MILLIS,
                android.R.string.ok, () -> {}, null);
            fallOver(v.getRootView());
        });
    }

    private static void fallOver(View screen) {
        if (!Motion.canBeSeen(screen)) return;
        ViewGroup parent = (ViewGroup) screen;
        LuckyRain rain = new LuckyRain(screen);
        rain.setBounds(0, 0, parent.getWidth(), parent.getHeight());
        parent.getOverlay().add(rain);
        ValueAnimator animator = ValueAnimator.ofFloat(0, 1).setDuration(MILLIS);
        animator.setInterpolator(new LinearInterpolator());
        animator.addUpdateListener(a -> {
            rain.mTime = (float) a.getAnimatedValue();
            rain.invalidateSelf();
        });
        animator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(@NonNull Animator animation) {
                parent.getOverlay().remove(rain);
            }
        });
        animator.start();
    }

    @Override
    public void draw(@NonNull Canvas canvas) {
        for (Drop drop : mDrops) {
            float part = (mTime - drop.start) / drop.duration;
            if (part <= 0 || part >= 1) continue;
            float radius = drop.radius * mDensity;
            float fall = part * (0.6f + 0.4f * part); // faster towards the end
            canvas.save();
            canvas.translate(
                getBounds().width() * (drop.x + drop.sway * (float) Math.sin(6 * part)),
                -radius + fall * (getBounds().height() + 2 * radius));
            if (drop.isHeart) drawHeart(canvas, radius);
            else drawCoin(canvas, radius, (float) Math.cos(9 * part + 6 * drop.x));
            canvas.restore();
        }
    }

    private void drawHeart(Canvas canvas, float radius) {
        canvas.scale(radius, radius);
        mPaint.setStyle(Paint.Style.FILL);
        mPaint.setColor(ROSE);
        canvas.drawPath(mHeart, mPaint);
    }

    /** @param turn how much of its face is seen; the coin spins while it falls */
    private void drawCoin(Canvas canvas, float radius, float turn) {
        canvas.scale(Math.max(0.15f, Math.abs(turn)), 1);
        mPaint.setStyle(Paint.Style.FILL);
        mPaint.setColor(GOLD);
        canvas.drawCircle(0, 0, radius, mPaint);
        mPaint.setColor(DARK_GOLD);
        mPaint.setTextSize(radius * (mSymbol.length() > 2 ? 0.7f : 1.1f));
        canvas.drawText(mSymbol, 0, -(mPaint.ascent() + mPaint.descent()) / 2, mPaint);
        mPaint.setStyle(Paint.Style.STROKE);
        mPaint.setStrokeWidth(radius / 8);
        canvas.drawCircle(0, 0, 0.82f * radius, mPaint);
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
