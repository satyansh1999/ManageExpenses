package androidsamples.java.ManageExpenses.data.repository;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.MainThread;
import androidx.annotation.NonNull;
import androidx.annotation.StringRes;
import androidx.annotation.VisibleForTesting;
import androidx.annotation.WorkerThread;
import androidx.core.content.FileProvider;
import androidx.exifinterface.media.ExifInterface;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.database.PhotoDao;
import androidsamples.java.ManageExpenses.data.model.ExpensePhoto;
import androidsamples.java.ManageExpenses.ui.photos.EditedPhotos;

/**
 * The files of the photos, in the private storage of the app. {@link ExpensePhoto} says which
 * expense a photo belongs to. Get it from {@link ExpenseRepository#photos}.
 *
 * <p><b>Adding photos to an expense.</b> {@link #add} copies a picture and returns its id. The screen
 * keeps the ids, in its saved state, and passes them to {@code addExpense} or {@code updateExpense}.
 * If the user cancels, it passes the new ones to {@link #discard}. {@link EditedPhotos} does all this.
 *
 * <p><b>Files without an expense.</b> Until the expense is saved, no row refers to the file, just as
 * for one that a crash left behind. {@link #cleanUp} therefore deletes a file only if this process
 * has not added it, and if it is a week old. A screen that Android restores after closing the app
 * calls {@link #keep}, which protects its photos for longer than that.
 *
 * <p>Every picture is written anew, so nothing but the pixels is kept: no place, time or camera.
 */
public final class PhotoStore {
    public static final int MAX_PER_EXPENSE = 5;
    /** Longest side of a stored photo, in pixels. */
    public static final int MAX_SIZE = 2048;
    static final long ORPHAN_AGE_MS = 7L * 24 * 60 * 60 * 1000;

    /** The directory, also named in the rules for Android's own backup. */
    private static final String DIRECTORY = "photos";
    /** Also named in res/xml/shared_files.xml. */
    private static final String CAMERA_DIRECTORY = "camera";
    private static final String EXTENSION = ".jpg";
    private static final int JPEG_QUALITY = 85;
    /** Stops a video picked by mistake from filling the storage. */
    private static final long MAX_SOURCE_BYTES = 200L * 1024 * 1024;

    private final Context mContext;
    private final PhotoDao mDao;
    private final File mDirectory;
    private final File mCameraDirectory;
    /** Decoding takes long, and changes of expenses must not wait for it. */
    private final Executor mExecutor = Executors.newSingleThreadExecutor();
    private final Handler mMainThread = new Handler(Looper.getMainLooper());
    /** Photos that a screen may still save. Guarded by itself. */
    private final Set<UUID> mHeld = new HashSet<>();

    /**
     * Held while files are deleted, and by a restore from before its transaction until after it, so
     * that no file is deleted that the restore has just put there. Never take it in a transaction.
     */
    public final Object filesLock = new Object();

    PhotoStore(@NonNull Context context, @NonNull PhotoDao dao) {
        mContext = context;
        mDao = dao;
        mDirectory = new File(context.getFilesDir(), DIRECTORY);
        mCameraDirectory = new File(context.getCacheDir(), CAMERA_DIRECTORY);
    }

    /** The picture could not be read: not an image, or a format that this phone does not know. */
    static final class UnreadableException extends IOException {
        UnreadableException() {
            super("Not a picture");
        }
    }

    /** What to tell the user when {@link #add} fails. */
    @StringRes
    public static int describeFailure(@NonNull Exception error) {
        return error instanceof UnreadableException ? R.string.photo_unreadable
            : ExpenseRepository.isStorageFull(error) ? R.string.photo_storage_full
            : R.string.photo_failed;
    }

    /**
     * The file of a photo. It may be missing, for example after a backup of Android without photos
     * was restored; {@link #load} then returns null.
     */
    @NonNull
    public File file(@NonNull UUID id) {
        return new File(mDirectory, id + EXTENSION);
    }

    /**
     * Copies a picture from the photo picker or the camera: upright, at most {@link #MAX_SIZE}
     * pixels, without anything but the pixels.
     *
     * @param callback receives the id, or an error for {@link #describeFailure}
     */
    @MainThread
    public void add(@NonNull Uri picture, @NonNull ExpenseRepository.Callback<UUID> callback) {
        add(picture, UUID.randomUUID(), callback);
    }

    /**
     * As above, with an id that the screen has chosen and keeps in its saved state together with the
     * picture. If Android closes the app meanwhile, the restored screen calls this again with the
     * same id: a photo that was finished in the last moment is then not copied twice, which would
     * fail for the camera, whose file is gone.
     */
    @MainThread
    public void add(@NonNull Uri picture, @NonNull UUID id,
                    @NonNull ExpenseRepository.Callback<UUID> callback) {
        mExecutor.execute(() -> {
            synchronized (mHeld) {
                mHeld.add(id);
            }
            try {
                if (!file(id).exists()) store(picture, id);
                deleteIfFromCamera(picture);
            } catch (IOException | RuntimeException e) {
                release(Collections.singleton(id));
                mMainThread.post(() -> callback.onError(e));
                return;
            }
            mMainThread.post(() -> callback.onResult(id));
        });
    }

    /**
     * Protects photos that are not saved yet. Call it when a screen is restored with ids from its
     * saved state.
     */
    @MainThread
    public void keep(@NonNull Collection<UUID> ids) {
        synchronized (mHeld) {
            mHeld.addAll(ids);
        }
    }

    /** Deletes photos that will not be saved. Those that belong to an expense stay. */
    @MainThread
    public void discard(@NonNull Collection<UUID> ids) {
        Set<UUID> unwanted = new HashSet<>(ids);
        mExecutor.execute(() -> {
            release(unwanted);
            deleteUnused(unwanted);
        });
    }

    /**
     * Loads a photo.
     *
     * @param maxSize longest side in pixels, for example the size of a thumbnail
     * @param callback receives null if the file is missing or damaged
     */
    @MainThread
    public void load(@NonNull UUID id, int maxSize,
                     @NonNull ExpenseRepository.Callback<Bitmap> callback) {
        mExecutor.execute(() -> {
            Bitmap bitmap;
            try {
                bitmap = decode(file(id), maxSize);
            } catch (IOException | RuntimeException e) {
                bitmap = null;
            }
            Bitmap result = bitmap;
            mMainThread.post(() -> callback.onResult(result));
        });
    }

    /**
     * An empty file for the camera app to write to. Keep it in the saved state, and pass it to
     * {@link #add} afterwards, which deletes it.
     */
    @NonNull
    public Uri newCameraFile() {
        mCameraDirectory.mkdirs();
        return FileProvider.getUriForFile(mContext, authority(),
            new File(mCameraDirectory, UUID.randomUUID() + EXTENSION));
    }

    private String authority() {
        return mContext.getPackageName() + ".files";
    }

    /** Deletes a picture of the camera that will not be used. Leaves all other pictures alone. */
    public void deleteIfFromCamera(@NonNull Uri picture) {
        if (authority().equals(picture.getAuthority()) && picture.getLastPathSegment() != null) {
            new File(mCameraDirectory, new File(picture.getLastPathSegment()).getName()).delete();
        }
    }

    // For the repository

    /** The photos of an expense in their order. */
    @WorkerThread
    @NonNull
    public List<UUID> idsOf(@NonNull UUID expenseId) {
        List<UUID> ids = new ArrayList<>();
        for (ExpensePhoto photo : mDao.of(expenseId)) ids.add(photo.id);
        return ids;
    }

    /**
     * Gives an expense these photos, in this order, and no others. Must run in a transaction. Does not
     * delete the files of those that it had before.
     */
    @WorkerThread
    void assign(@NonNull UUID expenseId, @NonNull List<UUID> ids) {
        if (ids.size() > MAX_PER_EXPENSE) throw new IllegalArgumentException("Too many photos");
        Set<UUID> known = new HashSet<>(idsOf(expenseId));
        List<ExpensePhoto> photos = new ArrayList<>();
        for (UUID id : new LinkedHashSet<>(ids)) {
            // A new photo whose file is gone, because the user cleared the storage, is no photo.
            if (known.contains(id) || file(id).exists()) {
                photos.add(new ExpensePhoto(id, expenseId, photos.size()));
            }
        }
        mDao.deleteOf(expenseId);
        mDao.insert(photos);
    }

    /**
     * Makes another photo with the same content, for another expense. It is protected like a new one
     * until {@link #release} or {@link #deleteLeftOver}.
     *
     * @throws IOException if there is no such photo or no room; then there is no new file
     */
    @WorkerThread
    void copyExactly(@NonNull UUID from, @NonNull UUID to) throws IOException {
        synchronized (mHeld) {
            mHeld.add(to);
        }
        temporaryDirectory().mkdirs();
        File unfinished = new File(temporaryDirectory(), to + EXTENSION);
        try {
            try (InputStream in = new FileInputStream(file(from));
                 FileOutputStream out = new FileOutputStream(unfinished)) {
                byte[] buffer = new byte[64 * 1024];
                for (int n; (n = in.read(buffer)) != -1; ) out.write(buffer, 0, n);
                out.getFD().sync();
            }
            moveIn(unfinished, to);
        } finally {
            unfinished.delete();
        }
    }

    /**
     * Releases photos and deletes those that no expense has. Never fails: what cannot be deleted now is
     * left to {@link #cleanUp}. Not in a transaction.
     */
    @WorkerThread
    void deleteLeftOver(@NonNull Collection<UUID> ids) {
        release(ids);
        try {
            deleteUnused(ids);
        } catch (RuntimeException e) {
            // The database cannot be read. What the caller has done or failed to do is more important.
        }
    }

    /** The photos have been saved, or never will be. */
    void release(@NonNull Collection<UUID> ids) {
        synchronized (mHeld) {
            mHeld.removeAll(ids);
        }
    }

    /** Deletes the files of those photos that no expense has. Not in a transaction. */
    @WorkerThread
    void deleteUnused(@NonNull Collection<UUID> ids) {
        if (ids.isEmpty()) return;
        synchronized (filesLock) {
            Set<UUID> used = new HashSet<>(mDao.allIds());
            for (UUID id : ids) if (!used.contains(id)) file(id).delete();
        }
    }

    /** Starts {@link #cleanUpNow} in the background. Called when the app starts. */
    void cleanUp() {
        mExecutor.execute(() -> cleanUpNow(System.currentTimeMillis()));
    }

    /** Deletes what a crash or a closed app has left behind. */
    @VisibleForTesting
    @WorkerThread
    void cleanUpNow(long now) {
        synchronized (filesLock) {
            // In this order: a photo that is saved in between is still in the first set.
            Set<UUID> needed;
            synchronized (mHeld) {
                needed = new HashSet<>(mHeld);
            }
            needed.addAll(mDao.allIds());
            Set<String> names = new HashSet<>();
            for (UUID id : needed) names.add(file(id).getName());
            deleteOld(mDirectory, names, now);
        }
        deleteOld(mCameraDirectory, Collections.emptySet(), now);
        deleteOld(temporaryDirectory(), Collections.emptySet(), now);
    }

    private static void deleteOld(File directory, Set<String> except, long now) {
        File[] files = directory.listFiles();
        if (files == null) return;
        for (File file : files) {
            // A file from the future means that the clock was changed; then its age is unknown.
            if (!except.contains(file.getName()) && now - file.lastModified() >= ORPHAN_AGE_MS) {
                file.delete();
            }
        }
    }

    /**
     * Puts a complete file in the place of a photo. It must be in the storage of the app.
     *
     * @throws IOException if that is not possible
     */
    public void moveIn(@NonNull File file, @NonNull UUID id) throws IOException {
        mDirectory.mkdirs();
        if (!file.renameTo(file(id))) throw new IOException("Cannot move a photo");
    }

    // Pictures

    private File temporaryDirectory() {
        return new File(mContext.getCacheDir(), "new_photos");
    }

    private void store(Uri picture, UUID id) throws IOException {
        temporaryDirectory().mkdirs();
        // First a copy, because the source may allow reading it only once.
        File copy = new File(temporaryDirectory(), id.toString());
        File unfinished = new File(temporaryDirectory(), id + EXTENSION);
        try {
            copy(picture, copy);
            Bitmap bitmap = decode(copy, MAX_SIZE);
            try (FileOutputStream out = new FileOutputStream(unfinished)) {
                if (!bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)) {
                    throw new IOException("Cannot write the photo");
                }
                out.getFD().sync();
            } finally {
                bitmap.recycle();
            }
            moveIn(unfinished, id);
        } finally {
            copy.delete();
            unfinished.delete();
        }
    }

    private void copy(Uri from, File to) throws IOException {
        try (InputStream in = mContext.getContentResolver().openInputStream(from);
             OutputStream out = new FileOutputStream(to)) {
            if (in == null) throw new IOException("Cannot open the picture");
            byte[] buffer = new byte[64 * 1024];
            long length = 0;
            for (int n; (n = in.read(buffer)) != -1; ) {
                length += n;
                if (length > MAX_SOURCE_BYTES) throw new UnreadableException();
                out.write(buffer, 0, n);
            }
        }
    }

    /** Reads a picture upright, on white if it is transparent, and not larger than asked for. */
    @VisibleForTesting
    @NonNull
    static Bitmap decode(@NonNull File file, int maxSize) throws IOException {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(file.getPath(), options);
        int longest = Math.max(options.outWidth, options.outHeight);
        if (options.outWidth <= 0 || options.outHeight <= 0) throw new UnreadableException();
        int sample = 1;
        while (longest / (sample * 2) >= maxSize) sample *= 2;
        options.inJustDecodeBounds = false;
        for (int attempt = 0; ; attempt++, sample *= 2) {
            options.inSampleSize = sample;
            Bitmap raw = null;
            try {
                raw = BitmapFactory.decodeFile(file.getPath(), options);
                if (raw == null) throw new UnreadableException();
                return upright(raw, new ExifInterface(file), maxSize);
            } catch (OutOfMemoryError e) {
                // A smaller picture is better than none.
                if (attempt == 2) throw new IOException("The picture is too large", e);
            } finally {
                if (raw != null) raw.recycle();
            }
        }
    }

    private static Bitmap upright(Bitmap raw, ExifInterface exif, int maxSize) {
        float scale = Math.min(1f, (float) maxSize / Math.max(raw.getWidth(), raw.getHeight()));
        int width = Math.max(1, Math.round(raw.getWidth() * scale));
        int height = Math.max(1, Math.round(raw.getHeight() * scale));
        int degrees = exif.getRotationDegrees();
        boolean onItsSide = degrees % 180 != 0;

        Matrix matrix = new Matrix();
        matrix.postTranslate(-raw.getWidth() / 2f, -raw.getHeight() / 2f);
        matrix.postScale((float) width / raw.getWidth(), (float) height / raw.getHeight());
        if (exif.isFlipped()) matrix.postScale(-1, 1); // before the rotation, as EXIF defines it
        matrix.postRotate(degrees);
        int newWidth = onItsSide ? height : width;
        int newHeight = onItsSide ? width : height;
        matrix.postTranslate(newWidth / 2f, newHeight / 2f);

        Bitmap result = Bitmap.createBitmap(newWidth, newHeight, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(result);
        canvas.drawColor(Color.WHITE);
        canvas.drawBitmap(raw, matrix, new Paint(Paint.FILTER_BITMAP_FLAG));
        return result;
    }
}
