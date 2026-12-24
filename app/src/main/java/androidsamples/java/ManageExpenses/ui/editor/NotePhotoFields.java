package androidsamples.java.ManageExpenses.ui.editor;

import android.content.Context;
import android.graphics.Rect;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.Observer;

import java.util.List;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.repository.PhotoStore;
import androidsamples.java.ManageExpenses.databinding.ViewNotePhotosBinding;
import androidsamples.java.ManageExpenses.ui.common.ChoiceDialog;
import androidsamples.java.ManageExpenses.ui.common.EditorSheet;
import androidsamples.java.ManageExpenses.ui.photos.EditedPhotos;
import androidsamples.java.ManageExpenses.ui.photos.PhotoSources;
import androidsamples.java.ManageExpenses.ui.photos.PhotoStrip;
import androidsamples.java.ManageExpenses.ui.photos.PhotoViewer;

/**
 * The note and the photos in the editor of an expense, view_note_photos.xml, and the buttons that add
 * them. Create it in {@code onViewCreated}.
 *
 * <p>As with {@link ExpenseFields}, a screen with several expenses has one of these, and {@link
 * #show(Content, String)} changes to another expense.
 */
public final class NotePhotoFields {
    private static final String ADD_PHOTO = "add_photo";

    /** What an expense has, and what can be done with it by now. Asked again at each {@link #show}. */
    public interface Content {
        /** Whether the field for the note is there. */
        boolean isNoteOpen();

        void openNote();

        boolean canType();

        boolean canChangePhotos();

        /** Always the same ones, until another content is shown. */
        @NonNull
        EditedPhotos photos();

        /**
         * The user is about to choose a picture for this expense. It may arrive after another one has
         * been shown, or after a restart of the app; see {@link PhotoSources}.
         */
        default void onAddPhoto() {}

        /** Shown after the photos; null for none. See also {@link EditedPhotos#setReserved}. */
        @Nullable
        default PhotoStrip.Receipt receipt() {
            return null;
        }

        /** Whether photos that the expense has already cannot be removed here. */
        default boolean keepsSavedPhotos() {
            return false;
        }

        /** Something to say below the photos, or null. */
        @Nullable
        default CharSequence photoHint() {
            return null;
        }
    }

    private final EditorSheet mScreen;
    private final ViewNotePhotosBinding mBinding;
    private final View mAddNote;
    private final View mAddPhoto;
    private final Runnable mOnPhotosChanged;
    private final Observer<List<EditedPhotos.Item>> mItemsObserver = this::onItems;
    private final Observer<EditedPhotos.Problem> mProblemObserver = this::showProblem;
    private Content mContent;
    private EditedPhotos mPhotos;
    private final PhotoStrip mStrip;

    /**
     * @param addNote the button that opens the field for the note
     * @param addPhoto the button for another photo, from one of the sources
     * @param onPhotosChanged runs whenever photos have been added or removed
     */
    public NotePhotoFields(@NonNull EditorSheet screen, @NonNull ViewNotePhotosBinding binding,
                           @NonNull View addNote, @NonNull View addPhoto, @NonNull Content content,
                           @NonNull PhotoSources sources, @NonNull Runnable onPhotosChanged) {
        mScreen = screen;
        mBinding = binding;
        mAddNote = addNote;
        mAddPhoto = addPhoto;
        mOnPhotosChanged = onPhotosChanged;
        mContent = content;
        mPhotos = content.photos();
        mStrip = new PhotoStrip(mPhotos, (ids, start) -> PhotoViewer.show(screen, ids, start));
        setUpNote();

        binding.photos.setAdapter(mStrip);
        mAddPhoto.setOnClickListener(v -> {
            mContent.onAddPhoto();
            addPhoto(sources);
        });
        ChoiceDialog.onChosen(screen, ADD_PHOTO, index -> {
            if (index == 0) sources.openCamera();
            else sources.openPicker();
        });
        observePhotos();
    }

    private void observePhotos() {
        mPhotos.items().observe(mScreen.getViewLifecycleOwner(), mItemsObserver);
        mPhotos.problem().observe(mScreen.getViewLifecycleOwner(), mProblemObserver);
    }

    private void onItems(List<EditedPhotos.Item> items) {
        boolean added = items.size() > mStrip.ownCount() && items.get(items.size() - 1).isAdding();
        mStrip.show(items);
        mOnPhotosChanged.run();
        if (added) showLastPhoto();
    }

    private void showProblem(@Nullable EditedPhotos.Problem problem) {
        EditorSheet.showError(mBinding.photoProblem,
            problem == null ? null : problem.describe(mScreen.requireContext()));
    }

    /** Changes to another expense, with this text in the field for the note. */
    public void show(@NonNull Content content, @NonNull String note) {
        mPhotos.items().removeObserver(mItemsObserver);
        mPhotos.problem().removeObserver(mProblemObserver);
        if (content.photos() != mPhotos) mPhotos.forgetThumbnails();
        mContent = content;
        mPhotos = content.photos();
        ExpenseFields.put(mBinding.noteLayout, note);
        mStrip.show(mPhotos);
        mBinding.photos.scrollToPosition(0);
        showProblem(mPhotos.problem().getValue());
        show();
        observePhotos();
    }

    private void setUpNote() {
        NoteLimit.setUp(mBinding.noteLayout, mBinding.note);
        mAddNote.setOnClickListener(v -> {
            mContent.openNote();
            show();
            mScreen.showKeyboard(mBinding.note);
        });
    }

    /** The user should see that something happens. In portrait, the photos are below the edge. */
    private void showLastPhoto() {
        mBinding.photos.scrollToPosition(mStrip.ownCount() - 1);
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
    public void show() {
        boolean noteOpen = mContent.isNoteOpen();
        boolean room = mPhotos.room() > 0;
        setVisible(mAddNote, !noteOpen);
        setVisible(mAddPhoto, room);
        setVisible(mBinding.noteLayout, noteOpen);
        mAddNote.setEnabled(mContent.canType());
        mBinding.note.setEnabled(mContent.canType());
        mAddPhoto.setEnabled(mContent.canChangePhotos());
        mStrip.setEnabled(mContent.canChangePhotos());
        mStrip.setKeepsSaved(mContent.keepsSavedPhotos());
        PhotoStrip.Receipt receipt = mContent.receipt();
        mStrip.showReceipt(receipt);

        List<EditedPhotos.Item> items = mPhotos.items().getValue();
        boolean any = receipt != null || (items != null && !items.isEmpty());
        setVisible(mBinding.photoCount, any);
        setVisible(mBinding.photos, any);
        setVisible(mBinding.removedHint, mPhotos.hasRemoved());
        CharSequence hint = mContent.photoHint();
        setVisible(mBinding.photoHint, hint != null);
        showText(mBinding.photoHint, hint == null ? "" : hint);
        boolean adding = mPhotos.isAdding() || (receipt != null && receipt.item.isAdding());
        showText(mBinding.photoCount, mScreen.getString(
            adding ? R.string.photos_count_adding : R.string.photos_count,
            PhotoStore.MAX_PER_EXPENSE - mPhotos.room(), PhotoStore.MAX_PER_EXPENSE));
    }

    private static void showText(TextView view, CharSequence text) {
        // Only a change, or TalkBack would say it again and again.
        if (!text.toString().contentEquals(view.getText())) view.setText(text);
    }

    private static void setVisible(View view, boolean visible) {
        view.setVisibility(visible ? View.VISIBLE : View.GONE);
    }
}
