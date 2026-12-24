package androidsamples.java.ManageExpenses;

import android.content.Context;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.PluralsRes;
import androidx.annotation.StringRes;
import androidx.fragment.app.Fragment;

import com.google.android.material.chip.Chip;

import java.time.LocalDate;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

import androidsamples.java.ManageExpenses.databinding.ViewFilterBarBinding;

/**
 * A row of chips that filter a list, one for each part of a {@link SearchFilter} except the text. A
 * tap on a chip opens its choices. A chip that filters says by what, and has a cross to stop it.
 *
 * <p>The filter itself belongs to the screen. Create this in {@code onViewCreated}, and call {@link
 * #show} whenever the filter has changed.
 */
final class FilterBar {
    private static final String DATE = "filter_date";
    private static final String CATEGORY = "filter_category";
    private static final String TYPE = "filter_type";
    private static final String GROUP = "filter_group";
    private static final String CURRENCY = "filter_currency";

    private final Fragment mScreen;
    private final ViewFilterBarBinding mBinding;
    private final boolean mWithGroups;
    private final Supplier<SearchFilter> mFilter;
    private final Consumer<SearchFilter> mOnChanged;
    private final DatePicker mFrom;
    private final DateRangePicker mBetween;

    // Null until the database has answered.
    @Nullable private Map<UUID, String> mGroups;
    @Nullable private Map<UUID, String> mCategories;
    @Nullable private Map<UUID, String> mTypes;
    @Nullable private Rates mRates;

    /**
     * @param withGroups false on the screen of a single group
     * @param filter gives the filter as it is now
     * @param onChanged receives the filter that the user has made of it
     */
    FilterBar(@NonNull Fragment screen, @NonNull ViewFilterBarBinding binding, boolean withGroups,
              @NonNull Supplier<SearchFilter> filter, @NonNull Consumer<SearchFilter> onChanged) {
        mScreen = screen;
        mBinding = binding;
        mWithGroups = withGroups;
        mFilter = filter;
        mOnChanged = onChanged;
        mFrom = new DatePicker(screen, "filter_from",
            date -> onChanged.accept(filter.get().withDates(date, null)));
        mBetween = new DateRangePicker(screen, "filter_between",
            (from, until) -> onChanged.accept(filter.get().withDates(from, until)));
        ChoiceDialog.onChosen(screen, DATE, this::onDateChosen);
        AmountRangeSheet.onChosen(screen,
            (min, max) -> onChanged.accept(filter.get().withAmounts(min, max)));
        PickerSheet.onPicked(screen, CATEGORY,
            picked -> onChanged.accept(filter.get().withCategories(idsOf(picked))));
        PickerSheet.onPicked(screen, TYPE,
            picked -> onChanged.accept(filter.get().withTypes(idsOf(picked))));
        PickerSheet.onPicked(screen, GROUP,
            picked -> onChanged.accept(filter.get().withGroups(picked.ids)));
        PickerSheet.onPicked(screen, CURRENCY,
            picked -> onChanged.accept(filter.get().withCurrencies(picked.codes)));
        binding.filterClear.setOnClickListener(
            v -> onChanged.accept(SearchFilter.ALL.withText(filter.get().text())));
        observeNames();
    }

    private void observeNames() {
        ExpenseRepository repository = ExpenseRepository.getInstance();
        repository.getGroups().observe(mScreen.getViewLifecycleOwner(), groups -> {
            mGroups = new HashMap<>();
            for (ExpenseGroup group : groups) mGroups.put(group.id, group.name);
            show();
        });
        repository.getCategories().observe(mScreen.getViewLifecycleOwner(), categories -> {
            mCategories = new HashMap<>();
            for (Category category : categories) mCategories.put(category.id, category.name);
            mCategories.put(SearchFilter.NOT_SET, context().getString(R.string.filter_no_category));
            show();
        });
        repository.getTypes().observe(mScreen.getViewLifecycleOwner(), types -> {
            mTypes = new HashMap<>();
            for (SpendType type : types) mTypes.put(type.id, type.name);
            mTypes.put(SearchFilter.NOT_SET, context().getString(R.string.filter_no_type));
            show();
        });
        repository.getRates().observe(mScreen.getViewLifecycleOwner(), rates -> {
            mRates = rates;
            show();
        });
    }

    private Context context() {
        return mBinding.getRoot().getContext();
    }

    private static Collection<UUID> idsOf(PickerSheet.Picked picked) {
        Set<UUID> ids = new HashSet<>(picked.ids);
        if (picked.notSet) ids.add(SearchFilter.NOT_SET);
        return ids;
    }

    // What the chips say

    /** Shows the filter as it is now. */
    void show() {
        // Without the names the chips would say for a moment that everything has been deleted.
        if (mGroups == null || mCategories == null || mTypes == null || mRates == null) return;
        SearchFilter filter = mFilter.get();
        int set = 0;
        set += show(mBinding.filterDate, R.string.filter_dates, describeDates(filter),
            this::openDates, f -> f.withDates(null, null));
        set += show(mBinding.filterCategory, R.string.category, describe(filter.categoryIds(),
                mCategories, R.string.filter_deleted_category, R.plurals.filter_categories),
            this::openCategories, f -> f.withCategories(Collections.emptySet()));
        set += show(mBinding.filterType, R.string.type, describe(filter.typeIds(), mTypes,
                R.string.filter_deleted_type, R.plurals.filter_types),
            this::openTypes, f -> f.withTypes(Collections.emptySet()));
        set += show(mBinding.filterAmount, R.string.expense_amount, describeAmounts(filter),
            () -> AmountRangeSheet.show(
                mScreen, mFilter.get().minAmount(), mFilter.get().maxAmount()),
            f -> f.withAmounts(null, null));
        if (mWithGroups) {
            set += show(mBinding.filterGroup, R.string.choose_group, describe(filter.groupIds(),
                    mGroups, R.string.filter_deleted_group, R.plurals.filter_groups),
                this::openGroups, f -> f.withGroups(Collections.emptySet()));
        }
        // Pointless for those who have only one.
        if (mRates.codes().size() > 1 || !filter.currencies().isEmpty()) {
            set += show(mBinding.filterCurrency, R.string.currency, describeCurrencies(filter),
                this::openCurrencies, f -> f.withCurrencies(Collections.emptySet()));
        } else {
            mBinding.filterCurrency.setVisibility(View.GONE);
        }
        mBinding.filterClear.setVisibility(set > 1 ? View.VISIBLE : View.GONE);
    }

    /**
     * @param value what it filters by, or null if it does not
     * @param open shows the choices
     * @return 1 if it filters, else 0
     */
    private int show(Chip chip, @StringRes int name, @Nullable String value, Runnable open,
                     Function<SearchFilter, SearchFilter> without) {
        String label = context().getString(name);
        boolean isSet = value != null;
        chip.setVisibility(View.VISIBLE);
        chip.setText(isSet ? value : label);
        chip.setContentDescription(
            isSet ? context().getString(R.string.filter_chip_set, label, value) : label);
        chip.setSelected(isSet);
        chip.setCloseIconResource(isSet ? R.drawable.ic_close : R.drawable.ic_drop_down);
        chip.setCloseIconContentDescription(context().getString(
            isSet ? R.string.filter_remove : R.string.filter_choose, isSet ? value : label));
        chip.setOnClickListener(v -> open.run());
        chip.setOnCloseIconClickListener(v -> {
            if (isSet) mOnChanged.accept(without.apply(mFilter.get()));
            else open.run();
        });
        return isSet ? 1 : 0;
    }

    @Nullable
    private String describe(Set<UUID> ids, Map<UUID, String> names, @StringRes int deleted,
                            @PluralsRes int many) {
        if (ids.isEmpty()) return null;
        if (ids.size() > 1) {
            return context().getResources().getQuantityString(many, ids.size(), ids.size());
        }
        String name = names.get(ids.iterator().next());
        return name == null ? context().getString(deleted) : name;
    }

    @Nullable
    private String describeCurrencies(SearchFilter filter) {
        Set<String> codes = filter.currencies();
        if (codes.isEmpty()) return null;
        return codes.size() == 1 ? codes.iterator().next() : context().getResources()
            .getQuantityString(R.plurals.filter_currencies, codes.size(), codes.size());
    }

    @Nullable
    private String describeDates(SearchFilter filter) {
        LocalDate from = filter.fromDate();
        LocalDate until = filter.toDate();
        Period period = Period.of(from, until, LocalDate.now());
        if (period != null) return context().getString(period.label);
        if (from != null && until != null) return Ui.formatDateRange(context(), from, until);
        return describeRange(from == null ? null : Ui.formatShortDate(context(), from),
            until == null ? null : Ui.formatShortDate(context(), until),
            R.string.from_date, R.string.until_date);
    }

    @Nullable
    private String describeAmounts(SearchFilter filter) {
        Long min = filter.minAmount();
        Long max = filter.maxAmount();
        return describeRange(min == null ? null : Ui.formatAmount(context(), min),
            max == null ? null : Ui.formatAmount(context(), max),
            R.string.filter_at_least, R.string.filter_at_most);
    }

    @Nullable
    private String describeRange(@Nullable String from, @Nullable String until,
                                 @StringRes int onlyFrom, @StringRes int onlyUntil) {
        if (from == null && until == null) return null;
        return from == null ? context().getString(onlyUntil, until)
            : until == null ? context().getString(onlyFrom, from)
            : from.equals(until) ? from : context().getString(R.string.filter_range, from, until);
    }

    // The choices

    private void openDates() {
        Period[] periods = Period.values();
        LocalDate from = mFilter.get().fromDate();
        LocalDate until = mFilter.get().toDate();
        // Any date, the periods, from a date, between two dates.
        String[] options = new String[periods.length + 3];
        options[0] = context().getString(R.string.filter_any_date);
        for (Period period : periods) {
            options[period.ordinal() + 1] = context().getString(period.label);
        }
        options[periods.length + 1] = context().getString(R.string.period_from_date);
        options[periods.length + 2] = context().getString(R.string.period_between);
        Period period = Period.of(from, until, LocalDate.now());
        ChoiceDialog.ask(mScreen, DATE, context().getString(R.string.filter_dates), options,
            from == null && until == null ? 0 : period != null ? period.ordinal() + 1
                : until == null ? periods.length + 1 : periods.length + 2);
    }

    private void onDateChosen(int index) {
        Period[] periods = Period.values();
        SearchFilter filter = mFilter.get();
        if (index == 0) {
            mOnChanged.accept(filter.withDates(null, null));
        } else if (index <= periods.length) {
            LocalDate today = LocalDate.now();
            Period period = periods[index - 1];
            mOnChanged.accept(filter.withDates(period.firstDay(today), period.lastDay(today)));
        } else if (index == periods.length + 1) {
            mFrom.show(filter.fromDate());
        } else {
            mBetween.show(filter.fromDate(), filter.toDate());
        }
    }

    private void openCategories() {
        select(PickerSheet.categories(CATEGORY), mFilter.get().categoryIds());
    }

    private void openTypes() {
        select(PickerSheet.types(TYPE), mFilter.get().typeIds());
    }

    private void select(PickerSheet.Request request, Set<UUID> chosen) {
        Set<UUID> ids = new HashSet<>(chosen);
        if (ids.remove(SearchFilter.NOT_SET)) request.selectedNotSet();
        request.withNotSet().several().selected(ids).show(mScreen);
    }

    private void openGroups() {
        PickerSheet.groups(GROUP).title(context().getString(R.string.filter_choose_groups))
            .several().selected(mFilter.get().groupIds()).show(mScreen);
    }

    private void openCurrencies() {
        PickerSheet.Request request = PickerSheet.currencies(CURRENCY).onlyInUse().several();
        for (String code : mFilter.get().currencies()) request.selectedCurrency(code);
        request.show(mScreen);
    }
}
