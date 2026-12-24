package androidsamples.java.ManageExpenses.ui.backup;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import java.util.function.Consumer;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.model.ImportRow;
import androidsamples.java.ManageExpenses.databinding.ItemImportRowBinding;

class ImportRowAdapter extends ListAdapter<ImportRow, ImportRowAdapter.Holder> {
    private static final DiffUtil.ItemCallback<ImportRow> DIFF = new DiffUtil.ItemCallback<>() {
        @Override
        public boolean areItemsTheSame(@NonNull ImportRow a, @NonNull ImportRow b) {
            return a.id == b.id;
        }

        /** A row never changes, it only leaves the list. */
        @Override
        public boolean areContentsTheSame(@NonNull ImportRow a, @NonNull ImportRow b) {
            return true;
        }
    };

    private final Consumer<ImportRow> mOnCorrect;
    private final Consumer<ImportRow> mOnDismiss;

    ImportRowAdapter(@NonNull Consumer<ImportRow> onCorrect,
                     @NonNull Consumer<ImportRow> onDismiss) {
        super(DIFF);
        mOnCorrect = onCorrect;
        mOnDismiss = onDismiss;
        // Keeps the scroll position after a rotation: the list arrives after the first layout.
        setStateRestorationPolicy(StateRestorationPolicy.PREVENT_WHEN_EMPTY);
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemImportRowBinding row = ItemImportRowBinding.inflate(
            LayoutInflater.from(parent.getContext()), parent, false);
        row.buttons.remove.setText(R.string.import_row_dismiss);
        row.buttons.keep.setText(R.string.import_row_correct);
        return new Holder(row);
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        ImportRow item = getItem(position);
        ItemImportRowBinding row = holder.binding;
        Context context = row.getRoot().getContext();
        row.line.setText(context.getString(R.string.import_row_line, item.lineNumber));
        row.reason.setText(item.reason.text);
        row.rawText.setText(item.rawText);
        row.buttons.remove.setContentDescription(
            context.getString(R.string.import_row_dismiss_line, item.lineNumber));
        row.buttons.remove.setOnClickListener(v -> mOnDismiss.accept(item));
        row.buttons.keep.setContentDescription(
            context.getString(R.string.import_row_title, item.lineNumber));
        row.buttons.keep.setOnClickListener(v -> mOnCorrect.accept(item));
    }

    static class Holder extends RecyclerView.ViewHolder {
        final ItemImportRowBinding binding;

        Holder(@NonNull ItemImportRowBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}
