package androidsamples.java.ManageExpenses;

import android.content.Context;
import android.text.format.DateUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewbinding.ViewBinding;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

import androidsamples.java.ManageExpenses.databinding.ItemGroupBinding;
import androidsamples.java.ManageExpenses.databinding.ItemSectionHeaderBinding;

/** The groups with their totals: the months below a header for each year, then the custom groups. */
class GroupAdapter extends ListAdapter<GroupAdapter.Row, GroupAdapter.Holder> {
    /** A group, or the header of a section. */
    static final class Row {
        /** Null for a header. */
        @Nullable final GroupSummary group;
        /** For a header: the year, or null for the custom groups. */
        @Nullable final Integer year;
        /** For a header: what was spent in its section. */
        final long totalMinor;

        private Row(@Nullable GroupSummary group, @Nullable Integer year, long totalMinor) {
            this.group = group;
            this.year = year;
            this.totalMinor = totalMinor;
        }

        @Override
        public boolean equals(Object o) {
            if (!(o instanceof Row)) return false;
            Row other = (Row) o;
            return Objects.equals(group, other.group) && Objects.equals(year, other.year)
                && totalMinor == other.totalMinor;
        }

        @Override
        public int hashCode() {
            return Objects.hash(group, year, totalMinor);
        }
    }

    private static final DiffUtil.ItemCallback<Row> DIFF = new DiffUtil.ItemCallback<>() {
        @Override
        public boolean areItemsTheSame(@NonNull Row a, @NonNull Row b) {
            if (a.group == null || b.group == null) {
                return a.group == b.group && Objects.equals(a.year, b.year);
            }
            return a.group.group.id.equals(b.group.group.id);
        }

        @Override
        public boolean areContentsTheSame(@NonNull Row a, @NonNull Row b) {
            return a.equals(b);
        }
    };

    private final Consumer<ExpenseGroup> mOnOpen;
    private final Consumer<ExpenseGroup> mOnEdit;

    GroupAdapter(@NonNull Consumer<ExpenseGroup> onOpen, @NonNull Consumer<ExpenseGroup> onEdit) {
        super(DIFF);
        mOnOpen = onOpen;
        mOnEdit = onEdit;
        // Keeps the scroll position after a rotation: the list arrives after the first layout.
        setStateRestorationPolicy(StateRestorationPolicy.PREVENT_WHEN_EMPTY);
    }

    /** Puts a header before every section. The groups come in the order of the repository. */
    @NonNull
    static List<Row> withHeaders(@NonNull List<GroupSummary> groups) {
        List<Row> rows = new ArrayList<>();
        int start = 0;
        while (start < groups.size()) {
            Integer year = yearOf(groups.get(start));
            long total = 0;
            int end = start;
            for (; end < groups.size() && Objects.equals(year, yearOf(groups.get(end))); end++) {
                total += groups.get(end).totalMinor;
            }
            rows.add(new Row(null, year, total));
            for (GroupSummary group : groups.subList(start, end)) rows.add(new Row(group, null, 0));
            start = end;
        }
        return rows;
    }

    @Nullable
    private static Integer yearOf(GroupSummary summary) {
        return summary.group.month == null ? null : summary.group.month.getYear();
    }

    @Override
    public int getItemViewType(int position) {
        return getItem(position).group == null ? R.layout.item_section_header : R.layout.item_group;
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        LayoutInflater inflater = LayoutInflater.from(parent.getContext());
        return new Holder(viewType == R.layout.item_group
            ? ItemGroupBinding.inflate(inflater, parent, false)
            : ItemSectionHeaderBinding.inflate(inflater, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        Row row = getItem(position);
        if (row.group == null) {
            ItemSectionHeaderBinding header = (ItemSectionHeaderBinding) holder.binding;
            Context context = header.getRoot().getContext();
            header.sectionTitle.setText(row.year == null
                ? context.getString(R.string.custom_groups) : String.valueOf(row.year));
            header.sectionAmount.setText(Ui.formatAmount(context, row.totalMinor));
        } else {
            bind((ItemGroupBinding) holder.binding, row.group);
        }
    }

    private void bind(ItemGroupBinding row, GroupSummary summary) {
        Context context = row.getRoot().getContext();
        ExpenseGroup group = summary.group;
        row.name.setText(group.name);
        String dates = describeDates(context, group.startDate, group.endDate);
        row.dates.setText(dates);
        row.dates.setVisibility(dates == null ? View.GONE : View.VISIBLE);
        row.count.setText(context.getResources().getQuantityString(
            R.plurals.expense_count, summary.expenseCount, summary.expenseCount));
        row.groupTotal.setText(Ui.formatAmount(context, summary.totalMinor));
        row.edit.setContentDescription(context.getString(R.string.edit_group_named, group.name));
        row.getRoot().setOnClickListener(v -> mOnOpen.accept(group));
        row.edit.setOnClickListener(v -> mOnEdit.accept(group));
    }

    /** For example "Feb 10 – 14, 2026", or null if there are no dates. */
    @Nullable
    private static String describeDates(Context context, @Nullable LocalDate start,
                                        @Nullable LocalDate end) {
        if (start == null && end == null) return null;
        int flags = DateUtils.FORMAT_SHOW_DATE | DateUtils.FORMAT_SHOW_YEAR
            | DateUtils.FORMAT_ABBREV_MONTH;
        if (start != null && end != null) {
            return DateUtils.formatDateRange(context, noon(start), noon(end), flags);
        }
        return start != null
            ? context.getString(R.string.from_date,
                DateUtils.formatDateTime(context, noon(start), flags))
            : context.getString(R.string.until_date,
                DateUtils.formatDateTime(context, noon(end), flags));
    }

    /** Midnight would count as the end of the day before. */
    private static long noon(LocalDate date) {
        LocalDateTime noon = date.atTime(12, 0);
        return noon.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
    }

    static class Holder extends RecyclerView.ViewHolder {
        final ViewBinding binding;

        Holder(@NonNull ViewBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}
