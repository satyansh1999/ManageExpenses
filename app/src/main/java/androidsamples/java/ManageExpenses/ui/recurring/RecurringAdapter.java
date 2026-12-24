package androidsamples.java.ManageExpenses.ui.recurring;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import java.time.LocalDate;
import java.util.function.Consumer;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.model.RecurringItem;
import androidsamples.java.ManageExpenses.data.model.RecurringRule;
import androidsamples.java.ManageExpenses.databinding.ItemRecurringBinding;
import androidsamples.java.ManageExpenses.ui.common.CategoryLook;
import androidsamples.java.ManageExpenses.ui.common.Ui;

class RecurringAdapter extends ListAdapter<RecurringItem, RecurringAdapter.Holder> {
    private static final DiffUtil.ItemCallback<RecurringItem> DIFF = new DiffUtil.ItemCallback<>() {
        @Override
        public boolean areItemsTheSame(@NonNull RecurringItem a, @NonNull RecurringItem b) {
            return a.rule.id.equals(b.rule.id);
        }

        @Override
        public boolean areContentsTheSame(@NonNull RecurringItem a, @NonNull RecurringItem b) {
            return a.equals(b);
        }
    };

    private final Consumer<RecurringRule> mOnOpen;
    private final Consumer<RecurringRule> mOnSwitchPaused;
    private LocalDate mToday = LocalDate.now();

    RecurringAdapter(@NonNull Consumer<RecurringRule> onOpen,
                     @NonNull Consumer<RecurringRule> onSwitchPaused) {
        super(DIFF);
        mOnOpen = onOpen;
        mOnSwitchPaused = onSwitchPaused;
        // Keeps the scroll position after a rotation: the list arrives after the first layout.
        setStateRestorationPolicy(StateRestorationPolicy.PREVENT_WHEN_EMPTY);
    }

    /** The rows say when each expense comes next, which depends on the day. */
    void setToday(@NonNull LocalDate today) {
        if (today.equals(mToday)) return;
        mToday = today;
        notifyItemRangeChanged(0, getItemCount());
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new Holder(ItemRecurringBinding.inflate(
            LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        RecurringItem item = getItem(position);
        RecurringRule rule = item.rule;
        ItemRecurringBinding row = holder.binding;
        Context context = row.getRoot().getContext();
        if (item.categoryName == null) {
            row.icon.showNotSet();
        } else {
            row.icon.show(CategoryLook.Icon.of(item.categoryIcon),
                CategoryLook.Colour.of(item.categoryColour));
        }
        row.title.setText(rule.title);
        row.amount.setText(Ui.formatAmount(context, rule.amountMinor, rule.currency));
        String interval = RecurringText.interval(context.getResources(), rule);
        row.interval.setText(item.groupName == null ? interval
            : context.getString(R.string.interval_and_group, interval, item.groupInTrash
                ? context.getString(R.string.group_in_trash, item.groupName) : item.groupName));
        row.state.setText(RecurringText.state(context, rule, mToday));
        // One that has ended can neither be paused nor go on.
        row.pause.setVisibility(rule.nextDate(mToday) == null ? View.INVISIBLE : View.VISIBLE);
        row.pause.setImageResource(rule.paused ? R.drawable.ic_resume : R.drawable.ic_pause);
        row.pause.setContentDescription(context.getString(
            rule.paused ? R.string.resume_named : R.string.pause_named, rule.title));
        row.pause.setOnClickListener(v -> mOnSwitchPaused.accept(rule));
        row.getRoot().setOnClickListener(v -> mOnOpen.accept(rule));
    }

    static class Holder extends RecyclerView.ViewHolder {
        final ItemRecurringBinding binding;

        Holder(@NonNull ItemRecurringBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}
