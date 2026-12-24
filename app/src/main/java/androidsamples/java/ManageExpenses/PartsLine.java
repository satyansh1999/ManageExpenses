package androidsamples.java.ManageExpenses;

import android.content.Context;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.List;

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
        line.setText(context.getString(R.string.part_summary, parts.size(), sum(context, parts)));
        line.setCompoundDrawablesRelativeWithIntrinsicBounds(
            R.drawable.ic_call_split, 0, open == null ? 0 : R.drawable.ic_next, 0);
        line.setOnClickListener(open == null ? null : v -> open.run());
        line.setClickable(open != null);
        line.setFocusable(open != null);
    }

    /** What the parts come to: in their currency if it is the same for all, else in that of the app. */
    @NonNull
    static String sum(@NonNull Context context, @NonNull List<ExpenseItem> parts) {
        String currency = parts.get(0).expense.currency;
        long sum = 0;
        long worth = 0;
        boolean isSame = true;
        for (ExpenseItem part : parts) {
            sum += part.expense.amountMinor;
            worth += part.expense.mainMinor;
            isSame &= part.expense.currency.equals(currency);
        }
        return isSame ? Ui.formatAmount(context, sum, currency) : Ui.formatAmount(context, worth);
    }
}
