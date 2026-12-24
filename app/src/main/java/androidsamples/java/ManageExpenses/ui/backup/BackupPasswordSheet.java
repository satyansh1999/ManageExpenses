package androidsamples.java.ManageExpenses.ui.backup;

import android.app.Dialog;
import android.content.DialogInterface;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.core.os.BundleCompat;
import androidx.core.view.inputmethod.EditorInfoCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;

import java.util.Arrays;
import java.util.Objects;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.databinding.SheetBackupPasswordBinding;
import androidsamples.java.ManageExpenses.lock.KeptSecrets;
import androidsamples.java.ManageExpenses.lock.QuestionForm;
import androidsamples.java.ManageExpenses.lock.SecureBottomSheet;
import androidsamples.java.ManageExpenses.ui.common.EditorSheet;

/**
 * Asks for the password of a backup, see {@link Purpose}. It is always the last question, after the
 * file or folder has been chosen. So the password goes straight to the work, and nothing has to
 * remember it while another app is in front.
 *
 * <p>What is typed is never in saved state and never in a result for another fragment, because
 * Android may write both to the storage. If Android closes the app in the background, the sheet
 * comes back empty.
 */
public class BackupPasswordSheet extends SecureBottomSheet {
    static final int MIN_LENGTH = 8;

    private static final String TAG = "backup_password";
    private static final String ARG_PURPOSE = "purpose";
    private static final String ARG_PLACE = "place";

    public enum Purpose {
        /** For an encrypted backup in the file that has just been created. */
        SAVE(R.string.encrypted_backup, R.string.password_save_message,
            R.string.password_save_action),
        /** To restore a file. A wrong password can be tried again. */
        RESTORE(R.string.password_restore_title, R.string.password_restore_message,
            R.string.password_restore_action),
        /** Turns the automatic backup on, in the folder that has just been chosen. */
        TURN_ON(R.string.password_auto_title, R.string.password_auto_message,
            R.string.security_turn_on),
        /** Another password for the automatic backup, or the first one after CSV files. */
        CHANGE(R.string.password_auto_title, R.string.password_change_message, R.string.save);

        @StringRes final int title;
        @StringRes final int message;
        @StringRes final int action;

        Purpose(@StringRes int title, @StringRes int message, @StringRes int action) {
            this.title = title;
            this.message = message;
            this.action = action;
        }
    }

    public static class Model extends ViewModel {
        private final KeptSecrets typed = new KeptSecrets();

        @Override
        protected void onCleared() {
            typed.wipe();
        }
    }

    private Purpose mPurpose;
    private Model mModel;
    private TransferViewModel mTransfers;
    private SheetBackupPasswordBinding mBinding;

    /** @param place the file or the folder; null for {@link Purpose#CHANGE} */
    public static void show(@NonNull Fragment screen, @NonNull Purpose purpose, @Nullable Uri place) {
        FragmentManager fragments = screen.getChildFragmentManager();
        if (fragments.isStateSaved() || fragments.findFragmentByTag(TAG) != null) return; // double tap
        Bundle args = new Bundle();
        args.putString(ARG_PURPOSE, purpose.name());
        args.putParcelable(ARG_PLACE, place);
        BackupPasswordSheet sheet = new BackupPasswordSheet();
        sheet.setArguments(args);
        sheet.showNow(fragments, TAG);
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        mPurpose = Purpose.valueOf(requireArguments().getString(ARG_PURPOSE));
        mModel = new ViewModelProvider(this).get(Model.class);
        mTransfers = new ViewModelProvider(requireActivity()).get(TransferViewModel.class);
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        Dialog dialog = super.onCreateDialog(savedInstanceState);
        if (savedInstanceState == null) {
            Objects.requireNonNull(dialog.getWindow()).setSoftInputMode(
                WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                    | WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        }
        return dialog;
    }

    @NonNull
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        mBinding = SheetBackupPasswordBinding.inflate(inflater, container, false);
        return mBinding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        mBinding.heading.setText(mPurpose.title);
        mBinding.message.setText(mPurpose.message);
        mBinding.buttons.save.setText(mPurpose.action);

        EditText last = isNew() ? mBinding.repeat : mBinding.password;
        // Not for the dictionary of the keyboard, which may be stored or sent to its maker.
        int privately = EditorInfoCompat.IME_FLAG_NO_PERSONALIZED_LEARNING
            | EditorInfo.IME_FLAG_NO_EXTRACT_UI;
        mBinding.password.setImeOptions(privately
            | (isNew() ? EditorInfo.IME_ACTION_NEXT : EditorInfo.IME_ACTION_DONE));
        mBinding.repeat.setImeOptions(privately | EditorInfo.IME_ACTION_DONE);
        last.setOnEditorActionListener((v, action, event) -> {
            if (action == EditorInfo.IME_ACTION_DONE) submit();
            return action == EditorInfo.IME_ACTION_DONE;
        });
        EditorSheet.prepareForErrors(mBinding.passwordLayout);
        EditorSheet.prepareForErrors(mBinding.repeatLayout);
        EditorSheet.keepFocusVisible(mBinding.scroll);
        if (isNew()) {
            mBinding.passwordLayout.setHelperText(
                getResources().getQuantityString(R.plurals.password_help, MIN_LENGTH, MIN_LENGTH));
        } else {
            mBinding.repeatLayout.setVisibility(View.GONE);
            mBinding.warning.setVisibility(View.GONE);
        }

        mBinding.buttons.cancel.setOnClickListener(v -> requireDialog().cancel());
        mBinding.buttons.save.setOnClickListener(v -> submit());
        if (mPurpose == Purpose.RESTORE) {
            mTransfers.restoring.observe(getViewLifecycleOwner(), this::onRestoring);
        }
        if (savedInstanceState == null) mBinding.password.requestFocus();
    }

    /** Whether the user is choosing a password now, rather than entering that of a file. */
    private boolean isNew() {
        return mPurpose != Purpose.RESTORE;
    }

    @Override
    public void onStart() {
        super.onStart();
        // Now, because hiding the dialog takes the focus away, and showing it gives it back.
        mModel.typed.giveBack(mBinding.password, mBinding.repeat);
    }

    @Override
    public void onStop() {
        if (requireActivity().isChangingConfigurations()) {
            mModel.typed.keep(mBinding.password, mBinding.repeat);
        }
        super.onStop();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        mBinding = null;
    }

    private void submit() {
        if (!mBinding.buttons.save.isEnabled() || !isAcceptable()) return;
        mBinding.buttons.save.setEnabled(false); // double tap
        Uri place = BundleCompat.getParcelable(requireArguments(), ARG_PLACE, Uri.class);
        char[] password = QuestionForm.chars(mBinding.password);
        AutoBackupViewModel autoBackup =
            new ViewModelProvider(requireActivity()).get(AutoBackupViewModel.class);
        try {
            // Each of them makes a copy, which is wiped when the work is done.
            switch (mPurpose) {
                case SAVE:
                    mTransfers.createBackup(Objects.requireNonNull(place), password);
                    break;
                case RESTORE:
                    mTransfers.restoreBackup(Objects.requireNonNull(place), password);
                    return; // stays open, see onRestoring
                case TURN_ON:
                    autoBackup.turnOn(Objects.requireNonNull(place), password);
                    break;
                case CHANGE:
                    autoBackup.setPassword(password);
                    break;
            }
        } finally {
            Arrays.fill(password, '\0');
        }
        clear();
        dismiss();
    }

    private boolean isAcceptable() {
        int length = mBinding.password.length();
        if (!isNew()) {
            if (length == 0) {
                EditorSheet.showError(mBinding.passwordLayout, getString(R.string.password_missing));
            }
            return length > 0;
        }
        if (length < MIN_LENGTH) {
            EditorSheet.showError(mBinding.passwordLayout, getResources().getQuantityString(
                R.plurals.password_too_short, MIN_LENGTH, MIN_LENGTH));
            return false;
        }
        char[] first = QuestionForm.chars(mBinding.password);
        char[] second = QuestionForm.chars(mBinding.repeat);
        boolean same = Arrays.equals(first, second);
        Arrays.fill(first, '\0');
        Arrays.fill(second, '\0');
        if (!same) {
            EditorSheet.showError(mBinding.repeatLayout, getString(R.string.password_different));
        }
        return same;
    }

    /** The sheet stays until the password was right, so the file need not be chosen again. */
    private void onRestoring(TransferViewModel.Restoring restoring) {
        boolean running = restoring == TransferViewModel.Restoring.RUNNING;
        // The work cannot be stopped, so a button that only hides it would be misleading.
        setCancelable(!running);
        mBinding.progress.setVisibility(running ? View.VISIBLE : View.INVISIBLE);
        mBinding.passwordLayout.setEnabled(!running);
        mBinding.buttons.cancel.setEnabled(!running);
        mBinding.buttons.save.setEnabled(!running);
        if (restoring == TransferViewModel.Restoring.WRONG_PASSWORD) {
            mTransfers.restoring.setValue(TransferViewModel.Restoring.WAITING);
            EditorSheet.showError(
                mBinding.passwordLayout, getString(R.string.restore_wrong_password));
        } else if (restoring == TransferViewModel.Restoring.DONE) {
            clear();
            dismiss();
        }
    }

    private void clear() {
        mBinding.password.setText(null);
        mBinding.repeat.setText(null);
    }

    /** Back or the button Cancel, but not a rotation. */
    @Override
    public void onCancel(@NonNull DialogInterface dialog) {
        super.onCancel(dialog);
        if (mBinding != null) clear();
        if (mPurpose == Purpose.SAVE) {
            mTransfers.discardFile(Objects.requireNonNull(
                BundleCompat.getParcelable(requireArguments(), ARG_PLACE, Uri.class)));
        }
    }
}
