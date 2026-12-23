package androidsamples.java.ManageExpenses;

import android.app.Dialog;
import android.graphics.Rect;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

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
    private static final String FOCUSED = "focused_field";

    private int mFocused = View.NO_ID;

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

    // The dialog is hidden before its state is saved, and hiding takes the focus away. Without this
    // the field would not have it any more after a rotation or a visit to another app.

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState != null) mFocused = savedInstanceState.getInt(FOCUSED, View.NO_ID);
    }

    @Override
    public void onStart() {
        super.onStart();
        View field = mFocused == View.NO_ID ? null : requireView().findViewById(mFocused);
        if (field != null) field.requestFocus();
        mFocused = View.NO_ID;
    }

    @Override
    public void onStop() {
        rememberFocus();
        super.onStop();
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        rememberFocus(); // old versions of Android save before they stop
        outState.putInt(FOCUSED, mFocused);
    }

    private void rememberFocus() {
        View focused = getView() == null ? null : getView().findFocus();
        if (focused != null) mFocused = focused.getId();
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

    /** Scrolls to the field with the cursor when the keyboard takes away room. */
    static void keepFocusVisible(@NonNull View scrollView) {
        scrollView.addOnLayoutChangeListener((v, left, top, right, bottom,
                                              oldLeft, oldTop, oldRight, oldBottom) -> {
            if (bottom - top < oldBottom - oldTop) {
                v.post(() -> {
                    View field = v.findFocus();
                    if (field == null) return;
                    Rect needed = new Rect(0, 0, field.getWidth(), field.getHeight());
                    // Of a long note at least the line with the cursor.
                    if (field.getHeight() > v.getHeight()) field.getFocusedRect(needed);
                    field.requestRectangleOnScreen(needed);
                });
            }
        });
    }

    static void showError(@NonNull TextInputLayout field, @NonNull String error) {
        field.setError(error);
        field.requestFocus();
        scrollToEnd(field); // for when the error was there already
    }

    /** For anything but a text field: shows the error in a text with the style FieldError. */
    static void showError(@NonNull TextView view, @Nullable String error) {
        view.setText(error);
        view.setVisibility(error == null ? View.GONE : View.VISIBLE);
        // Once it has its place.
        if (error != null) view.post(() -> scrollToEnd(view));
    }

    /** Puts the cursor in a field that has just appeared, and opens the keyboard. */
    final void showKeyboard(@NonNull EditText field) {
        field.requestFocus();
        keyboard(field).show(WindowInsetsCompat.Type.ime());
    }

    final void hideKeyboard() {
        keyboard(requireView()).hide(WindowInsetsCompat.Type.ime());
    }

    private WindowInsetsControllerCompat keyboard(View view) {
        return WindowCompat.getInsetsController(
            Objects.requireNonNull(requireDialog().getWindow()), view);
    }

    private static void scrollToEnd(View field) {
        field.requestRectangleOnScreen(
            new Rect(0, field.getHeight() - 1, field.getWidth(), field.getHeight()));
    }
}
