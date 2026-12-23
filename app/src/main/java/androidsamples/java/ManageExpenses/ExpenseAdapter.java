package androidsamples.java.ManageExpenses;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import java.util.function.Consumer;

import androidsamples.java.ManageExpenses.databinding.ItemExpenseBinding;

class ExpenseAdapter extends ListAdapter<Expense, ExpenseAdapter.Holder> {
    private static final DiffUtil.ItemCallback<Expense> DIFF = new DiffUtil.ItemCallback<>() {
        @Override
        public boolean areItemsTheSame(@NonNull Expense a, @NonNull Expense b) {
            return a.id.equals(b.id);
        }

        @Override
        public boolean areContentsTheSame(@NonNull Expense a, @NonNull Expense b) {
            return a.equals(b);
        }
    };

    private final Consumer<Expense> mOnOpen;

    ExpenseAdapter(@NonNull Consumer<Expense> onOpen) {
        super(DIFF);
        mOnOpen = onOpen;
        // Keeps the scroll position after a rotation: the list arrives after the first layout.
        setStateRestorationPolicy(StateRestorationPolicy.PREVENT_WHEN_EMPTY);
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new Holder(ItemExpenseBinding.inflate(
            LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        Expense expense = getItem(position);
        ItemExpenseBinding row = holder.binding;
        Context context = row.getRoot().getContext();
        row.title.setText(titleOf(context, expense.title));
        row.date.setText(Ui.formatDate(context, expense.date));
        row.amount.setText(Ui.formatAmount(row.amount.getContext(), expense.amountMinor));
        row.getRoot().setOnClickListener(v -> mOnOpen.accept(expense));
    }

    /** The title to show for an expense; old versions of the app allowed it to be empty. */
    @NonNull
    static String titleOf(@NonNull Context context, @NonNull String title) {
        return title.trim().isEmpty() ? context.getString(R.string.no_title) : title;
    }

    static class Holder extends RecyclerView.ViewHolder {
        final ItemExpenseBinding binding;

        Holder(@NonNull ItemExpenseBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}
