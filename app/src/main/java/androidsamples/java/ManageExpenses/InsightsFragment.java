package androidsamples.java.ManageExpenses;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.HorizontalScrollView;
import android.widget.ImageButton;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.R.attr;
import com.google.android.material.chip.Chip;
import com.google.android.material.color.MaterialColors;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

import androidsamples.java.ManageExpenses.InsightsChoice.Days;
import androidsamples.java.ManageExpenses.InsightsChoice.Span;
import androidsamples.java.ManageExpenses.InsightsChoice.WeekSpan;
import androidsamples.java.ManageExpenses.databinding.FragmentInsightsBinding;
import androidsamples.java.ManageExpenses.databinding.ItemCompareBarBinding;

/**
 * Charts of all spending over time: by month, by category and type in each month, by day in a
 * calendar, and by day of the week. {@link Insights} has the numbers.
 */
public class InsightsFragment extends Fragment {
    private static final String CATEGORIES = "insights_categories";
    private static final String WEEK_TIME = "insights_week_time";
    private static final int DAYS_OF_WEEK = 7;
    private static final float DISABLED_ALPHA = 0.38f;

    private InsightsViewModel mViewModel;
    private FragmentInsightsBinding mBinding;
    private MonthCard mMonths;
    private MonthCard mCategories;
    private MonthCard mTypes;
    private final List<ItemCompareBarBinding> mWeekdays = new ArrayList<>();
    /** The chip that {@link #bringIntoView} has shown last. */
    @Nullable private String mSpanInView;
    private DateRangePicker mDates;
    private DateRangePicker mWeekDates;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        mViewModel = new ViewModelProvider(this).get(InsightsViewModel.class);
    }

    @NonNull
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        mBinding = FragmentInsightsBinding.inflate(inflater, container, false);
        return mBinding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        setUpSpans();
        mMonths = new MonthCard(mBinding.months, R.string.insights_months,
            R.string.insights_months_chart, (month, part) -> openMonths(month, SearchFilter.ALL));
        mMonths.showNote(R.string.insights_months_hint);
        setUpCategories();
        setUpTypes();
        keepPlace(mMonths, "months");
        keepPlace(mCategories, "categories");
        keepPlace(mTypes, "types");
        setUpCalendar();
        setUpWeekdays();
        mViewModel.insights.observe(getViewLifecycleOwner(), this::show);
    }

    @Override
    public void onStart() {
        super.onStart();
        mViewModel.refresh();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        mWeekdays.clear();
        mSpanInView = null;
        mBinding = null;
    }

    private void keepPlace(MonthCard card, String name) {
        card.keepPlace(mViewModel.getPlace(name), place -> mViewModel.setPlace(name, place));
    }

    private void show(Insights insights) {
        mBinding.charts.setVisibility(insights.hasExpenses ? View.VISIBLE : View.GONE);
        mBinding.empty.setVisibility(insights.hasExpenses ? View.GONE : View.VISIBLE);
        if (!insights.hasExpenses) return;
        showSpans(insights);
        mMonths.showBars(insights, insights.all, null, Collections.emptyList());
        showCategories(insights);
        mTypes.showWays(true, insights.choice.shares);
        mTypes.showStacks(insights, insights.all, insights.types, insights.typePercents,
            insights.choice.shares);
        showCalendar(insights);
        showWeekdays(insights);
    }

    /** Null until the database has answered. */
    @Nullable
    private Insights shown() {
        return mViewModel.insights.getValue();
    }

    // Opening the expenses

    /** @param month index of the month, or -1 for all that are shown */
    private void openMonths(int month, SearchFilter filter) {
        Insights insights = shown();
        if (insights == null) return;
        int first = month < 0 ? 0 : month;
        int last = month < 0 ? insights.months.size() - 1 : month;
        open(filter.withDates(insights.firstDay(first), insights.lastDay(last)));
    }

    private void open(SearchFilter filter) {
        Ui.navigate(this, InsightsFragmentDirections.openFound(filter));
    }

    // The time of the charts by month

    private void setUpSpans() {
        mDates = new DateRangePicker(this, "insights_dates", (from, until) ->
            mViewModel.change(choice -> {
                choice.span = Span.DATES;
                choice.dates = new Days(from, until);
            }));
        for (Span span : Span.values()) {
            View chip = mBinding.getRoot().findViewById(span.chip);
            // The state of the chips comes from the choice, not from a view before a rotation.
            chip.setSaveEnabled(false);
            chip.setOnClickListener(v -> {
                if (span != Span.DATES) {
                    mViewModel.change(choice -> choice.span = span);
                    return;
                }
                InsightsChoice choice = mViewModel.getChoice();
                mBinding.spans.check(choice.span.chip); // until there are dates
                mDates.show(choice.dates == null ? null : choice.dates.from,
                    choice.dates == null ? null : choice.dates.until);
            });
        }
    }

    private void showSpans(Insights insights) {
        InsightsChoice choice = insights.choice;
        mBinding.spans.check(choice.span.chip);
        mBinding.spanDates.setText(choice.span == Span.DATES && choice.dates != null
            ? Ui.formatDateRange(requireContext(), choice.dates.from, choice.dates.until)
            : getString(R.string.insights_choose_dates));
        bringIntoView(mBinding.getRoot().findViewById(choice.span.chip));
        mBinding.shortened.setVisibility(insights.isShortened ? View.VISIBLE : View.GONE);
        mBinding.shortened.setText(getString(R.string.insights_shortened, Insights.MAX_MONTHS));
    }

    /** Scrolls the row of chips to the chosen one, but only when it is another or says another text. */
    private void bringIntoView(Chip chip) {
        String chosen = chip.getId() + chip.getText().toString();
        if (chosen.equals(mSpanInView)) return; // the user may have scrolled in the meantime
        mSpanInView = chosen;
        HorizontalScrollView scroll = mBinding.spansScroll;
        // Its new width is known after the next layout.
        scroll.post(() -> {
            int edge = Math.round(24 * scroll.getResources().getDisplayMetrics().density);
            int start = chip.getLeft() - edge;
            int end = chip.getRight() + edge - scroll.getWidth();
            if (scroll.getScrollX() > start || end > start) scroll.scrollTo(start, 0);
            else if (scroll.getScrollX() < end) scroll.scrollTo(end, 0);
        });
    }

    /** A chip that opens choices and says what is chosen. */
    private void showChip(Chip chip, String name, String value) {
        chip.setText(value);
        chip.setContentDescription(getString(R.string.filter_chip_set, name, value));
        chip.setCloseIconContentDescription(getString(R.string.filter_choose, name));
    }

    // Categories and types

    private void setUpCategories() {
        mCategories = new MonthCard(mBinding.categories, R.string.insights_categories,
            R.string.insights_categories_chart, this::openCategories);
        mCategories.setWays(R.string.insights_separate, R.string.insights_combined,
            combined -> mViewModel.change(choice -> choice.combined = combined));
        Chip chip = mBinding.categories.choose;
        chip.setVisibility(View.VISIBLE);
        chip.setOnClickListener(v -> chooseCategories());
        chip.setOnCloseIconClickListener(v -> chooseCategories());
        PickerSheet.onPicked(this, CATEGORIES, picked -> {
            List<UUID> ids = new ArrayList<>(picked.ids);
            if (picked.notSet) ids.add(SearchFilter.NOT_SET);
            mViewModel.change(choice -> choice.categories = ids);
        });
    }

    private void chooseCategories() {
        Insights insights = shown();
        if (insights == null) return;
        PickerSheet.Request request = PickerSheet.categories(CATEGORIES).withNotSet()
            .several(1, Insights.MAX_CATEGORIES);
        List<UUID> chosen = new ArrayList<>();
        for (Comparison.Part part : insights.categories) {
            if (part.id == null) request.selectedNotSet();
            else chosen.add(part.id);
        }
        request.selected(chosen).show(this);
    }

    private void showCategories(Insights insights) {
        List<Comparison.Part> parts = insights.categories;
        boolean several = parts.size() > 1;
        Chip chip = mBinding.categories.choose;
        String name;
        if (parts.isEmpty()) name = getString(R.string.category);
        else if (several) {
            name = getResources().getQuantityString(
                R.plurals.filter_categories, parts.size(), parts.size());
        } else name = parts.get(0).name == null ? getString(R.string.not_set) : parts.get(0).name;
        showChip(chip, getString(R.string.category), name);
        mCategories.showWays(several, insights.choice.combined);
        if (several && !insights.choice.combined) {
            mCategories.showLines(insights, insights.chosenCategories, parts);
        } else {
            mCategories.showBars(insights, insights.chosenCategories,
                parts.size() == 1 ? parts.get(0) : null, parts);
        }
    }

    private void openCategories(int month, int part) {
        Insights insights = shown();
        if (insights == null) return;
        Set<UUID> ids = new HashSet<>();
        for (int i = 0; i < insights.categories.size(); i++) {
            if (part < 0 || part == i) ids.add(insights.categories.get(i).filterId());
        }
        openMonths(month, SearchFilter.ALL.withCategories(ids));
    }

    private void setUpTypes() {
        mTypes = new MonthCard(mBinding.types, R.string.insights_types,
            R.string.insights_types_chart, (month, part) -> {
                Insights insights = shown();
                if (insights == null) return;
                openMonths(month, part < 0 ? SearchFilter.ALL : SearchFilter.ALL.withTypes(
                    Collections.singleton(insights.types.get(part).filterId())));
            });
        mTypes.setWays(R.string.insights_amounts, R.string.insights_share,
            shares -> mViewModel.change(choice -> choice.shares = shares));
    }

    // Calendar

    private void setUpCalendar() {
        mBinding.calendar.previous.setOnClickListener(v -> moveCalendar(-1));
        mBinding.calendar.next.setOnClickListener(v -> moveCalendar(1));
        mBinding.calendar.days.setOnOpen(day -> {
            Insights insights = shown();
            if (insights == null) return;
            LocalDate date = insights.calendar.month.atDay(day);
            open(SearchFilter.ALL.withDates(date, date));
        });
        LinearLayout levels = mBinding.calendar.levels;
        float dp = getResources().getDisplayMetrics().density;
        for (int level = 0; level <= Insights.LEVELS; level++) {
            View swatch = new View(requireContext());
            swatch.setBackgroundResource(R.drawable.bg_swatch);
            swatch.setBackgroundTintList(
                ColorStateList.valueOf(HeatmapView.colourOf(levels, level)));
            LinearLayout.LayoutParams size =
                new LinearLayout.LayoutParams(Math.round(14 * dp), Math.round(14 * dp));
            size.setMarginEnd(Math.round(3 * dp));
            levels.addView(swatch, size);
        }
    }

    private void moveCalendar(int months) {
        Insights insights = shown();
        if (insights == null) return;
        YearMonth month = insights.calendar.month.plusMonths(months);
        mViewModel.setCalendarMonth(month.equals(YearMonth.from(insights.today)) ? null : month);
    }

    private void showCalendar(Insights insights) {
        Context context = requireContext();
        Insights.CalendarMonth calendar = insights.calendar;
        mBinding.calendar.month.setText(Ui.formatMonth(calendar.month));
        mBinding.calendar.total.setText(Ui.formatAmount(context, calendar.total));
        enable(mBinding.calendar.previous, calendar.hasPrevious);
        enable(mBinding.calendar.next, calendar.hasNext);
        mBinding.calendar.days.show(calendar, insights.today, Week.firstDay(locale()),
            day -> getString(R.string.compare_group_bar, describeDay(calendar.month.atDay(day)),
                Ui.formatAmount(context, calendar.amounts[day - 1])));
        mBinding.calendar.highest.setText(calendar.highest == 0
            ? getString(R.string.insights_nothing_spent)
            : getString(R.string.insights_highest_day,
                describeDay(calendar.month.atDay(calendar.highest)),
                Ui.formatAmount(context, calendar.amounts[calendar.highest - 1])));
    }

    private static void enable(ImageButton button, boolean enabled) {
        button.setEnabled(enabled);
        button.setAlpha(enabled ? 1 : DISABLED_ALPHA);
    }

    private String describeDay(LocalDate date) {
        return Ui.formatDate(requireContext(), date.atTime(12, 0)); // midnight may not exist
    }

    // Days of the week

    private void setUpWeekdays() {
        mWeekDates = new DateRangePicker(this, "insights_week_dates", (from, until) ->
            mViewModel.change(choice -> {
                choice.weekSpan = WeekSpan.DATES;
                choice.weekDates = new Days(from, until);
            }));
        ChoiceDialog.onChosen(this, WEEK_TIME, index -> {
            WeekSpan span = WeekSpan.values()[index];
            Days dates = mViewModel.getChoice().weekDates;
            if (span == WeekSpan.DATES) {
                mWeekDates.show(dates == null ? null : dates.from,
                    dates == null ? null : dates.until);
            } else {
                mViewModel.change(choice -> choice.weekSpan = span);
            }
        });
        mBinding.weekdays.duration.setOnClickListener(v -> chooseWeekTime());
        mBinding.weekdays.duration.setOnCloseIconClickListener(v -> chooseWeekTime());
        mBinding.weekdays.withoutRecurring.setSaveEnabled(false);
        mBinding.weekdays.withoutRecurring.setOnClickListener(v -> {
            boolean without = mBinding.weekdays.withoutRecurring.isChecked();
            mViewModel.change(choice -> choice.withoutRecurring = without);
        });
        for (int i = 0; i < DAYS_OF_WEEK; i++) {
            ItemCompareBarBinding row = ItemCompareBarBinding.inflate(
                getLayoutInflater(), mBinding.weekdays.averages, false);
            row.getRoot().setBackground(null); // a tap does nothing: no filter has weekdays
            row.getRoot().setFocusable(true); // so that TalkBack reads the row as one
            mBinding.weekdays.averages.addView(row.getRoot());
            mWeekdays.add(row);
        }
    }

    private void chooseWeekTime() {
        WeekSpan[] spans = WeekSpan.values();
        String[] labels = new String[spans.length];
        for (int i = 0; i < labels.length; i++) labels[i] = getString(spans[i].label);
        ChoiceDialog.ask(this, WEEK_TIME, getString(R.string.insights_time), labels,
            mViewModel.getChoice().weekSpan.ordinal());
    }

    private void showWeekdays(Insights insights) {
        InsightsChoice choice = insights.choice;
        showChip(mBinding.weekdays.duration, getString(R.string.insights_time),
            choice.weekSpan == WeekSpan.DATES && choice.weekDates != null
                ? Ui.formatDateRange(
                    requireContext(), choice.weekDates.from, choice.weekDates.until)
                : getString(choice.weekSpan.label));
        mBinding.weekdays.withoutRecurring.setChecked(choice.withoutRecurring);
        Insights.Weekdays weekdays = insights.weekdays;
        int visibility = weekdays == null ? View.GONE : View.VISIBLE;
        mBinding.weekdays.range.setVisibility(visibility);
        mBinding.weekdays.averages.setVisibility(visibility);
        if (weekdays == null) {
            mBinding.weekdays.summary.setText(R.string.insights_weekdays_short);
            return;
        }
        Context context = requireContext();
        mBinding.weekdays.range.setText(getString(R.string.insights_weekdays_range,
            Ui.formatShortDate(context, weekdays.from), Ui.formatShortDate(context, weekdays.until)));
        mBinding.weekdays.summary.setText(getString(R.string.insights_weekdays_summary,
            Ui.formatAmount(context, weekdays.weekday), Ui.formatAmount(context, weekdays.weekend)));
        ChartMath.Range range = ChartMath.Range.of(Collections.singleton(weekdays.averages));
        Set<DayOfWeek> weekend = Week.weekend(locale());
        int main = MaterialColors.getColor(mBinding.getRoot(), androidx.appcompat.R.attr.colorPrimary);
        int other = MaterialColors.getColor(mBinding.getRoot(), attr.colorTertiary);
        for (int i = 0; i < DAYS_OF_WEEK; i++) {
            DayOfWeek day = Week.firstDay(locale()).plus(i);
            long average = weekdays.averages[day.ordinal()];
            boolean isWeekend = weekend.contains(day);
            ItemCompareBarBinding row = mWeekdays.get(i);
            row.name.setText(day.getDisplayName(TextStyle.FULL_STANDALONE, locale()));
            row.name.setTypeface(isWeekend ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            row.amount.setText(Ui.formatAmount(context, average));
            row.bar.showAmount(average, range, isWeekend ? other : main);
        }
    }

    private Locale locale() {
        return getResources().getConfiguration().getLocales().get(0);
    }
}
