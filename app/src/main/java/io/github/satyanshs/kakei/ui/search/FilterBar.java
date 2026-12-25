package io.github.satyanshs.kakei.ui.search;

import android.content.Context;
import android.content.res.ColorStateList;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.appcompat.content.res.AppCompatResources;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.LiveData;

import com.google.android.material.chip.Chip;

import java.time.LocalDate;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

import io.github.satyanshs.kakei.R;
import io.github.satyanshs.kakei.databinding.ViewFilterBarBinding;
import io.github.satyanshs.kakei.logic.money.AppCurrency;
import io.github.satyanshs.kakei.logic.money.Rates;
import io.github.satyanshs.kakei.logic.search.SearchFilter;
import io.github.satyanshs.kakei.logic.time.Period;
import io.github.satyanshs.kakei.ui.common.ChoiceDialog;
import io.github.satyanshs.kakei.ui.common.DatePicker;
import io.github.satyanshs.kakei.ui.common.DateRangePicker;
import io.github.satyanshs.kakei.ui.common.PickerSheet;

/**
 * A row of chips that filter a list, one for each part of a {@link SearchFilter} except the text. A
 * tap on a chip opens its choices. A chip that filters says by what, and has a cross to stop it.
 *
 * <p>The filter itself belongs to the screen. Create this in {@code onViewCreated}, and call {@link
 * #show} whenever the filter has changed.
 */
public final class FilterBar {
    private static final String DATE = "filter_date";
    private static final String CATEGORY = "filter_category";
    private static final String TYPE = "filter_type";
    private static final String TAG = "filter_tag";
    private static final String GROUP = "filter_group";
    private static final String CURRENCY = "filter_currency";

    private final Fragment mScreen;
    private final ViewFilterBarBinding mBinding;
    private final boolean mWithGroups;
    private final Supplier<SearchFilter> mFilter;
    private final Consumer<SearchFilter> mOnChanged;
    private final DatePicker mFrom;
    private final DateRangePicker mBetween;
    private final LiveData<FilterTexts> mTexts;

    private boolean mTellsPeriodsApart;
    private boolean mOnlyLabels;

    /**
     * @param withGroups false on the screen of a single group
     * @param filter gives the filter as it is now
     * @param onChanged receives the filter that the user has made of it
     */
    public FilterBar(@NonNull Fragment screen, @NonNull ViewFilterBarBinding binding, boolean withGroups,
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
        AmountRangeSheet.onChosen(screen, this::onAmountsChosen);
        PickerSheet.onPicked(screen, CATEGORY,
            picked -> onChanged.accept(filter.get().withCategories(idsOf(picked))));
        PickerSheet.onPicked(screen, TYPE,
            picked -> onChanged.accept(filter.get().withTypes(idsOf(picked))));
        PickerSheet.onPicked(screen, TAG,
            picked -> onChanged.accept(filter.get().withTags(idsOf(picked), picked.all)));
        PickerSheet.onPicked(screen, GROUP,
            picked -> onChanged.accept(filter.get().withGroups(picked.ids)));
        PickerSheet.onPicked(screen, CURRENCY,
            picked -> onChanged.accept(filter.get().withCurrencies(picked.codes)));
        binding.filterClear.setOnClickListener(
            v -> onChanged.accept(SearchFilter.ALL.withText(filter.get().text())));
        mTexts = FilterTexts.observe(context());
        mTexts.observe(screen.getViewLifecycleOwner(), texts -> show());
    }

    /**
     * Calls days "This month" only if they move on with the calendar, and fixed ones always by their
     * dates. Without this, fixed days are called "This month" as well, as long as they are just that.
     */
    void tellPeriodsApart() {
        mTellsPeriodsApart = true;
    }

    /** Has only the chips for categories, types and tags. Call this before the first {@link #show}. */
    public void showOnlyLabels() {
        mOnlyLabels = true;
        for (Chip chip : new Chip[] {mBinding.filterDate, mBinding.filterAmount,
            mBinding.filterGroup, mBinding.filterCurrency}) {
            chip.setVisibility(View.GONE);
        }
    }

    /** Fills the chips that are set less strongly, where others choose what the screen shows. */
    public void lookQuiet() {
        for (Chip chip : new Chip[] {mBinding.filterCategory, mBinding.filterType,
            mBinding.filterTag, mBinding.filterClear}) {
            chip.setChipBackgroundColorResource(R.color.filter_chip_background_quiet);
            chip.setTextColor(AppCompatResources.getColorStateList(
                context(), R.color.filter_chip_content_quiet));
        }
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

    /** The words for this and other filters, once the database has answered. */
    @NonNull
    LiveData<FilterTexts> texts() {
        return mTexts;
    }

    /** Shows the filter as it is now. */
    public void show() {
        FilterTexts texts = mTexts.getValue();
        if (texts == null) return; // until the database has answered
        SearchFilter filter = mFilter.get();
        int set = 0;
        if (!mOnlyLabels) {
            set += show(mBinding.filterDate, R.string.filter_dates,
                mTellsPeriodsApart ? texts.dates(filter) : texts.datesByName(filter),
                this::openDates, f -> f.withDates(null, null));
        }
        set += show(mBinding.filterCategory, R.string.category, texts.categories(filter),
            this::openCategories, f -> f.withCategories(Collections.emptySet()));
        set += show(mBinding.filterType, R.string.type, texts.types(filter),
            this::openTypes, f -> f.withTypes(Collections.emptySet()));
        if (!texts.facts.tags.isEmpty() || !filter.tagIds().isEmpty()) {
            set += show(mBinding.filterTag, R.string.filter_tag, texts.tags(filter),
                this::openTags, f -> f.withTags(Collections.emptySet(), false));
        } else {
            mBinding.filterTag.setVisibility(View.GONE);
        }
        mBinding.filterClear.setVisibility(set > 1 ? View.VISIBLE : View.GONE);
        if (mOnlyLabels) return;
        set += show(mBinding.filterAmount, R.string.expense_amount, texts.amounts(filter),
            this::openAmounts, f -> f.withAmounts(null, null, null));
        if (mWithGroups) {
            set += show(mBinding.filterGroup, R.string.choose_group, texts.groups(filter),
                this::openGroups, f -> f.withGroups(Collections.emptySet()));
        }
        // Pointless for those who have only one.
        if (texts.facts.rates.codes().size() > 1 || !filter.currencies().isEmpty()) {
            set += show(mBinding.filterCurrency, R.string.currency, texts.currencies(filter),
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
        // A new icon does not know that the chip is selected, and would stay dark on dark.
        chip.setCloseIconTint(ColorStateList.valueOf(chip.getCurrentTextColor()));
        chip.setCloseIconContentDescription(context().getString(
            isSet ? R.string.filter_remove : R.string.filter_choose, isSet ? value : label));
        chip.setOnClickListener(v -> open.run());
        chip.setOnCloseIconClickListener(v -> {
            if (isSet) mOnChanged.accept(without.apply(mFilter.get()));
            else open.run();
        });
        return isSet ? 1 : 0;
    }

    // The choices

    private LocalDate today() {
        FilterTexts texts = mTexts.getValue();
        return texts == null ? LocalDate.now() : texts.facts.today;
    }

    private void openDates() {
        Period[] periods = Period.values();
        SearchFilter filter = mFilter.get();
        // Any date, the periods, from a date, between two dates.
        String[] options = new String[periods.length + 3];
        options[0] = context().getString(R.string.filter_any_date);
        for (Period period : periods) {
            options[period.ordinal() + 1] = context().getString(period.label);
        }
        options[periods.length + 1] = context().getString(R.string.period_from_date);
        options[periods.length + 2] = context().getString(R.string.period_between);
        ChoiceDialog.ask(mScreen, DATE, context().getString(R.string.filter_dates), options,
            chosenDates(filter, periods.length));
    }

    /** Which of the options is the present one. */
    private int chosenDates(SearchFilter filter, int periods) {
        LocalDate from = filter.fromDate();
        LocalDate until = filter.toDate();
        Period period = filter.period() != null || mTellsPeriodsApart ? filter.period()
            : Period.of(from, until, today());
        if (period != null) return period.ordinal() + 1;
        return from == null && until == null ? 0 : until == null ? periods + 1 : periods + 2;
    }

    private void onDateChosen(int index) {
        Period[] periods = Period.values();
        SearchFilter filter = mFilter.get();
        if (index == 0) {
            mOnChanged.accept(filter.withDates(null, null));
        } else if (index <= periods.length) {
            mOnChanged.accept(filter.withPeriod(periods[index - 1]));
        } else if (index == periods.length + 1) {
            mFrom.show(filter.firstDay(today()));
        } else {
            mBetween.show(filter.firstDay(today()), filter.lastDay(today()));
        }
    }

    /** In the currency of the app. The fields are empty if nobody knows what the amounts are in it. */
    private void openAmounts() {
        SearchFilter filter = mFilter.get();
        Rates rates = Objects.requireNonNull(mTexts.getValue()).facts.rates; // the chip is there
        AmountRangeSheet.show(mScreen, filter.minAmount(rates), filter.maxAmount(rates));
    }

    private void onAmountsChosen(@Nullable Long min, @Nullable Long max) {
        SearchFilter filter = mFilter.get();
        // Converted amounts that nobody has changed stay as they were typed, in the other currency.
        FilterTexts texts = mTexts.getValue();
        Rates rates = texts == null ? null : texts.facts.rates;
        boolean unchanged = rates != null && filter.amountCurrency() != null
            && !filter.lacksRate(rates) && Objects.equals(min, filter.minAmount(rates))
            && Objects.equals(max, filter.maxAmount(rates));
        mOnChanged.accept(
            unchanged ? filter : filter.withAmounts(min, max, AppCurrency.get(context())));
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

    private void openTags() {
        SearchFilter filter = mFilter.get();
        select(PickerSheet.tags(TAG).anyOrAll(filter.needsAllTags()), filter.tagIds());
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
