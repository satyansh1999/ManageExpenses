package androidsamples.java.ManageExpenses;

import android.content.Context;
import android.content.Intent;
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

import androidsamples.java.ManageExpenses.databinding.FragmentSettingsBinding;

/**
 * The settings. The sections and rows are in fragment_settings.xml; there is one method here for
 * each section, which says what its rows show and do.
 */
public class SettingsFragment extends Fragment {
    private static final String CHOOSE_MODE = "mode";
    private static final String CONFIRM_IMPORT = "import";
    private static final String CONFIRM_DELETE_ALL = "delete_all";
    private static final DateTimeFormatter FILE_NAME_DATE =
        DateTimeFormatter.ofPattern("uuuuMMdd_HHmmss", Locale.US);

    private SettingsViewModel mViewModel;
    private TransferViewModel mTransfers;
    private FragmentSettingsBinding mBinding;

    private final ActivityResultLauncher<String> mPickExportFile = registerForActivityResult(
        new ActivityResultContracts.CreateDocument("text/csv"),
        file -> {
            if (file != null) mTransfers.exportCsv(file);
        });

    private final ActivityResultLauncher<String[]> mPickImportFile = registerForActivityResult(
        new ActivityResultContracts.OpenDocument() {
            @NonNull
            @Override
            public Intent createIntent(@NonNull Context context, @NonNull String[] types) {
                // Leaves out online documents that cannot be read as a file.
                return super.createIntent(context, types).addCategory(Intent.CATEGORY_OPENABLE);
            }
        },
        file -> {
            if (file != null) mTransfers.importCsv(file);
        });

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
        setUpAppearance();
        setUpOrganise();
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
        ThemePrefs.Mode mode = ThemePrefs.mode(requireContext());
        mBinding.mode.setSummary(getString(mode.label));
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

        mBinding.colourTheme.setSummary(getString(ThemePrefs.colourTheme(requireContext()).label));
        mBinding.colourTheme.setOnClickListener(v -> ColourThemeSheet.show(this));
    }

    private void setUpOrganise() {
        mBinding.categories.setOnClickListener(v -> Ui.navigate(this,
            SettingsFragmentDirections.openLabels(true, getString(R.string.settings_categories))));
        mBinding.types.setOnClickListener(v -> Ui.navigate(this,
            SettingsFragmentDirections.openLabels(false, getString(R.string.settings_types))));
        mBinding.recurring.setOnClickListener(v -> Ui.navigate(this,
            SettingsFragmentDirections.openRecurring()));
    }

    private void setUpData() {
        mBinding.exportCsv.setOnClickListener(v -> mPickExportFile.launch(
            "expenses_" + FILE_NAME_DATE.format(LocalDateTime.now()) + ".csv"));
        mBinding.importCsv.setOnClickListener(v -> ConfirmDialog.ask(this, CONFIRM_IMPORT,
            getString(R.string.import_csv), getString(R.string.import_message),
            getString(R.string.choose_file)));
        // Files are not filtered by type: many phones do not recognise CSV files as such.
        ConfirmDialog.onConfirmed(this, CONFIRM_IMPORT,
            () -> mPickImportFile.launch(new String[] {"*/*"}));

        mBinding.unreadableRows.setOnClickListener(v -> Ui.navigate(this,
            NavSettingsDirections.openImportRows()));
        mViewModel.unreadableRows.observe(getViewLifecycleOwner(), rows -> {
            int count = rows.size();
            mBinding.unreadableRows.setVisibility(count > 0 ? View.VISIBLE : View.GONE);
            mBinding.unreadableRows.setSummary(getResources().getQuantityString(
                R.plurals.import_rows_summary, count, count));
        });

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
        mBinding.exportCsv.setEnabled(hasGroups && !busy);
        mBinding.importCsv.setEnabled(!busy);
        // The question says how many recurring expenses will be paused.
        mBinding.deleteAll.setEnabled(hasGroups && !busy && mViewModel.rules.getValue() != null);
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
