package androidsamples.java.ManageExpenses.ui.backup;

import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import java.text.NumberFormat;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.backup.AutoBackup;
import androidsamples.java.ManageExpenses.data.backup.AutoBackup.Frequency;
import androidsamples.java.ManageExpenses.data.backup.AutoBackup.Problem;
import androidsamples.java.ManageExpenses.databinding.FragmentAutoBackupBinding;
import androidsamples.java.ManageExpenses.ui.common.ChoiceDialog;
import androidsamples.java.ManageExpenses.ui.common.ConfirmDialog;
import androidsamples.java.ManageExpenses.ui.common.ExternalPicker;
import androidsamples.java.ManageExpenses.ui.common.Ui;

/**
 * The automatic backup. How often, how many and in which form can be set before it is turned on.
 * Turning it on asks for the folder and then, for encrypted files, for the password.
 */
public class AutoBackupFragment extends Fragment {
    private static final String CHOOSE_FREQUENCY = "frequency";
    private static final String CHOOSE_KEEP = "keep";
    private static final String CONFIRM_CSV = "csv";
    private static final String CONFIRM_TURN_OFF = "turn_off";
    private static final int[] KEEP = {1, 2, 3, 5, 10, 20, 50, AutoBackup.MAX_KEEP};

    private AutoBackupViewModel mModel;
    private FragmentAutoBackupBinding mBinding;

    private final ExternalPicker mPicker = new ExternalPicker(this);
    /** Starts in the folder used last, if there is one. */
    private final ActivityResultLauncher<Uri> mPickFolder = registerForActivityResult(
        new ActivityResultContracts.OpenDocumentTree(),
        folder -> {
            if (folder != null) onFolderPicked(folder);
        });

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        mModel = new ViewModelProvider(requireActivity()).get(AutoBackupViewModel.class);
    }

    @NonNull
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        mBinding = FragmentAutoBackupBinding.inflate(inflater, container, false);
        return mBinding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        mBinding.enabled.setOnSwitched(on -> {
            if (on) {
                pickFolder();
            } else {
                ConfirmDialog.ask(this, CONFIRM_TURN_OFF,
                    getString(R.string.auto_backup_turn_off_title),
                    getString(R.string.auto_backup_turn_off_message),
                    getString(R.string.auto_backup_turn_off_action));
            }
        });
        ConfirmDialog.onConfirmed(this, CONFIRM_TURN_OFF, mModel::turnOff);

        mBinding.backUpNow.setOnClickListener(v -> backUpNow());
        mBinding.folder.setOnClickListener(v -> pickFolder());

        Frequency[] frequencies = Frequency.values();
        mBinding.frequency.setOnClickListener(v -> {
            String[] options = new String[frequencies.length];
            for (int i = 0; i < options.length; i++) options[i] = getString(frequencies[i].label);
            ChoiceDialog.ask(this, CHOOSE_FREQUENCY, getString(R.string.auto_backup_frequency),
                options, mModel.current().frequency.ordinal());
        });
        ChoiceDialog.onChosen(this, CHOOSE_FREQUENCY,
            index -> mModel.setFrequency(frequencies[index]));

        mBinding.keep.setOnClickListener(v -> {
            String[] options = new String[KEEP.length];
            int current = -1;
            for (int i = 0; i < KEEP.length; i++) {
                options[i] = NumberFormat.getInstance().format(KEEP[i]);
                if (KEEP[i] == mModel.current().keep) current = i;
            }
            ChoiceDialog.ask(
                this, CHOOSE_KEEP, getString(R.string.auto_backup_keep), options, current);
        });
        ChoiceDialog.onChosen(this, CHOOSE_KEEP, index -> mModel.setKeep(KEEP[index]));

        mBinding.encrypted.setOnSwitched(on -> {
            if (!on) {
                ConfirmDialog.ask(this, CONFIRM_CSV, getString(R.string.auto_backup_csv_title),
                    getString(R.string.auto_backup_csv_message),
                    getString(R.string.auto_backup_csv_action));
            } else if (mModel.current().enabled) {
                askForPassword();
            } else {
                mModel.setEncrypted();
            }
        });
        ConfirmDialog.onConfirmed(this, CONFIRM_CSV, mModel::setPlainCsv);
        mBinding.changePassword.setOnClickListener(v -> askForPassword());

        mModel.state.observe(getViewLifecycleOwner(), this::show);
        mModel.busy.observe(getViewLifecycleOwner(), busy -> show(mModel.current()));
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        mBinding = null;
    }

    /** One backup, also on a double tap. */
    private void backUpNow() {
        if (!Boolean.TRUE.equals(mModel.busy.getValue())) mModel.backUpNow();
    }

    private void pickFolder() {
        mPicker.open(() -> mPickFolder.launch(mModel.current().folder));
    }

    private void onFolderPicked(Uri folder) {
        AutoBackup.State state = mModel.current();
        if (state.enabled) mModel.setFolder(folder);
        else if (!state.encrypted) mModel.turnOn(folder, null);
        else BackupPasswordSheet.show(this, BackupPasswordSheet.Purpose.TURN_ON, folder);
    }

    private void askForPassword() {
        BackupPasswordSheet.show(this, BackupPasswordSheet.Purpose.CHANGE, null);
    }

    private void show(AutoBackup.State state) {
        boolean busy = state.running || Boolean.TRUE.equals(mModel.busy.getValue());
        mBinding.progress.setVisibility(busy ? View.VISIBLE : View.GONE);
        for (View row : new View[] {mBinding.enabled, mBinding.backUpNow, mBinding.folder,
            mBinding.frequency, mBinding.keep, mBinding.encrypted, mBinding.changePassword,
            mBinding.solve}) {
            row.setEnabled(!busy);
        }

        mBinding.enabled.setChecked(state.enabled);
        showOnlyIf(state.enabled, mBinding.status, mBinding.folder);
        mBinding.lastSuccess.setSummary(state.running ? getString(R.string.auto_backup_running)
            : state.lastSuccess == null ? getString(R.string.auto_backup_none_yet)
            : Ui.formatDateTime(requireContext(), state.lastSuccess));
        mBinding.folder.setSummary(state.folderName.isEmpty()
            ? getString(R.string.auto_backup_folder_chosen) : state.folderName);
        mBinding.frequency.setSummary(getString(state.frequency.label));
        mBinding.keep.setSummary(getResources().getQuantityString(
            R.plurals.auto_backup_keep_summary, state.keep, state.keep));
        mBinding.encrypted.setChecked(state.encrypted);
        mBinding.encrypted.setSummary(getString(state.encrypted
            ? R.string.auto_backup_encrypted_on : R.string.auto_backup_encrypted_off));
        showOnlyIf(state.enabled && state.encrypted, mBinding.changePassword);
        showProblem(state);
    }

    private void showProblem(AutoBackup.State state) {
        Problem problem = state.enabled ? state.problem : null;
        showOnlyIf(problem != null, mBinding.problem);
        if (problem == null) return;
        mBinding.problemText.setText(problem.text);
        showOnlyIf(state.problemSince != null, mBinding.problemSince);
        if (state.problemSince != null) {
            mBinding.problemSince.setText(getString(R.string.auto_backup_problem_since,
                Ui.formatDateTime(requireContext(), state.problemSince)));
        }
        switch (problem) {
            case FOLDER_LOST:
                mBinding.solve.setText(R.string.auto_backup_choose_folder);
                mBinding.solve.setOnClickListener(v -> pickFolder());
                break;
            case PASSWORD_LOST:
                mBinding.solve.setText(R.string.auto_backup_enter_password);
                mBinding.solve.setOnClickListener(v -> askForPassword());
                break;
            default:
                mBinding.solve.setText(R.string.auto_backup_try_again);
                mBinding.solve.setOnClickListener(v -> backUpNow());
                break;
        }
    }

    private static void showOnlyIf(boolean condition, View... views) {
        for (View view : views) view.setVisibility(condition ? View.VISIBLE : View.GONE);
    }
}
