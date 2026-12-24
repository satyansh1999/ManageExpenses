package androidsamples.java.ManageExpenses.ui.photos;

import android.app.Dialog;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.widget.ViewPager2;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.data.repository.PhotoStore;
import androidsamples.java.ManageExpenses.databinding.DialogPhotoViewerBinding;
import androidsamples.java.ManageExpenses.databinding.ItemPhotoPageBinding;
import androidsamples.java.ManageExpenses.lock.AppLockGuard;

/**
 * Photos on the whole screen: swipe from one to the next, zoom with two fingers or a double tap.
 * Buttons do the same for those who cannot use gestures. A dialog, so that {@link AppLockGuard}
 * covers it and keeps it out of screenshots like all others.
 */
public class PhotoViewer extends DialogFragment {
    private static final String TAG = "photo_viewer";
    private static final String ARG_IDS = "ids";
    private static final String ARG_START = "start";

    private DialogPhotoViewerBinding mBinding;
    private final List<UUID> mIds = new ArrayList<>();

    /** @param start index of the photo to begin with */
    public static void show(@NonNull Fragment screen, @NonNull List<UUID> ids, int start) {
        FragmentManager fragments = screen.getChildFragmentManager();
        if (fragments.findFragmentByTag(TAG) != null) return; // double tap
        Bundle args = new Bundle();
        ArrayList<String> texts = new ArrayList<>();
        for (UUID id : ids) texts.add(id.toString());
        args.putStringArrayList(ARG_IDS, texts);
        args.putInt(ARG_START, start);
        PhotoViewer viewer = new PhotoViewer();
        viewer.setArguments(args);
        viewer.showNow(fragments, TAG);
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setStyle(STYLE_NO_TITLE, R.style.ThemeOverlay_ManageExpenses_FullScreen);
        for (String id : Objects.requireNonNull(requireArguments().getStringArrayList(ARG_IDS))) {
            mIds.add(UUID.fromString(id));
        }
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        Dialog dialog = super.onCreateDialog(savedInstanceState);
        Window window = Objects.requireNonNull(dialog.getWindow());
        WindowCompat.setDecorFitsSystemWindows(window, false); // as Android 15 does it anyway
        boolean light = getResources().getBoolean(R.bool.light_bars);
        WindowCompat.getInsetsController(window, window.getDecorView())
            .setAppearanceLightStatusBars(light);
        return dialog;
    }

    @NonNull
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        mBinding = DialogPhotoViewerBinding.inflate(inflater, container, false);
        return mBinding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        ViewCompat.setOnApplyWindowInsetsListener(view, (v, insets) -> {
            Insets bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return WindowInsetsCompat.CONSUMED;
        });
        mBinding.photos.setAdapter(new Pages());
        if (savedInstanceState == null) {
            mBinding.photos.setCurrentItem(requireArguments().getInt(ARG_START), false);
        } // else the pager knows where it was
        mBinding.photos.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override
            public void onPageSelected(int position) {
                showState();
            }
        });
        boolean several = mIds.size() > 1;
        mBinding.position.setVisibility(several ? View.VISIBLE : View.INVISIBLE);
        mBinding.previous.setVisibility(several ? View.VISIBLE : View.GONE);
        mBinding.next.setVisibility(several ? View.VISIBLE : View.GONE);
        mBinding.close.setOnClickListener(v -> dismiss());
        mBinding.previous.setOnClickListener(v -> turnPage(-1));
        mBinding.next.setOnClickListener(v -> turnPage(1));
        mBinding.zoomIn.setOnClickListener(v -> zoomBy(PhotoZoom.STEP));
        mBinding.zoomOut.setOnClickListener(v -> zoomBy(1 / PhotoZoom.STEP));
        showState();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        mBinding = null;
    }

    private void turnPage(int by) {
        int position = mBinding.photos.getCurrentItem() + by;
        if (position >= 0 && position < mIds.size()) mBinding.photos.setCurrentItem(position);
    }

    private void zoomBy(float factor) {
        ZoomView photo = currentPhoto();
        if (photo != null) photo.zoomBy(factor);
    }

    /** Null while it is not on the screen yet. */
    @Nullable
    private ZoomView currentPhoto() {
        RecyclerView pages = (RecyclerView) mBinding.photos.getChildAt(0);
        RecyclerView.ViewHolder page =
            pages.findViewHolderForAdapterPosition(mBinding.photos.getCurrentItem());
        return page == null ? null : ((Page) page).binding.photo;
    }

    private void showState() {
        if (mBinding == null) return;
        int position = mBinding.photos.getCurrentItem();
        mBinding.position.setText(
            getString(R.string.photo_position, position + 1, mIds.size()));
        mBinding.position.setContentDescription(
            getString(R.string.photo_number, position + 1, mIds.size()));
        mBinding.previous.setEnabled(position > 0);
        mBinding.next.setEnabled(position < mIds.size() - 1);
        ZoomView photo = currentPhoto();
        boolean canZoom = photo != null && photo.hasPhoto();
        mBinding.zoomIn.setEnabled(canZoom && photo.zoom().zoom() < PhotoZoom.MAX);
        mBinding.zoomOut.setEnabled(canZoom && photo.zoom().isZoomed());
    }

    private final class Pages extends RecyclerView.Adapter<Page> {
        @Override
        public int getItemCount() {
            return mIds.size();
        }

        @NonNull
        @Override
        public Page onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            Page page = new Page(ItemPhotoPageBinding.inflate(getLayoutInflater(), parent, false));
            page.binding.photo.setOnZoomed(PhotoViewer.this::showState);
            return page;
        }

        @Override
        public void onBindViewHolder(@NonNull Page page, int position) {
            page.binding.photo.setPhoto(null);
            page.binding.photo.setContentDescription(
                getString(R.string.photo_number, position + 1, mIds.size()));
            page.binding.missing.setVisibility(View.GONE);
            UUID id = mIds.get(position);
            page.shown = id;
            ExpenseRepository.getInstance().photos().load(id, PhotoStore.MAX_SIZE, photo -> {
                if (id.equals(page.shown)) show(page, photo);
            });
        }

        private void show(Page page, @Nullable Bitmap photo) {
            page.binding.photo.setPhoto(photo);
            page.binding.missing.setVisibility(photo == null ? View.VISIBLE : View.GONE);
        }

        @Override
        public void onViewDetachedFromWindow(@NonNull Page page) {
            page.binding.photo.fit(); // to be whole when the user comes back to it
        }

        @Override
        public void onViewRecycled(@NonNull Page page) {
            page.shown = null;
            page.binding.photo.setPhoto(null); // large
        }
    }

    private static final class Page extends RecyclerView.ViewHolder {
        final ItemPhotoPageBinding binding;
        @Nullable UUID shown;

        Page(@NonNull ItemPhotoPageBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}
