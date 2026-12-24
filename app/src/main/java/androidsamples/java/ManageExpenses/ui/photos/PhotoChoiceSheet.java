package androidsamples.java.ManageExpenses.ui.photos;

import android.app.Dialog;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Consumer;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.databinding.SheetPhotoChoiceBinding;

/** Lets the user pick one of the photos that an expense has, by its thumbnail. */
public class PhotoChoiceSheet extends BottomSheetDialogFragment {
    private static final String ARG_KEY = "key";
    private static final String ARG_PHOTOS = "photos";
    private static final String RESULT_PHOTO = "photo";

    /** @param key names the question; pass the same one to {@link #onChosen} */
    public static void show(@NonNull Fragment screen, @NonNull String key, @NonNull List<UUID> photos) {
        FragmentManager fragments = screen.getChildFragmentManager();
        if (fragments.findFragmentByTag(key) != null) return; // double tap
        ArrayList<String> ids = new ArrayList<>();
        for (UUID photo : photos) ids.add(photo.toString());
        Bundle args = new Bundle();
        args.putString(ARG_KEY, key);
        args.putStringArrayList(ARG_PHOTOS, ids);
        PhotoChoiceSheet sheet = new PhotoChoiceSheet();
        sheet.setArguments(args);
        sheet.showNow(fragments, key);
    }

    /** Call from {@code onViewCreated}, so that it is set again after a rotation. */
    public static void onChosen(@NonNull Fragment screen, @NonNull String key,
                                @NonNull Consumer<UUID> action) {
        screen.getChildFragmentManager().setFragmentResultListener(key,
            screen.getViewLifecycleOwner(), (requestKey, result) ->
                action.accept(UUID.fromString(result.getString(RESULT_PHOTO))));
    }

    /** On a phone on its side, only the heading would be there at first. */
    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        BottomSheetDialog dialog = (BottomSheetDialog) super.onCreateDialog(savedInstanceState);
        dialog.getBehavior().setSkipCollapsed(true);
        dialog.getBehavior().setState(BottomSheetBehavior.STATE_EXPANDED);
        return dialog;
    }

    @NonNull
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        SheetPhotoChoiceBinding binding =
            SheetPhotoChoiceBinding.inflate(inflater, container, false);
        List<UUID> ids = new ArrayList<>();
        for (String id : Objects.requireNonNull(
            requireArguments().getStringArrayList(ARG_PHOTOS))) {
            ids.add(UUID.fromString(id));
        }
        EditedPhotos photos = new EditedPhotos(ExpenseRepository.getInstance().photos());
        photos.start(ids);
        PhotoStrip strip = new PhotoStrip(photos, (all, start) -> choose(all.get(start)));
        strip.setKeepsSaved(true);
        strip.setOpenAction(R.string.receipt_use_photo);
        strip.show(photos);
        binding.choices.setAdapter(strip);
        return binding.getRoot();
    }

    private void choose(UUID photo) {
        Bundle result = new Bundle();
        result.putString(RESULT_PHOTO, photo.toString());
        getParentFragmentManager().setFragmentResult(requireArguments().getString(ARG_KEY), result);
        dismiss();
    }
}
