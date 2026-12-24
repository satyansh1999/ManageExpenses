package androidsamples.java.ManageExpenses.ui.editor;

import android.text.Editable;
import android.text.InputFilter;
import android.text.TextWatcher;
import android.widget.EditText;

import androidx.annotation.NonNull;

import com.google.android.material.textfield.TextInputLayout;

import java.text.NumberFormat;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.model.Expense;

/** Keeps the field for a note within {@link Expense#MAX_NOTE_LENGTH} and says so in time. */
public final class NoteLimit {
    /** From here on, a counter shows how much of the note is left. */
    private static final int COUNTER_FROM = Expense.MAX_NOTE_LENGTH - 200;

    private NoteLimit() {}

    public static void setUp(@NonNull TextInputLayout layout, @NonNull EditText note) {
        note.setFilters(new InputFilter[] {
            new InputFilter.LengthFilter(Expense.MAX_NOTE_LENGTH)});
        layout.setCounterMaxLength(Expense.MAX_NOTE_LENGTH);
        note.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable text) {
                showLength(layout, text.length());
            }
        });
    }

    private static void showLength(TextInputLayout layout, int length) {
        boolean near = length >= COUNTER_FROM;
        if (near != layout.isCounterEnabled()) layout.setCounterEnabled(near);
        // The field takes nothing more, which would look like a fault without a word about it. One
        // less, because half an emoji is left out.
        layout.setHelperText(length >= Expense.MAX_NOTE_LENGTH - 1
            ? layout.getResources().getString(R.string.note_full,
                NumberFormat.getIntegerInstance().format(Expense.MAX_NOTE_LENGTH)) : null);
    }
}
