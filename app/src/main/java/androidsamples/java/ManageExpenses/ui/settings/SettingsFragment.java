package androidsamples.java.ManageExpenses.ui.settings;

import android.content.pm.PackageManager;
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

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

import androidsamples.java.ManageExpenses.NavSettingsDirections;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.backup.AutoBackup;
import androidsamples.java.ManageExpenses.data.backup.BackupJob;
import androidsamples.java.ManageExpenses.data.backup.SettingsBackup;
import androidsamples.java.ManageExpenses.data.model.ExpenseGroup;
import androidsamples.java.ManageExpenses.data.model.RecurringItem;
import androidsamples.java.ManageExpenses.data.model.TrashItem;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.databinding.FragmentSettingsBinding;
import androidsamples.java.ManageExpenses.lock.AppLock;
import androidsamples.java.ManageExpenses.logic.money.Currencies;
import androidsamples.java.ManageExpenses.logic.money.Rates;
import androidsamples.java.ManageExpenses.ui.backup.BackupPasswordSheet;
import androidsamples.java.ManageExpenses.ui.backup.FileImport;
import androidsamples.java.ManageExpenses.ui.backup.TransferViewModel;
import androidsamples.java.ManageExpenses.ui.common.ChoiceDialog;
import androidsamples.java.ManageExpenses.ui.common.ConfirmDialog;
import androidsamples.java.ManageExpenses.ui.common.ExternalPicker;
import androidsamples.java.ManageExpenses.ui.common.PickerSheet;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.common.Undo;
import androidsamples.java.ManageExpenses.ui.groups.HomeTotal;
import androidsamples.java.ManageExpenses.ui.groups.HomeTotalChooser;
import androidsamples.java.ManageExpenses.ui.theme.ColourThemeSheet;
import androidsamples.java.ManageExpenses.ui.theme.ThemePrefs;

/**
 * The settings. The sections and rows are in fragment_settings.xml; there is one method here for
 * each section, which says what its rows show and do.
 */
public class SettingsFragment extends Fragment {
    private static final String CHOOSE_MODE = "mode";
    private static final String CHOOSE_CURRENCY = "currency";
    private static final String CHOOSE_RATE = "rate_of";
    private static final String CONFIRM_DELETE_ALL = "delete_all";
    private static final DateTimeFormatter FILE_NAME_DATE =
        DateTimeFormatter.ofPattern("uuuuMMdd_HHmmss", Locale.US);

    private SettingsViewModel mViewModel;
    private TransferViewModel mTransfers;
    private FragmentSettingsBinding mBinding;

    private final ExternalPicker mPicker = new ExternalPicker(this);

    private final ActivityResultLauncher<String> mPickBackupFile = registerForActivityResult(
        new ActivityResultContracts.CreateDocument(BackupJob.MIME_TYPE),
        file -> {
            if (file != null) {
                BackupPasswordSheet.show(this, BackupPasswordSheet.Purpose.SAVE, file);
            }
        });

    private final ActivityResultLauncher<String> mPickExportFile = registerForActivityResult(
        new ActivityResultContracts.CreateDocument("text/csv"),
        file -> {
            if (file != null) mTransfers.exportCsv(file);
        });

    private final FileImport mImport = new FileImport(this, mPicker);

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        mViewModel = new ViewModelProvider(this).get(SettingsViewModel.class);
        mTransfers = new ViewModelProvider(requireActivity()).get(TransferViewModel.class);
    }

    @NonNull
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        mBinding = FragmentSettingsBinding.inflate(inflater, container, false);
        return mBinding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        setUpOrganise();
        setUpBackup();
        setUpMoney();
        setUpAppLock();
        setUpAppearance();
        setUpData();
        setUpAbout();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        mBinding = null;
    }

    private void setUpAppearance() {
        ThemePrefs.Mode[] modes = ThemePrefs.Mode.values();
        mBinding.mode.setOnClickListener(v -> {
            String[] options = new String[modes.length];
            for (int i = 0; i < modes.length; i++) options[i] = getString(modes[i].label);
            ChoiceDialog.ask(this, CHOOSE_MODE, getString(R.string.settings_mode), options,
                ThemePrefs.mode(requireContext()).ordinal());
        });
        ChoiceDialog.onChosen(this, CHOOSE_MODE, index -> {
            // Not every change creates the screen again: "dark" may be what the phone has anyway.
            mBinding.mode.setSummary(getString(modes[index].label));
            ThemePrefs.setMode(requireContext(), modes[index]);
        });

        mBinding.colourTheme.setOnClickListener(v -> ColourThemeSheet.show(this));

        HomeTotalChooser chooser = new HomeTotalChooser(this, this::showAppearance);
        mBinding.homeTotal.setOnClickListener(v -> chooser.show());
        SettingsBackup.restored().observe(getViewLifecycleOwner(), count -> showAppearance());
    }

    private void showAppearance() {
        mBinding.mode.setSummary(getString(ThemePrefs.mode(requireContext()).label));
        mBinding.colourTheme.setSummary(getString(ThemePrefs.colourTheme(requireContext()).label));
        mBinding.homeTotal.setSummary(HomeTotal.get(requireContext()).describe(requireContext()));
    }

    private void setUpMoney() {
        mViewModel.rates.observe(getViewLifecycleOwner(), rates -> mBinding.currency.setSummary(
            getString(R.string.settings_currency_summary,
                Currencies.name(requireContext(), rates.main), rates.main)));
        mBinding.currency.setOnClickListener(v -> {
            Rates rates = mViewModel.rates.getValue();
            if (rates == null) return;
            PickerSheet.currencies(CHOOSE_CURRENCY).title(getString(R.string.settings_currency))
                .selectedCurrency(rates.main).show(this);
        });
        PickerSheet.onPicked(this, CHOOSE_CURRENCY, picked -> {
            if (!picked.codes.isEmpty()) changeCurrency(picked.codes.get(0));
        });
        mBinding.rates.setOnClickListener(v -> PickerSheet.currencies(CHOOSE_RATE)
            .title(getString(R.string.settings_rates)).withRates().show(this));
        PickerSheet.onPicked(this, CHOOSE_RATE, picked -> {
            Rates rates = mViewModel.rates.getValue();
            if (rates == null || picked.codes.isEmpty()) return;
            RateSheet.show(this, rates, picked.codes.get(0), false);
        });
    }

    /** Asks what the new currency is worth, unless there is nothing to convert yet. */
    private void changeCurrency(String currency) {
        ExpenseRepository repository = ExpenseRepository.getInstance();
        repository.isEmpty(empty -> {
            Rates rates = mViewModel.rates.getValue();
            if (rates == null || currency.equals(rates.main)) return;
            if (empty) repository.changeCurrency(currency, null, done -> {});
            else if (isAdded() && !isStateSaved()) RateSheet.show(this, rates, currency, true);
        });
    }

    private void setUpOrganise() {
        mBinding.categories.setOnClickListener(v -> Ui.navigate(this,
            SettingsFragmentDirections.openLabels(true, getString(R.string.settings_categories))));
        mBinding.types.setOnClickListener(v -> Ui.navigate(this,
            SettingsFragmentDirections.openLabels(false, getString(R.string.settings_types))));
        mBinding.tags.setOnClickListener(v -> Ui.navigate(this,
            SettingsFragmentDirections.openTags()));
        mBinding.recurring.setOnClickListener(v -> Ui.navigate(this,
            SettingsFragmentDirections.openRecurring()));
    }

    private void setUpAppLock() {
        // The switch moves only when the PIN has been set, or entered to turn the lock off.
        mBinding.appLock.setOnSwitched(on -> {
            if (on) AppLock.startSetup(requireActivity());
            else AppLock.startTurnOff(requireActivity());
        });
        mBinding.changePin.setOnClickListener(v -> AppLock.startChangePin(requireActivity()));
        mBinding.changeQuestion.setOnClickListener(
            v -> AppLock.startChangeQuestion(requireActivity()));
        AppLock.enabled().observe(getViewLifecycleOwner(), on -> {
            mBinding.appLock.setChecked(on);
            int visibility = on ? View.VISIBLE : View.GONE;
            mBinding.changePin.setVisibility(visibility);
            mBinding.changeQuestion.setVisibility(visibility);
        });
    }

    private static String fileName(String extension) {
        return "expenses_" + FILE_NAME_DATE.format(LocalDateTime.now()) + extension;
    }

    private void setUpBackup() {
        mBinding.encryptedBackup.setOnClickListener(v -> mPicker.open(
            () -> mPickBackupFile.launch(fileName(BackupJob.EXTENSION))));

        mBinding.autoBackup.setOnClickListener(v -> Ui.navigate(this,
            NavSettingsDirections.openAutoBackup()));
        AutoBackup.getInstance().getState().observe(getViewLifecycleOwner(), state -> {
            if (state.enabled && state.problem != null) {
                mBinding.autoBackup.setProblem(getString(state.problem.text));
            } else {
                mBinding.autoBackup.setSummary(describe(state));
            }
        });

        mBinding.exportCsv.setOnClickListener(v -> mPicker.open(
            () -> mPickExportFile.launch(fileName(".csv"))));
        mBinding.importCsv.setOnClickListener(v -> mImport.start());
        mImport.onViewCreated();

        mBinding.unreadableRows.setOnClickListener(v -> Ui.navigate(this,
            NavSettingsDirections.openImportRows()));
        mViewModel.unreadableRows.observe(getViewLifecycleOwner(), rows -> {
            int count = rows.size();
            mBinding.unreadableRows.setVisibility(count > 0 ? View.VISIBLE : View.GONE);
            mBinding.unreadableRows.setSummary(getResources().getQuantityString(
                R.plurals.import_rows_summary, count, count));
        });
    }

    private String describe(AutoBackup.State state) {
        if (!state.enabled) return getString(R.string.auto_backup_off);
        String frequency = getString(state.frequency.label);
        return state.lastSuccess == null ? frequency : getString(R.string.auto_backup_summary,
            frequency, Ui.formatShortDate(requireContext(), state.lastSuccess));
    }

    private void setUpData() {
        mBinding.trash.setOnClickListener(v -> Ui.navigate(this,
            SettingsFragmentDirections.openTrash()));

        mBinding.deleteAll.setOnClickListener(v -> confirmDeleteAll());
        Undo undo = Undo.of(this);
        ConfirmDialog.onConfirmed(this, CONFIRM_DELETE_ALL,
            () -> ExpenseRepository.getInstance().deleteAll(undo::offer));

        mViewModel.groups.observe(getViewLifecycleOwner(), groups -> enableData());
        mViewModel.rules.observe(getViewLifecycleOwner(), rules -> enableData());
        mTransfers.busy.observe(getViewLifecycleOwner(), busy -> {
            mBinding.progress.setVisibility(busy ? View.VISIBLE : View.GONE);
            enableData();
        });
    }

    private void enableData() {
        boolean busy = Boolean.TRUE.equals(mTransfers.busy.getValue());
        List<ExpenseGroup> groups = mViewModel.groups.getValue();
        boolean hasGroups = groups != null && !groups.isEmpty();
        // Until the groups have been read, nobody knows whether there are none.
        boolean isEmpty = groups != null && groups.isEmpty();
        mBinding.exportCsv.setEnabled(hasGroups && !busy);
        mBinding.exportCsv.setSummary(getString(
            isEmpty ? R.string.settings_no_groups : R.string.settings_export_hint));
        mBinding.encryptedBackup.setEnabled(!busy);
        mBinding.importCsv.setEnabled(!busy);
        // The question says how many recurring expenses will be paused.
        mBinding.deleteAll.setEnabled(hasGroups && !busy && mViewModel.rules.getValue() != null);
        mBinding.deleteAll.setSummary(getString(
            isEmpty ? R.string.settings_no_groups : R.string.settings_delete_all_hint));
    }

    private void confirmDeleteAll() {
        List<ExpenseGroup> groups = mViewModel.groups.getValue();
        List<RecurringItem> rules = mViewModel.rules.getValue();
        if (groups == null || rules == null) return;
        int count = groups.size();
        String message = getResources().getQuantityString(
            R.plurals.delete_all_message, count, count, TrashItem.DAYS_KEPT);
        int running = 0;
        LocalDate today = LocalDate.now();
        for (RecurringItem item : rules) if (item.rule.isRunning(today)) running++;
        if (running > 0) {
            message += " " + getResources().getQuantityString(
                R.plurals.rules_will_be_paused, running, running);
        }
        ConfirmDialog.askToDelete(this, CONFIRM_DELETE_ALL, getString(R.string.delete_all_title),
            message, getString(R.string.delete_all));
    }

    private void setUpAbout() {
        try {
            String version = requireContext().getPackageManager()
                .getPackageInfo(requireContext().getPackageName(), 0).versionName;
            mBinding.about.setSummary(getString(R.string.settings_version, version));
        } catch (PackageManager.NameNotFoundException e) {
            throw new IllegalStateException(e); // an app always finds itself
        }
    }
}
