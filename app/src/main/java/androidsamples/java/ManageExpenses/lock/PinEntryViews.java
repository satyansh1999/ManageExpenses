package androidsamples.java.ManageExpenses.lock;

import android.view.View;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;

import androidsamples.java.ManageExpenses.R;

/** The views of view_pin_pad_entry.xml: heading, message, error and visible keypad. */
final class PinEntryViews {
    final PinPadView pad;
    private final TextView mTitle;
    private final TextView mMessage;
    private final TextView mError;
    private final PinBuffer mBuffer;

    /** @param onSubmit called when the check key is pressed after at least one digit */
    PinEntryViews(@NonNull View root, @NonNull PinBuffer buffer, @NonNull Runnable onSubmit) {
        pad = root.findViewById(R.id.pin_entry_pad);
        mTitle = root.findViewById(R.id.pin_entry_title);
        mMessage = root.findViewById(R.id.pin_entry_message);
        mError = root.findViewById(R.id.pin_entry_error);
        mBuffer = buffer;
        pad.setMode(PinPadView.MODE_VISIBLE);
        pad.setListener(new PinPadView.Listener() {
            @Override
            public void onDigit(char digit) {
                if (mBuffer.length() < PinRules.MAX_LENGTH) {
                    mBuffer.append(digit);
                    mError.setText(null);
                }
                refreshDots();
            }

            @Override
            public void onBackspace() {
                mBuffer.backspace();
                refreshDots();
            }

            @Override
            public void onCheck() {
                if (!mBuffer.isEmpty()) onSubmit.run();
            }
        });
        refreshDots();
    }

    void setTexts(@StringRes int title, @StringRes int message) {
        mTitle.setText(title);
        mMessage.setText(message);
    }

    void setError(@Nullable CharSequence error) {
        mError.setText(error);
    }

    void refreshDots() {
        pad.setFilledCount(mBuffer.length());
    }
}
