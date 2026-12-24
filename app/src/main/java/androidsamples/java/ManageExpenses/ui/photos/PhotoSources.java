package androidsamples.java.ManageExpenses.ui.photos;

import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.provider.MediaStore;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContract;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import java.util.List;
import java.util.function.Supplier;

import androidsamples.java.ManageExpenses.lock.AppLock;

/**
 * Opens the camera app and the photo picker, and passes what they bring to {@link EditedPhotos}.
 * Neither needs a permission: the camera app writes into a file of this app, and the picker gives
 * access to the chosen pictures only.
 *
 * <p>Create it in {@code onCreate}. Android may close the app while the camera is open; the restored
 * screen then gets the result. If the screen has photos of several expenses, it must therefore have
 * in its saved state for which one the camera or the picker was opened, before that opens.
 */
public final class PhotoSources {
    private final Fragment mScreen;
    private final Supplier<EditedPhotos> mPhotos;
    private final ActivityResultLauncher<Uri> mCamera;
    private final ActivityResultLauncher<Integer> mPicker;
    /** From the tap until the screen is back in front, to ignore the second tap of a double tap. */
    private boolean mOpen;

    /** @param photos asked again when a picture arrives: where it has to go */
    public PhotoSources(@NonNull Fragment screen, @NonNull Supplier<EditedPhotos> photos) {
        mScreen = screen;
        mPhotos = photos;
        mCamera = screen.registerForActivityResult(new TakePhoto(), taken -> {
            mOpen = false;
            photos.get().onCameraClosed(taken);
        });
        mPicker = screen.registerForActivityResult(new PickPhotos(), pictures -> {
            mOpen = false;
            photos.get().add(pictures);
        });
    }

    /** Call from {@code onResume}. */
    public void onBackInFront() {
        mOpen = false;
    }

    public static boolean hasCamera(@NonNull Context context) {
        // The manifest has an entry in "queries", or this would find nothing since Android 11.
        return new Intent(MediaStore.ACTION_IMAGE_CAPTURE)
            .resolveActivity(context.getPackageManager()) != null;
    }

    public void openCamera() {
        if (canOpen()) open(() -> mCamera.launch(mPhotos.get().startCamera()));
    }

    public void openPicker() {
        if (canOpen()) open(() -> mPicker.launch(mPhotos.get().room()));
    }

    private boolean canOpen() {
        EditedPhotos photos = mPhotos.get();
        return !mOpen && photos.isLoaded() && photos.room() > 0;
    }

    private void open(Runnable launch) {
        mOpen = true;
        // With the app lock on, coming back must not ask for the PIN.
        if (AppLock.openExternal(launch)) return;
        mOpen = false;
        mPhotos.get().onNoApp();
    }

    /** As the contract it extends, and says itself that the camera may write to the file. */
    private static final class TakePhoto extends ActivityResultContracts.TakePicture {
        @NonNull
        @Override
        public Intent createIntent(@NonNull Context context, @NonNull Uri file) {
            Intent intent = super.createIntent(context, file);
            // Android has done this for the app so far, but intends to stop.
            intent.setClipData(ClipData.newRawUri(null, file));
            return intent.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                | Intent.FLAG_GRANT_READ_URI_PERMISSION);
        }
    }

    /** The photo picker of Android, for at most as many pictures as there is room for. */
    private static final class PickPhotos extends ActivityResultContract<Integer, List<Uri>> {
        @NonNull
        @Override
        public Intent createIntent(@NonNull Context context, Integer room) {
            PickVisualMediaRequest request = new PickVisualMediaRequest.Builder()
                .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE).build();
            return room > 1
                ? new ActivityResultContracts.PickMultipleVisualMedia(room)
                    .createIntent(context, request)
                : new ActivityResultContracts.PickVisualMedia().createIntent(context, request);
        }

        @Override
        public List<Uri> parseResult(int resultCode, @Nullable Intent intent) {
            // Understands the answer to both.
            return new ActivityResultContracts.PickMultipleVisualMedia()
                .parseResult(resultCode, intent);
        }
    }
}
