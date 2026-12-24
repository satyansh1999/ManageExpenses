package androidsamples.java.ManageExpenses.ui.insights;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.HorizontalScrollView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.MenuProvider;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.Observer;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.chip.Chip;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.backup.SettingsBackup;
import androidsamples.java.ManageExpenses.databinding.FragmentInsightsBinding;
import androidsamples.java.ManageExpenses.databinding.ItemInsightsMoreBinding;
import androidsamples.java.ManageExpenses.logic.insights.Insights;
import androidsamples.java.ManageExpenses.logic.insights.InsightsChoice;
import androidsamples.java.ManageExpenses.logic.insights.InsightsChoice.Days;
import androidsamples.java.ManageExpenses.logic.insights.InsightsChoice.Span;
import androidsamples.java.ManageExpenses.logic.insights.InsightsLayout;
import androidsamples.java.ManageExpenses.logic.insights.InsightsSection;
import androidsamples.java.ManageExpenses.logic.insights.InsightsTime;
import androidsamples.java.ManageExpenses.logic.search.SearchFilter;
import androidsamples.java.ManageExpenses.ui.common.DateRangePicker;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.insights.cards.InsightsCard;
import androidsamples.java.ManageExpenses.ui.insights.cards.InsightsCards;

/**
 * Charts and lists of all spending over time. This is only the frame: the chips for the time that
 * several sections share, and the cards of the sections that are shown, in the order of {@link
 * InsightsLayout}. Each section is an {@link InsightsCard}.
 *
 * <p>{@link CustomiseInsightsFragment} changes that order. It covers the tab, so the cards are made
 * anew afterwards. Only a backup can change it while the tab is open, see {@link #showRestored}.
 */
public class InsightsFragment extends Fragment implements MenuProvider {
    private InsightsViewModel mViewModel;
    private FragmentInsightsBinding mBinding;
    /** The chip that {@link #bringIntoView} has shown last. */
    @Nullable private String mSpanInView;
    private DateRangePicker mDates;
    private ChipSlide mSpans;
    /** The sections that are shown, but have no numbers yet. */
    private final Set<InsightsSection> mWaitingFor = EnumSet.noneOf(InsightsSection.class);
    /** Those on the screen, from top to bottom. */
    private final List<InsightsCard<?>> mCards = new ArrayList<>();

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
        mViewModel.reload();
        setUpSpans();
        addCards();
        addMoreSections();
        mBinding.noneShown.addButton(R.string.customise, this::customise);
        mBinding.empty.addButton(
            R.string.empty_open_groups, () -> Ui.openTab(this, R.id.nav_groups, null));
        requireActivity().addMenuProvider(this, getViewLifecycleOwner(), Lifecycle.State.RESUMED);
        mViewModel.hasExpenses.observe(getViewLifecycleOwner(), any -> {
            requireActivity().invalidateMenu();
            show();
        });
        mViewModel.choice.observe(getViewLifecycleOwner(), choice -> show());
        mViewModel.time.observe(getViewLifecycleOwner(), time -> show());
        SettingsBackup.restored().observe(getViewLifecycleOwner(), count -> showRestored());
    }

    @Override
    public void onStart() {
        super.onStart();
        mViewModel.refresh();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        rememberPlace();
        mSpanInView = null;
        mCards.clear();
        mBinding = null;
    }

    // For the cards

    @NonNull
    public InsightsViewModel model() {
        return mViewModel;
    }

    /** Opens the expenses behind a number, inside this tab. */
    public void open(@NonNull SearchFilter filter) {
        Ui.navigate(this, InsightsFragmentDirections.openFound(filter));
    }

    // The sections

    private void addCards() {
        mWaitingFor.clear();
        // All of them first: numbers that are already there come while the cards are being added.
        mWaitingFor.addAll(mViewModel.getLayout().shown());
        mCards.clear();
        for (InsightsSection section : mViewModel.getLayout().shown()) {
            InsightsCard<?> card = InsightsCards.create(section, this);
            View view = card.inflate(getLayoutInflater(), mBinding.column);
            view.setId(section.viewId);
            mBinding.column.addView(view, mBinding.column.indexOfChild(mBinding.insightsNote));
            mCards.add(card);
            observe(section, card);
        }
    }

    private void observe(InsightsSection section, InsightsCard<?> card) {
        // InsightsCards gives a section and its card the same type.
        @SuppressWarnings("unchecked") InsightsCard<Object> own = (InsightsCard<Object>) card;
        Observer<Object> observer = numbers -> {
            own.show(numbers);
            showHint();
            if (mWaitingFor.remove(section)) show();
        };
        mViewModel.numbers(section).observe(getViewLifecycleOwner(), observer);
    }

    /** In the first card with a chart by month, which can be another one when the time changes. */
    private void showHint() {
        boolean needsHint = true;
        for (InsightsCard<?> card : mCards) {
            card.showHint(needsHint && card.showsMonths());
            if (card.showsMonths()) needsHint = false;
        }
    }

    /**
     * Shows the settings of a backup that has been restored while the tab was open. Without this the
     * next change would write the old choices over them. If other sections are shown now, or in
     * another order, all cards are made anew.
     */
    private void showRestored() {
        InsightsLayout restored = InsightsLayout.load(requireContext());
        if (restored.equals(mViewModel.getLayout())) {
            mViewModel.reload();
            return;
        }
        rememberPlace(); // while the old cards are there
        mBinding.charts.setVisibility(View.GONE); // until all new ones have their numbers
        for (InsightsSection section : mViewModel.getLayout().shown()) {
            mViewModel.numbers(section).removeObservers(getViewLifecycleOwner());
        }
        int first = mBinding.column.indexOfChild(mBinding.shortened) + 1;
        int note = mBinding.column.indexOfChild(mBinding.insightsNote);
        mBinding.column.removeViews(note + 1, mBinding.column.getChildCount() - note - 1);
        mBinding.column.removeViews(first, note - first);
        mWaitingFor.addAll(restored.shown()); // nothing appears before the cards are there
        mViewModel.reload();
        addMoreSections();
        addCards();
        show(); // in case there are none
    }

    /**
     * Shows the sections, or that all are hidden, or that there are no expenses. The sections come
     * all at once, when each has its numbers; else those below would jump, and the tab could not be
     * scrolled to where the user left it.
     */
    private void show() {
        Boolean hasExpenses = mViewModel.hasExpenses.getValue();
        InsightsTime time = mViewModel.time.getValue();
        if (hasExpenses == null || time == null || (hasExpenses && !mWaitingFor.isEmpty())) return;
        boolean anyShown = !mViewModel.getLayout().shown().isEmpty();
        boolean appears = mBinding.charts.getVisibility() != View.VISIBLE;
        mBinding.charts.setVisibility(hasExpenses && anyShown ? View.VISIBLE : View.GONE);
        mBinding.noneShown.setVisibility(hasExpenses && !anyShown ? View.VISIBLE : View.GONE);
        mBinding.empty.setVisibility(hasExpenses ? View.GONE : View.VISIBLE);
        if (!hasExpenses || !anyShown) return;
        showSpans(mViewModel.getChoice(), time);
        if (appears) returnToPlace();
    }

    // Customise

    private void customise() {
        Ui.navigate(this, InsightsFragmentDirections.openCustomise());
    }

    /** Says at the end of the tab how many sections are hidden, if any are. */
    private void addMoreSections() {
        int hidden = mViewModel.getLayout().hidden().size();
        if (hidden == 0) return;
        ItemInsightsMoreBinding more =
            ItemInsightsMoreBinding.inflate(getLayoutInflater(), mBinding.column, true);
        more.title.setText(
            getResources().getQuantityString(R.plurals.insights_more_sections, hidden, hidden));
        more.getRoot().setOnClickListener(v -> customise());
    }

    @Override
    public void onCreateMenu(@NonNull Menu menu, @NonNull MenuInflater inflater) {
        inflater.inflate(R.menu.insights, menu);
    }

    /** Without expenses there is nothing to choose from. */
    @Override
    public void onPrepareMenu(@NonNull Menu menu) {
        menu.findItem(R.id.customise).setVisible(
            Boolean.TRUE.equals(mViewModel.hasExpenses.getValue()));
    }

    @Override
    public boolean onMenuItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() != R.id.customise) return false;
        customise();
        return true;
    }

    // The place where the user was. The view itself only knows it in pixels, which is right as long
    // as the sections stay the same.

    private void rememberPlace() {
        if (mBinding.charts.getVisibility() != View.VISIBLE) return;
        int scrolled = mBinding.charts.getScrollY();
        InsightsSection atTop = null;
        int offset = 0;
        if (scrolled > 0) {
            for (InsightsSection section : mViewModel.getLayout().shown()) {
                View card = mBinding.column.findViewById(section.viewId);
                atTop = section;
                offset = scrolled - card.getTop();
                if (card.getBottom() > scrolled) break;
            }
        }
        mViewModel.setLeftAt(atTop, offset);
    }

    /**
     * If the sections have been arranged anew, scrolls to the one that was at the top, or to the top
     * of the tab if it is hidden now.
     */
    private void returnToPlace() {
        boolean isArrangedAnew = mViewModel.isArrangedAnew();
        InsightsSection section = mViewModel.getLeftSection();
        int offset = mViewModel.getLeftOffset();
        mViewModel.forgetLeft(); // from here on the pixels are right again
        if (!isArrangedAnew) return;
        mBinding.charts.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override
            public void onLayoutChange(View charts, int left, int top, int right, int bottom,
                                       int oldLeft, int oldTop, int oldRight, int oldBottom) {
                // In this layout the view has already gone back to the old place in pixels.
                charts.removeOnLayoutChangeListener(this);
                View card = section == null ? null : charts.findViewById(section.viewId);
                charts.scrollTo(0, card == null ? 0 : card.getTop() + offset);
            }
        });
    }

    // The time that several sections share

    private void setUpSpans() {
        mSpans = new ChipSlide(mBinding.spans);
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

    private void showSpans(InsightsChoice choice, InsightsTime time) {
        boolean used = mViewModel.getLayout().usesSharedTime();
        mBinding.spansScroll.setVisibility(used ? View.VISIBLE : View.GONE);
        mBinding.shortened.setVisibility(used && time.isShortened ? View.VISIBLE : View.GONE);
        if (!used) return;
        Chip chosen = mBinding.getRoot().findViewById(choice.span.chip);
        mSpans.check(chosen);
        mBinding.spanDates.setText(choice.span == Span.DATES && choice.dates != null
            ? Ui.formatDateRange(requireContext(), choice.dates.from, choice.dates.until)
            : getString(R.string.insights_choose_dates));
        bringIntoView(chosen);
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
}
