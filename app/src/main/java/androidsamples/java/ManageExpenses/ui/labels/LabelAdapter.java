package androidsamples.java.ManageExpenses.ui.labels;

import android.content.Context;
import android.content.res.ColorStateList;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import java.util.function.Consumer;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.databinding.ItemLabelBinding;

class LabelAdapter extends ListAdapter<LabelRow, LabelAdapter.Holder> {
    private static final DiffUtil.ItemCallback<LabelRow> DIFF = new DiffUtil.ItemCallback<>() {
        @Override
        public boolean areItemsTheSame(@NonNull LabelRow a, @NonNull LabelRow b) {
            return a.id.equals(b.id);
        }

        @Override
        public boolean areContentsTheSame(@NonNull LabelRow a, @NonNull LabelRow b) {
            return a.equals(b);
        }
    };

    private final Consumer<LabelRow> mOnOpen;

    LabelAdapter(@NonNull Consumer<LabelRow> onOpen) {
        super(DIFF);
        mOnOpen = onOpen;
        // Keeps the scroll position after a rotation: the list arrives after the first layout.
        setStateRestorationPolicy(StateRestorationPolicy.PREVENT_WHEN_EMPTY);
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new Holder(ItemLabelBinding.inflate(
            LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        LabelRow label = getItem(position);
        ItemLabelBinding row = holder.binding;
        Context context = row.getRoot().getContext();
        boolean isCategory = label.icon != null;
        row.icon.setVisibility(isCategory ? View.VISIBLE : View.GONE);
        row.dot.setVisibility(isCategory ? View.GONE : View.VISIBLE);
        row.detail.setVisibility(isCategory ? View.VISIBLE : View.GONE);
        if (isCategory) {
            row.icon.show(label.icon, label.colour);
            row.detail.setText(context.getString(R.string.labels_usual_type,
                label.usualType == null ? context.getString(R.string.not_set)
                    : label.usualType));
        } else {
            row.dot.setBackgroundTintList(ColorStateList.valueOf(label.colour.in(context)));
        }
        row.name.setText(label.name);
        row.getRoot().setOnClickListener(v -> mOnOpen.accept(label));
    }

    static class Holder extends RecyclerView.ViewHolder {
        final ItemLabelBinding binding;

        Holder(@NonNull ItemLabelBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}
