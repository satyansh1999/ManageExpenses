package androidsamples.java.ManageExpenses.ui.rows;

import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import androidsamples.java.ManageExpenses.data.repository.PhotoStore;
import androidsamples.java.ManageExpenses.ui.photos.EditedPhotos;

/**
 * The one receipt that all rows of a {@link RowsDraft} can have. While it is on the screen there is one
 * file, however many rows show it. Nothing about it changes before a new picture has been copied, so
 * one that cannot be read leaves everything as it was.
 */
public final class SharedReceipt {
    private static final String PHOTOS = "photos";
    private static final String ID = "id";
    private static final String REMOVED = "removed";

    /** The receipt, those that it has replaced, and one that is being copied. */
    private final EditedPhotos mPhotos;
    /** Null if there is none. Not in {@link #mPhotos} if it is a photo of a row. */
    @Nullable private UUID mId;
    private boolean mRemoved;
    private final Consumer<Boolean> mOnArrived;

    /**
     * @param onArrived runs when there is a new receipt; receives whether it takes the place of
     *     another one
     */
    SharedReceipt(@NonNull PhotoStore store, @Nullable Bundle saved,
                  @NonNull Consumer<Boolean> onArrived) {
        mOnArrived = onArrived;
        if (saved == null) {
            mPhotos = new EditedPhotos(store);
            mPhotos.start(Collections.emptyList());
        } else {
            mPhotos = new EditedPhotos(store, saved.getBundle(PHOTOS));
            String id = saved.getString(ID);
            mId = id == null ? null : UUID.fromString(id);
            mRemoved = saved.getBoolean(REMOVED);
        }
        mPhotos.items().observeForever(this::onItems); // lives as long as this
    }

    @NonNull
    Bundle toBundle() {
        Bundle bundle = new Bundle();
        bundle.putBundle(PHOTOS, mPhotos.toBundle());
        bundle.putString(ID, mId == null ? null : mId.toString());
        bundle.putBoolean(REMOVED, mRemoved);
        return bundle;
    }

    /** Where a picture for the receipt has to go. Takes one at a time. */
    @NonNull
    EditedPhotos photos() {
        return mPhotos;
    }

    /** Also if it has been {@link #isRemoved removed}, null if there is none. */
    @Nullable
    public UUID id() {
        return mId;
    }

    /** Whether the user has taken it away; {@link #bringBack} is still possible. */
    boolean isRemoved() {
        return mRemoved;
    }

    /** Whether there is one for the rows. */
    boolean isActive() {
        return mId != null && !mRemoved;
    }

    /** Whether a picture is being copied, for the first receipt or for another one. */
    boolean isAdding() {
        return mPhotos.isAdding();
    }

    void remove() {
        stopAdding();
        mRemoved = mId != null;
    }

    /** Do not take the picture that is being copied. The receipt so far stays. */
    void stopAdding() {
        for (EditedPhotos.Item item : items()) if (item.isAdding()) mPhotos.remove(item.id);
    }

    void bringBack() {
        mRemoved = false;
    }

    /** Takes a photo that one of the rows has. It stays a photo of that row as well. */
    void use(@NonNull UUID photo) {
        arrive(photo);
    }

    /**
     * Keeps the receipt if it is a new photo of a row that is gone. Otherwise its file would go with
     * the row, although others still have it.
     */
    void takeOverFrom(@NonNull EditedPhotos photosOfRow) {
        if (mId != null) mPhotos.takeOver(mId, photosOfRow);
    }

    private void arrive(UUID id) {
        boolean replaces = isActive();
        UUID before = mId;
        mId = id;
        mRemoved = false;
        if (before != null && !before.equals(id)) mPhotos.remove(before);
        mOnArrived.accept(replaces);
    }

    private void onItems(List<EditedPhotos.Item> items) {
        // Room for exactly one more.
        mPhotos.setReserved(PhotoStore.MAX_PER_EXPENSE - 1 - mPhotos.count());
        for (EditedPhotos.Item item : items) {
            if (!item.isRemoved && !item.isAdding() && !item.id.equals(mId)) {
                arrive(item.id);
                return;
            }
        }
    }

    private List<EditedPhotos.Item> items() {
        List<EditedPhotos.Item> items = mPhotos.items().getValue();
        return items == null ? Collections.emptyList() : items;
    }
}
