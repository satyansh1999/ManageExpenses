package androidsamples.java.ManageExpenses;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.PluralsRes;
import androidx.annotation.StringRes;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * What a {@link SearchFilter} filters by, in words: one text for each of its parts except the text
 * that is searched, or null for a part that is not set. The chips of a {@link FilterBar} say these.
 */
final class FilterTexts {
    private final Context mContext;
    private final Map<UUID, String> mGroups = new HashMap<>();
    private final Map<UUID, String> mCategories = new HashMap<>();
    private final Map<UUID, String> mTypes = new HashMap<>();
    private final SearchFacts mFacts;

    /** With all that exist: any other group, category or type is called a deleted one. */
    FilterTexts(@NonNull Context context, @NonNull List<ExpenseGroup> groups,
                @NonNull List<Category> categories, @NonNull List<SpendType> types,
                @NonNull SearchFacts facts) {
        mContext = context;
        mFacts = facts;
        for (ExpenseGroup group : groups) mGroups.put(group.id, group.name);
        for (Category category : categories) mCategories.put(category.id, category.name);
        mCategories.put(SearchFilter.NOT_SET, context.getString(R.string.filter_no_category));
        for (SpendType type : types) mTypes.put(type.id, type.name);
        mTypes.put(SearchFilter.NOT_SET, context.getString(R.string.filter_no_type));
    }

    /** "This month" only if that is what was chosen, so that it moves on; else the days. */
    @Nullable
    String dates(@NonNull SearchFilter filter) {
        if (filter.period() != null) return mContext.getString(filter.period().label);
        LocalDate from = filter.fromDate();
        LocalDate until = filter.toDate();
        if (from != null && until != null) return Ui.formatDateRange(mContext, from, until);
        return range(from == null ? null : Ui.formatShortDate(mContext, from),
            until == null ? null : Ui.formatShortDate(mContext, until),
            R.string.from_date, R.string.until_date);
    }

    /** As {@link #dates}, but fixed days are called "This month", too, while they are just that. */
    @Nullable
    String datesByName(@NonNull SearchFilter filter) {
        Period period = Period.of(filter.fromDate(), filter.toDate(), mFacts.today);
        return period == null ? dates(filter) : mContext.getString(period.label);
    }

    /** In the currency of the app, whatever they were typed in. */
    @Nullable
    String amounts(@NonNull SearchFilter filter) {
        if (filter.lacksRate(mFacts.rates)) {
            return mContext.getString(R.string.filter_no_rate, filter.amountCurrency());
        }
        return range(amount(filter.minAmount(mFacts.rates)), amount(filter.maxAmount(mFacts.rates)),
            R.string.filter_at_least, R.string.filter_at_most);
    }

    @Nullable
    private String amount(@Nullable Long minor) {
        return minor == null ? null : Ui.formatAmount(mContext, minor, mFacts.rates.main);
    }

    @Nullable
    private String range(@Nullable String from, @Nullable String until, @StringRes int onlyFrom,
                         @StringRes int onlyUntil) {
        if (from == null && until == null) return null;
        return from == null ? mContext.getString(onlyUntil, until)
            : until == null ? mContext.getString(onlyFrom, from)
            : from.equals(until) ? from : mContext.getString(R.string.filter_range, from, until);
    }

    @Nullable
    String categories(@NonNull SearchFilter filter) {
        return names(filter.categoryIds(), mCategories, R.string.filter_deleted_category,
            R.plurals.filter_categories);
    }

    @Nullable
    String types(@NonNull SearchFilter filter) {
        return names(
            filter.typeIds(), mTypes, R.string.filter_deleted_type, R.plurals.filter_types);
    }

    @Nullable
    String groups(@NonNull SearchFilter filter) {
        return names(
            filter.groupIds(), mGroups, R.string.filter_deleted_group, R.plurals.filter_groups);
    }

    @Nullable
    private String names(Set<UUID> ids, Map<UUID, String> names, @StringRes int deleted,
                         @PluralsRes int many) {
        if (ids.isEmpty()) return null;
        if (ids.size() > 1) return count(many, ids.size());
        String name = names.get(ids.iterator().next());
        return name == null ? mContext.getString(deleted) : name;
    }

    @Nullable
    String currencies(@NonNull SearchFilter filter) {
        Set<String> codes = filter.currencies();
        if (codes.isEmpty()) return null;
        return codes.size() == 1
            ? codes.iterator().next() : count(R.plurals.filter_currencies, codes.size());
    }

    private String count(@PluralsRes int many, int count) {
        return mContext.getResources().getQuantityString(many, count, count);
    }
}
