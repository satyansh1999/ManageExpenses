package androidsamples.java.ManageExpenses.ui.backup;

import android.net.Uri;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import java.util.Objects;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.backup.AutoBackup;
import androidsamples.java.ManageExpenses.data.backup.AutoBackup.Problem;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;

/**
 * Changes the automatic backup. Belongs to the activity, because the first backup may take longer
 * than the user stays on the screen. {@link AutoBackupMessages} tells how it went.
 */
public class AutoBackupViewModel extends ViewModel {
    /** What to tell the user once. */
    static final class Message {
        @StringRes final int text;
        /** Whether it must stay until the user has seen it. */
        final boolean failure;

        Message(@StringRes int text, boolean failure) {
            this.text = text;
            this.failure = failure;
        }
    }

    private final AutoBackup mBackup = AutoBackup.getInstance();

    final LiveData<AutoBackup.State> state = mBackup.getState();
    /** True while a change that the user has made is carried out. */
    final MutableLiveData<Boolean> busy = new MutableLiveData<>(false);
    /** Set back to null once it has been shown. */
    final MutableLiveData<Message> message = new MutableLiveData<>();
    /** The problem that the user has been told about since the app was opened. */
    @Nullable Problem toldProblem;
    /** The same problem while its message is still open, to show that again after a rotation. */
    @Nullable Problem openProblem;

    @NonNull
    AutoBackup.State current() {
        return Objects.requireNonNull(state.getValue());
    }

    /** @param password is copied; null for CSV files */
    void turnOn(@NonNull Uri folder, @Nullable char[] password) {
        AutoBackup.State now = current();
        mBackup.turnOn(folder, now.frequency, now.keep, password,
            whenBackedUp(R.string.auto_backup_turned_on));
    }

    void turnOff() {
        mBackup.turnOff(whenDone(R.string.auto_backup_turned_off));
    }

    void setFolder(@NonNull Uri folder) {
        mBackup.setFolder(folder, whenBackedUp(R.string.auto_backup_made));
    }

    void setFrequency(@NonNull AutoBackup.Frequency frequency) {
        mBackup.setFrequency(frequency, whenDone(0));
    }

    void setKeep(int keep) {
        mBackup.setKeep(keep, whenDone(0));
    }

    /** @param password is copied */
    void setPassword(@NonNull char[] password) {
        if (current().problem == Problem.PASSWORD_LOST) {
            mBackup.setPassword(password, whenDone(0));
            backUpNow(); // backups have failed since, and it shows whether that is over
        } else {
            mBackup.setPassword(password, whenDone(current().encrypted
                ? R.string.auto_backup_password_changed : R.string.auto_backup_now_encrypted));
        }
    }

    void setPlainCsv() {
        boolean passwordLost = current().problem == Problem.PASSWORD_LOST;
        mBackup.setPlainCsv(whenDone(0));
        if (passwordLost) backUpNow(); // else the app would go on asking for the password
    }

    /** Only while it is turned off. Turning it on then asks for a password. */
    void setEncrypted() {
        mBackup.setEncryptedWhileOff(whenDone(0));
    }

    void backUpNow() {
        mBackup.backUpNow(whenBackedUp(R.string.auto_backup_made));
    }

    /** @param success what to say if the settings were changed, or 0 for nothing */
    private ExpenseRepository.Callback<AutoBackup.State> whenDone(@StringRes int success) {
        return callback(success, false);
    }

    /** For changes that also make a backup, which can fail although the settings were changed. */
    private ExpenseRepository.Callback<AutoBackup.State> whenBackedUp(@StringRes int success) {
        return callback(success, true);
    }

    private ExpenseRepository.Callback<AutoBackup.State> callback(@StringRes int success,
                                                                  boolean madeBackup) {
        busy.setValue(true);
        return new ExpenseRepository.Callback<AutoBackup.State>() {
            @Override
            public void onResult(AutoBackup.State state) {
                busy.setValue(false);
                if (madeBackup && state.problem != null) {
                    toldProblem = state.problem;
                    message.setValue(new Message(state.problem.text, true));
                } else if (success != 0) {
                    message.setValue(new Message(success, false));
                }
            }

            @Override
            public void onError(@NonNull Exception error) {
                busy.setValue(false);
                message.setValue(new Message(AutoBackup.describeFailure(error), true));
            }
        };
    }
}
