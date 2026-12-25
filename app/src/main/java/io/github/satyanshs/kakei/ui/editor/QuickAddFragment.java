package io.github.satyanshs.kakei.ui.editor;

import android.app.Activity;
import android.content.DialogInterface;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;
import androidx.lifecycle.ViewModelProvider;

import java.util.ArrayList;
import java.util.List;

import io.github.satyanshs.kakei.QuickAddActivity;
import io.github.satyanshs.kakei.R;
import io.github.satyanshs.kakei.data.model.ExpenseGroup;
import io.github.satyanshs.kakei.data.repository.ExpenseRepository;
import io.github.satyanshs.kakei.databinding.FragmentQuickAddBinding;
import io.github.satyanshs.kakei.logic.time.Months;
import io.github.satyanshs.kakei.ui.common.DatePicker;
import io.github.satyanshs.kakei.ui.common.EditorSheet;
import io.github.satyanshs.kakei.ui.common.PickerSheet;
import io.github.satyanshs.kakei.ui.motion.Haptics;
import io.github.satyanshs.kakei.ui.photos.EditedPhotos;
import io.github.satyanshs.kakei.ui.photos.PhotoSources;

/**
 * The sheet of {@link QuickAddActivity}. It has all that {@link ExpenseEditorFragment} has for a new
 * expense, except the split, which needs a screen of the app. The expense goes to the group of the
 * month of its date unless the user chooses another one. While the app lock is on there is nothing to
 * choose from, and neither titles nor tags are suggested.
 */
public class QuickAddFragment extends EditorSheet {
    private static final String DATE_PICKER = "date_picker";
    private static final String GROUP_PICKER = "group_picker";

    private QuickAddViewModel mViewModel;
    private FragmentQuickAddBinding mBinding;
    private PhotoSources mPhotoSources;
    private ExpenseFields mFields;
    private TagField mTagField;
    private FlexibleField mFlexibleField;
    private NotePhotoFields mNotePhotoFields;
    private boolean mHidesData;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        mViewModel = new ViewModelProvider(this).get(QuickAddViewModel.class);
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
        // Not when Android closes the activity only to build it again later, as in the camera.
        if (isRemoving() || requireActivity().isFinishing()) mViewModel.onClosed();
    }

    @Override
    protected boolean opensKeyboard() {
        return true;
    }

    /** Also while the app lock is on: the question tells nothing about the expense. */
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
        return mViewModel.isBusy();
    }

    @NonNull
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        mBinding = FragmentQuickAddBinding.inflate(inflater, container, false);
        return mBinding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        mHidesData = QuickAddActivity.hidesData(requireActivity());
        keepFocusVisible(mBinding.fields);
        ViewCompat.setAccessibilityPaneTitle(view, getString(R.string.new_expense));
        mFields = new ExpenseFields(this, view, mViewModel.labels(), mViewModel.currency());
        if (!mHidesData) mFields.suggestTitles(mViewModel.suggestions, () -> true);
        if (savedInstanceState == null) mBinding.expense.amount.requestFocus();
        mTagField = new TagField(this, mBinding.tagField, mBinding.chips.getRoot(), mViewModel.tags(),
            mFields::title, () -> {});
        mFlexibleField = new FlexibleField(
            mBinding.flexibleField, mFields.labels, mViewModel.labels(), mHidesData, mViewModel);
        // The labels are loaded by now: the fields for them have asked first.
        ExpenseRepository.getInstance().getCategories().observe(
            getViewLifecycleOwner(), categories -> mFlexibleField.show());
        ExpenseRepository.getInstance().getTypes().observe(
            getViewLifecycleOwner(), types -> mFlexibleField.show());
        mFields.setOnLabelPicked(mFlexibleField::show);
        mNotePhotoFields = new NotePhotoFields(this, mBinding.extras, mBinding.bottom.addNote,
            mBinding.bottom.addPhoto, notePhotos(), mPhotoSources, this::showReady);
        setUpDateAndGroup();

        mBinding.bottom.buttons.cancel.setOnClickListener(v -> dismiss());
        mBinding.bottom.buttons.save.setOnClickListener(v -> save());
        mViewModel.busy.observe(getViewLifecycleOwner(), busy -> showReady());
        mViewModel.error.observe(getViewLifecycleOwner(), error ->
            showError(mBinding.error, error == null ? null : getString(error)));
        mViewModel.saved.observe(getViewLifecycleOwner(), group -> {
            Toast.makeText(requireContext(), mHidesData ? getString(R.string.quick_added)
                : getString(R.string.quick_added_to, group.name), Toast.LENGTH_SHORT).show();
            Haptics.saved(requireView());
            dismiss();
        });
        if (savedInstanceState == null) rememberContent();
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
                return true;
            }

            @Override
            public boolean canChangePhotos() {
                return !mViewModel.isBusy();
            }

            @NonNull
            @Override
            public EditedPhotos photos() {
                return mViewModel.photos();
            }
        };
    }

    private void showReady() {
        mNotePhotoFields.show();
        mBinding.bottom.buttons.save.setEnabled(mViewModel.canSave());
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        mBinding = null;
    }

    /** The activity has nothing else to show. */
    @Override
    public void onDismiss(@NonNull DialogInterface dialog) {
        super.onDismiss(dialog);
        Activity activity = getActivity();
        // Also called when Android takes the sheet away to bring it back later.
        if (activity == null || activity.isChangingConfigurations() || isStateSaved()) return;
        activity.finishAndRemoveTask();
    }

    /** See {@link QuickAddActivity#onNewIntent}. */
    public void onOpenedAgain() {
        if (mBinding == null || !mFields.title().isEmpty() || !mFields.amount().isEmpty()) return;
        mViewModel.startAgain();
        showDateAndGroup();
    }

    // Date and group

    private void setUpDateAndGroup() {
        DatePicker datePicker = new DatePicker(this, DATE_PICKER, date -> {
            mViewModel.setDate(date);
            showDateAndGroup();
        });
        mBinding.chips.date.setOnClickListener(
            v -> datePicker.show(mViewModel.getDateTime().toLocalDate()));
        mBinding.chips.group.setVisibility(mHidesData ? View.GONE : View.VISIBLE);
        mBinding.groupHint.setVisibility(mHidesData ? View.VISIBLE : View.GONE);
        PickerSheet.onPicked(this, GROUP_PICKER, picked -> {
            mViewModel.chooseGroup(picked.id());
            showDateAndGroup();
        });
        mBinding.chips.group.setOnClickListener(v -> {
            PickerSheet.Request request = PickerSheet.groups(GROUP_PICKER)
                .withGroupOfDate(getString(R.string.group_of_date, month()));
            if (mViewModel.getGroupId() == null) request.selectedGroupOfDate();
            else request.selected(mViewModel.getGroupId());
            request.show(this);
        });
        mViewModel.group.observe(getViewLifecycleOwner(), group -> {
            if (group != null) mViewModel.onGroupLoaded(group);
            // Once it is saved, the message names the group.
            else if (mViewModel.getGroupId() != null && !mViewModel.isBusy()) mViewModel.onGroupGone();
            showDateAndGroup();
        });
        if (mHidesData) return;
        mBinding.chips.trip.setOnClickListener(v -> {
            ExpenseGroup trip = mViewModel.getTrip();
            if (trip != null) mViewModel.chooseGroup(trip.id);
            showDateAndGroup();
        });
        mViewModel.groups.observe(getViewLifecycleOwner(), groups -> showDateAndGroup());
    }

    private String month() {
        return Months.format(mViewModel.getMonth());
    }

    private void showDateAndGroup() {
        ExpenseFields.showDate(mBinding.chips.date, mViewModel.getDateTime());
        ExpenseGroup group = mViewModel.group.getValue();
        ExpenseFields.showGroup(mBinding.chips.group, group == null ? month() : group.name);
        ExpenseFields.showTrip(mBinding.chips.trip, mHidesData ? null : mViewModel.getTrip());
        mBinding.groupHint.setText(getString(R.string.group_of_date_hint, month()));
    }

    private void save() {
        if (!mViewModel.canSave()) return;
        boolean tagsAreRight = mTagField.finish();
        Long amount = mFields.check(null, null);
        if (amount == null || !tagsAreRight) return;
        mViewModel.save(mFields.title(), amount, mBinding.extras.note.getText().toString());
    }
}
