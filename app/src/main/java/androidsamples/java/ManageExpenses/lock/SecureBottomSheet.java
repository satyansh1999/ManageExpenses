package androidsamples.java.ManageExpenses.lock;

import android.app.Dialog;
import android.os.Bundle;
import android.view.WindowManager;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;

import java.util.Objects;

/** A sheet in which a PIN or an answer is typed. Not in screenshots, not closed by accident. */
public abstract class SecureBottomSheet extends BottomSheetDialogFragment {
    /** Dark whatever the theme of the app, for a sheet over the black lock screen. */
    protected boolean isAlwaysDark() {
        return false;
    }

    @Override
    public int getTheme() {
        return isAlwaysDark()
            ? com.google.android.material.R.style.Theme_Material3_Dark_BottomSheetDialog
            : super.getTheme();
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        BottomSheetDialog dialog = (BottomSheetDialog) super.onCreateDialog(savedInstanceState);
        dialog.setCanceledOnTouchOutside(false);
        dialog.getBehavior().setDraggable(false);
        dialog.getBehavior().setSkipCollapsed(true);
        dialog.getBehavior().setState(BottomSheetBehavior.STATE_EXPANDED);
        SecureWindows.protect(dialog.getWindow());
        // The sheet pads itself for the keyboard.
        Objects.requireNonNull(dialog.getWindow())
            .setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        return dialog;
    }
}
