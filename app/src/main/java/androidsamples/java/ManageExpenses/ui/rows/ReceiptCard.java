package androidsamples.java.ManageExpenses.ui.rows;

import android.content.Context;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.view.View;
import android.widget.ImageView;

import androidx.annotation.NonNull;

import java.util.Collections;
import java.util.UUID;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.repository.PhotoStore;
import androidsamples.java.ManageExpenses.databinding.ViewReceiptBinding;
import androidsamples.java.ManageExpenses.ui.common.EditorSheet;
import androidsamples.java.ManageExpenses.ui.photos.EditedPhotos;
import androidsamples.java.ManageExpenses.ui.photos.PhotoViewer;

/** Shows the receipt of a {@link RowsDraft} above its rows, and which of them have it. */
final class ReceiptCard {
    private static final float REMOVED_ALPHA = 0.35f;

    private final EditorSheet mScreen;
    private final ViewReceiptBinding mBinding;
    private final RowsDraft mDraft;

    /** @param onChanged runs when the receipt has been removed here, or brought back */
    ReceiptCard(@NonNull EditorSheet screen, @NonNull ViewReceiptBinding binding,
                @NonNull RowsDraft draft, @NonNull Runnable onChanged) {
        mScreen = screen;
        mBinding = binding;
        mDraft = draft;
        binding.thumbnail.setOnClickListener(v -> open());
        binding.getRoot().setOnClickListener(v -> open());
        binding.changeReceipt.setOnClickListener(v -> {
            if (draft.receipt().isRemoved()) draft.bringBackReceipt();
            else draft.removeReceipt();
            onChanged.run();
        });
    }

    private void open() {
        UUID id = mDraft.receipt().id();
        if (id != null) PhotoViewer.show(mScreen, Collections.singletonList(id), 0);
    }

    /** @param enabled whether it can be removed now */
    void show(boolean enabled) {
        SharedReceipt receipt = mDraft.receipt();
        UUID id = receipt.id();
        boolean adding = receipt.isAdding();
        boolean removed = receipt.isRemoved();
        mBinding.getRoot().setVisibility(id == null && !adding ? View.GONE : View.VISIBLE);
        mBinding.progress.setVisibility(adding ? View.VISIBLE : View.GONE);
        mBinding.getRoot().setClickable(id != null);
        // The picture is the one that a screen reader can open.
        mBinding.getRoot().setFocusable(false);
        mBinding.thumbnail.setEnabled(id != null);
        mBinding.thumbnail.setImageAlpha(Math.round(255 * (removed ? REMOVED_ALPHA : 1)));
        showThumbnail(adding ? null : id);
        showText(removed ? context().getString(R.string.receipt_removed)
            : id == null ? context().getString(R.string.rows_adding_photo) : describePlace());
        mBinding.changeReceipt.setImageResource(removed ? R.drawable.ic_undo : R.drawable.ic_close);
        mBinding.changeReceipt.setContentDescription(context().getString(
            removed ? R.string.receipt_bring_back : R.string.receipt_remove));
        mBinding.changeReceipt.setEnabled(enabled);
    }

    private void showText(String text) {
        if (!text.contentEquals(mBinding.where.getText())) mBinding.where.setText(text);
    }

    private Context context() {
        return mBinding.getRoot().getContext();
    }

    private void showThumbnail(UUID id) {
        EditedPhotos photos = mDraft.receipt().photos();
        if (id == null || !photos.hasThumbnail(id)) {
            mBinding.thumbnail.setImageDrawable(null);
            if (id == null) return;
            // As in PhotoStrip: the shorter side has to fill the square.
            int size = 2 * context().getResources().getDimensionPixelSize(R.dimen.photo_thumbnail);
            photos.loadThumbnail(id, size, () -> {
                if (id.equals(mDraft.receipt().id()) && !mDraft.receipt().isAdding()) {
                    showThumbnail(id);
                }
            });
            return;
        }
        Bitmap thumbnail = photos.thumbnail(id);
        mBinding.thumbnail.setScaleType(
            thumbnail == null ? ImageView.ScaleType.CENTER : ImageView.ScaleType.CENTER_CROP);
        if (thumbnail == null) mBinding.thumbnail.setImageResource(R.drawable.ic_photo);
        else mBinding.thumbnail.setImageBitmap(thumbnail);
    }

    /** "On 2 of 3 expenses. One already has 5 photos." Empty rows do not count. */
    private String describePlace() {
        Resources resources = context().getResources();
        int all = mDraft.count();
        int with = mDraft.countWithReceipt();
        String where = all == 0 ? resources.getString(R.string.receipt_on_none_yet)
            : with == 0 ? resources.getString(
                all == 1 ? R.string.receipt_not_on_this : R.string.receipt_on_none)
            : with < all ? resources.getString(R.string.receipt_on_some, with, all)
            : all == 1 ? resources.getString(R.string.receipt_on_this)
            : all == 2 ? resources.getString(R.string.receipt_on_both)
            : resources.getString(R.string.receipt_on_all, all);
        int noRoom = mDraft.countWithoutRoom();
        return noRoom == 0 ? where : resources.getString(R.string.receipt_where_and_no_room, where,
            resources.getQuantityString(
                R.plurals.receipt_no_room_on, noRoom, noRoom, PhotoStore.MAX_PER_EXPENSE));
    }
}
