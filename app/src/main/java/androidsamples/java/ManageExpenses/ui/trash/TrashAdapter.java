package androidsamples.java.ManageExpenses.ui.trash;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.color.MaterialColors;

import java.util.function.Consumer;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.model.TrashItem;
import androidsamples.java.ManageExpenses.databinding.ItemTrashBinding;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.expenses.ExpenseAdapter;

class TrashAdapter extends ListAdapter<TrashItem, TrashAdapter.Holder> {
    private static final DiffUtil.ItemCallback<TrashItem> DIFF = new DiffUtil.ItemCallback<>() {
        @Override
        public boolean areItemsTheSame(@NonNull TrashItem a, @NonNull TrashItem b) {
            return a.id.equals(b.id);
        }

        @Override
        public boolean areContentsTheSame(@NonNull TrashItem a, @NonNull TrashItem b) {
            return a.equals(b);
        }
    };

    private final Consumer<TrashItem> mOnRestore;
    private final Consumer<TrashItem> mOnDelete;

    TrashAdapter(@NonNull Consumer<TrashItem> onRestore, @NonNull Consumer<TrashItem> onDelete) {
        super(DIFF);
        mOnRestore = onRestore;
        mOnDelete = onDelete;
        // Keeps the scroll position after a rotation: the list arrives after the first layout.
        setStateRestorationPolicy(StateRestorationPolicy.PREVENT_WHEN_EMPTY);
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemTrashBinding row = ItemTrashBinding.inflate(
            LayoutInflater.from(parent.getContext()), parent, false);
        row.buttons.remove.setText(R.string.delete);
        row.buttons.remove.setTextColor(MaterialColors.getColor(
            row.getRoot(), androidx.appcompat.R.attr.colorError));
        row.buttons.keep.setText(R.string.trash_restore);
        return new Holder(row);
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        TrashItem item = getItem(position);
        ItemTrashBinding row = holder.binding;
        Context context = row.getRoot().getContext();
        String name = nameOf(context, item);
        row.title.setText(name);
        row.detail.setText(describe(context, item));
        row.amount.setText(item.currency == null
            ? Ui.formatAmount(context, item.amountMinor)
            : Ui.formatAmount(context, item.amountMinor, item.currency));
        row.removal.setText(context.getString(
            R.string.trash_removed_after, Ui.formatDate(context, item.removalDate())));
        row.buttons.remove.setContentDescription(
            context.getString(R.string.trash_delete_named, name));
        row.buttons.remove.setOnClickListener(v -> mOnDelete.accept(item));
        row.buttons.keep.setContentDescription(
            context.getString(R.string.trash_restore_named, name));
        row.buttons.keep.setOnClickListener(v -> mOnRestore.accept(item));
    }

    @NonNull
    static String nameOf(@NonNull Context context, @NonNull TrashItem item) {
        return item.isGroup ? item.name : ExpenseAdapter.titleOf(context, item.name);
    }

    private static String describe(Context context, TrashItem item) {
        if (!item.isGroup) {
            return context.getString(item.groupInTrash
                ? R.string.trash_expense_of_trashed_group : R.string.trash_expense, item.groupName);
        }
        return item.expenseCount == 0 ? context.getString(R.string.trash_empty_group)
            : context.getResources().getQuantityString(
                R.plurals.trash_group, item.expenseCount, item.expenseCount);
    }

    static class Holder extends RecyclerView.ViewHolder {
        final ItemTrashBinding binding;

        Holder(@NonNull ItemTrashBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}
