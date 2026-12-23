package androidsamples.java.ManageExpenses;

import android.content.Context;
import android.graphics.Rect;
import android.text.Editable;
import android.text.InputFilter;
import android.text.TextWatcher;
import android.view.View;

import androidx.annotation.NonNull;

import java.text.NumberFormat;
import java.util.List;

import androidsamples.java.ManageExpenses.databinding.ViewNotePhotosBinding;

/**
 * The note and the photos in the editor of an expense, view_note_photos.xml. Create it in
 * {@code onViewCreated}.
 */
final class NotePhotoFields {
    private static final String ADD_PHOTO = "add_photo";
    /** From here on, a counter shows how much of the note is left. */
    private static final int COUNTER_FROM = Expense.MAX_NOTE_LENGTH - 200;

    private final EditorSheet mScreen;
    private final ViewNotePhotosBinding mBinding;
    private final ExpenseEditorViewModel mViewModel;
    private final EditedPhotos mPhotos;
    private final PhotoStrip mStrip;

    /** @param onPhotosChanged runs whenever photos have been added or removed */
    NotePhotoFields(@NonNull EditorSheet screen, @NonNull ViewNotePhotosBinding binding,
                    @NonNull ExpenseEditorViewModel viewModel, @NonNull PhotoSources sources,
                    @NonNull Runnable onPhotosChanged) {
        mScreen = screen;
        mBinding = binding;
        mViewModel = viewModel;
        mPhotos = viewModel.photos();
        mStrip = new PhotoStrip(mPhotos, (ids, start) -> PhotoViewer.show(screen, ids, start));
        setUpNote();

        binding.photos.setAdapter(mStrip);
        binding.addPhoto.setOnClickListener(v -> addPhoto(sources));
        ChoiceDialog.onChosen(screen, ADD_PHOTO, index -> {
            if (index == 0) sources.openCamera();
            else sources.openPicker();
        });
        mPhotos.items().observe(screen.getViewLifecycleOwner(), items -> {
            boolean added = items.size() > mStrip.getItemCount()
                && items.get(items.size() - 1).isAdding();
            mStrip.show(items);
            onPhotosChanged.run();
            if (added) showLastPhoto();
        });
        mPhotos.problem().observe(screen.getViewLifecycleOwner(), problem ->
            EditorSheet.showError(binding.photoProblem,
                problem == null ? null : problem.describe(screen.requireContext())));
    }

    private void setUpNote() {
        mBinding.note.setFilters(new InputFilter[] {
            new InputFilter.LengthFilter(Expense.MAX_NOTE_LENGTH)});
        mBinding.noteLayout.setCounterMaxLength(Expense.MAX_NOTE_LENGTH);
        mBinding.note.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable text) {
                showNoteLength(text.length());
            }
        });
        mBinding.addNote.setOnClickListener(v -> {
            mViewModel.openNote();
            show();
            mScreen.showKeyboard(mBinding.note);
        });
    }

    private void showNoteLength(int length) {
        boolean near = length >= COUNTER_FROM;
        if (near != mBinding.noteLayout.isCounterEnabled()) {
            mBinding.noteLayout.setCounterEnabled(near);
        }
        // The field takes nothing more, which would look like a fault without a word about it. One
        // less, because half an emoji is left out.
        mBinding.noteLayout.setHelperText(length >= Expense.MAX_NOTE_LENGTH - 1
            ? mScreen.getString(R.string.note_full,
                NumberFormat.getIntegerInstance().format(Expense.MAX_NOTE_LENGTH)) : null);
    }

    /** The user should see that something happens. In portrait, the photos are below the edge. */
    private void showLastPhoto() {
        mBinding.photos.scrollToPosition(mStrip.getItemCount() - 1);
        // Once they have their place.
        mBinding.photos.post(() -> mBinding.photos.requestRectangleOnScreen(
            new Rect(0, 0, mBinding.photos.getWidth(), mBinding.photos.getHeight())));
    }

    private void addPhoto(PhotoSources sources) {
        Context context = mScreen.requireContext();
        if (!PhotoSources.hasCamera(context)) {
            sources.openPicker();
            return;
        }
        ChoiceDialog.askWhatToDo(mScreen, ADD_PHOTO, context.getString(R.string.add_photo),
            new String[] {
                context.getString(R.string.take_photo), context.getString(R.string.choose_photos)});
    }

    /** Shows what there is and what can be done with it by now. */
    void show() {
        boolean noteOpen = mViewModel.isNoteOpen();
        boolean room = mPhotos.room() > 0;
        setVisible(mBinding.addNote, !noteOpen);
        setVisible(mBinding.addPhoto, room);
        setVisible(mBinding.addButtons, !noteOpen || room);
        setVisible(mBinding.noteLayout, noteOpen);
        mBinding.addNote.setEnabled(mViewModel.canType());
        mBinding.note.setEnabled(mViewModel.canType());
        mBinding.addPhoto.setEnabled(mViewModel.canChangePhotos());
        mStrip.setEnabled(mViewModel.canChangePhotos());

        List<EditedPhotos.Item> items = mPhotos.items().getValue();
        boolean any = items != null && !items.isEmpty();
        setVisible(mBinding.photoCount, any);
        setVisible(mBinding.photos, any);
        setVisible(mBinding.removedHint, mPhotos.hasRemoved());
        String count = mScreen.getString(
            mPhotos.isAdding() ? R.string.photos_count_adding : R.string.photos_count,
            mPhotos.count(), PhotoStore.MAX_PER_EXPENSE);
        // Only a change, or TalkBack would say it again and again.
        if (!count.contentEquals(mBinding.photoCount.getText())) mBinding.photoCount.setText(count);
    }

    private static void setVisible(View view, boolean visible) {
        view.setVisibility(visible ? View.VISIBLE : View.GONE);
    }
}
