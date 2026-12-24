package androidsamples.java.ManageExpenses.ui.backup;

import android.graphics.Rect;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.AttrRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.color.MaterialColors;
import com.google.android.material.textfield.TextInputEditText;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.backup.FileTags;
import androidsamples.java.ManageExpenses.data.model.GroupSummary;
import androidsamples.java.ManageExpenses.data.model.ImportRow;
import androidsamples.java.ManageExpenses.databinding.FragmentImportRowEditorBinding;
import androidsamples.java.ManageExpenses.logic.money.AppCurrency;
import androidsamples.java.ManageExpenses.logic.money.Calculator;
import androidsamples.java.ManageExpenses.logic.money.Currencies;
import androidsamples.java.ManageExpenses.logic.money.Money;
import androidsamples.java.ManageExpenses.ui.common.ChoiceDialog;
import androidsamples.java.ManageExpenses.ui.common.DatePicker;
import androidsamples.java.ManageExpenses.ui.common.EditorSheet;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.expenses.ExpenseAdapter;

/** Corrects a row of an imported file that could not be read, and adds its expense. */
public class ImportRowEditorFragment extends EditorSheet {
    private static final String DATE_PICKER = "date_picker";
    private static final String CHOOSE_GROUP = "group";
    /** As for every expense that is typed in. */
    private static final int MAX_TITLE_LENGTH = 200;

    private ImportRowEditorViewModel mViewModel;
    private FragmentImportRowEditorBinding mBinding;
    private DatePicker mDatePicker;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        mViewModel = new ViewModelProvider(this).get(ImportRowEditorViewModel.class);
    }

    @Override
    protected boolean opensKeyboard() {
        return false; // often only the date is wrong
    }

    @NonNull
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        mBinding = FragmentImportRowEditorBinding.inflate(inflater, container, false);
        return mBinding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        prepareForErrors(mBinding.titleLayout);
        prepareForErrors(mBinding.amountLayout);
        prepareForErrors(mBinding.groupLayout);
        allowSums(mBinding.amount);
        mBinding.group.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable s) {
                showWhetherGroupIsNew();
            }
        });
        mBinding.groupLayout.setEndIconOnClickListener(v -> chooseGroup());
        ChoiceDialog.onChosen(this, CHOOSE_GROUP, index -> {
            List<GroupSummary> groups = mViewModel.groups.getValue();
            if (groups == null || index >= groups.size()) return;
            mBinding.group.setText(groups.get(index).group.name);
            mBinding.group.setSelection(mBinding.group.length());
        });
        mDatePicker = new DatePicker(this, DATE_PICKER, date -> {
            mViewModel.setDate(date);
            if (mViewModel.row() != null) showDate(mViewModel.row());
        });
        mBinding.date.setOnClickListener(v -> {
            LocalDateTime date = mViewModel.getDateTime();
            mDatePicker.show(date == null ? null : date.toLocalDate());
        });
        mBinding.buttons.save.setText(R.string.add);
        mBinding.buttons.save.setOnClickListener(v -> add());
        mBinding.buttons.cancel.setOnClickListener(v -> dismiss());

        mViewModel.rows.observe(getViewLifecycleOwner(), rows -> showRow());
        mViewModel.groups.observe(getViewLifecycleOwner(), groups -> showWhetherGroupIsNew());
        mViewModel.busy.observe(getViewLifecycleOwner(), busy -> showReady());
        mViewModel.added.observe(getViewLifecycleOwner(), added -> {
            if (added) {
                Ui.showMessage(requireActivity(), getString(R.string.import_row_added,
                    ExpenseAdapter.titleOf(requireContext(), textOf(mBinding.title)),
                    textOf(mBinding.group)));
            }
            dismiss();
        });
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        mBinding = null;
    }

    private void showRow() {
        ImportRow row = mViewModel.row();
        if (row == null) {
            if (!mViewModel.isBusy()) dismiss(); // else this sheet has just added its expense
            return;
        }
        mBinding.heading.setText(getString(R.string.import_row_title, row.lineNumber));
        mBinding.reason.setText(row.reason.text);
        mBinding.rawText.setText(row.rawText);
        mBinding.rawText.setContentDescription(getString(R.string.import_row_raw, row.rawText));
        mBinding.groupHint.setVisibility(
            ImportRowEditorViewModel.isGroup(row) ? View.VISIBLE : View.GONE);
        Long amount = ImportRowEditorViewModel.amountOf(row);
        if (amount == null && row.amountText != null && !row.amountText.isEmpty()
            && !ImportRowEditorViewModel.isGroup(row)) {
            mBinding.amountLayout.setHelperText(
                getString(R.string.import_row_in_file, row.amountText));
        }
        if (row.currency != null && !row.currency.equals(AppCurrency.get(requireContext()))) {
            mBinding.amountLayout.setPrefixText(
                Currencies.symbol(requireContext(), row.currency) + " ");
        }
        List<String> tags = FileTags.namesIn(row.tags);
        mBinding.tags.setText(
            getString(R.string.tags_names, TextUtils.join(getString(R.string.list_separator), tags)));
        mBinding.tags.setVisibility(
            tags.isEmpty() || ImportRowEditorViewModel.isGroup(row) ? View.GONE : View.VISIBLE);
        if (!mViewModel.isReady()) {
            mBinding.title.setText(ImportRowEditorViewModel.titleOf(row));
            if (amount != null) mBinding.amount.setText(Money.format(amount));
            mBinding.group.setText(row.groupName);
            mViewModel.onFieldsFilled(row);
        }
        showDate(row);
        showReady();
    }

    private void showReady() {
        boolean ready = mViewModel.isReady() && !mViewModel.isBusy();
        mBinding.date.setEnabled(ready);
        mBinding.buttons.save.setEnabled(ready);
    }

    private void showDate(ImportRow row) {
        LocalDateTime date = mViewModel.getDateTime();
        if (date == null) {
            mBinding.date.setText(R.string.import_row_choose_date);
            mBinding.date.setContentDescription(null);
        } else {
            String text = Ui.formatDate(requireContext(), date);
            mBinding.date.setText(text);
            mBinding.date.setContentDescription(getString(R.string.expense_date, text));
        }
        boolean unreadable = row.dateText != null && !row.dateText.isEmpty()
            && row.readDate() == null;
        showDateHint(unreadable ? getString(R.string.import_row_in_file, row.dateText) : null,
            com.google.android.material.R.attr.colorOnSurfaceVariant);
    }

    private void showDateHint(@Nullable String text, @AttrRes int colour) {
        mBinding.dateHint.setText(text);
        mBinding.dateHint.setTextColor(MaterialColors.getColor(mBinding.dateHint, colour));
        mBinding.dateHint.setVisibility(text == null ? View.GONE : View.VISIBLE);
    }

    private void chooseGroup() {
        List<GroupSummary> groups = mViewModel.groups.getValue();
        if (groups == null || groups.isEmpty()) return;
        String[] names = new String[groups.size()];
        for (int i = 0; i < names.length; i++) names[i] = groups.get(i).group.name;
        ChoiceDialog.ask(this, CHOOSE_GROUP, getString(R.string.import_row_choose_group), names,
            indexOf(textOf(mBinding.group), groups));
    }

    /** @return -1 if there is no group with this name */
    private static int indexOf(String name, List<GroupSummary> groups) {
        for (int i = 0; i < groups.size(); i++) if (groups.get(i).group.name.equals(name)) return i;
        return -1;
    }

    private void showWhetherGroupIsNew() {
        List<GroupSummary> groups = mViewModel.groups.getValue();
        if (groups == null) return;
        String name = textOf(mBinding.group);
        mBinding.groupLayout.setEndIconVisible(!groups.isEmpty());
        mBinding.groupLayout.setHelperText(!name.isEmpty() && indexOf(name, groups) < 0
            ? getString(R.string.import_row_new_group) : null);
    }

    private static String textOf(TextInputEditText field) {
        return Objects.requireNonNull(field.getText()).toString().trim();
    }

    private void add() {
        ImportRow row = mViewModel.row();
        if (row == null || !mViewModel.isReady() || mViewModel.isBusy()) return;
        String title = textOf(mBinding.title);
        String amountText = textOf(mBinding.amount);
        String group = textOf(mBinding.group);
        // What the file says is accepted as it is, as the import does: old versions allowed expenses
        // without a title and amounts of zero.
        Long fileAmount = ImportRowEditorViewModel.amountOf(row);
        boolean asInFile = fileAmount != null && amountText.equals(Money.format(fileAmount));
        Calculator.Result typed = Calculator.evaluate(amountText);
        long amount = asInFile ? fileAmount : typed.amountMinor;
        String titleError = title.equals(ImportRowEditorViewModel.titleOf(row))
            ? null : titleError(title);
        String amountError = asInFile ? null
            : typed.status == Calculator.Status.OK && amount == 0
            ? getString(R.string.amount_zero) : describeError(typed);

        // From the bottom to the top, so that the first field with an error gets the focus.
        boolean dateMissing = mViewModel.getDateTime() == null;
        if (dateMissing) {
            showDateHint(getString(R.string.import_row_date_missing),
                androidx.appcompat.R.attr.colorError);
            // Later, when it has got its new height.
            View hint = mBinding.dateHint;
            hint.post(() -> hint.requestRectangleOnScreen(
                new Rect(0, 0, hint.getWidth(), hint.getHeight()), true));
        }
        if (group.isEmpty()) {
            showError(mBinding.groupLayout, getString(R.string.import_row_group_missing));
        }
        if (amountError != null) showError(mBinding.amountLayout, amountError);
        if (titleError != null) showError(mBinding.titleLayout, titleError);
        if (dateMissing || group.isEmpty() || amountError != null || titleError != null) return;
        mViewModel.add(title, amount, group);
    }

    @Nullable
    private String titleError(String title) {
        if (title.isEmpty()) return getString(R.string.title_missing);
        return title.length() <= MAX_TITLE_LENGTH ? null : getResources().getQuantityString(
            R.plurals.title_too_long, MAX_TITLE_LENGTH, MAX_TITLE_LENGTH);
    }
}
