package androidsamples.java.ManageExpenses;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.io.Serializable;
import java.time.LocalDate;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * What to search for. All parts must match; a part that is not set matches everything. Immutable:
 * each {@code with} method returns a changed copy. Pure Java.
 *
 * <p>Serializable, so that a view model can keep it in its {@code SavedStateHandle}.
 */
public final class SearchFilter implements Serializable {
    private static final long serialVersionUID = 1;

    /** Matches everything. */
    public static final SearchFilter ALL =
        new SearchFilter("", null, null, null, null, noIds(), noIds(), noIds(),
            Collections.emptySet());

    /** Stands for "Not set" among the ids of categories and types. */
    public static final UUID NOT_SET = new UUID(0, 0);

    private final String mText;
    // Days since 1970: java.time classes are not safe to serialize on old Android versions.
    @Nullable private final Long mFromDay;
    @Nullable private final Long mToDay;
    @Nullable private final Long mMinAmount;
    @Nullable private final Long mMaxAmount;
    private final HashSet<UUID> mGroupIds;
    private final HashSet<UUID> mCategoryIds;
    private final HashSet<UUID> mTypeIds;
    /** Null only in a filter that an earlier version of the app has saved; see {@link #readResolve}. */
    private final HashSet<String> mCurrencies;

    private SearchFilter(String text, @Nullable Long fromDay, @Nullable Long toDay,
                         @Nullable Long minAmount, @Nullable Long maxAmount,
                         Collection<UUID> groupIds, Collection<UUID> categoryIds,
                         Collection<UUID> typeIds, Collection<String> currencies) {
        mText = text;
        mFromDay = fromDay;
        mToDay = toDay;
        mMinAmount = minAmount;
        mMaxAmount = maxAmount;
        mGroupIds = new HashSet<>(groupIds);
        mCategoryIds = new HashSet<>(categoryIds);
        mTypeIds = new HashSet<>(typeIds);
        mCurrencies = new HashSet<>(currencies);
    }

    private static Set<UUID> noIds() {
        return Collections.emptySet();
    }

    /** Text that the title or the note must contain, ignoring case, accents and spaces around it. */
    @NonNull
    public SearchFilter withText(@NonNull String text) {
        return new SearchFilter(text, mFromDay, mToDay, mMinAmount, mMaxAmount, mGroupIds,
            mCategoryIds, mTypeIds, mCurrencies);
    }

    /** First and last day, both included; either may be null. */
    @NonNull
    public SearchFilter withDates(@Nullable LocalDate from, @Nullable LocalDate to) {
        return new SearchFilter(mText, from == null ? null : Long.valueOf(from.toEpochDay()),
            to == null ? null : Long.valueOf(to.toEpochDay()), mMinAmount, mMaxAmount, mGroupIds,
            mCategoryIds, mTypeIds, mCurrencies);
    }

    /**
     * Smallest and largest amount in hundredths, in the currency of the app, both included; either may
     * be null.
     */
    @NonNull
    public SearchFilter withAmounts(@Nullable Long min, @Nullable Long max) {
        return new SearchFilter(mText, mFromDay, mToDay, min, max, mGroupIds, mCategoryIds, mTypeIds,
            mCurrencies);
    }

    /** Any of these groups; empty for all. */
    @NonNull
    public SearchFilter withGroups(@NonNull Collection<UUID> ids) {
        return new SearchFilter(mText, mFromDay, mToDay, mMinAmount, mMaxAmount, ids, mCategoryIds,
            mTypeIds, mCurrencies);
    }

    /** Any of these categories, among them possibly {@link #NOT_SET}; empty for all. */
    @NonNull
    public SearchFilter withCategories(@NonNull Collection<UUID> ids) {
        return new SearchFilter(mText, mFromDay, mToDay, mMinAmount, mMaxAmount, mGroupIds, ids,
            mTypeIds, mCurrencies);
    }

    /** Any of these types, among them possibly {@link #NOT_SET}; empty for all. */
    @NonNull
    public SearchFilter withTypes(@NonNull Collection<UUID> ids) {
        return new SearchFilter(mText, mFromDay, mToDay, mMinAmount, mMaxAmount, mGroupIds,
            mCategoryIds, ids, mCurrencies);
    }

    /** Codes of the currencies that the amount was entered in, such as "INR"; empty for all. */
    @NonNull
    public SearchFilter withCurrencies(@NonNull Collection<String> codes) {
        return new SearchFilter(mText, mFromDay, mToDay, mMinAmount, mMaxAmount, mGroupIds,
            mCategoryIds, mTypeIds, codes);
    }

    private Object readResolve() {
        return mCurrencies != null ? this : withCurrencies(Collections.emptySet());
    }

    @NonNull
    public String text() {
        return mText;
    }

    @Nullable
    public LocalDate fromDate() {
        return mFromDay == null ? null : LocalDate.ofEpochDay(mFromDay);
    }

    @Nullable
    public LocalDate toDate() {
        return mToDay == null ? null : LocalDate.ofEpochDay(mToDay);
    }

    @Nullable
    public Long minAmount() {
        return mMinAmount;
    }

    @Nullable
    public Long maxAmount() {
        return mMaxAmount;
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

    /** True if this matches everything, so that the screen can ask for a search first. */
    public boolean isEmpty() {
        return withText(mText.trim()).equals(ALL);
    }

    public boolean matches(@NonNull Expense expense) {
        return new Matcher(this).matches(expense);
    }

    /** Prepares the text only once for a whole list. */
    static final class Matcher {
        private final SearchFilter mFilter;
        private final String mKey;

        Matcher(SearchFilter filter) {
            mFilter = filter;
            mKey = Texts.searchKey(filter.mText);
        }

        boolean matches(Expense expense) {
            SearchFilter f = mFilter;
            long day = expense.date.toLocalDate().toEpochDay();
            return (f.mFromDay == null || day >= f.mFromDay)
                && (f.mToDay == null || day <= f.mToDay)
                && (f.mMinAmount == null || expense.mainMinor >= f.mMinAmount)
                && (f.mMaxAmount == null || expense.mainMinor <= f.mMaxAmount)
                && (f.mGroupIds.isEmpty() || f.mGroupIds.contains(expense.groupId))
                && isChosen(f.mCategoryIds, expense.categoryId)
                && isChosen(f.mTypeIds, expense.typeId)
                && (f.mCurrencies.isEmpty() || f.mCurrencies.contains(expense.currency))
                && (mKey.isEmpty() || Texts.searchKey(expense.title).contains(mKey)
                    || (expense.note != null && Texts.searchKey(expense.note).contains(mKey)));
        }

        private static boolean isChosen(Set<UUID> chosen, @Nullable UUID id) {
            return chosen.isEmpty() || chosen.contains(id == null ? NOT_SET : id);
        }
    }

    @Override
    public boolean equals(Object o) {
        if (!(o instanceof SearchFilter)) return false;
        SearchFilter other = (SearchFilter) o;
        return mText.equals(other.mText) && Objects.equals(mFromDay, other.mFromDay)
            && Objects.equals(mToDay, other.mToDay) && Objects.equals(mMinAmount, other.mMinAmount)
            && Objects.equals(mMaxAmount, other.mMaxAmount) && mGroupIds.equals(other.mGroupIds)
            && mCategoryIds.equals(other.mCategoryIds) && mTypeIds.equals(other.mTypeIds)
            && mCurrencies.equals(other.mCurrencies);
    }

    @Override
    public int hashCode() {
        return Objects.hash(mText, mFromDay, mToDay, mMinAmount, mMaxAmount, mGroupIds, mCategoryIds,
            mTypeIds, mCurrencies);
    }
}
