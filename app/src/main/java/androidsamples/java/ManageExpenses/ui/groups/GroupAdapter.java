package androidsamples.java.ManageExpenses.ui.groups;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewbinding.ViewBinding;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Predicate;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.model.ExpenseGroup;
import androidsamples.java.ManageExpenses.data.model.GroupSummary;
import androidsamples.java.ManageExpenses.databinding.ItemGroupBinding;
import androidsamples.java.ManageExpenses.databinding.ItemSectionHeaderBinding;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.motion.Motion;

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
        /** For a header: the number of groups in its section. */
        final int groupCount;
        /** For a header: whether these groups are shown. */
        final boolean isOpen;

        private Row(@NonNull GroupSummary group) {
            this(group, null, 0, 0, true);
        }

        private Row(@Nullable GroupSummary group, @Nullable Integer year, long totalMinor,
                    int groupCount, boolean isOpen) {
            this.group = group;
            this.year = year;
            this.totalMinor = totalMinor;
            this.groupCount = groupCount;
            this.isOpen = isOpen;
        }

        @Override
        public boolean equals(Object o) {
            if (!(o instanceof Row)) return false;
            Row other = (Row) o;
            return Objects.equals(group, other.group) && Objects.equals(year, other.year)
                && totalMinor == other.totalMinor && groupCount == other.groupCount
                && isOpen == other.isOpen;
        }

        @Override
        public int hashCode() {
            return Objects.hash(group, year, totalMinor, groupCount, isOpen);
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
    private final Consumer<ExpenseGroup> mOnMenu;
    private final Consumer<Row> mOnHeader;

    /**
     * @param onMenu receives the group after a long press
     * @param onHeader receives the header that was tapped
     */
    GroupAdapter(@NonNull Consumer<ExpenseGroup> onOpen, @NonNull Consumer<ExpenseGroup> onMenu,
                 @NonNull Consumer<Row> onHeader) {
        super(DIFF);
        mOnOpen = onOpen;
        mOnMenu = onMenu;
        mOnHeader = onHeader;
        // Keeps the scroll position after a rotation: the list arrives after the first layout.
        setStateRestorationPolicy(StateRestorationPolicy.PREVENT_WHEN_EMPTY);
    }

    /**
     * Puts a header before every section, and leaves out the groups of the closed ones.
     *
     * @param groups in the order of the repository
     * @param isOpen receives the year of a section, or null for the custom groups
     */
    @NonNull
    static List<Row> withHeaders(@NonNull List<GroupSummary> groups,
                                 @NonNull Predicate<Integer> isOpen) {
        List<Row> rows = new ArrayList<>();
        int start = 0;
        while (start < groups.size()) {
            Integer year = yearOf(groups.get(start));
            long total = 0;
            int end = start;
            for (; end < groups.size() && Objects.equals(year, yearOf(groups.get(end))); end++) {
                total += groups.get(end).totalMinor;
            }
            boolean open = isOpen.test(year);
            rows.add(new Row(null, year, total, end - start, open));
            if (open) for (GroupSummary group : groups.subList(start, end)) rows.add(new Row(group));
            start = end;
        }
        return rows;
    }

    @Nullable
    private static Integer yearOf(GroupSummary summary) {
        return OpenSections.yearOf(summary.group);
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
            bind((ItemSectionHeaderBinding) holder.binding, row, holder.shown);
        } else {
            bind((ItemGroupBinding) holder.binding, row.group);
        }
        holder.shown = row;
    }

    /** @param before what this view has shown until now, if anything */
    private void bind(ItemSectionHeaderBinding header, Row row, @Nullable Row before) {
        View view = header.getRoot();
        Context context = view.getContext();
        String name = row.year == null
            ? context.getString(R.string.kind_custom) : String.valueOf(row.year);
        header.sectionTitle.setText(row.isOpen ? name
            : context.getString(R.string.section_closed, name, context.getResources()
                .getQuantityString(R.plurals.filter_groups, row.groupCount, row.groupCount)));
        header.sectionAmount.setText(Ui.formatAmount(context, row.totalMinor));
        // Down, or in the direction of reading.
        boolean leftToRight = context.getResources().getConfiguration().getLayoutDirection()
            == View.LAYOUT_DIRECTION_LTR;
        float turn = row.isOpen ? 0 : leftToRight ? -90 : 90;
        header.sectionArrow.animate().cancel();
        if (before != null && DIFF.areItemsTheSame(before, row) && before.isOpen != row.isOpen
            && Motion.canBeSeen(header.sectionArrow)) {
            header.sectionArrow.animate().rotation(turn).setDuration(Motion.CHANGE)
                .setInterpolator(Motion.SPRING);
        } else if (before == null || !DIFF.areContentsTheSame(before, row)) {
            header.sectionArrow.setRotation(turn);
        }
        ViewCompat.setAccessibilityHeading(view, true);
        ViewCompat.setStateDescription(view, context.getString(
            row.isOpen ? R.string.section_is_open : R.string.section_is_closed));
        view.setOnClickListener(v -> mOnHeader.accept(row));
    }

    private void bind(ItemGroupBinding row, GroupSummary summary) {
        Context context = row.getRoot().getContext();
        ExpenseGroup group = summary.group;
        row.getRoot().setTransitionName(group.id.toString()); // for CardToScreen
        row.name.setText(group.name);
        String dates = describeDates(context, group.startDate, group.endDate);
        row.dates.setText(dates);
        row.dates.setVisibility(dates == null ? View.GONE : View.VISIBLE);
        row.count.setText(Ui.describeCount(
            context, R.plurals.expense_count, summary.expenseCount, summary.converted));
        row.groupTotal.setText(Ui.formatAmount(context, summary.totalMinor));
        row.getRoot().setOnClickListener(v -> mOnOpen.accept(group));
        row.getRoot().setOnLongClickListener(v -> {
            mOnMenu.accept(group);
            return true;
        });
        ViewCompat.replaceAccessibilityAction(row.getRoot(),
            AccessibilityActionCompat.ACTION_LONG_CLICK, context.getString(R.string.group_menu), null);
    }

    /** For example "Feb 10 – 14, 2026", or null if there are no dates. */
    @Nullable
    private static String describeDates(Context context, @Nullable LocalDate start,
                                        @Nullable LocalDate end) {
        if (start == null && end == null) return null;
        if (start != null && end != null) return Ui.formatDateRange(context, start, end);
        return start != null
            ? context.getString(R.string.from_date, Ui.formatDateRange(context, start, start))
            : context.getString(R.string.until_date, Ui.formatDateRange(context, end, end));
    }

    static class Holder extends RecyclerView.ViewHolder {
        final ViewBinding binding;
        /** Null before the first time. */
        @Nullable Row shown;

        Holder(@NonNull ViewBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}
