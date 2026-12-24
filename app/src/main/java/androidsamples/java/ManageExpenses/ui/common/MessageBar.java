package androidsamples.java.ManageExpenses.ui.common;

import android.animation.ObjectAnimator;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.behavior.SwipeDismissBehavior;
import com.google.android.material.snackbar.BaseTransientBottomBar;
import com.google.android.material.snackbar.Snackbar;

import androidsamples.java.ManageExpenses.R;

/**
 * What the messages of {@link Ui} do beyond a plain {@link Snackbar}: they can be swiped away to both
 * sides, have a button to close them if wanted, and lift the + button of the screen above them.
 */
final class MessageBar {
    private static final int MILLIS = 150;

    private MessageBar() {}

    /** Without this, only a swipe to the right takes a message away. */
    static void swipeBothWays(@NonNull Snackbar message) {
        BaseTransientBottomBar.Behavior behavior = new BaseTransientBottomBar.Behavior();
        behavior.setSwipeDirection(SwipeDismissBehavior.SWIPE_DIRECTION_ANY);
        message.setBehavior(behavior);
    }

    /** Adds a cross at the end, for a message whose own button does something else. */
    static void addClose(@NonNull Snackbar message) {
        FrameLayout bar = (FrameLayout) message.getView();
        View close = LayoutInflater.from(bar.getContext())
            .inflate(R.layout.view_message_close, bar, false);
        close.setOnClickListener(v -> message.dismiss());
        View texts = bar.getChildAt(0);
        // Not a margin: the message would measure its texts as if there were none.
        texts.setPaddingRelative(texts.getPaddingStart(), texts.getPaddingTop(),
            texts.getPaddingEnd() + close.getLayoutParams().width, texts.getPaddingBottom());
        ((FrameLayout.LayoutParams) close.getLayoutParams()).gravity =
            Gravity.END | Gravity.CENTER_VERTICAL;
        bar.addView(close);
    }

    /**
     * Keeps the + button above the message as long as that is there. Call before it is shown.
     *
     * @param content holds the screens and the message, which stays when the screen changes
     */
    static void liftAdd(@NonNull ViewGroup content, @NonNull Snackbar message) {
        View bar = message.getView();
        Lift lift = new Lift(content, bar);
        bar.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(@NonNull View v) {
                content.getViewTreeObserver().addOnPreDrawListener(lift);
            }

            @Override
            public void onViewDetachedFromWindow(@NonNull View v) {
                content.getViewTreeObserver().removeOnPreDrawListener(lift);
                lift.end();
            }
        });
    }

    /** Looks before each frame, because the screen and the height of the message may change. */
    private static final class Lift implements ViewTreeObserver.OnPreDrawListener {
        private final ViewGroup mContent;
        private final View mBar;
        @Nullable private View mAdd;
        private float mPlace;

        Lift(ViewGroup content, View bar) {
            mContent = content;
            mBar = bar;
        }

        @Override
        public boolean onPreDraw() {
            View add = mContent.findViewById(R.id.add);
            if (add == null || mBar.getHeight() == 0) return true;
            float place = mBar.getTop() - mContent.getHeight();
            if (add == mAdd && place == mPlace) return true;
            // The button of a screen that was opened after the message is there from the start.
            if (mAdd != null && add != mAdd) add.setTranslationY(place);
            else move(add, place);
            mAdd = add;
            mPlace = place;
            return true;
        }

        void end() {
            if (mAdd != null) move(mAdd, 0);
        }

        /** Not with animate(), which {@link HideOnScrollBehavior} uses and cancels. */
        private static void move(View add, float place) {
            ObjectAnimator animator = ObjectAnimator.ofFloat(add, View.TRANSLATION_Y, place);
            animator.setAutoCancel(true); // the one of an earlier message
            animator.setDuration(MILLIS).start();
        }
    }
}
