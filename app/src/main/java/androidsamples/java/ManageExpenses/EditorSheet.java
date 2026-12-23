package androidsamples.java.ManageExpenses;

import android.app.Dialog;
import android.graphics.Rect;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.WindowManager;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.textfield.TextInputLayout;

import java.util.Objects;

/**
 * A sheet with text fields. The sheet pads itself for the keyboard, which is why the window must
 * stay on "adjust resize".
 */
abstract class EditorSheet extends BottomSheetDialogFragment {
    /** Whether the user will certainly type, so that the keyboard may open with the sheet. */
    abstract boolean opensKeyboard();

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        BottomSheetDialog dialog = (BottomSheetDialog) super.onCreateDialog(savedInstanceState);
        // A stray tap beside the sheet or a drag must not throw away what was typed.
        dialog.setCanceledOnTouchOutside(false);
        dialog.getBehavior().setDraggable(false);
        dialog.getBehavior().setSkipCollapsed(true);
        dialog.getBehavior().setState(BottomSheetBehavior.STATE_EXPANDED);
        if (savedInstanceState == null) {
            Objects.requireNonNull(dialog.getWindow()).setSoftInputMode(
                WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE | (opensKeyboard()
                    ? WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE
                    : WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN));
        }
        return dialog;
    }

    /**
     * Makes an error below the field scroll into view, which matters when the keyboard leaves little
     * room, and disappear as soon as the text changes.
     */
    static void prepareForErrors(@NonNull TextInputLayout field) {
        // Repeated after every layout: the field gets its extra line only some frames after setError,
        // and in between it scrolls itself back to the cursor.
        field.addOnLayoutChangeListener((v, left, top, right, bottom,
                                         oldLeft, oldTop, oldRight, oldBottom) -> {
            if (field.getError() != null && field.hasFocus()) {
                field.post(() -> scrollToEnd(field));
            }
        });
        Objects.requireNonNull(field.getEditText()).addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable s) {
                field.setError(null);
            }
        });
    }

    static void showError(@NonNull TextInputLayout field, @NonNull String error) {
        field.setError(error);
        field.requestFocus();
        scrollToEnd(field); // for when the error was there already
    }

    private static void scrollToEnd(TextInputLayout field) {
        field.requestRectangleOnScreen(
            new Rect(0, field.getHeight() - 1, field.getWidth(), field.getHeight()));
    }
}
