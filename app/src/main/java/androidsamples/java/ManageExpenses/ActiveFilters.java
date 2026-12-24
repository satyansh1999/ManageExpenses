package androidsamples.java.ManageExpenses;

import android.content.Context;
import android.text.format.DateUtils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.PluralsRes;
import androidx.annotation.StringRes;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

/** Describes the parts of a {@link SearchFilter} except the text, one chip for each. */
final class ActiveFilters {
    /** More groups, categories or types than this get one chip together. */
    private static final int MOST_CHIPS = 3;

    /** One active filter. */
    static final class Active {
        @NonNull final String text;
        /** The filter without this one. */
        @NonNull final SearchFilter without;

        private Active(@NonNull String text, @NonNull SearchFilter without) {
            this.text = text;
            this.without = without;
        }
    }

    private final Context mContext;
    private final SearchFilter mFilter;
    private final List<Active> mActive = new ArrayList<>();

    private ActiveFilters(Context context, SearchFilter filter) {
        mContext = context;
        mFilter = filter;
    }

    /** What is not among the groups, categories and types has been deleted. */
    @NonNull
    static List<Active> of(@NonNull Context context, @NonNull SearchFilter filter,
                           @NonNull List<ExpenseGroup> groups, @NonNull List<Category> categories,
                           @NonNull List<SpendType> types) {
        ActiveFilters result = new ActiveFilters(context, filter);
        result.addDates();
        result.addAmounts();

        // In the order of the lists. The filter itself has none.
        Map<UUID, String> names = new LinkedHashMap<>();
        for (ExpenseGroup group : groups) names.put(group.id, group.name);
        result.addIds(filter.groupIds(), names, R.string.filter_deleted_group,
            R.plurals.filter_groups, filter::withGroups);

        names.clear();
        for (Category category : categories) names.put(category.id, category.name);
        names.put(SearchFilter.NOT_SET, context.getString(
            R.string.category_field, context.getString(R.string.not_set)));
        result.addIds(filter.categoryIds(), names, R.string.filter_deleted_category,
            R.plurals.filter_categories, filter::withCategories);

        names.clear();
        for (SpendType type : types) names.put(type.id, type.name);
        names.put(SearchFilter.NOT_SET, context.getString(
            R.string.type_field, context.getString(R.string.not_set)));
        result.addIds(filter.typeIds(), names, R.string.filter_deleted_type,
            R.plurals.filter_types, filter::withTypes);
        return result.mActive;
    }

    private void addDates() {
        LocalDate from = mFilter.fromDate();
        LocalDate to = mFilter.toDate();
        addRange(from == null ? null : formatDate(mContext, from),
            to == null ? null : formatDate(mContext, to),
            R.string.from_date, R.string.until_date, mFilter.withDates(null, null));
    }

    private void addAmounts() {
        Long min = mFilter.minAmount();
        Long max = mFilter.maxAmount();
        addRange(min == null ? null : Ui.formatAmount(mContext, min),
            max == null ? null : Ui.formatAmount(mContext, max),
            R.string.filter_at_least, R.string.filter_at_most, mFilter.withAmounts(null, null));
    }

    private void addRange(@Nullable String from, @Nullable String to, @StringRes int onlyFrom,
                          @StringRes int onlyTo, SearchFilter without) {
        if (from == null && to == null) return;
        String text = from == null ? mContext.getString(onlyTo, to)
            : to == null ? mContext.getString(onlyFrom, from)
            : from.equals(to) ? from : mContext.getString(R.string.filter_range, from, to);
        mActive.add(new Active(text, without));
    }

    private void addIds(Set<UUID> ids, Map<UUID, String> names, @StringRes int deleted,
                        @PluralsRes int many, Function<Set<UUID>, SearchFilter> with) {
        if (ids.size() > MOST_CHIPS) {
            mActive.add(new Active(mContext.getResources().getQuantityString(
                many, ids.size(), ids.size()), with.apply(new HashSet<>())));
            return;
        }
        List<UUID> ordered = new ArrayList<>(names.keySet());
        ordered.retainAll(ids);
        for (UUID id : ids) if (!names.containsKey(id)) ordered.add(id);
        for (UUID id : ordered) {
            Set<UUID> others = new HashSet<>(ids);
            others.remove(id);
            String name = names.get(id);
            mActive.add(new Active(
                name == null ? mContext.getString(deleted) : name, with.apply(others)));
        }
    }

    /** For example "Jan 1, 2026", in the phone's language. */
    @NonNull
    static String formatDate(@NonNull Context context, @NonNull LocalDate date) {
        // Noon: midnight does not exist on some days in some countries.
        long millis = date.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        return DateUtils.formatDateTime(context, millis, DateUtils.FORMAT_SHOW_DATE
            | DateUtils.FORMAT_SHOW_YEAR | DateUtils.FORMAT_ABBREV_ALL);
    }
}
