package androidsamples.java.ManageExpenses.ui.search;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.PluralsRes;
import androidx.annotation.StringRes;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MediatorLiveData;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.model.Category;
import androidsamples.java.ManageExpenses.data.model.ExpenseGroup;
import androidsamples.java.ManageExpenses.data.model.SpendType;
import androidsamples.java.ManageExpenses.data.model.Tag;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.logic.money.Rates;
import androidsamples.java.ManageExpenses.logic.search.SearchContent;
import androidsamples.java.ManageExpenses.logic.search.SearchFacts;
import androidsamples.java.ManageExpenses.logic.search.SearchFilter;
import androidsamples.java.ManageExpenses.logic.search.SortOrder;
import androidsamples.java.ManageExpenses.logic.tags.Tags;
import androidsamples.java.ManageExpenses.logic.time.Period;
import androidsamples.java.ManageExpenses.ui.common.Ui;

/**
 * What a {@link SearchFilter} filters by, in words: one text for each of its parts except the text
 * that is searched, or null for a part that is not set. The chips of a {@link FilterBar} say these.
 */
final class FilterTexts {
    /** A saved search says the names of its tags if it has at most so many. */
    private static final int MAX_NAMED_TAGS = 3;

    private final Context mContext;
    private final Map<UUID, String> mGroups = new HashMap<>();
    private final Map<UUID, String> mCategories = new HashMap<>();
    private final Map<UUID, String> mTypes = new HashMap<>();
    /** What the texts were made with. */
    @NonNull final SearchFacts facts;

    /** With all that exist: any other group, category, type or tag is called a deleted one. */
    FilterTexts(@NonNull Context context, @NonNull List<ExpenseGroup> groups,
                @NonNull List<Category> categories, @NonNull List<SpendType> types,
                @NonNull SearchFacts facts) {
        mContext = context;
        this.facts = facts;
        for (ExpenseGroup group : groups) mGroups.put(group.id, group.name);
        for (Category category : categories) mCategories.put(category.id, category.name);
        mCategories.put(SearchFilter.NOT_SET, context.getString(R.string.filter_no_category));
        for (SpendType type : types) mTypes.put(type.id, type.name);
        mTypes.put(SearchFilter.NOT_SET, context.getString(R.string.filter_no_type));
    }

    /**
     * The texts for all that exists now, again whenever something of it changes. Emits nothing until
     * all is known: else they would say for a moment that everything has been deleted.
     */
    @NonNull
    static LiveData<FilterTexts> observe(@NonNull Context context) {
        ExpenseRepository repository = ExpenseRepository.getInstance();
        LiveData<List<ExpenseGroup>> groups = repository.getGroups();
        LiveData<List<Category>> categories = repository.getCategories();
        LiveData<List<SpendType>> types = repository.getTypes();
        LiveData<Tags> tags = repository.getTags();
        LiveData<Rates> rates = repository.getRates();
        LiveData<LocalDate> today = repository.today();
        MediatorLiveData<FilterTexts> texts = new MediatorLiveData<>();
        Set<LiveData<?>> waitingFor = new HashSet<>();
        for (LiveData<?> source : Arrays.asList(groups, categories, types, tags, rates, today)) {
            waitingFor.add(source);
        }
        for (LiveData<?> source : new ArrayList<>(waitingFor)) {
            texts.addSource(source, value -> {
                waitingFor.remove(source);
                if (!waitingFor.isEmpty()) return;
                texts.setValue(new FilterTexts(context, groups.getValue(), categories.getValue(),
                    types.getValue(),
                    new SearchFacts(today.getValue(), rates.getValue(), tags.getValue())));
            });
        }
        return texts;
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
        Period period = Period.of(filter.fromDate(), filter.toDate(), facts.today);
        return period == null ? dates(filter) : mContext.getString(period.label);
    }

    /** In the currency of the app, whatever they were typed in. */
    @Nullable
    String amounts(@NonNull SearchFilter filter) {
        if (filter.lacksRate(facts.rates)) {
            return mContext.getString(R.string.filter_no_rate, filter.amountCurrency());
        }
        return range(amount(filter.minAmount(facts.rates)), amount(filter.maxAmount(facts.rates)),
            R.string.filter_at_least, R.string.filter_at_most);
    }

    @Nullable
    private String amount(@Nullable Long minor) {
        return minor == null ? null : Ui.formatAmount(mContext, minor, facts.rates.main);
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
    String tags(@NonNull SearchFilter filter) {
        Set<UUID> ids = filter.tagIds();
        if (ids.isEmpty()) return null;
        if (ids.size() == 1) return tag(ids.iterator().next());
        return count(filter.needsAllTags()
            ? R.plurals.filter_all_tags : R.plurals.filter_any_tags, ids.size());
    }

    private String tag(UUID id) {
        if (id.equals(SearchFilter.NOT_SET)) return mContext.getString(R.string.filter_no_tag);
        Tag tag = facts.tags.byId(id);
        return tag == null ? mContext.getString(R.string.filter_deleted_tag) : tag.name;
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

    // The whole filter

    /** What the chips say, in their order, without those that do not filter. */
    @NonNull
    private List<String> chips(SearchFilter filter, @Nullable String tags) {
        List<String> chips = new ArrayList<>();
        for (String chip : new String[] {dates(filter), categories(filter), types(filter), tags,
            amounts(filter), groups(filter), currencies(filter)}) {
            if (chip != null) chips.add(chip);
        }
        return chips;
    }

    /** A name for a search: the text and what the chips say. Can be longer than a name may be. */
    @NonNull
    String name(@NonNull SearchFilter filter) {
        List<String> parts = chips(filter, tags(filter));
        String text = filter.text().trim();
        if (!text.isEmpty()) parts.add(0, text);
        return String.join(mContext.getString(R.string.list_separator), parts);
    }

    /** All that a saved search finds, in one line: "“lunch” · This month · Any of Goa, Work". */
    @NonNull
    String describe(@NonNull SearchContent search) {
        SearchFilter filter = search.filter;
        List<String> parts = chips(filter, tagsByName(filter));
        String text = filter.text().trim();
        if (!text.isEmpty()) parts.add(0, mContext.getString(R.string.saved_search_text, text));
        if (search.order != SortOrder.NEWEST_FIRST) parts.add(mContext.getString(search.order.label));
        return String.join(" · ", parts);
    }

    /** As {@link #tags}, but with the names of up to three. */
    @Nullable
    private String tagsByName(SearchFilter filter) {
        Set<UUID> ids = filter.tagIds();
        if (ids.size() < 2 || ids.size() > MAX_NAMED_TAGS) return tags(filter);
        List<String> names = new ArrayList<>();
        if (ids.contains(SearchFilter.NOT_SET)) names.add(tag(SearchFilter.NOT_SET));
        names.addAll(facts.tags.names(ids));
        while (names.size() < ids.size()) names.add(mContext.getString(R.string.filter_deleted_tag));
        return mContext.getString(
            filter.needsAllTags() ? R.string.filter_all_of : R.string.filter_any_of,
            String.join(mContext.getString(R.string.list_separator), names));
    }

    /** Whether something that it looks for has been deleted, or could not be read. */
    boolean isIncomplete(@NonNull SearchContent search) {
        SearchFilter filter = search.filter;
        if (search.isDamaged || !mGroups.keySet().containsAll(filter.groupIds())
            || !mCategories.keySet().containsAll(filter.categoryIds())
            || !mTypes.keySet().containsAll(filter.typeIds())) return true;
        for (UUID id : filter.tagIds()) {
            if (!id.equals(SearchFilter.NOT_SET) && facts.tags.byId(id) == null) return true;
        }
        return false;
    }
}
