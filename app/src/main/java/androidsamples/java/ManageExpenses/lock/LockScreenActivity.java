package androidsamples.java.ManageExpenses.lock;

import android.graphics.Color;
import android.os.Bundle;

import androidx.activity.EdgeToEdge;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.SystemBarStyle;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.FragmentManager;
import androidx.lifecycle.ViewModelProvider;

import java.util.Arrays;

import androidsamples.java.ManageExpenses.R;

/**
 * The lock screen: completely black, with hidden zones for the digits 1 to 6 and a strip down the
 * middle that checks them ({@link PinPadView#MODE_HIDDEN}). Holding the strip for two seconds helps
 * a user who has forgotten the PIN.
 *
 * <p>{@link AppLockGuard} opens it over the activity that is to be unlocked, so with the right PIN
 * it only has to close. Back does not close it, but leaves the app.
 */
public class LockScreenActivity extends AppCompatActivity {
    /** Result of {@link SecurityQuestionSheet}: there is a new PIN. */
    static final String PIN_RESET = "pin_reset";
    private static final String TAG_FORGOTTEN = "forgotten";
    private static final int VERIFY = 1;
    /** Whoever is wrong this often has probably forgotten the PIN and is told about the strip. */
    private static final int HINT_AFTER_FAILURES = 2;

    public static class Model extends SecureTaskViewModel {
        final PinBuffer digits = new PinBuffer();

        void verify() {
            char[] pin = digits.take();
            boolean started = run(VERIFY, () -> {
                try {
                    return AppLock.pins().verifyPin(pin);
                } finally {
                    Arrays.fill(pin, '\0');
                }
            });
            if (!started) Arrays.fill(pin, '\0');
        }

        @Override
        protected void onCleared() {
            digits.clear();
        }
    }

    private Model mModel;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        SystemBarStyle bars = SystemBarStyle.dark(Color.TRANSPARENT);
        EdgeToEdge.enable(this, bars, bars);
        super.onCreate(savedInstanceState);
        SecureWindows.protect(getWindow());
        setContentView(R.layout.activity_lock_screen);
        mModel = new ViewModelProvider(this).get(Model.class);
        mModel.outcome().observe(this, this::onOutcome);

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                moveTaskToBack(true);
            }
        });
        getSupportFragmentManager().setFragmentResultListener(
            PIN_RESET, this, (key, result) -> unlock());

        PinPadView pad = findViewById(R.id.lock_pad);
        pad.setMode(PinPadView.MODE_HIDDEN);
        pad.setListener(new PinPadView.Listener() {
            @Override
            public void onDigit(char digit) {
                if (!mModel.isBusy()) mModel.digits.append(digit);
            }

            @Override
            public void onCheck() {
                if (!mModel.isBusy() && !mModel.digits.isEmpty()) mModel.verify();
            }

            @Override
            public void onCheckHeld() {
                if (mModel.isBusy()) return;
                mModel.digits.clear(); // of a try that the user gives up
                askQuestion();
            }
        });
    }

    @Override
    protected void onStart() {
        super.onStart();
        // Another lock screen, above this one, has been unlocked in the meantime.
        if (!AppLock.isLocked()) finish();
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (isChangingConfigurations()) return;
        // Nothing half done may be waiting for the next person who opens the app: no digits, no
        // correct PIN whose check ends only now, and no question that is already answered.
        mModel.digits.clear();
        mModel.dropOutcome();
        DialogFragment sheet =
            (DialogFragment) getSupportFragmentManager().findFragmentByTag(TAG_FORGOTTEN);
        if (sheet != null) sheet.dismissAllowingStateLoss();
    }

    private void askQuestion() {
        FragmentManager fragments = getSupportFragmentManager();
        if (fragments.isStateSaved() || fragments.findFragmentByTag(TAG_FORGOTTEN) != null) return;
        SecurityQuestionSheet.forgottenPin().showNow(fragments, TAG_FORGOTTEN);
    }

    private void onOutcome(@Nullable SecureTaskViewModel.Outcome outcome) {
        if (outcome == null) return;
        mModel.consumeOutcome();
        PinManager.Result result = (PinManager.Result) outcome.value;
        if (result == null) { // the try could not be counted, so the PIN was not checked
            SecurityText.toast(this, R.string.security_save_failed);
        } else if (result.isOk()) {
            unlock();
        } else if (result.mustWait()) {
            SecurityText.toast(this, getString(R.string.security_wait_hint,
                SecurityText.duration(getResources(), result.waitMs)));
            // The wait is stored: opening the app again leads back to here.
            moveTaskToBack(true);
        } else {
            SecurityText.toast(this,
                AppLock.pins().getPinFailures() >= HINT_AFTER_FAILURES
                    ? R.string.security_incorrect_pin_hint : R.string.security_incorrect_pin);
        }
    }

    private void unlock() {
        AppLock.unlock();
        finish();
    }
}
