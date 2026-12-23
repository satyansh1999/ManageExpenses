package androidsamples.java.ManageExpenses;

import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import java.util.function.Consumer;

import androidsamples.java.ManageExpenses.databinding.ItemGroupBinding;

class GroupAdapter extends ListAdapter<ExpenseGroup, GroupAdapter.Holder> {
    private static final DiffUtil.ItemCallback<ExpenseGroup> DIFF = new DiffUtil.ItemCallback<>() {
        @Override
        public boolean areItemsTheSame(@NonNull ExpenseGroup a, @NonNull ExpenseGroup b) {
            return a.id.equals(b.id);
        }

        @Override
        public boolean areContentsTheSame(@NonNull ExpenseGroup a, @NonNull ExpenseGroup b) {
            return a.equals(b);
        }
    };

    private final Consumer<ExpenseGroup> mOnOpen;
    private final Consumer<ExpenseGroup> mOnRename;

    GroupAdapter(@NonNull Consumer<ExpenseGroup> onOpen, @NonNull Consumer<ExpenseGroup> onRename) {
        super(DIFF);
        mOnOpen = onOpen;
        mOnRename = onRename;
        // Keeps the scroll position after a rotation: the list arrives after the first layout.
        setStateRestorationPolicy(StateRestorationPolicy.PREVENT_WHEN_EMPTY);
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new Holder(ItemGroupBinding.inflate(
            LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        ExpenseGroup group = getItem(position);
        ItemGroupBinding row = holder.binding;
        row.name.setText(group.name);
        row.rename.setContentDescription(
            row.getRoot().getContext().getString(R.string.rename_group_named, group.name));
        row.getRoot().setOnClickListener(v -> mOnOpen.accept(group));
        row.rename.setOnClickListener(v -> mOnRename.accept(group));
    }

    static class Holder extends RecyclerView.ViewHolder {
        final ItemGroupBinding binding;

        Holder(@NonNull ItemGroupBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}
