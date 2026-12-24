package androidsamples.java.ManageExpenses.ui.motion;

import android.animation.Animator;
import android.animation.ValueAnimator;
import android.graphics.Outline;
import android.graphics.Rect;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;

import androidx.annotation.AnimatorRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.ColorUtils;

import com.google.android.material.color.MaterialColors;

import androidsamples.java.ManageExpenses.R;

/**
 * A card in a list grows into the screen that it opens, and that screen shrinks back into it. The
 * card has the name of what it stands for as its transition name.
 *
 * <p>Not a transition of Material, which the back gesture cannot drive. That also needs the card
 * before it starts, while on the way back the list is there only after the first frame. If the card
 * is not on the screen, for example because its year is closed, the screen fades instead.
 */
public final class CardToScreen {
    /**
     * How large a part of the way the screen takes to cover the card. Short, because the texts of
     * both are in each other's way meanwhile.
     */
    private static final float COVERS = 0.25f;

    private final View mScreen;
    private final String mCard;
    private final float mRadius;
    /** Where the card is in the container of the screens. Null if it is not there, or not yet. */
    @Nullable private Rect mPlace;
    /** Whether it is known if there is a card. If there is none, the screen goes on fading. */
    private boolean mLooked;
    private float mVisibleHeight;
    private float mCorner;

    private CardToScreen(View screen, @Nullable String card) {
        mScreen = screen;
        mCard = card;
        mLooked = card == null;
        mRadius = screen.getResources().getDimension(R.dimen.card_corner);
    }

    /**
     * For {@code onCreateAnimator} of the screen.
     *
     * @param nextAnim as Android gives it
     * @param card the transition name of the card, or null if there is none any more
     * @return null if the screen comes or goes in another way
     */
    @Nullable
    public static Animator create(@NonNull View screen, @AnimatorRes int nextAnim,
                                  @Nullable String card) {
        boolean opens = nextAnim == R.animator.card_open;
        if (!opens && nextAnim != R.animator.card_close) return null;
        CardToScreen movement = new CardToScreen(screen, card);
        if (opens) movement.lookBeforeTheListGoes();
        ValueAnimator animator = opens ? ValueAnimator.ofFloat(0, 1) : ValueAnimator.ofFloat(1, 0);
        animator.setDuration(opens ? Motion.SCREEN : Motion.CHANGE);
        animator.setInterpolator(opens ? Motion.GLIDE : Motion.FOLLOW);
        animator.addUpdateListener(a -> movement.show((float) a.getAnimatedValue()));
        return animator;
    }

    private void lookBeforeTheListGoes() {
        if (mCard != null) mPlace = find((ViewGroup) mScreen.getParent());
        mLooked = true;
    }

    /** @param open 0: as large as the card, 1: the whole screen */
    private void show(float open) {
        ViewGroup container = (ViewGroup) mScreen.getParent();
        if (container == null) return; // closed meanwhile
        if (open == 1) {
            putAtRest(mScreen);
            return;
        }
        if (mScreen.getWidth() == 0) { // before the first frame
            mScreen.setAlpha(0);
            return;
        }
        if (!mLooked) {
            if (!isLaidOut(container)) return; // stays as it is until the list below is there
            mPlace = find(container);
            mLooked = true;
        }
        mScreen.setAlpha(mPlace == null ? open : Math.min(1, open / COVERS));
        // The screens have none of their own, and the list below would shine through.
        int screen = MaterialColors.getColor(
            mScreen, com.google.android.material.R.attr.colorSurface);
        int card = MaterialColors.getColor(
            mScreen, com.google.android.material.R.attr.colorSurfaceContainer);
        mScreen.setBackgroundColor(
            mPlace == null ? screen : ColorUtils.blendARGB(card, screen, open));
        if (mPlace != null) shrink(mPlace, open);
    }

    private void shrink(Rect card, float open) {
        float scale = between(card.width(), mScreen.getWidth(), open) / mScreen.getWidth();
        mScreen.setPivotX(0);
        mScreen.setPivotY(0);
        mScreen.setScaleX(scale);
        mScreen.setScaleY(scale);
        mScreen.setTranslationX(between(card.left, 0, open));
        mScreen.setTranslationY(between(card.top, 0, open));
        mVisibleHeight = between(card.height(), mScreen.getHeight(), open) / scale;
        mCorner = mRadius * (1 - open) / scale;
        if (!mScreen.getClipToOutline()) {
            mScreen.setOutlineProvider(new ViewOutlineProvider() {
                @Override
                public void getOutline(View view, Outline outline) {
                    outline.setRoundRect(
                        0, 0, view.getWidth(), Math.round(mVisibleHeight), mCorner);
                }
            });
            mScreen.setClipToOutline(true);
        }
        mScreen.invalidateOutline();
    }

    /**
     * The screen is as if it had never moved. Also for the other movements between screens: when a
     * back gesture is given up, the navigation leaves the screen where it is at that moment.
     */
    public static void putAtRest(@NonNull View screen) {
        screen.setAlpha(1);
        screen.setScaleX(1);
        screen.setScaleY(1);
        screen.setTranslationX(0);
        screen.setTranslationY(0);
        screen.setClipToOutline(false);
        screen.setOutlineProvider(ViewOutlineProvider.BACKGROUND);
        screen.setBackground(null);
    }

    private static float between(float from, float to, float part) {
        return from + (to - from) * part;
    }

    /** Whether the screens have their places, so that a card that is not found is not there. */
    private static boolean isLaidOut(ViewGroup container) {
        for (int i = 0; i < container.getChildCount(); i++) {
            View screen = container.getChildAt(i);
            if (!screen.isLaidOut() || screen.isLayoutRequested()) return false;
        }
        return true;
    }

    @Nullable
    private Rect find(ViewGroup container) {
        Rect visible = new Rect(0, 0, container.getWidth(), container.getHeight());
        for (int i = 0; i < container.getChildCount(); i++) {
            View card = container.getChildAt(i) == mScreen
                ? null : find(container.getChildAt(i), mCard);
            if (card == null || !card.isLaidOut()) continue;
            Rect place = new Rect(0, 0, card.getWidth(), card.getHeight());
            container.offsetDescendantRectToMyCoords(card, place);
            if (Rect.intersects(place, visible)) return place;
        }
        return null;
    }

    @Nullable
    private static View find(View view, String card) {
        if (card.equals(view.getTransitionName())) return view;
        if (!(view instanceof ViewGroup)) return null;
        ViewGroup group = (ViewGroup) view;
        for (int i = 0; i < group.getChildCount(); i++) {
            View found = find(group.getChildAt(i), card);
            if (found != null) return found;
        }
        return null;
    }
}
