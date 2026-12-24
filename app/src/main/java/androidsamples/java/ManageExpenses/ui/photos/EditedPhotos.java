package androidsamples.java.ManageExpenses.ui.photos;

import android.content.Context;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.data.repository.PhotoStore;

/**
 * The photos of an expense while it is edited. New ones are copied at once, but belong to nothing
 * until the expense is saved, and removed ones stay until then, so that they can be brought back.
 * The view model keeps this in its saved state; see {@link #toBundle}.
 *
 * <p>Call {@link #discardNew} when the editor closes for good, whether it has saved or not. Not when
 * Android only closes the activity: the restored editor still needs the photos.
 */
public final class EditedPhotos {
    private static final String LOADED = "loaded";
    private static final String IDS = "ids";
    private static final String NEW = "new";
    private static final String REMOVED = "removed";
    private static final String SOURCES = "sources";
    private static final String CAMERA = "camera";
    private static final String ORIGINAL_HAS_PHOTOS = "original_has_photos";
    private static final String RESERVED = "reserved";

    /** One photo in the editor. Immutable. */
    public static final class Item {
        @NonNull public final UUID id;
        /** Added since the editor was opened, so no expense has it yet. */
        final boolean isNew;
        public final boolean isRemoved;
        /** The picture that is still being copied; null once the photo is there. */
        @Nullable final Uri source;

        public Item(@NonNull UUID id, boolean isNew, boolean isRemoved, @Nullable Uri source) {
            this.id = id;
            this.isNew = isNew;
            this.isRemoved = isRemoved;
            this.source = source;
        }

        public boolean isAdding() {
            return source != null;
        }

        @Override
        public boolean equals(Object o) {
            if (!(o instanceof Item)) return false;
            Item other = (Item) o;
            return id.equals(other.id) && isRemoved == other.isRemoved
                && isAdding() == other.isAdding();
        }

        @Override
        public int hashCode() {
            return id.hashCode();
        }
    }

    private interface Text {
        String in(Context context);
    }

    /** Something to tell the user. */
    public static final class Problem {
        private final Text mText;

        private Problem(Text text) {
            mText = text;
        }

        @NonNull
        public String describe(@NonNull Context context) {
            return mText.in(context);
        }
    }

    private final PhotoStore mStore;
    private final MutableLiveData<List<Item>> mItems = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<Problem> mProblem = new MutableLiveData<>();
    private int mFailures;
    /** Small pictures, so that a rotation does not load them again. Null for a missing file. */
    private final Map<UUID, Bitmap> mThumbnails = new HashMap<>();
    /** Counts how often they were forgotten, for those that are still being loaded. */
    private int mForgotten;
    /** Where the camera app writes to while it is open. */
    @Nullable private Uri mCameraFile;
    private boolean mLoaded;
    private boolean mOriginalHasPhotos;
    /** Places taken by pictures that are not in the list. */
    private int mReserved;
    private boolean mHandedOver;

    public EditedPhotos(@NonNull PhotoStore store) {
        mStore = store;
    }

    /** After Android closed the app: goes on where it was. */
    public EditedPhotos(@NonNull PhotoStore store, @NonNull Bundle saved) {
        this(store);
        mLoaded = saved.getBoolean(LOADED);
        mOriginalHasPhotos = saved.getBoolean(ORIGINAL_HAS_PHOTOS);
        mReserved = saved.getInt(RESERVED);
        mCameraFile = toUri(saved.getString(CAMERA));
        String[] ids = saved.getStringArray(IDS);
        boolean[] isNew = saved.getBooleanArray(NEW);
        boolean[] isRemoved = saved.getBooleanArray(REMOVED);
        String[] sources = saved.getStringArray(SOURCES);
        List<Item> items = new ArrayList<>();
        for (int i = 0; i < ids.length; i++) {
            items.add(new Item(
                UUID.fromString(ids[i]), isNew[i], isRemoved[i], toUri(sources[i])));
        }
        mItems.setValue(items);
        mStore.keep(newIds());
        for (Item item : items) if (item.isAdding()) copy(item);
    }

    @NonNull
    public Bundle toBundle() {
        List<Item> items = list();
        String[] ids = new String[items.size()];
        boolean[] isNew = new boolean[ids.length];
        boolean[] isRemoved = new boolean[ids.length];
        String[] sources = new String[ids.length];
        for (int i = 0; i < ids.length; i++) {
            Item item = items.get(i);
            ids[i] = item.id.toString();
            isNew[i] = item.isNew;
            isRemoved[i] = item.isRemoved;
            sources[i] = item.isAdding() ? item.source.toString() : null;
        }
        Bundle bundle = new Bundle();
        bundle.putBoolean(LOADED, mLoaded);
        bundle.putBoolean(ORIGINAL_HAS_PHOTOS, mOriginalHasPhotos);
        bundle.putInt(RESERVED, mReserved);
        bundle.putString(CAMERA, mCameraFile == null ? null : mCameraFile.toString());
        bundle.putStringArray(IDS, ids);
        bundle.putBooleanArray(NEW, isNew);
        bundle.putBooleanArray(REMOVED, isRemoved);
        bundle.putStringArray(SOURCES, sources);
        return bundle;
    }

    @Nullable
    private static Uri toUri(@Nullable String text) {
        return text == null ? null : Uri.parse(text);
    }

    // What there is

    /** In the order to show them, including the removed ones. */
    @NonNull
    public LiveData<List<Item>> items() {
        return mItems;
    }

    /** What went wrong last; null for nothing. */
    @NonNull
    public LiveData<Problem> problem() {
        return mProblem;
    }

    @NonNull
    private List<Item> list() {
        return mItems.getValue();
    }

    /** False until the photos that the expense has are known. Until then none can be added. */
    public boolean isLoaded() {
        return mLoaded;
    }

    public boolean isAdding() {
        for (Item item : list()) if (item.isAdding()) return true;
        return false;
    }

    /** Whether there is one that the expense had before. */
    public boolean hasSaved() {
        for (Item item : list()) if (!item.isNew) return true;
        return false;
    }

    public boolean hasRemoved() {
        for (Item item : list()) if (item.isRemoved) return true;
        return false;
    }

    /** Which photos the user has added or taken away; empty if saving would change none. */
    @NonNull
    public String changes() {
        StringBuilder changed = new StringBuilder();
        for (Item item : list()) if (item.isNew != item.isRemoved) changed.append(item.id).append(' ');
        return changed.toString();
    }

    /** Whether this is a duplicate of an expense with photos, which are not copied. */
    public boolean originalHasPhotos() {
        return mOriginalHasPhotos;
    }

    /** Without the removed ones, and without those of {@link #setReserved}. */
    public int count() {
        int count = 0;
        for (Item item : list()) if (!item.isRemoved) count++;
        return count;
    }

    /** How many more there is room for. */
    public int room() {
        return PhotoStore.MAX_PER_EXPENSE - mReserved - count();
    }

    /**
     * Keeps places free for pictures that the expense gets as well but that are not in this list, such
     * as a receipt that several expenses share. Nothing is taken away if there are too many already.
     */
    public void setReserved(int places) {
        mReserved = places;
    }

    /** What the expense should have once it is saved. */
    @NonNull
    public List<UUID> idsToSave() {
        List<UUID> ids = new ArrayList<>();
        for (Item item : list()) if (!item.isRemoved && !item.isAdding()) ids.add(item.id);
        return ids;
    }

    // Start

    /** @param ids what the expense has; empty for a new one */
    public void start(@NonNull Collection<UUID> ids) {
        List<Item> items = new ArrayList<>();
        for (UUID id : ids) items.add(new Item(id, false, false, null));
        mLoaded = true;
        mItems.setValue(items);
    }

    /**
     * From now on this is for a duplicate. The photos of the original stay with it alone. Those that
     * the user has just added were never part of it, and stay here.
     *
     * @param original what the original has
     */
    public void startCopy(@NonNull Collection<UUID> original) {
        mOriginalHasPhotos = !original.isEmpty();
        List<Item> items = new ArrayList<>();
        for (Item item : list()) if (item.isNew) items.add(item);
        mLoaded = true;
        mItems.setValue(items);
    }

    /** The same when the photos of the original are the ones shown here. */
    public void turnIntoCopy() {
        if (!mLoaded) return; // startCopy follows once they are known
        List<UUID> original = new ArrayList<>();
        for (Item item : list()) if (!item.isNew) original.add(item.id);
        startCopy(original);
    }

    // Changes

    /** Copies pictures from the photo picker or the camera, as many as there is room for. */
    public void add(@NonNull List<Uri> pictures) {
        if (pictures.isEmpty()) return;
        forgetProblem();
        int room = Math.max(0, room());
        List<Item> added = new ArrayList<>();
        for (Uri picture : pictures.subList(0, Math.min(room, pictures.size()))) {
            added.add(new Item(UUID.randomUUID(), true, false, picture));
        }
        List<Item> items = new ArrayList<>(list());
        items.addAll(added);
        mItems.setValue(items);
        for (Item item : added) copy(item);
        // The picker of old versions of Android lets the user choose more than was asked for.
        int left = pictures.size() - added.size();
        if (left == 0) return;
        for (Uri picture : pictures.subList(added.size(), pictures.size())) {
            mStore.deleteIfFromCamera(picture);
        }
        show(context -> context.getResources().getQuantityString(
            R.plurals.photos_too_many, left, left, PhotoStore.MAX_PER_EXPENSE));
    }

    private void copy(Item item) {
        mStore.add(item.source, item.id, new ExpenseRepository.Callback<>() {
            @Override
            public void onResult(UUID id) {
                replace(id, new Item(id, true, false, null));
            }

            @Override
            public void onError(@NonNull Exception error) {
                mStore.deleteIfFromCamera(item.source);
                // Otherwise the user has taken it away meanwhile and need not know.
                if (replace(item.id, null)) onFailed(PhotoStore.describeFailure(error));
            }
        });
    }

    private void onFailed(@StringRes int reason) {
        int count = ++mFailures;
        show(context -> count == 1 ? context.getString(reason)
            : context.getResources().getQuantityString(
                R.plurals.photos_failed, count, count, context.getString(reason)));
    }

    /** Takes a photo away. {@link #bringBack} is possible until the editor closes. */
    public void remove(@NonNull UUID id) {
        forgetProblem();
        Item item = find(id);
        if (item == null || item.isRemoved) return;
        if (item.isAdding()) {
            replace(id, null);
            mStore.discard(Collections.singleton(id)); // waits until the copy is complete
        } else {
            replace(id, new Item(id, item.isNew, true, null));
        }
    }

    public void bringBack(@NonNull UUID id) {
        forgetProblem();
        Item item = find(id);
        if (item == null || !item.isRemoved) return;
        if (room() > 0) {
            replace(id, new Item(id, item.isNew, false, null));
        } else {
            show(context -> context.getString(
                R.string.photos_no_room, PhotoStore.MAX_PER_EXPENSE));
        }
    }

    @Nullable
    private Item find(UUID id) {
        for (Item item : list()) if (item.id.equals(id)) return item;
        return null;
    }

    /**
     * @param item null to take it off the list
     * @return false if it is no longer on the list
     */
    private boolean replace(UUID id, @Nullable Item item) {
        List<Item> items = new ArrayList<>(list());
        int index = items.indexOf(find(id));
        if (index == -1) return false;
        if (item == null) items.remove(index);
        else items.set(index, item);
        mItems.setValue(items);
        return true;
    }

    /** Deletes the new photos, unless an expense or another screen has them by now. */
    public void discardNew() {
        if (!mHandedOver) mStore.discard(newIds());
    }

    /** Moves a new photo from there to the end of this list. Does nothing if it is not one of those. */
    public void takeOver(@NonNull UUID id, @NonNull EditedPhotos from) {
        Item item = from.find(id);
        if (item == null || !item.isNew || item.isAdding() || find(id) != null) return;
        from.replace(id, null);
        List<Item> items = new ArrayList<>(list());
        items.add(new Item(id, true, false, null));
        mItems.setValue(items);
    }

    /**
     * Gives the photos to another screen, which goes on with them in place of this one. Call it just
     * before that screen opens: from now on only it can delete the new ones.
     *
     * @return for the constructor there
     */
    @NonNull
    public Bundle handOver() {
        mHandedOver = true;
        return toBundle();
    }

    private List<UUID> newIds() {
        List<UUID> ids = new ArrayList<>();
        for (Item item : list()) if (item.isNew) ids.add(item.id);
        return ids;
    }

    // Camera

    /** The file for the camera app to write to. Follow up with {@link #onCameraClosed}. */
    @NonNull
    Uri startCamera() {
        forgetProblem();
        mCameraFile = mStore.newCameraFile();
        return mCameraFile;
    }

    /** @param taken false if the user came back without a picture */
    void onCameraClosed(boolean taken) {
        Uri file = mCameraFile;
        if (file == null) return;
        mCameraFile = null;
        if (taken) add(Collections.singletonList(file));
        else mStore.deleteIfFromCamera(file);
    }

    /** There is no camera app or photo picker. */
    void onNoApp() {
        onCameraClosed(false);
        show(context -> context.getString(R.string.photos_no_app));
    }

    private void forgetProblem() {
        mFailures = 0;
        if (mProblem.getValue() != null) mProblem.setValue(null);
    }

    private void show(Text text) {
        mProblem.setValue(new Problem(text));
    }

    // Pictures

    /** Whether {@link #thumbnail} knows the answer already. */
    public boolean hasThumbnail(@NonNull UUID id) {
        return mThumbnails.containsKey(id);
    }

    /** Null if the file is missing or damaged. */
    @Nullable
    public Bitmap thumbnail(@NonNull UUID id) {
        return mThumbnails.get(id);
    }

    /** @param size longest side in pixels */
    public void loadThumbnail(@NonNull UUID id, int size, @NonNull Runnable onLoaded) {
        int forgotten = mForgotten;
        mStore.load(id, size, bitmap -> {
            if (forgotten != mForgotten) return; // nobody shows it any more
            mThumbnails.put(id, bitmap);
            onLoaded.run();
        });
    }

    /** Frees the memory while the photos are not shown. They are loaded again when they are. */
    public void forgetThumbnails() {
        mForgotten++;
        mThumbnails.clear();
    }
}
