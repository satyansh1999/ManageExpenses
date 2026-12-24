package androidsamples.java.ManageExpenses.ui.insights.cards;

import androidx.annotation.NonNull;

import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.motion.RollingTextView;

/** An amount in a section whose digits roll up for more and down for less. */
final class CardAmount {
    private final RollingTextView mView;
    private long mAmount;

    CardAmount(@NonNull RollingTextView view) {
        mView = view;
    }

    /**
     * @param isFollowing while a finger moves, which can be faster than the digits. Then they do not
     *     start to roll again for each amount on the way
     */
    void show(long amount, boolean isFollowing) {
        String text = Ui.formatAmount(mView.getContext(), amount);
        if (isFollowing && mView.isRolling()) mView.setText(text);
        else if (isFollowing) mView.rollQuickly(text, amount > mAmount);
        else mView.roll(text, amount > mAmount);
        mAmount = amount;
    }

    /** The next amount has nothing to do with the last. */
    void clear() {
        mView.setText("");
    }
}
