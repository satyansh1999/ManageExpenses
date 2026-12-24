package androidsamples.java.ManageExpenses.ui.editor;

import android.content.Context;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.List;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.model.ExpenseItem;

/** The line in the editor of an expense that is part of a split: how many parts, and their sum. */
final class PartsLine {
    private PartsLine() {}

    /**
     * @param parts all parts outside the trash; null or a single one if there is nothing to say
     * @param open opens the list of the parts; null if the line is only text
     */
    static void show(@NonNull TextView line, @Nullable List<ExpenseItem> parts,
                     @Nullable Runnable open) {
        boolean show = parts != null && parts.size() > 1;
        line.setVisibility(show ? View.VISIBLE : View.GONE);
        if (!show) return;
        Context context = line.getContext();
        line.setText(context.getString(
            R.string.part_summary, parts.size(), PartsSheet.describeSum(context, parts)));
        line.setCompoundDrawablesRelativeWithIntrinsicBounds(
            R.drawable.ic_call_split, 0, open == null ? 0 : R.drawable.ic_next, 0);
        line.setOnClickListener(open == null ? null : v -> open.run());
        line.setClickable(open != null);
        line.setFocusable(open != null);
    }
}
