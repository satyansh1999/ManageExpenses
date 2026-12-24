package androidsamples.java.ManageExpenses.ui.photos;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Bitmap;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;

import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.databinding.ItemPhotoBinding;

/** The thumbnails of {@link EditedPhotos}, and after them a receipt that other expenses have too. */
public final class PhotoStrip extends RecyclerView.Adapter<PhotoStrip.Holder> {
    private static final float REMOVED_ALPHA = 0.35f;

    public interface OnOpen {
        /** @param start index of the photo that was tapped */
        void open(List<UUID> ids, int start);
    }

    /** A picture that is not among the {@link EditedPhotos}, because several expenses share it. */
    public static final class Receipt {
        /** Removed means: from this expense. */
        @NonNull public final EditedPhotos.Item item;
        @DrawableRes final int mark;
        /** For the screen reader: what it is, and what its button does. */
        @NonNull final String name;
        @NonNull final String change;
        @NonNull final Runnable onChange;

        /** @param onChange is called when the user wants to remove it here, or to bring it back */
        public Receipt(@NonNull EditedPhotos.Item item, @DrawableRes int mark, @NonNull String name,
                       @NonNull String change, @NonNull Runnable onChange) {
            this.item = item;
            this.mark = mark;
            this.name = name;
            this.change = change;
            this.onChange = onChange;
        }
    }

    private EditedPhotos mPhotos;
    private final OnOpen mOnOpen;
    private List<EditedPhotos.Item> mOwn = new ArrayList<>();
    @Nullable private Receipt mReceipt;
    /** {@link #mOwn} and the receipt. */
    private List<EditedPhotos.Item> mItems = new ArrayList<>();
    private boolean mEnabled = true;
    private boolean mKeepsSaved;
    @StringRes private int mOpenAction = R.string.photo_open;

    public PhotoStrip(@NonNull EditedPhotos photos, @NonNull OnOpen onOpen) {
        mPhotos = photos;
        mOnOpen = onOpen;
    }

    /** Changes to the photos of another expense, without moving anything. */
    @SuppressLint("NotifyDataSetChanged") // no picture stays the same
    public void show(@NonNull EditedPhotos photos) {
        mPhotos = photos;
        mOwn = Objects.requireNonNull(photos.items().getValue());
        mItems = withReceipt();
        notifyDataSetChanged();
    }

    public void show(@NonNull List<EditedPhotos.Item> items) {
        mOwn = items;
        update();
    }

    /** @param receipt null for none */
    public void showReceipt(@Nullable Receipt receipt) {
        boolean same = receipt == null ? mReceipt == null
            : mReceipt != null && receipt.item.equals(mReceipt.item);
        mReceipt = receipt;
        if (!same) update();
    }

    /** @param keepsSaved whether photos that the expense has already cannot be removed */
    public void setKeepsSaved(boolean keepsSaved) {
        if (keepsSaved == mKeepsSaved) return;
        mKeepsSaved = keepsSaved;
        notifyItemRangeChanged(0, mItems.size(), this);
    }

    /** What a tap on a photo does, for the screen reader, if it does not show it large. */
    void setOpenAction(@StringRes int name) {
        mOpenAction = name;
    }

    /** How many there are, including removed ones, without the receipt. */
    public int ownCount() {
        return mOwn.size();
    }

    private List<EditedPhotos.Item> withReceipt() {
        List<EditedPhotos.Item> all = new ArrayList<>(mOwn);
        if (mReceipt != null) all.add(mReceipt.item);
        return all;
    }

    private void update() {
        List<EditedPhotos.Item> before = mItems;
        List<EditedPhotos.Item> items = withReceipt();
        mItems = items;
        DiffUtil.calculateDiff(new DiffUtil.Callback() {
            @Override
            public int getOldListSize() {
                return before.size();
            }

            @Override
            public int getNewListSize() {
                return items.size();
            }

            @Override
            public boolean areItemsTheSame(int oldPosition, int newPosition) {
                return before.get(oldPosition).id.equals(items.get(newPosition).id);
            }

            @Override
            public boolean areContentsTheSame(int oldPosition, int newPosition) {
                return true; // see below
            }
        }).dispatchUpdatesTo(this);
        // All of them, because each says which of how many it is. With a payload they change in
        // place, so that TalkBack stays where it is.
        notifyItemRangeChanged(0, items.size(), this);
    }

    public void setEnabled(boolean enabled) {
        if (enabled == mEnabled) return;
        mEnabled = enabled;
        notifyItemRangeChanged(0, mItems.size(), this);
    }

    @Override
    public int getItemCount() {
        return mItems.size();
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new Holder(ItemPhotoBinding.inflate(
            LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        ItemPhotoBinding view = holder.binding;
        Context context = view.getRoot().getContext();
        EditedPhotos.Item item = mItems.get(position);
        view.progress.setVisibility(item.isAdding() ? View.VISIBLE : View.GONE);
        view.photo.setImageAlpha(Math.round(255 * (item.isRemoved ? REMOVED_ALPHA : 1)));
        view.photo.setEnabled(!item.isAdding());
        view.photo.setOnClickListener(item.isAdding() ? null : v -> open(item));
        view.photo.setClickable(!item.isAdding());
        ViewCompat.replaceAccessibilityAction(view.photo, AccessibilityActionCompat.ACTION_CLICK,
            context.getString(mOpenAction), null);
        boolean missing = false;
        if (item.isAdding()) {
            view.photo.setImageDrawable(null);
        } else if (mPhotos.hasThumbnail(item.id)) {
            Bitmap thumbnail = mPhotos.thumbnail(item.id);
            missing = thumbnail == null;
            view.photo.setScaleType(
                missing ? ImageView.ScaleType.CENTER : ImageView.ScaleType.CENTER_CROP);
            if (missing) view.photo.setImageResource(R.drawable.ic_photo);
            else view.photo.setImageBitmap(thumbnail);
        } else {
            view.photo.setImageDrawable(null);
            // The shorter side has to fill the square, and a receipt can be long.
            int size = 2 * context.getResources().getDimensionPixelSize(R.dimen.photo_thumbnail);
            mPhotos.loadThumbnail(item.id, size, () -> onLoaded(item.id));
        }

        @StringRes int description = item.isAdding() ? R.string.photo_number_adding
            : item.isRemoved ? R.string.photo_number_removed
            : missing ? R.string.photo_number_missing : R.string.photo_number;
        boolean isReceipt = mReceipt != null && position == mOwn.size();
        String text = context.getString(description, position + 1, mItems.size());
        view.photo.setContentDescription(isReceipt ? text + ", " + mReceipt.name : text);
        view.mark.setVisibility(isReceipt ? View.VISIBLE : View.GONE);
        if (isReceipt) view.mark.setImageResource(mReceipt.mark);

        MaterialButton change = (MaterialButton) view.change;
        change.setIconResource(item.isRemoved ? R.drawable.ic_undo : R.drawable.ic_close);
        change.setContentDescription(isReceipt ? mReceipt.change
            : context.getString(item.isAdding() ? R.string.photo_stop_adding
                : item.isRemoved ? R.string.photo_bring_back : R.string.photo_remove, position + 1));
        change.setEnabled(mEnabled);
        change.setVisibility(
            mKeepsSaved && !isReceipt && !item.isNew ? View.GONE : View.VISIBLE);
        change.setOnClickListener(v -> {
            if (isReceipt) mReceipt.onChange.run();
            else if (item.isRemoved) mPhotos.bringBack(item.id);
            else mPhotos.remove(item.id);
        });
    }

    private void onLoaded(UUID id) {
        for (int i = 0; i < mItems.size(); i++) {
            if (mItems.get(i).id.equals(id)) notifyItemChanged(i, this);
        }
    }

    private void open(EditedPhotos.Item tapped) {
        List<UUID> ids = new ArrayList<>();
        for (EditedPhotos.Item item : mItems) if (!item.isAdding()) ids.add(item.id);
        int start = ids.indexOf(tapped.id);
        if (start != -1) mOnOpen.open(ids, start);
    }

    static final class Holder extends RecyclerView.ViewHolder {
        final ItemPhotoBinding binding;

        Holder(@NonNull ItemPhotoBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}
