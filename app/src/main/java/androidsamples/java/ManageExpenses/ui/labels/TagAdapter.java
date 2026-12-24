package androidsamples.java.ManageExpenses.ui.labels;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import java.util.function.Consumer;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.model.Tag;
import androidsamples.java.ManageExpenses.data.model.TagItem;
import androidsamples.java.ManageExpenses.databinding.ItemLabelBinding;

/** The tags in the settings, each with the number of its expenses. */
class TagAdapter extends ListAdapter<TagItem, TagAdapter.Holder> {
    private static final DiffUtil.ItemCallback<TagItem> DIFF = new DiffUtil.ItemCallback<>() {
        @Override
        public boolean areItemsTheSame(@NonNull TagItem a, @NonNull TagItem b) {
            return a.tag.id.equals(b.tag.id);
        }

        @Override
        public boolean areContentsTheSame(@NonNull TagItem a, @NonNull TagItem b) {
            return a.equals(b);
        }
    };

    private final Consumer<Tag> mOnOpen;

    TagAdapter(@NonNull Consumer<Tag> onOpen) {
        super(DIFF);
        mOnOpen = onOpen;
        // Keeps the scroll position after a rotation: the list arrives after the first layout.
        setStateRestorationPolicy(StateRestorationPolicy.PREVENT_WHEN_EMPTY);
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemLabelBinding row = ItemLabelBinding.inflate(
            LayoutInflater.from(parent.getContext()), parent, false);
        row.icon.setVisibility(View.GONE);
        row.dot.setVisibility(View.GONE);
        return new Holder(row);
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        TagItem item = getItem(position);
        ItemLabelBinding row = holder.binding;
        row.name.setText(item.tag.name);
        row.detail.setText(row.getRoot().getResources().getQuantityString(
            R.plurals.expense_count, item.expenseCount, item.expenseCount));
        row.getRoot().setOnClickListener(v -> mOnOpen.accept(item.tag));
    }

    static class Holder extends RecyclerView.ViewHolder {
        final ItemLabelBinding binding;

        Holder(@NonNull ItemLabelBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}
