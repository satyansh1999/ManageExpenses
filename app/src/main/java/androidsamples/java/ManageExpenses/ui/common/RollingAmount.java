package androidsamples.java.ManageExpenses.ui.common;

import android.os.SystemClock;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import androidsamples.java.ManageExpenses.logic.money.AppCurrency;
import androidsamples.java.ManageExpenses.ui.motion.Motion;
import androidsamples.java.ManageExpenses.ui.motion.RollingTextView;

/**
 * A total of which the digits roll when it becomes more or less. It does not when it is shown for
 * the first time or right after that, as when coming back to a screen, nor when it becomes the
 * total of something else or is in another currency: the two amounts then have nothing to do with
 * each other.
 */
public final class RollingAmount {
    private final RollingTextView mView;
    /** In hundredths; null before the first one. */
    @Nullable private Long mAmount;
    @Nullable private String mCurrency;
    private long mFirst;
    private boolean mIsOther;

    public RollingAmount(@NonNull RollingTextView view) {
        mView = view;
    }

    /** The next amount is the total of something else. */
    void becomesOther() {
        mIsOther = true;
    }

    /** @param minor in hundredths, in the currency of the app */
    public void show(long minor) {
        String text = Ui.formatAmount(mView.getContext(), minor);
        String currency = AppCurrency.get(mView.getContext());
        long now = SystemClock.uptimeMillis();
        boolean isSame = mAmount != null && mAmount == minor;
        if (mAmount == null) mFirst = now;
        boolean rolls = mAmount != null && !mIsOther && currency.equals(mCurrency)
            && now - mFirst >= Motion.SCREEN;
        // Nothing rolls from an empty text, and what still rolls has to stop.
        if (!rolls && !text.contentEquals(mView.getText())) mView.setText("");
        mView.roll(text, mAmount != null && minor > mAmount);
        mAmount = minor;
        mCurrency = currency;
        // The amount before can arrive once more, just before the one of something else.
        if (!isSame) mIsOther = false;
    }
}
