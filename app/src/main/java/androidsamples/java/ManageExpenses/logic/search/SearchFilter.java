package androidsamples.java.ManageExpenses.logic.search;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.VisibleForTesting;

import java.io.Serializable;
import java.time.LocalDate;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.ExpenseItem;
import androidsamples.java.ManageExpenses.data.model.Tag;
import androidsamples.java.ManageExpenses.logic.money.Rates;
import androidsamples.java.ManageExpenses.logic.tags.TagNames;
import androidsamples.java.ManageExpenses.logic.tags.Tags;
import androidsamples.java.ManageExpenses.logic.text.Texts;
import androidsamples.java.ManageExpenses.logic.time.Period;

/**
 * What to search for. All parts must match; a part that is not set matches everything. Immutable:
 * each {@code with} method returns a changed copy. Pure Java.
 *
 * <p>It says what was chosen, not what that means today: "this month" stays "this month" when the
 * month changes, and "at least 1,000 rupees" when the app shows its totals in dollars. {@link
 * SearchFacts} say the rest.
 *
 * <p>Serializable, so that a view model can keep it in its {@code SavedStateHandle}.
 */
public final class SearchFilter implements Serializable {
    private static final long serialVersionUID = 1;

    /** Matches everything. */
    public static final SearchFilter ALL =
        new SearchFilter("", null, null, null, null, null, null, noIds(), noIds(), noIds(),
            Collections.emptySet(), noIds(), false);

    /** Stands for "Not set" among the ids of categories and types, for "No tag" among tags. */
    public static final UUID NOT_SET = new UUID(0, 0);

    private final String mText;
    // Days since 1970: java.time classes are not safe to serialize on old Android versions.
    @Nullable private final Long mFromDay;
    @Nullable private final Long mToDay;
    /** Instead of the two days. Null also in a filter that an earlier version has saved. */
    @Nullable private final Period mPeriod;
    @Nullable private final Long mMinAmount;
    @Nullable private final Long mMaxAmount;
    /**
     * The currency of the two amounts, which was that of the app when they were typed. Null if there
     * is none, and in a filter that an earlier version has saved: then it is that of today.
     */
    @Nullable private final String mAmountCurrency;
    private final HashSet<UUID> mGroupIds;
    private final HashSet<UUID> mCategoryIds;
    private final HashSet<UUID> mTypeIds;
    /** Null only in a filter that an earlier version of the app has saved; see {@link #readResolve}. */
    private final HashSet<String> mCurrencies;
    /** Null as {@link #mCurrencies}. */
    private final HashSet<UUID> mTagIds;
    /** Whether all of the tags are needed, and not just one of them. Only with at least two. */
    private final boolean mAllTags;

    private SearchFilter(String text, @Nullable Long fromDay, @Nullable Long toDay,
                         @Nullable Period period, @Nullable Long minAmount,
                         @Nullable Long maxAmount, @Nullable String amountCurrency,
                         Collection<UUID> groupIds, Collection<UUID> categoryIds,
                         Collection<UUID> typeIds, Collection<String> currencies,
                         Collection<UUID> tagIds, boolean allTags) {
        mText = text;
        mFromDay = fromDay;
        mToDay = toDay;
        mPeriod = period;
        mMinAmount = minAmount;
        mMaxAmount = maxAmount;
        mAmountCurrency = amountCurrency;
        mGroupIds = new HashSet<>(groupIds);
        mCategoryIds = new HashSet<>(categoryIds);
        mTypeIds = new HashSet<>(typeIds);
        mCurrencies = new HashSet<>(currencies);
        mTagIds = new HashSet<>(tagIds);
        mAllTags = allTags && mTagIds.size() > 1;
    }

    private static Set<UUID> noIds() {
        return Collections.emptySet();
    }

    /**
     * Text that the title, the note or the name of a tag must contain, ignoring case, accents and
     * spaces around it, and for tags also number signs at its start.
     */
    @NonNull
    public SearchFilter withText(@NonNull String text) {
        return new SearchFilter(text, mFromDay, mToDay, mPeriod, mMinAmount, mMaxAmount,
            mAmountCurrency, mGroupIds, mCategoryIds, mTypeIds, mCurrencies, mTagIds, mAllTags);
    }

    /** First and last day, both included; either may be null. They stay these days for ever. */
    @NonNull
    public SearchFilter withDates(@Nullable LocalDate from, @Nullable LocalDate to) {
        return new SearchFilter(mText, from == null ? null : Long.valueOf(from.toEpochDay()),
            to == null ? null : Long.valueOf(to.toEpochDay()), null, mMinAmount, mMaxAmount,
            mAmountCurrency, mGroupIds, mCategoryIds, mTypeIds, mCurrencies, mTagIds, mAllTags);
    }

    /** In place of a first and a last day: days that move on with the calendar. */
    @NonNull
    public SearchFilter withPeriod(@NonNull Period period) {
        return new SearchFilter(mText, null, null, period, mMinAmount, mMaxAmount, mAmountCurrency,
            mGroupIds, mCategoryIds, mTypeIds, mCurrencies, mTagIds, mAllTags);
    }

    /**
     * Smallest and largest amount in hundredths, both included; either may be null.
     *
     * @param currency what they are in: the currency of the app, at the time when they are typed
     */
    @NonNull
    public SearchFilter withAmounts(@Nullable Long min, @Nullable Long max,
                                    @Nullable String currency) {
        return new SearchFilter(mText, mFromDay, mToDay, mPeriod, min, max,
            min == null && max == null ? null : currency, mGroupIds, mCategoryIds, mTypeIds,
            mCurrencies, mTagIds, mAllTags);
    }

    /** As above in rupees, the currency of a new app. */
    @VisibleForTesting
    public SearchFilter withAmounts(@Nullable Long min, @Nullable Long max) {
        return withAmounts(min, max, Rates.RUPEE);
    }

    /** Any of these groups; empty for all. */
    @NonNull
    public SearchFilter withGroups(@NonNull Collection<UUID> ids) {
        return new SearchFilter(mText, mFromDay, mToDay, mPeriod, mMinAmount, mMaxAmount,
            mAmountCurrency, ids, mCategoryIds, mTypeIds, mCurrencies, mTagIds, mAllTags);
    }

    /** Any of these categories, among them possibly {@link #NOT_SET}; empty for all. */
    @NonNull
    public SearchFilter withCategories(@NonNull Collection<UUID> ids) {
        return new SearchFilter(mText, mFromDay, mToDay, mPeriod, mMinAmount, mMaxAmount,
            mAmountCurrency, mGroupIds, ids, mTypeIds, mCurrencies, mTagIds, mAllTags);
    }

    /** Any of these types, among them possibly {@link #NOT_SET}; empty for all. */
    @NonNull
    public SearchFilter withTypes(@NonNull Collection<UUID> ids) {
        return new SearchFilter(mText, mFromDay, mToDay, mPeriod, mMinAmount, mMaxAmount,
            mAmountCurrency, mGroupIds, mCategoryIds, ids, mCurrencies, mTagIds, mAllTags);
    }

    /** Codes of the currencies that the amount was entered in, such as "INR"; empty for all. */
    @NonNull
    public SearchFilter withCurrencies(@NonNull Collection<String> codes) {
        return new SearchFilter(mText, mFromDay, mToDay, mPeriod, mMinAmount, mMaxAmount,
            mAmountCurrency, mGroupIds, mCategoryIds, mTypeIds, codes, mTagIds, mAllTags);
    }

    /**
     * Any of these tags, among them possibly {@link #NOT_SET}, or all of them; empty for all expenses.
     * An id stays when its tag is deleted, and then finds nothing.
     *
     * @param all makes no difference with a single tag
     */
    @NonNull
    public SearchFilter withTags(@NonNull Collection<UUID> ids, boolean all) {
        return new SearchFilter(mText, mFromDay, mToDay, mPeriod, mMinAmount, mMaxAmount,
            mAmountCurrency, mGroupIds, mCategoryIds, mTypeIds, mCurrencies, ids, all);
    }

    private Object readResolve() {
        if (mCurrencies != null && mTagIds != null) return this;
        return new SearchFilter(mText, mFromDay, mToDay, mPeriod, mMinAmount, mMaxAmount,
            mAmountCurrency, mGroupIds, mCategoryIds, mTypeIds,
            mCurrencies == null ? Collections.emptySet() : mCurrencies,
            mTagIds == null ? noIds() : mTagIds, mAllTags);
    }

    @NonNull
    public String text() {
        return mText;
    }

    /** The days that move on with the calendar, or null if there are none or they are fixed. */
    @Nullable
    public Period period() {
        return mPeriod;
    }

    /** The fixed first day. Null also if there is a {@link #period}; see {@link #firstDay}. */
    @Nullable
    public LocalDate fromDate() {
        return mFromDay == null ? null : LocalDate.ofEpochDay(mFromDay);
    }

    /** The fixed last day, as {@link #fromDate}. */
    @Nullable
    public LocalDate toDate() {
        return mToDay == null ? null : LocalDate.ofEpochDay(mToDay);
    }

    /** The first day that it lets through today, or null if there is none. */
    @Nullable
    public LocalDate firstDay(@NonNull LocalDate today) {
        return mPeriod == null ? fromDate() : mPeriod.firstDay(today);
    }

    /** The last day that it lets through today, or null if there is none. */
    @Nullable
    public LocalDate lastDay(@NonNull LocalDate today) {
        return mPeriod == null ? toDate() : mPeriod.lastDay(today);
    }

    /** As it was typed, in {@link #amountCurrency}. */
    @Nullable
    public Long minAmount() {
        return mMinAmount;
    }

    /** As it was typed, in {@link #amountCurrency}. */
    @Nullable
    public Long maxAmount() {
        return mMaxAmount;
    }

    /** The currency of the amounts; null for that of the app, whatever it is. */
    @Nullable
    public String amountCurrency() {
        return mAmountCurrency;
    }

    /** In the currency of the app. Null if there is none, or if it {@link #lacksRate}. */
    @Nullable
    public Long minAmount(@NonNull Rates rates) {
        return convert(mMinAmount, rates);
    }

    /** As {@link #minAmount(Rates)}. */
    @Nullable
    public Long maxAmount(@NonNull Rates rates) {
        return convert(mMaxAmount, rates);
    }

    @Nullable
    private Long convert(@Nullable Long amount, Rates rates) {
        return amount == null || mAmountCurrency == null ? amount
            : rates.convert(amount, mAmountCurrency, null, null);
    }

    /** True if nobody can say what the amounts are worth in the app. Then it finds nothing. */
    public boolean lacksRate(@NonNull Rates rates) {
        return mAmountCurrency != null && rates.of(mAmountCurrency) == null;
    }

    @NonNull
    public Set<UUID> groupIds() {
        return Collections.unmodifiableSet(mGroupIds);
    }

    @NonNull
    public Set<UUID> categoryIds() {
        return Collections.unmodifiableSet(mCategoryIds);
    }

    @NonNull
    public Set<UUID> typeIds() {
        return Collections.unmodifiableSet(mTypeIds);
    }

    @NonNull
    public Set<String> currencies() {
        return Collections.unmodifiableSet(mCurrencies);
    }

    @NonNull
    public Set<UUID> tagIds() {
        return Collections.unmodifiableSet(mTagIds);
    }

    /** Whether an expense needs all of the {@link #tagIds}, of which there are at least two then. */
    public boolean needsAllTags() {
        return mAllTags;
    }

    /** True if this matches everything, so that the screen can ask for a search first. */
    public boolean isEmpty() {
        return withText(mText.trim()).equals(ALL);
    }

    /**
     * Whether it lets an expense through today, in an app that knows only rupees and no tags. A filter
     * with tags lets nothing through here, because an expense does not know its own.
     */
    public boolean matches(@NonNull Expense expense) {
        return new Matcher(this, new SearchFacts(LocalDate.now(), Rates.NEW_APP)).matches(expense);
    }

    /** Prepares the text, the tags, the days and the amounts only once for a whole list. */
    static final class Matcher {
        private final SearchFilter mFilter;
        private final String mKey;
        private final long mFirstDay;
        private final long mLastDay;
        private final long mMin;
        private final long mMax;
        private final boolean mFindsNothing;
        /** The tags that the text finds. */
        private final Set<UUID> mFoundTags;

        Matcher(@NonNull SearchFilter filter, @NonNull SearchFacts facts) {
            mFilter = filter;
            mKey = Texts.searchKey(filter.mText);
            LocalDate first = filter.firstDay(facts.today);
            LocalDate last = filter.lastDay(facts.today);
            mFirstDay = first == null ? Long.MIN_VALUE : first.toEpochDay();
            mLastDay = last == null ? Long.MAX_VALUE : last.toEpochDay();
            Long min = filter.minAmount(facts.rates);
            Long max = filter.maxAmount(facts.rates);
            mMin = min == null ? Long.MIN_VALUE : min;
            mMax = max == null ? Long.MAX_VALUE : max;
            mFindsNothing = filter.lacksRate(facts.rates);
            mFoundTags = tagsWith(filter.mText, facts.tags);
        }

        private static Set<UUID> tagsWith(String text, Tags tags) {
            Set<UUID> found = new HashSet<>();
            String key = Texts.searchKey(TagNames.clean(text));
            if (key.isEmpty()) return found;
            for (Tag tag : tags.all()) if (Texts.searchKey(tag.name).contains(key)) found.add(tag.id);
            return found;
        }

        boolean matches(@NonNull ExpenseItem item) {
            return matchesWithoutText(item.expense) && hasChosenTags(item)
                && (hasText(item.expense) || hasFoundTag(item));
        }

        private boolean matches(Expense expense) {
            // Better nothing than expenses without the chosen tags.
            return mFilter.mTagIds.isEmpty() && matchesWithoutText(expense) && hasText(expense);
        }

        /** Everything but the text and the tags. */
        private boolean matchesWithoutText(Expense expense) {
            if (mFindsNothing) return false;
            SearchFilter f = mFilter;
            long day = expense.date.toLocalDate().toEpochDay();
            return day >= mFirstDay && day <= mLastDay
                && expense.mainMinor >= mMin && expense.mainMinor <= mMax
                && (f.mGroupIds.isEmpty() || f.mGroupIds.contains(expense.groupId))
                && isChosen(f.mCategoryIds, expense.categoryId)
                && isChosen(f.mTypeIds, expense.typeId)
                && (f.mCurrencies.isEmpty() || f.mCurrencies.contains(expense.currency));
        }

        private boolean hasText(Expense expense) {
            return mKey.isEmpty() || Texts.searchKey(expense.title).contains(mKey)
                || (expense.note != null && Texts.searchKey(expense.note).contains(mKey));
        }

        private boolean hasFoundTag(ExpenseItem item) {
            return !mFoundTags.isEmpty() && !Collections.disjoint(mFoundTags, item.tagIds());
        }

        /** A deleted tag is on no expense, so it finds nothing. */
        private boolean hasChosenTags(ExpenseItem item) {
            Set<UUID> chosen = mFilter.mTagIds;
            if (chosen.isEmpty()) return true;
            List<UUID> tags = item.tagIds();
            if (mFilter.mAllTags) return tags.containsAll(chosen); // never with "No tag" among them
            return tags.isEmpty() ? chosen.contains(NOT_SET) : !Collections.disjoint(chosen, tags);
        }

        private static boolean isChosen(Set<UUID> chosen, @Nullable UUID id) {
            return chosen.isEmpty() || chosen.contains(id == null ? NOT_SET : id);
        }
    }

    /** What was chosen, so that a filter stays equal to itself when the day or a rate changes. */
    @Override
    public boolean equals(Object o) {
        if (!(o instanceof SearchFilter)) return false;
        SearchFilter other = (SearchFilter) o;
        return mText.equals(other.mText) && Objects.equals(mFromDay, other.mFromDay)
            && Objects.equals(mToDay, other.mToDay) && mPeriod == other.mPeriod
            && Objects.equals(mMinAmount, other.mMinAmount)
            && Objects.equals(mMaxAmount, other.mMaxAmount)
            && Objects.equals(mAmountCurrency, other.mAmountCurrency)
            && mGroupIds.equals(other.mGroupIds)
            && mCategoryIds.equals(other.mCategoryIds) && mTypeIds.equals(other.mTypeIds)
            && mCurrencies.equals(other.mCurrencies) && mTagIds.equals(other.mTagIds)
            && mAllTags == other.mAllTags;
    }

    @Override
    public int hashCode() {
        return Objects.hash(mText, mFromDay, mToDay, mPeriod, mMinAmount, mMaxAmount,
            mAmountCurrency, mGroupIds, mCategoryIds, mTypeIds, mCurrencies, mTagIds, mAllTags);
    }
}
