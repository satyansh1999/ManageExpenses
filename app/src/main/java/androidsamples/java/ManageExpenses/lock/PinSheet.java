package androidsamples.java.ManageExpenses.lock;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.lifecycle.ViewModelProvider;

import java.util.Arrays;

import androidsamples.java.ManageExpenses.R;

/**
 * Asks for the PIN on a visible keypad and then does one of three things, see {@link Task}.
 * {@link AppLock} opens it. After Android closed the app in the background, it begins again.
 */
public class PinSheet extends SecureBottomSheet {
    public static final String TAG = "pin_sheet";
    private static final String ARG_TASK = "task";
    private static final int CHECK = 1;
    private static final int CHANGE = 2;

    enum Task { TURN_OFF, CHANGE_PIN, CHANGE_QUESTION }

    private enum Step { CURRENT, NEW, REPEAT }

    public static class Model extends SecureTaskViewModel {
        private final PinBuffer digits = new PinBuffer();
        private Step step = Step.CURRENT;
        private char[] currentPin = {};
        private char[] newPin = {};
        private String error;

        private void wipePins() {
            Arrays.fill(currentPin, '\0');
            Arrays.fill(newPin, '\0');
        }

        @Override
        protected void onCleared() {
            digits.clear();
            wipePins();
        }
    }

    private Task mTask;
    private Model mModel;
    private PinEntryViews mEntry;

    @NonNull
    static PinSheet create(@NonNull Task task) {
        Bundle args = new Bundle();
        args.putString(ARG_TASK, task.name());
        PinSheet sheet = new PinSheet();
        sheet.setArguments(args);
        return sheet;
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        mTask = Task.valueOf(requireArguments().getString(ARG_TASK));
        mModel = new ViewModelProvider(this).get(Model.class);
    }

    @NonNull
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.sheet_pin, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        mEntry = new PinEntryViews(view.findViewById(R.id.pin_sheet_entry), mModel.digits,
            this::onSubmit);
        view.findViewById(R.id.pin_sheet_cancel).setOnClickListener(v -> dismiss());
        View progress = view.findViewById(R.id.pin_sheet_progress);
        mModel.busy().observe(getViewLifecycleOwner(), busy -> {
            progress.setVisibility(busy ? View.VISIBLE : View.INVISIBLE);
            mEntry.pad.setEnabled(!busy);
        });
        mModel.outcome().observe(getViewLifecycleOwner(), this::onOutcome);

        long wait = AppLock.pins().getPinWait();
        if (wait > 0 && mModel.step == Step.CURRENT) mModel.error = waitText(wait);
        showStep();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        mEntry = null;
    }

    private void showStep() {
        switch (mModel.step) {
            case CURRENT:
                mEntry.setTexts(currentTitle(), currentMessage());
                break;
            case NEW:
                mEntry.setTexts(R.string.security_enter_new_pin, R.string.security_pin_rules);
                break;
            case REPEAT:
                mEntry.setTexts(R.string.security_repeat_pin, R.string.security_repeat_pin_message);
                break;
        }
        mEntry.setError(mModel.error);
        mEntry.refreshDots();
    }

    @StringRes
    private int currentTitle() {
        switch (mTask) {
            case TURN_OFF:
                return R.string.security_turn_off_title;
            case CHANGE_PIN:
                return R.string.settings_change_pin;
            default:
                return R.string.settings_change_question;
        }
    }

    @StringRes
    private int currentMessage() {
        return mTask == Task.TURN_OFF
            ? R.string.security_turn_off_message : R.string.security_enter_current_pin;
    }

    private String waitText(long millis) {
        return getString(R.string.security_wait, SecurityText.duration(getResources(), millis));
    }

    private void showError(@NonNull String error) {
        mModel.error = error;
        showStep();
        mEntry.pad.shake();
    }

    private void goTo(@NonNull Step step) {
        mModel.step = step;
        mModel.error = null;
        showStep();
    }

    private void onSubmit() {
        if (mModel.isBusy()) return;
        char[] typed = mModel.digits.take();
        switch (mModel.step) {
            case CURRENT:
                mModel.currentPin = typed;
                checkCurrent(typed.clone());
                break;
            case NEW:
                PinRules.Problem problem = PinRules.check(typed);
                if (problem == PinRules.Problem.OK) {
                    mModel.newPin = typed;
                    goTo(Step.REPEAT);
                } else {
                    showError(getString(SecurityText.pinProblem(problem)));
                }
                break;
            case REPEAT:
                if (CredentialHasher.constantTimeEquals(typed, mModel.newPin)) {
                    changePin(mModel.currentPin.clone(), typed);
                } else {
                    mModel.step = Step.NEW;
                    showError(getString(R.string.security_pin_mismatch));
                }
                break;
        }
        mEntry.refreshDots();
    }

    private void checkCurrent(char[] pin) {
        boolean turnOff = mTask == Task.TURN_OFF;
        mModel.run(CHECK, () -> {
            try {
                return turnOff ? AppLock.pins().turnOff(pin) : AppLock.pins().verifyPin(pin);
            } finally {
                Arrays.fill(pin, '\0');
            }
        });
    }

    private void changePin(char[] currentPin, char[] newPin) {
        mModel.run(CHANGE, () -> {
            try {
                return AppLock.pins().changePin(currentPin, newPin);
            } finally {
                Arrays.fill(currentPin, '\0');
                Arrays.fill(newPin, '\0');
            }
        });
    }

    private void onOutcome(@Nullable SecureTaskViewModel.Outcome outcome) {
        if (outcome == null) return;
        mModel.consumeOutcome();
        PinManager.Result result = (PinManager.Result) outcome.value;
        if (result == null) {
            showError(getString(R.string.security_save_failed));
        } else if (!result.isOk()) {
            mModel.wipePins();
            mModel.step = Step.CURRENT;
            showError(result.mustWait()
                ? waitText(result.waitMs) : getString(R.string.security_incorrect_pin));
        } else if (outcome.task == CHANGE) {
            finishWith(R.string.security_pin_changed);
        } else if (mTask == Task.TURN_OFF) {
            finishWith(R.string.security_turned_off);
        } else if (mTask == Task.CHANGE_PIN) {
            goTo(Step.NEW);
        } else {
            SecurityQuestionSheet.changeQuestion()
                .show(getParentFragmentManager(), SecurityQuestionSheet.TAG_CHANGE);
            dismiss();
        }
    }

    private void finishWith(@StringRes int message) {
        SecurityText.toast(requireContext(), message);
        dismiss();
    }
}
