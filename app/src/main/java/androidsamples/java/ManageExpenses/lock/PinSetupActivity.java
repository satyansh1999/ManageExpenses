package androidsamples.java.ManageExpenses.lock;

import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.SystemBarStyle;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.color.MaterialColors;
import com.google.android.material.progressindicator.LinearProgressIndicator;

import java.util.Arrays;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.ui.theme.ThemePrefs;

/**
 * Turns the app lock on: explains the black lock screen, sets the PIN, lets the user practise it,
 * and sets the security question. Nothing is stored before the last of these, so leaving earlier
 * leaves the lock off.
 *
 * <p>What was typed survives a rotation, but not Android closing the app in the background: a PIN
 * does not belong in saved state.
 */
public class PinSetupActivity extends AppCompatActivity {
    private static final int SAVE = 1;

    private enum Step { EXPLAIN, CHOOSE, REPEAT, PRACTISE, QUESTION, DONE }

    public static class Model extends SecureTaskViewModel {
        private Step step = Step.EXPLAIN;
        private final PinBuffer digits = new PinBuffer();
        private char[] pin = {};
        private final KeptSecrets answer = new KeptSecrets();
        private String error;
        private boolean practised;
        /** This screen has turned the lock on, so it may stay open for its last step. */
        private volatile boolean saved;

        @Override
        protected void onCleared() {
            digits.clear();
            answer.wipe();
            Arrays.fill(pin, '\0');
        }
    }

    private Model mModel;
    private PinEntryViews mPinEntry;
    private TextView mPractiseFeedback;
    private QuestionForm mQuestionForm;
    private LinearProgressIndicator mStepProgress;
    private Button mBack;
    private Button mNext;
    private OnBackPressedCallback mBackCallback;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        ThemePrefs.applyColourTheme(this);
        super.onCreate(savedInstanceState);
        SecureWindows.protect(getWindow());
        mModel = new ViewModelProvider(this).get(Model.class);
        if (AppLock.isEnabled() && !mModel.saved && !mModel.isBusy()) {
            // Android closed the app after the PIN was stored. Setup never replaces a PIN.
            finish();
            return;
        }
        setContentView(R.layout.activity_pin_setup);
        drawBehindSystemBars(findViewById(R.id.setup_root));

        mStepProgress = findViewById(R.id.setup_step_progress);
        mStepProgress.setMax(Step.values().length - 1);
        mPinEntry = new PinEntryViews(findViewById(R.id.setup_pin_entry), mModel.digits,
            this::onPinSubmitted);
        mPractiseFeedback = findViewById(R.id.setup_practise_feedback);
        mQuestionForm = new QuestionForm(findViewById(R.id.setup_question_form));
        showAsPicture(findViewById(R.id.setup_explain_picture));
        showAsPicture(findViewById(R.id.setup_done_picture));

        PinPadView practisePad = findViewById(R.id.setup_practise_pad);
        practisePad.setMode(PinPadView.MODE_OUTLINED);
        practisePad.setListener(new PinPadView.Listener() {
            @Override
            public void onDigit(char digit) {
                mModel.digits.append(digit);
            }

            @Override
            public void onCheck() {
                onPractised();
            }
        });

        mBack = findViewById(R.id.setup_back);
        mNext = findViewById(R.id.setup_next);
        mBack.setOnClickListener(v -> goBack());
        mNext.setOnClickListener(v -> goNext());
        mBackCallback = new OnBackPressedCallback(false) {
            @Override
            public void handleOnBackPressed() {
                goBack();
            }
        };
        getOnBackPressedDispatcher().addCallback(this, mBackCallback);

        View busyBar = findViewById(R.id.setup_busy);
        mModel.busy().observe(this, busy -> {
            busyBar.setVisibility(busy ? View.VISIBLE : View.INVISIBLE);
            mBack.setEnabled(!busy);
            mNext.setEnabled(!busy);
            mQuestionForm.setEnabled(!busy);
        });
        mModel.outcome().observe(this, this::onOutcome);
        showStep(mModel.step);
    }

    @Override
    protected void onRestoreInstanceState(@NonNull Bundle savedInstanceState) {
        super.onRestoreInstanceState(savedInstanceState);
        mQuestionForm.onRestored();
        mModel.answer.giveBack(mQuestionForm.answerField());
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (isChangingConfigurations()) mModel.answer.keep(mQuestionForm.answerField());
    }

    private void drawBehindSystemBars(View root) {
        boolean light = MaterialColors.isColorLight(MaterialColors.getColor(root,
            com.google.android.material.R.attr.colorSurface));
        SystemBarStyle bars = light
            ? SystemBarStyle.light(Color.TRANSPARENT, Color.argb(128, 0, 0, 0))
            : SystemBarStyle.dark(Color.TRANSPARENT);
        EdgeToEdge.enable(this, bars, bars);
        ViewCompat.setOnApplyWindowInsetsListener(root, (view, windowInsets) -> {
            Insets insets = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars()
                | WindowInsetsCompat.Type.displayCutout() | WindowInsetsCompat.Type.ime());
            view.setPadding(insets.left, insets.top, insets.right, insets.bottom);
            return WindowInsetsCompat.CONSUMED;
        });
    }

    private static void showAsPicture(PinPadView pad) {
        pad.setMode(PinPadView.MODE_OUTLINED);
        pad.setInteractive(false);
    }

    private void showStep(Step step) {
        mModel.step = step;
        boolean pin = step == Step.CHOOSE || step == Step.REPEAT;
        show(R.id.setup_explain, step == Step.EXPLAIN);
        show(R.id.setup_pin, pin);
        show(R.id.setup_practise, step == Step.PRACTISE);
        show(R.id.setup_question, step == Step.QUESTION);
        show(R.id.setup_done, step == Step.DONE);
        mStepProgress.setProgressCompat(step.ordinal(), true);
        mBack.setText(step == Step.EXPLAIN ? R.string.cancel : R.string.security_back);
        mBack.setVisibility(step == Step.DONE ? View.INVISIBLE : View.VISIBLE);
        // In the first and the last step, Back closes the screen.
        mBackCallback.setEnabled(step != Step.EXPLAIN && step != Step.DONE);

        int next = R.string.security_next;
        switch (step) {
            case CHOOSE:
                mPinEntry.setTexts(R.string.security_choose_pin, R.string.security_pin_rules);
                break;
            case REPEAT:
                mPinEntry.setTexts(R.string.security_repeat_pin,
                    R.string.security_repeat_pin_message);
                break;
            case PRACTISE:
                mPractiseFeedback.setText(
                    mModel.practised ? getString(R.string.security_practise_right) : null);
                if (!mModel.practised) next = R.string.security_skip;
                break;
            case QUESTION:
                next = R.string.security_turn_on;
                break;
            case DONE:
                next = R.string.done;
                break;
            default:
                break;
        }
        if (pin) {
            mPinEntry.setError(mModel.error);
            mPinEntry.refreshDots();
        }
        mNext.setText(next);
    }

    private void show(int id, boolean visible) {
        findViewById(id).setVisibility(visible ? View.VISIBLE : View.GONE);
    }

    private void goNext() {
        if (mModel.isBusy()) return;
        switch (mModel.step) {
            case EXPLAIN:
                showStep(Step.CHOOSE);
                break;
            case CHOOSE:
            case REPEAT:
                onPinSubmitted();
                break;
            case PRACTISE:
                mModel.digits.clear();
                showStep(Step.QUESTION);
                break;
            case QUESTION:
                save();
                break;
            case DONE:
                finish();
                break;
        }
    }

    private void goBack() {
        if (mModel.isBusy()) return;
        mModel.digits.clear();
        mModel.error = null;
        switch (mModel.step) {
            case CHOOSE:
                showStep(Step.EXPLAIN);
                break;
            case REPEAT:
            case PRACTISE:
                mModel.practised = false;
                showStep(Step.CHOOSE);
                break;
            case QUESTION:
                showStep(Step.PRACTISE);
                break;
            default:
                finish();
                break;
        }
    }

    private void onPinSubmitted() {
        char[] typed = mModel.digits.take();
        if (mModel.step == Step.CHOOSE) {
            PinRules.Problem problem = PinRules.check(typed);
            if (problem == PinRules.Problem.OK) {
                Arrays.fill(mModel.pin, '\0');
                mModel.pin = typed;
                mModel.error = null;
                showStep(Step.REPEAT);
            } else {
                showPinError(getString(SecurityText.pinProblem(problem)));
            }
        } else if (CredentialHasher.constantTimeEquals(typed, mModel.pin)) {
            Arrays.fill(typed, '\0');
            mModel.error = null;
            showStep(Step.PRACTISE);
        } else {
            showPinError(getString(R.string.security_pin_mismatch));
        }
    }

    /** Every error leads back to choosing the PIN. */
    private void showPinError(String error) {
        mModel.error = error;
        showStep(Step.CHOOSE);
        mPinEntry.pad.shake();
    }

    private void onPractised() {
        if (mModel.digits.isEmpty()) return;
        char[] typed = mModel.digits.take();
        if (CredentialHasher.constantTimeEquals(typed, mModel.pin)) {
            mModel.practised = true;
            showStep(Step.PRACTISE);
        } else {
            mPractiseFeedback.setText(R.string.security_practise_wrong);
        }
        Arrays.fill(typed, '\0');
    }

    private void save() {
        String question = mQuestionForm.readQuestion();
        if (question == null) return;
        char[] answer = mQuestionForm.readAnswer();
        if (answer == null) return;
        char[] pin = mModel.pin.clone();
        mModel.run(SAVE, () -> {
            try {
                AppLock.pins().turnOn(pin, question, answer);
                mModel.saved = true;
                return true;
            } finally {
                Arrays.fill(pin, '\0');
                Arrays.fill(answer, '\0');
            }
        });
    }

    private void onOutcome(@Nullable SecureTaskViewModel.Outcome outcome) {
        if (outcome == null) return;
        mModel.consumeOutcome();
        if (outcome.value == null) {
            SecurityText.toast(this, R.string.security_save_failed);
            return;
        }
        Arrays.fill(mModel.pin, '\0');
        mQuestionForm.clearAnswer();
        showStep(Step.DONE);
    }
}
