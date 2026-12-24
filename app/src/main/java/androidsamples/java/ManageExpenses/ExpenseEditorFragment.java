package androidsamples.java.ManageExpenses;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;
import androidx.lifecycle.ViewModelProvider;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import androidsamples.java.ManageExpenses.databinding.FragmentExpenseEditorBinding;

/**
 * Adds, edits, duplicates or deletes an expense, in a sheet over the list. Opened without a group, it
 * adds one to the group of the month of its date, unless the user chooses another one.
 */
public class ExpenseEditorFragment extends EditorSheet {
    private static final String DATE_PICKER = "date_picker";
    private static final String GROUP_PICKER = "group_picker";
    private static final String CONFIRM_DELETE = "delete_expense";

    private ExpenseEditorViewModel mViewModel;
    private FragmentExpenseEditorBinding mBinding;
    private PhotoSources mPhotoSources;
    private ExpenseFields mFields;
    private NotePhotoFields mNotePhotoFields;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        mViewModel = new ViewModelProvider(this).get(ExpenseEditorViewModel.class);
        mPhotoSources = new PhotoSources(this, mViewModel::photos);
    }

    @Override
    public void onResume() {
        super.onResume();
        mPhotoSources.onBackInFront();
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        // Not when Android closes the activity only to build it again later, maybe while the camera
        // is open. That is why this is not in onCleared of the view model.
        if (isRemoving() || requireActivity().isFinishing()) mViewModel.onClosed();
    }

    @Override
    boolean opensKeyboard() {
        return mViewModel.isNew() && !mViewModel.isCopy();
    }

    @Override
    boolean guardsChanges() {
        return true;
    }

    @NonNull
    @Override
    List<String> content() {
        List<String> content = new ArrayList<>(mFields.content());
        content.add(mBinding.extras.note.getText().toString().trim());
        content.addAll(mViewModel.choices());
        return content;
    }

    @Override
    boolean isSaving() {
        return mViewModel.isSaving();
    }

    @NonNull
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        mBinding = FragmentExpenseEditorBinding.inflate(inflater, container, false);
        return mBinding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        keepFocusVisible(mBinding.fields);
        mFields = new ExpenseFields(this, view, mViewModel.labels(), mViewModel.currency());
        mFields.suggestTitles(mViewModel.suggestions, mViewModel::canType);
        if (mViewModel.selectsAmount()) {
            mFields.selectAmountOnFirstFocus(mViewModel::onAmountFocused);
        }
        mNotePhotoFields = new NotePhotoFields(this, mBinding.extras, mBinding.bottom.addNote,
            mBinding.bottom.addPhoto, notePhotos(), mPhotoSources, this::showReady);
        setUpDateAndGroup();
        if (savedInstanceState == null && opensKeyboard()) mBinding.expense.title.requestFocus();

        mBinding.bottom.buttons.cancel.setOnClickListener(v -> dismiss());
        mBinding.bottom.buttons.save.setOnClickListener(v -> save());
        mBinding.duplicate.setOnClickListener(v -> {
            boolean wasChanged = isChanged();
            mViewModel.duplicate(LocalDateTime.now());
            mFields.currency.show();
            showReady();
            if (!wasChanged) rememberContent();
        });
        mBinding.repeat.setOnClickListener(v -> {
            if (mViewModel.canSave()) RecurringEditorFragment.repeat(this, mViewModel.getStoredId());
        });
        mBinding.delete.setOnClickListener(v -> confirmDelete());
        ConfirmDialog.onConfirmed(this, CONFIRM_DELETE, () -> mViewModel.delete(Undo.of(this)));

        mViewModel.getLoaded().observe(getViewLifecycleOwner(), expense -> {
            if (expense == null) close(ExpenseEditorViewModel.Outcome.GONE);
            else if (mViewModel.needsFilling()) fill(expense);
        });
        mViewModel.saving.observe(getViewLifecycleOwner(), saving -> showReady());
        mViewModel.outcome.observe(getViewLifecycleOwner(), this::close);
        showReady();
        if (savedInstanceState == null && mViewModel.canType()) rememberContent();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        mBinding = null;
    }

    private NotePhotoFields.Content notePhotos() {
        return new NotePhotoFields.Content() {
            @Override
            public boolean isNoteOpen() {
                return mViewModel.isNoteOpen();
            }

            @Override
            public void openNote() {
                mViewModel.openNote();
            }

            @Override
            public boolean canType() {
                return mViewModel.canType();
            }

            @Override
            public boolean canChangePhotos() {
                return mViewModel.canChangePhotos();
            }

            @NonNull
            @Override
            public EditedPhotos photos() {
                return mViewModel.photos();
            }
        };
    }

    private void fill(Expense expense) {
        String amount = Money.format(expense.amountMinor);
        mViewModel.suggestions.expectTitle(expense.title);
        mBinding.expense.title.setText(expense.title);
        mBinding.expense.amount.setText(amount);
        mBinding.extras.note.setText(expense.note);
        mViewModel.onFieldsFilled(expense, amount);
        mFields.labels.show();
        mFields.currency.show();
        showReady();
        rememberContent();
    }

    private void close(ExpenseEditorViewModel.Outcome outcome) {
        if (outcome == ExpenseEditorViewModel.Outcome.GONE) {
            Ui.showMessage(requireActivity(), getString(R.string.expense_gone));
        } else if (mViewModel.getSavedTo() != null) {
            Ui.showMessage(requireActivity(),
                getString(R.string.quick_added_to, mViewModel.getSavedTo().name));
        }
        dismiss();
    }

    /** Shows what kind of editor this is, and what can be used by now. */
    private void showReady() {
        boolean isNew = mViewModel.isNew();
        mBinding.heading.setText(mViewModel.isCopy() ? R.string.duplicate_expense
            : isNew ? R.string.new_expense : R.string.edit_expense);
        boolean isPlain = isNew && !mViewModel.isCopy();
        mBinding.headingRow.setVisibility(isPlain ? View.GONE : View.VISIBLE);
        ViewCompat.setAccessibilityPaneTitle(mBinding.getRoot(), mBinding.heading.getText());
        mBinding.copyHint.setVisibility(mViewModel.isCopy() ? View.VISIBLE : View.GONE);
        if (mViewModel.photos().originalHasPhotos()) {
            String hint = getString(R.string.copy_hint) + " " + getString(R.string.copy_without_photos);
            // Once, or TalkBack would say it again and again.
            if (!hint.contentEquals(mBinding.copyHint.getText())) mBinding.copyHint.setText(hint);
        }
        mBinding.duplicate.setVisibility(isNew ? View.GONE : View.VISIBLE);
        mBinding.repeat.setVisibility(isNew ? View.GONE : View.VISIBLE);
        mBinding.delete.setVisibility(isNew ? View.GONE : View.VISIBLE);

        boolean canType = mViewModel.canType();
        mFields.setEnabled(canType);
        mBinding.chips.group.setEnabled(canType);
        mBinding.chips.trip.setEnabled(canType);
        mBinding.chips.date.setEnabled(canType);
        mNotePhotoFields.show();
        boolean canSave = mViewModel.canSave();
        mBinding.bottom.buttons.save.setEnabled(canSave);
        mBinding.duplicate.setEnabled(canSave);
        mBinding.repeat.setEnabled(canSave);
        mBinding.delete.setEnabled(canSave);
        showDateAndGroup();
    }

    // Date and group

    private void setUpDateAndGroup() {
        DatePicker datePicker = new DatePicker(this, DATE_PICKER, date -> {
            mViewModel.setDate(date);
            showDateAndGroup();
        });
        mBinding.chips.date.setOnClickListener(v -> {
            LocalDateTime date = mViewModel.getDateTime();
            if (date != null) datePicker.show(date.toLocalDate());
        });
        PickerSheet.onPicked(this, GROUP_PICKER, picked -> {
            mViewModel.setGroup(picked.id());
            showReady();
        });
        mBinding.chips.group.setOnClickListener(v -> chooseGroup());
        mViewModel.group.observe(getViewLifecycleOwner(), group -> {
            if (group != null) {
                mViewModel.onGroupLoaded(group, LocalDateTime.now());
            } else if (mViewModel.getGroupId() != null) { // deleted
                if (!mViewModel.startedWithoutGroup()) {
                    close(ExpenseEditorViewModel.Outcome.GONE);
                    return;
                }
                // While it is being saved, the answer of the repository counts.
                if (!mViewModel.isSaving()) mViewModel.onGroupGone();
            }
            showReady();
        });
        mViewModel.groupGone.observe(getViewLifecycleOwner(), gone -> showError(
            mBinding.groupError, gone ? getString(R.string.quick_add_group_gone) : null));
        if (!mViewModel.startedWithoutGroup()) return;
        mBinding.chips.trip.setOnClickListener(v -> {
            ExpenseGroup trip = mViewModel.getTrip();
            if (trip != null) mViewModel.chooseTrip(trip);
            showReady();
        });
        mViewModel.groups.observe(getViewLifecycleOwner(), groups -> showDateAndGroup());
    }

    private void chooseGroup() {
        PickerSheet.Request request = PickerSheet.groups(GROUP_PICKER);
        if (mViewModel.startedWithoutGroup()) {
            request.withGroupOfDate(
                getString(R.string.group_of_date, Months.format(mViewModel.getMonth())));
            if (mViewModel.getGroupId() == null) request.selectedGroupOfDate();
        }
        request.selected(mViewModel.getGroupId()).show(this);
    }

    private void showDateAndGroup() {
        LocalDateTime date = mViewModel.getDateTime();
        if (date != null) ExpenseFields.showDate(mBinding.chips.date, date);
        ExpenseGroup group = mViewModel.group.getValue();
        if (mViewModel.startedWithoutGroup() && mViewModel.getGroupId() == null) {
            ExpenseFields.showGroup(mBinding.chips.group, Months.format(mViewModel.getMonth()));
        } else if (group != null) {
            ExpenseFields.showGroup(mBinding.chips.group, group.name);
        }
        ExpenseFields.showTrip(mBinding.chips.trip, mViewModel.getTrip());
    }

    // Save and delete

    private void save() {
        if (!mViewModel.canSave()) return;
        // Old versions of the app allowed any title. It can stay when something else is changed.
        Long amount = mFields.check(mViewModel.getFilledTitle(),
            mViewModel.getUnchangedAmount(mFields.amount()));
        if (amount == null) return;
        mViewModel.save(mFields.title(), amount, mBinding.extras.note.getText().toString());
    }

    private void confirmDelete() {
        String title = mViewModel.getFilledTitle();
        if (!mViewModel.canSave() || title == null) return;
        ConfirmDialog.askToDelete(this, CONFIRM_DELETE, getString(R.string.delete_expense_title),
            getString(R.string.delete_expense_message,
                ExpenseAdapter.titleOf(requireContext(), title)),
            getString(R.string.delete));
    }
}
