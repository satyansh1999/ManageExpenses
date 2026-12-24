package androidsamples.java.ManageExpenses.lock;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.textfield.TextInputLayout;

import java.util.Arrays;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.ui.common.EditorSheet;

/**
 * Two uses of the security question. In the settings, after {@link PinSheet} has checked the PIN:
 * choose another question and answer. On the lock screen, for a forgotten PIN: answer the question,
 * then enter a new PIN twice, which also unlocks the app.
 */
public class SecurityQuestionSheet extends SecureBottomSheet {
    static final String TAG_CHANGE = "change_question";
    private static final String ARG_FORGOTTEN = "forgotten";
    private static final int SAVE_QUESTION = 1;
    private static final int CHECK_ANSWER = 2;
    private static final int RESET_PIN = 3;

    private enum Step { QUESTION, NEW_PIN, REPEAT_PIN }

    public static class Model extends SecureTaskViewModel {
        private final PinBuffer digits = new PinBuffer();
        private Step step = Step.QUESTION;
        /** Set by the correct answer. Kept only here, so it is gone when the sheet closes. */
        private PinManager.ResetToken token;
        private char[] newPin = {};
        private final KeptSecrets answers = new KeptSecrets();
        private String error;

        @Override
        protected void onCleared() {
            digits.clear();
            Arrays.fill(newPin, '\0');
            answers.wipe();
            token = null;
        }
    }

    private boolean mForgotten;
    private Model mModel;
    private View mQuestionPart;
    private TextView mQuestion;
    private TextInputLayout mAnswerLayout;
    private EditText mAnswer;
    private QuestionForm mForm;
    private View mPinPart;
    private PinEntryViews mPinEntry;
    private Button mSubmit;

    @NonNull
    static SecurityQuestionSheet changeQuestion() {
        return create(false);
    }

    @NonNull
    static SecurityQuestionSheet forgottenPin() {
        return create(true);
    }

    private static SecurityQuestionSheet create(boolean forgotten) {
        Bundle args = new Bundle();
        args.putBoolean(ARG_FORGOTTEN, forgotten);
        SecurityQuestionSheet sheet = new SecurityQuestionSheet();
        sheet.setArguments(args);
        return sheet;
    }

    @Override
    protected boolean isAlwaysDark() {
        return requireArguments().getBoolean(ARG_FORGOTTEN);
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        mForgotten = requireArguments().getBoolean(ARG_FORGOTTEN);
        mModel = new ViewModelProvider(this).get(Model.class);
    }

    @NonNull
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.sheet_security_question, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        mQuestionPart = view.findViewById(R.id.question_part);
        mQuestion = view.findViewById(R.id.question_text);
        mAnswerLayout = view.findViewById(R.id.forgotten_answer_layout);
        mAnswer = view.findViewById(R.id.forgotten_answer);
        mPinPart = view.findViewById(R.id.question_new_pin);
        mSubmit = view.findViewById(R.id.question_submit);
        mPinEntry = new PinEntryViews(mPinPart, mModel.digits, this::onPinSubmitted);
        mForm = new QuestionForm(view.findViewById(R.id.question_form));
        view.findViewById(R.id.question_cancel).setOnClickListener(v -> dismiss());

        TextView title = view.findViewById(R.id.question_title);
        TextView message = view.findViewById(R.id.question_message);
        view.findViewById(R.id.question_form).setVisibility(mForgotten ? View.GONE : View.VISIBLE);
        mQuestion.setVisibility(mForgotten ? View.VISIBLE : View.GONE);
        mAnswerLayout.setVisibility(mForgotten ? View.VISIBLE : View.GONE);
        if (mForgotten) {
            title.setText(R.string.security_forgotten_title);
            message.setText(R.string.security_forgotten_message);
            mQuestion.setText(AppLock.pins().getSecurityQuestion());
            mSubmit.setText(R.string.security_check_answer);
            mSubmit.setOnClickListener(v -> checkAnswer());
            EditorSheet.prepareForErrors(mAnswerLayout);
            mAnswer.setOnEditorActionListener((v, action, event) -> {
                if (action == EditorInfo.IME_ACTION_DONE) checkAnswer();
                return action == EditorInfo.IME_ACTION_DONE;
            });
        } else {
            title.setText(R.string.settings_change_question);
            message.setText(R.string.security_question_message);
            mSubmit.setText(R.string.save);
            mSubmit.setOnClickListener(v -> saveQuestion());
            if (savedInstanceState == null) mForm.setQuestion(AppLock.pins().getSecurityQuestion());
        }

        View progress = view.findViewById(R.id.question_progress);
        mModel.busy().observe(getViewLifecycleOwner(), busy -> {
            progress.setVisibility(busy ? View.VISIBLE : View.INVISIBLE);
            mSubmit.setEnabled(!busy);
            mAnswerLayout.setEnabled(!busy);
            mForm.setEnabled(!busy);
            mPinEntry.pad.setEnabled(!busy);
        });
        mModel.outcome().observe(getViewLifecycleOwner(), this::onOutcome);

        long wait = mForgotten ? AppLock.pins().getAnswerWait() : 0;
        if (wait > 0 && mModel.step == Step.QUESTION) mModel.error = waitText(wait);
        showStep();
    }

    @Override
    public void onViewStateRestored(@Nullable Bundle savedInstanceState) {
        super.onViewStateRestored(savedInstanceState);
        mForm.onRestored();
    }

    @Override
    public void onStart() {
        super.onStart();
        mModel.answers.giveBack(mAnswer, mForm.answerField());
    }

    @Override
    public void onStop() {
        if (requireActivity().isChangingConfigurations()) {
            mModel.answers.keep(mAnswer, mForm.answerField());
        }
        super.onStop();
    }

    private void showStep() {
        boolean question = mModel.step == Step.QUESTION;
        mQuestionPart.setVisibility(question ? View.VISIBLE : View.GONE);
        mSubmit.setVisibility(question ? View.VISIBLE : View.GONE);
        mPinPart.setVisibility(question ? View.GONE : View.VISIBLE);
        if (question) {
            if (mModel.error != null) EditorSheet.showError(mAnswerLayout, mModel.error);
            return;
        }
        if (mModel.step == Step.NEW_PIN) {
            mPinEntry.setTexts(R.string.security_enter_new_pin, R.string.security_pin_rules);
        } else {
            mPinEntry.setTexts(R.string.security_repeat_pin, R.string.security_repeat_pin_message);
        }
        mPinEntry.setError(mModel.error);
        mPinEntry.refreshDots();
    }

    private void goTo(@NonNull Step step, @Nullable String error) {
        mModel.step = step;
        mModel.error = error;
        showStep();
    }

    private String waitText(long millis) {
        return getString(R.string.security_answer_wait,
            SecurityText.duration(getResources(), millis));
    }

    private void saveQuestion() {
        String question = mForm.readQuestion();
        if (question == null) return;
        char[] answer = mForm.readAnswer();
        if (answer == null) return;
        boolean started = mModel.run(SAVE_QUESTION, () -> {
            try {
                AppLock.pins().changeSecurityQuestion(question, answer);
                return true;
            } finally {
                Arrays.fill(answer, '\0');
            }
        });
        if (!started) Arrays.fill(answer, '\0');
    }

    private void checkAnswer() {
        if (mModel.isBusy() || mAnswer.length() == 0) return;
        char[] answer = QuestionForm.chars(mAnswer);
        mModel.run(CHECK_ANSWER, () -> {
            try {
                return AppLock.pins().verifySecurityAnswer(answer);
            } finally {
                Arrays.fill(answer, '\0');
            }
        });
    }

    private void onPinSubmitted() {
        if (mModel.isBusy()) return;
        char[] typed = mModel.digits.take();
        if (mModel.step == Step.NEW_PIN) {
            PinRules.Problem problem = PinRules.check(typed);
            if (problem == PinRules.Problem.OK) {
                mModel.newPin = typed;
                goTo(Step.REPEAT_PIN, null);
            } else {
                goTo(Step.NEW_PIN, getString(SecurityText.pinProblem(problem)));
                mPinEntry.pad.shake();
            }
        } else if (CredentialHasher.constantTimeEquals(typed, mModel.newPin)) {
            PinManager.ResetToken token = mModel.token;
            mModel.run(RESET_PIN, () -> {
                try {
                    return AppLock.pins().resetPin(token, typed);
                } finally {
                    Arrays.fill(typed, '\0');
                }
            });
        } else {
            goTo(Step.NEW_PIN, getString(R.string.security_pin_mismatch));
            mPinEntry.pad.shake();
        }
        mPinEntry.refreshDots();
    }

    private void onOutcome(@Nullable SecureTaskViewModel.Outcome outcome) {
        if (outcome == null) return;
        mModel.consumeOutcome();
        switch (outcome.task) {
            case SAVE_QUESTION:
                if (outcome.value == null) {
                    SecurityText.toast(requireContext(), R.string.security_save_failed);
                } else {
                    SecurityText.toast(requireContext(), R.string.security_question_changed);
                    dismiss();
                }
                break;
            case CHECK_ANSWER:
                onAnswerChecked((PinManager.Result) outcome.value);
                break;
            case RESET_PIN:
                if (outcome.value == null) {
                    goTo(Step.QUESTION, getString(R.string.security_save_failed));
                } else if ((Boolean) outcome.value) {
                    SecurityText.toast(requireContext(), R.string.security_pin_changed);
                    getParentFragmentManager()
                        .setFragmentResult(LockScreenActivity.PIN_RESET, Bundle.EMPTY);
                    dismiss();
                } else {
                    goTo(Step.QUESTION, getString(R.string.security_answer_expired));
                }
                break;
        }
    }

    private void onAnswerChecked(@Nullable PinManager.Result result) {
        if (result == null) {
            goTo(Step.QUESTION, getString(R.string.security_save_failed));
        } else if (result.isOk()) {
            mModel.token = result.resetToken;
            mAnswer.setText(null);
            goTo(Step.NEW_PIN, null);
        } else {
            goTo(Step.QUESTION, result.mustWait()
                ? waitText(result.waitMs) : getString(R.string.security_answer_wrong));
        }
    }
}
