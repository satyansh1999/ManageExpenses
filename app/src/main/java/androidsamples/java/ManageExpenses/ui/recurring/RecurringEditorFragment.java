package androidsamples.java.ManageExpenses.ui.recurring;

import android.content.Context;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.lifecycle.ViewModelProvider;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.model.RecurringRule;
import androidsamples.java.ManageExpenses.data.repository.RecurringResult;
import androidsamples.java.ManageExpenses.databinding.FragmentRecurringEditorBinding;
import androidsamples.java.ManageExpenses.lock.AppLock;
import androidsamples.java.ManageExpenses.logic.money.Money;
import androidsamples.java.ManageExpenses.ui.common.ChoiceDialog;
import androidsamples.java.ManageExpenses.ui.common.ConfirmDialog;
import androidsamples.java.ManageExpenses.ui.common.DatePicker;
import androidsamples.java.ManageExpenses.ui.common.EditorSheet;
import androidsamples.java.ManageExpenses.ui.common.PickerSheet;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.editor.ExpenseFields;
import androidsamples.java.ManageExpenses.ui.editor.NoteLimit;
import androidsamples.java.ManageExpenses.ui.editor.TagField;

/**
 * Adds, changes or deletes a recurring expense, in a sheet over the list. Also opens over the editor
 * of an expense, to repeat that one; see {@link #repeat}.
 */
public class RecurringEditorFragment extends EditorSheet {
    private static final String REPEAT = "repeat";
    private static final String START_PICKER = "start_picker";
    private static final String END_PICKER = "end_picker";
    private static final String GROUP_PICKER = "group_picker";
    private static final String CHOOSE_UNIT = "unit";
    private static final String CONFIRM_PAST = "add_past";
    private static final String CONFIRM_DELETE = "delete_rule";

    private RecurringEditorViewModel mViewModel;
    private FragmentRecurringEditorBinding mBinding;
    private ExpenseFields mFields;
    private TagField mTagField;

    /**
     * Opens the editor for a new rule whose first expense is an existing one, or for the rule that the
     * expense already belongs to. The screen stays as it is below, with everything typed into it.
     */
    public static void repeat(@NonNull Fragment screen, @NonNull UUID expenseId) {
        FragmentManager fragments = screen.getChildFragmentManager();
        if (fragments.findFragmentByTag(REPEAT) != null) return; // double tap
        RecurringEditorFragment editor = new RecurringEditorFragment();
        editor.setArguments(
            new RecurringEditorFragmentArgs.Builder().setExpenseId(expenseId).build().toBundle());
        editor.showNow(fragments, REPEAT);
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        mViewModel = new ViewModelProvider(this).get(RecurringEditorViewModel.class);
    }

    @Override
    protected boolean opensKeyboard() {
        return mViewModel.isNew() && !mViewModel.isFromExpense();
    }

    @Nullable
    @Override
    protected View opener() {
        return opensKeyboard() ? addButton() : null;
    }

    @Override
    protected boolean guardsChanges() {
        return true;
    }

    @NonNull
    @Override
    protected List<String> content() {
        List<String> content = new ArrayList<>(mFields.content());
        content.add(textOf(mBinding.every));
        content.add(textOf(mBinding.note));
        content.add(mViewModel.choices());
        return content;
    }

    @Override
    protected boolean isSaving() {
        return Boolean.TRUE.equals(mViewModel.busy.getValue());
    }

    @NonNull
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        mBinding = FragmentRecurringEditorBinding.inflate(inflater, container, false);
        return mBinding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        keepFocusVisible(mBinding.fields);
        prepareForErrors(mBinding.everyLayout);
        mFields = new ExpenseFields(this, view, mViewModel.labels(), mViewModel.currency());
        mTagField = new TagField(this, mBinding.tagField, mBinding.chips, mViewModel.tags(),
            mFields::title, () -> {});
        mViewModel.tagsLoaded.observe(getViewLifecycleOwner(), loaded -> {
            mTagField.show();
            showReady();
        });
        NoteLimit.setUp(mBinding.noteLayout, mBinding.note);
        if (savedInstanceState == null) {
            mBinding.every.setText("1");
            if (opensKeyboard()) mBinding.expense.amount.requestFocus();
        }
        setUpInterval();
        setUpDates();
        setUpGroup();

        mBinding.bottom.buttons.cancel.setOnClickListener(v -> dismiss());
        mBinding.bottom.buttons.save.setOnClickListener(v -> save(false));
        ConfirmDialog.onConfirmed(this, CONFIRM_PAST, () -> save(true));
        mBinding.delete.setOnClickListener(v -> {
            if (mViewModel.canSave()) confirmDelete();
        });
        ConfirmDialog.onConfirmed(this, CONFIRM_DELETE, mViewModel::delete);

        mViewModel.getLoaded().observe(getViewLifecycleOwner(), rule -> {
            if (rule == null) close(mViewModel.isFromExpense()
                ? R.string.expense_gone : R.string.rule_gone);
            else if (!mViewModel.isReady()) fill(rule);
        });
        mViewModel.busy.observe(getViewLifecycleOwner(), busy -> showReady());
        mViewModel.pastToConfirm.observe(getViewLifecycleOwner(), count -> {
            if (count == null) return;
            mViewModel.pastToConfirm.setValue(null);
            ConfirmDialog.ask(this, CONFIRM_PAST, getString(R.string.add_past_title),
                getResources().getQuantityString(R.plurals.add_past_message, count, count),
                getString(R.string.add));
        });
        mViewModel.saved.observe(getViewLifecycleOwner(), result -> {
            if (result == null) return;
            mViewModel.saved.setValue(null);
            onResult(result);
        });
        mViewModel.deleted.observe(getViewLifecycleOwner(), deleted -> dismiss());
        showReady();
        if (savedInstanceState == null && mViewModel.isReady()) rememberContent();
    }

    /** The text of an error is saved with the views, but not that it was visible. */
    @Override
    public void onViewStateRestored(@Nullable Bundle savedInstanceState) {
        super.onViewStateRestored(savedInstanceState);
        mBinding.datesError.setVisibility(
            mBinding.datesError.length() == 0 ? View.GONE : View.VISIBLE);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        mBinding = null;
    }

    private void fill(RecurringRule rule) {
        mBinding.expense.title.setText(rule.title);
        mBinding.expense.amount.setText(Money.format(rule.amountMinor));
        mBinding.every.setText(String.valueOf(rule.every));
        mBinding.note.setText(rule.note);
        mViewModel.onFieldsFilled(rule);
        mFields.labels.show();
        mFields.currency.show();
        showInterval();
        showReady();
        rememberContent();
    }

    private void close(int message) {
        tell(getString(message));
        dismiss();
    }

    /** Over another sheet, a message at the bottom of the screen would be hidden. */
    private void tell(String text) {
        if (mViewModel.isFromExpense()) {
            Context app = requireContext().getApplicationContext();
            AppLock.whenUnlocked(() -> Toast.makeText(app, text, Toast.LENGTH_LONG).show());
        } else {
            Ui.showMessage(requireActivity(), text);
        }
    }

    /** Shows what kind of editor this is, and what can be used by now. */
    private void showReady() {
        boolean isNew = mViewModel.isNew();
        boolean fromExpense = mViewModel.isFromExpense();
        boolean ready = mViewModel.isReady();
        mBinding.heading.setText(isNew ? R.string.new_recurring : R.string.edit_recurring);
        mBinding.hint.setText(!isNew && fromExpense ? R.string.rule_exists_hint
            : isNew ? R.string.rule_from_expense_hint : R.string.rule_edit_hint);
        mBinding.hint.setVisibility(isNew && !fromExpense ? View.GONE : View.VISIBLE);
        mBinding.delete.setVisibility(isNew ? View.GONE : View.VISIBLE);

        mFields.setEnabled(ready);
        mTagField.setEnabled(mViewModel.canChangeTags());
        mBinding.every.setEnabled(ready);
        mBinding.unit.setEnabled(ready);
        mBinding.start.setEnabled(ready);
        mBinding.end.setEnabled(ready);
        mBinding.group.setEnabled(ready);
        mBinding.note.setEnabled(ready);
        mBinding.bottom.buttons.save.setEnabled(mViewModel.canSave());
        mBinding.delete.setEnabled(mViewModel.canSave());
        showDates();
    }

    // How often

    private void setUpInterval() {
        RecurringRule.Unit[] units = RecurringRule.Unit.values();
        mBinding.unit.setOnClickListener(v -> {
            String[] options = new String[units.length];
            for (int i = 0; i < units.length; i++) {
                options[i] = RecurringText.unit(getResources(), units[i], every());
            }
            ChoiceDialog.ask(this, CHOOSE_UNIT, getString(R.string.unit), options,
                mViewModel.getUnit().ordinal());
        });
        ChoiceDialog.onChosen(this, CHOOSE_UNIT, index -> {
            mViewModel.setUnit(units[index]);
            showInterval();
        });
        mBinding.every.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable text) {
                showInterval(); // "month" or "months"
            }
        });
        showInterval();
    }

    private void showInterval() {
        mBinding.unit.setText(
            RecurringText.unit(getResources(), mViewModel.getUnit(), every()));
    }

    /** What is typed, or 0 if it is no number. The field takes only digits, and few of them. */
    private int every() {
        String text = textOf(mBinding.every);
        return text.matches("[0-9]{1,3}") ? Integer.parseInt(text) : 0;
    }

    // Dates

    private void setUpDates() {
        DatePicker startPicker = new DatePicker(this, START_PICKER, date -> {
            mViewModel.setStart(date);
            onDatesChanged();
        });
        DatePicker endPicker = new DatePicker(this, END_PICKER, date -> {
            mViewModel.setEnd(date);
            onDatesChanged();
        });
        mBinding.start.setOnClickListener(v -> startPicker.show(mViewModel.getStart()));
        mBinding.end.setOnClickListener(v -> endPicker.show(
            mViewModel.getEnd() != null ? mViewModel.getEnd() : mViewModel.getStart()));
        mBinding.clearEnd.setOnClickListener(v -> {
            mViewModel.setEnd(null);
            onDatesChanged();
        });
    }

    private void onDatesChanged() {
        showDates();
        showError(mBinding.datesError, findDatesError());
    }

    @Nullable
    private String findDatesError() {
        LocalDate start = mViewModel.getStart();
        LocalDate end = mViewModel.getEnd();
        if (start == null) return null;
        if (start.isBefore(RecurringRule.MIN_START) || start.isAfter(RecurringRule.MAX_START)) {
            return getString(R.string.rule_start_out_of_range,
                RecurringRule.MIN_START.getYear(), RecurringRule.MAX_START.getYear());
        }
        return end != null && end.isBefore(start) ? getString(R.string.end_before_start) : null;
    }

    private void showDates() {
        LocalDate start = mViewModel.getStart();
        LocalDate end = mViewModel.getEnd();
        mBinding.start.setText(start == null ? "" : getString(R.string.rule_start, format(start)));
        mBinding.end.setText(end == null ? getString(R.string.rule_end_none)
            : getString(R.string.rule_end, format(end)));
        mBinding.clearEnd.setVisibility(end == null ? View.GONE : View.VISIBLE);
    }

    private String format(LocalDate date) {
        return Ui.formatDate(requireContext(), date.atStartOfDay());
    }

    // Group

    private void setUpGroup() {
        PickerSheet.onPicked(this, GROUP_PICKER, picked -> mViewModel.setGroup(picked.id()));
        mBinding.group.setOnClickListener(v -> {
            PickerSheet.Request request = PickerSheet.groups(GROUP_PICKER).onlyCustom()
                .withGroupOfDate(getString(R.string.group_of_each_month));
            if (mViewModel.getGroupId() == null) request.selectedGroupOfDate();
            else request.selected(mViewModel.getGroupId());
            request.show(this);
        });
        mViewModel.group.observe(getViewLifecycleOwner(), group -> {
            boolean inTrash = group == null && mViewModel.getGroupId() != null;
            mBinding.group.setText(getString(R.string.group_field, group != null ? group.name
                : getString(inTrash ? R.string.settings_trash : R.string.group_of_each_month)));
            showError(mBinding.groupError,
                inTrash ? getString(R.string.rule_group_trashed) : null);
        });
    }

    // Save and delete

    private void save(boolean pastConfirmed) {
        if (!mViewModel.canSave()) return;
        String datesError = findDatesError();
        if (datesError != null) showError(mBinding.datesError, datesError);
        int every = every();
        if (every < 1) {
            showError(mBinding.everyLayout,
                getString(R.string.every_invalid, RecurringRule.MAX_EVERY));
        }
        boolean tagsAreRight = mTagField.finish();
        Long amount = mFields.check(null, null);
        if (datesError != null || every < 1 || amount == null || !tagsAreRight) return;
        mViewModel.save(mFields.title(), amount, every, textOf(mBinding.note), pastConfirmed);
    }

    private void onResult(RecurringResult result) {
        switch (result.status) {
            case SAVED:
                tellSaved(result.added);
                dismiss();
                break;
            case GONE:
                // Either the rule or the chosen group.
                if (mViewModel.getGroupId() != null && mViewModel.group.getValue() == null) {
                    showError(mBinding.groupError, getString(R.string.rule_group_gone));
                } else {
                    close(R.string.rule_gone);
                }
                break;
            case TITLE_MISSING:
            case EVERY_OUT_OF_RANGE:
            case START_OUT_OF_RANGE:
            case END_BEFORE_START:
                break; // cannot happen: checked before saving
        }
    }

    /** The list shows the rest by itself; the editor of an expense shows nothing of it. */
    private void tellSaved(int count) {
        String added = count == 0 ? "" : getResources().getQuantityString(
            R.plurals.rule_expenses_added, count, count);
        RecurringRule rule = mViewModel.savedRule;
        if (mViewModel.isFromExpense() && mViewModel.isNew() && rule != null) {
            String repeats = getString(R.string.repeats,
                RecurringText.interval(getResources(), rule),
                RecurringText.state(requireContext(), rule, LocalDate.now()));
            tell(count == 0 ? repeats : repeats + "\n" + added);
        } else if (count > 0) {
            tell(added);
        }
    }

    private void confirmDelete() {
        ConfirmDialog.askToDelete(this, CONFIRM_DELETE, getString(R.string.delete_rule_title),
            getString(R.string.delete_rule_message, mFields.title()), getString(R.string.delete));
    }

    private static String textOf(EditText field) {
        return field.getText().toString().trim();
    }
}
