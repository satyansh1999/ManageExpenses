package androidsamples.java.ManageExpenses.ui.rows;

import android.content.Context;
import android.content.res.ColorStateList;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.AccessibilityDelegateCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat;
import androidx.core.widget.TextViewCompat;

import com.google.android.material.color.MaterialColors;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.databinding.ViewSplitBandBinding;
import androidsamples.java.ManageExpenses.logic.money.AppCurrency;
import androidsamples.java.ManageExpenses.logic.money.SplitBill;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.motion.Motion;

/**
 * The band above the rows of a split, view_split_band.xml: the total of the bill, and what is left of
 * it, with which the open row can be filled. Create it in {@code onViewCreated}.
 */
final class SplitBand {
    /** A screen reader says what is left once the user has stopped typing for this long. */
    static final int QUIET_MILLIS = 1_000;
    /** An amount on its way through the right one, such as 45 to 450, is no moment to celebrate. */
    static final int SETTLED_MILLIS = 400;
    private static final float SMALL = 0.85f;

    private final ViewSplitBandBinding mBinding;
    /** The same text as what is left here, for when the band is hidden; or null. */
    @Nullable private TextView mShort;
    private final Runnable mSay = this::say;
    /** What a screen reader has said last; null before the first time. */
    @Nullable private String mSaid;
    private String mSpoken = "";
    private final Runnable mCelebrate = this::celebrate;
    private boolean mHasCelebrated;
    /** Null before the first time. */
    @Nullable private SplitBill.State mState;

    /**
     * @param onTotal changes the total; null if it is fixed
     * @param onTakeRest gives the open row all that is left
     */
    SplitBand(@NonNull ViewSplitBandBinding binding, @Nullable Runnable onTotal,
              @NonNull Runnable onTakeRest) {
        mBinding = binding;
        binding.totalEdit.setVisibility(onTotal == null ? View.GONE : View.VISIBLE);
        if (onTotal != null) makeButton(binding.totalPart, onTotal);
        else binding.totalPart.setFocusable(true); // one thing for a screen reader
        makeButton(binding.leftPart, onTakeRest);
    }

    /** @param view says what is left as well; the screen shows it while the band is hidden */
    void setShort(@NonNull TextView view) {
        mShort = view;
    }

    private static void makeButton(View view, Runnable action) {
        view.setOnClickListener(v -> {
            if (v.isClickable()) action.run();
        });
        ViewCompat.setAccessibilityDelegate(view, new AccessibilityDelegateCompat() {
            @Override
            public void onInitializeAccessibilityNodeInfo(@NonNull View host,
                                                          @NonNull AccessibilityNodeInfoCompat info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                if (host.isClickable()) info.setClassName(Button.class.getName());
            }
        });
    }

    /**
     * @param totalMinor 0 if it is not known yet; then nothing is said about what is left
     * @param rate what one unit is worth, to read; null for the currency of the app
     * @param canTakeRest whether a row is open that {@link SplitBill#restFor} has an amount for
     */
    void show(long totalMinor, @NonNull String currency, @Nullable String rate,
              @NonNull SplitBill bill, boolean canTakeRest) {
        Context context = mBinding.getRoot().getContext();
        mBinding.billTotal.setText(Ui.formatAmount(context, totalMinor, currency));
        mBinding.billRate.setVisibility(rate == null ? View.GONE : View.VISIBLE);
        if (rate != null) {
            String label = context.getString(R.string.rate_field, currency, AppCurrency.get(context));
            mBinding.billRate.setText(label + ": " + rate);
        }
        boolean isKnown = totalMinor != 0;
        mBinding.leftPart.setVisibility(isKnown ? View.VISIBLE : View.GONE);
        mBinding.assigned.setVisibility(isKnown ? View.VISIBLE : View.INVISIBLE);
        followState(isKnown ? bill.state : null);
        if (!isKnown) return;

        boolean tooMuch = bill.state == SplitBill.State.TOO_MUCH;
        String difference = Ui.formatAmount(context, bill.differenceMinor(), currency);
        mBinding.left.setText(describe(context, bill.state, difference));
        mBinding.left.setCompoundDrawablesRelativeWithIntrinsicBounds(
            tooMuch ? R.drawable.ic_warning
                : bill.state == SplitBill.State.ASSIGNED ? R.drawable.ic_check : 0, 0, 0, 0);
        int colour = MaterialColors.getColor(mBinding.left,
            tooMuch ? androidx.appcompat.R.attr.colorError
                : com.google.android.material.R.attr.colorOnSurface);
        mBinding.left.setTextColor(colour);
        if (mShort != null) {
            mShort.setText(mBinding.left.getText());
            mShort.setTextColor(colour);
        }
        TextViewCompat.setCompoundDrawableTintList(
            mBinding.left, ColorStateList.valueOf(colour));
        mBinding.assigned.setIndicatorColor(MaterialColors.getColor(mBinding.assigned,
            tooMuch ? androidx.appcompat.R.attr.colorError : androidx.appcompat.R.attr.colorPrimary));
        mBinding.assigned.setProgressCompat(bill.percentAssigned(), false);

        mBinding.takeRest.setVisibility(canTakeRest ? View.VISIBLE : View.GONE);
        mBinding.leftPart.setClickable(canTakeRest);
        mBinding.leftPart.setFocusable(true);
        mSpoken = bill.state == SplitBill.State.LEFT
            ? context.getString(R.string.split_left_spoken, difference)
            : tooMuch ? context.getString(R.string.split_too_much_spoken, difference)
            : context.getString(R.string.split_all_assigned);
        mBinding.leftPart.setContentDescription(!canTakeRest ? mSpoken
            : tooMuch ? context.getString(R.string.split_take_rest)
                + context.getString(R.string.list_separator) + mSpoken
            : context.getString(R.string.split_take_rest_spoken, difference));
        if (mSaid == null) mSaid = mSpoken; // the user has not done anything yet
        mBinding.getRoot().removeCallbacks(mSay);
        mBinding.getRoot().postDelayed(mSay, QUIET_MILLIS);
    }

    /** Waits until the user has stopped typing, and only the first time that everything fits. */
    private void followState(@Nullable SplitBill.State state) {
        boolean isAssigned = state == SplitBill.State.ASSIGNED;
        // From the start, or after a rotation, there is nothing that the user has done.
        boolean isReached = isAssigned && mState != null;
        boolean isNew = state != mState;
        mState = state;
        if (!isNew) return;
        mBinding.getRoot().removeCallbacks(mCelebrate);
        if (isReached && !mHasCelebrated) {
            mBinding.getRoot().postDelayed(mCelebrate, SETTLED_MILLIS);
        }
    }

    private void celebrate() {
        mHasCelebrated = true;
        bounce(mBinding.left);
        if (mShort != null) bounce(mShort);
    }

    private static void bounce(View view) {
        if (!Motion.canBeSeen(view)) return;
        // Towards the edge that the text is at, or it would leave it for a moment.
        boolean isRtl = view.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
        view.setPivotX(isRtl ? 0 : view.getWidth());
        view.setPivotY(view.getHeight() / 2f);
        view.setScaleX(SMALL);
        view.setScaleY(SMALL);
        view.animate().scaleX(1).scaleY(1)
            .setDuration(Motion.CHANGE).setInterpolator(Motion.SPRING);
    }

    /** With a sum of money, without a sign. */
    private static String describe(Context context, SplitBill.State state, String difference) {
        switch (state) {
            case LEFT:
                return context.getString(R.string.split_left, difference);
            case TOO_MUCH:
                return context.getString(R.string.split_too_much, difference);
            default:
                return context.getString(R.string.split_all_assigned);
        }
    }

    /** Not a live region, which would speak after every key. */
    private void say() {
        if (mSpoken.equals(mSaid)) return;
        mSaid = mSpoken;
        mBinding.getRoot().announceForAccessibility(mSpoken);
    }

    /** While the rows are being saved nothing can be changed. */
    void setEnabled(boolean enabled) {
        mBinding.totalPart.setEnabled(enabled);
        mBinding.leftPart.setEnabled(enabled);
    }

    /** Leaves only what is left, for when the keyboard takes almost all the room. */
    void setCompact(boolean compact) {
        mBinding.totalPart.setVisibility(compact ? View.GONE : View.VISIBLE);
    }
}
