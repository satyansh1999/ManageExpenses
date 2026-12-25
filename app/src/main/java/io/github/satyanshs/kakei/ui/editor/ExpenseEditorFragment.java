package io.github.satyanshs.kakei.ui.editor;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.NavBackStackEntry;
import androidx.navigation.NavDirections;
import androidx.navigation.fragment.NavHostFragment;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import io.github.satyanshs.kakei.R;
import io.github.satyanshs.kakei.data.model.Expense;
import io.github.satyanshs.kakei.data.model.ExpenseGroup;
import io.github.satyanshs.kakei.data.repository.ExpenseRepository;
import io.github.satyanshs.kakei.databinding.FragmentExpenseEditorBinding;
import io.github.satyanshs.kakei.logic.money.Money;
import io.github.satyanshs.kakei.logic.time.Months;
import io.github.satyanshs.kakei.ui.common.ConfirmDialog;
import io.github.satyanshs.kakei.ui.common.DatePicker;
import io.github.satyanshs.kakei.ui.common.EditorSheet;
import io.github.satyanshs.kakei.ui.common.JustSaved;
import io.github.satyanshs.kakei.ui.common.PickerSheet;
import io.github.satyanshs.kakei.ui.common.Ui;
import io.github.satyanshs.kakei.ui.common.Undo;
import io.github.satyanshs.kakei.ui.expenses.ExpenseAdapter;
import io.github.satyanshs.kakei.ui.motion.Haptics;
import io.github.satyanshs.kakei.ui.photos.EditedPhotos;
import io.github.satyanshs.kakei.ui.photos.PhotoSources;
import io.github.satyanshs.kakei.ui.recurring.RecurringEditorFragment;

/**
 * Adds, edits, duplicates or deletes an expense, in a sheet over the list. Opened without a group, it
 * adds one to the group of the month of its date, unless the user chooses another one.
 */
public class ExpenseEditorFragment extends EditorSheet {
    private static final String DATE_PICKER = "date_picker";
    private static final String GROUP_PICKER = "group_picker";
    private static final String CONFIRM_DELETE = "delete_expense";
    private static final String SAVE_AND_SPLIT = "save_and_split";

    private ExpenseEditorViewModel mViewModel;
    private FragmentExpenseEditorBinding mBinding;
    private PhotoSources mPhotoSources;
    private ExpenseFields mFields;
    private NotePhotoFields mNotePhotoFields;
    private TagField mTagField;
    private FlexibleField mFlexibleField;
    /** Whether the screen for a split takes over from here. */
    private boolean mIsReplaced;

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
    protected boolean opensKeyboard() {
        return mViewModel.isNew() && !mViewModel.isCopy();
    }

    /** A new expense comes from +, and goes back there unless the screen for a split takes over. */
    @Nullable
    @Override
    protected View opener() {
        return opensKeyboard() && !mIsReplaced ? addButton() : null;
    }

    @Override
    protected boolean guardsChanges() {
        return true;
    }

    @NonNull
    @Override
    protected List<String> content() {
        List<String> content = new ArrayList<>(mFields.content());
        content.add(mBinding.extras.note.getText().toString().trim());
        content.addAll(mViewModel.choices());
        return content;
    }

    @Override
    protected boolean isSaving() {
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
        mTagField = new TagField(this, mBinding.tagField, mBinding.chips.getRoot(), mViewModel.tags(),
            mFields::title, () -> {});
        mFlexibleField = new FlexibleField(
            mBinding.flexibleField, mFields.labels, mViewModel.labels(), false, mViewModel);
        // The labels are loaded by now: the fields for them have asked first.
        ExpenseRepository.getInstance().getCategories().observe(
            getViewLifecycleOwner(), categories -> mFlexibleField.show());
        ExpenseRepository.getInstance().getTypes().observe(
            getViewLifecycleOwner(), types -> mFlexibleField.show());
        mFields.setOnLabelPicked(mFlexibleField::show);
        mViewModel.recurring.observe(
            getViewLifecycleOwner(), recurring -> mFlexibleField.show());
        mViewModel.tagsLoaded.observe(getViewLifecycleOwner(), loaded -> {
            mTagField.show();
            showReady();
        });
        mNotePhotoFields = new NotePhotoFields(this, mBinding.extras, mBinding.bottom.addNote,
            mBinding.bottom.addPhoto, notePhotos(), mPhotoSources, this::showReady);
        setUpDateAndGroup();
        if (savedInstanceState == null && opensKeyboard()) mBinding.expense.amount.requestFocus();

        mBinding.bottom.buttons.cancel.setOnClickListener(v -> dismiss());
        mBinding.bottom.buttons.save.setOnClickListener(v -> save(mViewModel::save));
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
        mBinding.delete.setOnClickListener(v -> delete());
        ConfirmDialog.onConfirmed(this, CONFIRM_DELETE, () -> mViewModel.delete(Undo.of(this)));
        mBinding.chips.split.setOnClickListener(v -> split());
        ConfirmDialog.onConfirmed(this, SAVE_AND_SPLIT, () -> save(mViewModel::saveAndSplit));
        // Only now is it sure to be in front: after a rotation another editor may lie on top of it.
        if (savedInstanceState == null) mViewModel.setOnTopOfEditor(isOnTopOfEditor());
        mViewModel.parts.observe(getViewLifecycleOwner(), parts -> showParts());

        mViewModel.getLoaded().observe(getViewLifecycleOwner(), expense -> {
            if (expense == null) close(ExpenseEditorViewModel.Outcome.GONE);
            else if (mViewModel.needsFilling()) fill(expense);
        });
        mViewModel.saving.observe(getViewLifecycleOwner(), saving -> showReady());
        mViewModel.outcome.observe(getViewLifecycleOwner(), outcome -> {
            if (outcome == ExpenseEditorViewModel.Outcome.SPLIT) openSplit();
            else if (outcome != null) close(outcome);
        });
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
        if (outcome == ExpenseEditorViewModel.Outcome.SAVED) {
            Haptics.saved(requireView());
            if (mViewModel.isNew()) {
                JustSaved.of(this).tell(Collections.singleton(mViewModel.getNewId()));
            }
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
        mTagField.setEnabled(mViewModel.canChangeTags());
        mFlexibleField.setEnabled(canType);
        mFlexibleField.show();
        mNotePhotoFields.show();
        boolean canSave = mViewModel.canSave();
        mBinding.bottom.buttons.save.setEnabled(canSave);
        mBinding.duplicate.setEnabled(canSave);
        mBinding.repeat.setEnabled(canSave);
        mBinding.delete.setEnabled(canSave);
        mBinding.chips.split.setEnabled(canSave);
        showDateAndGroup();
        showParts();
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
        mBinding.chips.split.setVisibility(mViewModel.canBeSplit() ? View.VISIBLE : View.GONE);
    }

    // Save and delete

    private interface Saving {
        void save(@NonNull String title, long amountMinor, @NonNull String note);
    }

    /** Saves if nothing is wrong in the fields, else shows what is. */
    private void save(Saving saving) {
        if (!mViewModel.canSave()) return;
        boolean tagsAreRight = mTagField.finish();
        // Old versions of the app allowed any title. It can stay when something else is changed.
        Long amount = mFields.check(mViewModel.getFilledTitle(),
            mViewModel.getUnchangedAmount(mFields.amount()));
        if (amount == null || !tagsAreRight) return;
        saving.save(mFields.title(), amount, mBinding.extras.note.getText().toString());
    }

    /** At once: "Undo" brings the expense back, but not what was changed here and not saved. */
    private void delete() {
        String title = mViewModel.getFilledTitle();
        if (!mViewModel.canSave() || title == null) return;
        if (!isChanged()) {
            mViewModel.delete(Undo.of(this));
            return;
        }
        ConfirmDialog.askToDelete(this, CONFIRM_DELETE, getString(R.string.delete_expense_title),
            getString(R.string.delete_expense_message,
                ExpenseAdapter.titleOf(requireContext(), title)), getString(R.string.delete));
    }

    // Split

    /** What is stored is split, so changes have to be saved first. A new expense goes along as it is. */
    private void split() {
        if (!mViewModel.canSave()) return;
        if (mViewModel.isNew()) {
            if (mTagField.finish()) mViewModel.splitNew();
        } else if (isChanged()) {
            ConfirmDialog.ask(this, SAVE_AND_SPLIT, getString(R.string.split_save_first), null,
                getString(R.string.split_save_and_split));
        } else {
            mViewModel.splitStored();
        }
    }

    private void openSplit() {
        if (!Ui.isInFront(this)) {
            mViewModel.stayOpen();
            return;
        }
        NavDirections split = mViewModel.toSplit(textOf(mBinding.expense.title),
            textOf(mBinding.expense.amount), textOf(mBinding.expense.rate),
            textOf(mBinding.extras.note));
        if (split == null) return;
        mIsReplaced = true;
        Ui.navigateInstead(this, split);
    }

    private static String textOf(EditText field) {
        return field.getText().toString();
    }

    /** In an editor that the list of parts opened, the line leads nowhere: the list is right below. */
    private void showParts() {
        PartsLine.show(mBinding.parts, mViewModel.getPartsOfSplit(),
            mViewModel.isOnTopOfEditor() ? null : () -> PartsSheet.show(
                this, mViewModel.getSplitId(), mViewModel.getStoredId()));
    }

    private boolean isOnTopOfEditor() {
        NavBackStackEntry below =
            NavHostFragment.findNavController(this).getPreviousBackStackEntry();
        return below != null && below.getDestination().getId() == R.id.expense_editor;
    }
}
