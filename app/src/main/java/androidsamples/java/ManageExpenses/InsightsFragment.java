package androidsamples.java.ManageExpenses;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.HorizontalScrollView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.Observer;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.chip.Chip;

import java.util.EnumSet;
import java.util.Set;

import androidsamples.java.ManageExpenses.InsightsChoice.Days;
import androidsamples.java.ManageExpenses.InsightsChoice.Span;
import androidsamples.java.ManageExpenses.databinding.FragmentInsightsBinding;

/**
 * Charts and lists of all spending over time. This is only the frame: the chips for the time that
 * several sections share, and the cards of the sections that are shown, in the order of {@link
 * InsightsLayout}. Each section is an {@link InsightsCard}.
 */
public class InsightsFragment extends Fragment {
    private InsightsViewModel mViewModel;
    private FragmentInsightsBinding mBinding;
    /** The chip that {@link #bringIntoView} has shown last. */
    @Nullable private String mSpanInView;
    private DateRangePicker mDates;
    /** The sections that are shown, but have no numbers yet. */
    private final Set<InsightsSection> mWaitingFor = EnumSet.noneOf(InsightsSection.class);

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
        mViewModel.hasExpenses.observe(getViewLifecycleOwner(), any -> show());
        mViewModel.choice.observe(getViewLifecycleOwner(), choice -> show());
        mViewModel.time.observe(getViewLifecycleOwner(), time -> show());
    }

    @Override
    public void onStart() {
        super.onStart();
        mViewModel.refresh();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        mSpanInView = null;
        mBinding = null;
    }

    // For the cards

    @NonNull
    InsightsViewModel model() {
        return mViewModel;
    }

    /** Opens the expenses behind a number, inside this tab. */
    void open(@NonNull SearchFilter filter) {
        Ui.navigate(this, InsightsFragmentDirections.openFound(filter));
    }

    // The sections

    private void addCards() {
        mWaitingFor.clear();
        boolean needsHint = true;
        for (InsightsSection section : mViewModel.getLayout().shown()) {
            InsightsCard<?> card = InsightsCards.create(section, this);
            View view = card.inflate(getLayoutInflater(), mBinding.column);
            view.setId(section.viewId);
            mBinding.column.addView(view, mBinding.column.indexOfChild(mBinding.insightsNote));
            card.showHint(needsHint && section.monthChart);
            if (section.monthChart) needsHint = false;
            mWaitingFor.add(section);
            observe(section, card);
        }
    }

    private void observe(InsightsSection section, InsightsCard<?> card) {
        // InsightsCards gives a section and its card the same type.
        @SuppressWarnings("unchecked") InsightsCard<Object> own = (InsightsCard<Object>) card;
        Observer<Object> observer = numbers -> {
            own.show(numbers);
            if (mWaitingFor.remove(section)) show();
        };
        mViewModel.numbers(section).observe(getViewLifecycleOwner(), observer);
    }

    /**
     * Shows either the sections or that there are no expenses. The sections come all at once, when
     * each has its numbers; else those below would jump, and the tab could not be scrolled to where
     * the user left it.
     */
    private void show() {
        Boolean hasExpenses = mViewModel.hasExpenses.getValue();
        InsightsTime time = mViewModel.time.getValue();
        if (hasExpenses == null || time == null || (hasExpenses && !mWaitingFor.isEmpty())) return;
        mBinding.charts.setVisibility(hasExpenses ? View.VISIBLE : View.GONE);
        mBinding.empty.setVisibility(hasExpenses ? View.GONE : View.VISIBLE);
        if (hasExpenses) showSpans(mViewModel.getChoice(), time);
    }

    // The time that several sections share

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

    private void showSpans(InsightsChoice choice, InsightsTime time) {
        mBinding.spans.check(choice.span.chip);
        mBinding.spanDates.setText(choice.span == Span.DATES && choice.dates != null
            ? Ui.formatDateRange(requireContext(), choice.dates.from, choice.dates.until)
            : getString(R.string.insights_choose_dates));
        bringIntoView(mBinding.getRoot().findViewById(choice.span.chip));
        mBinding.shortened.setVisibility(time.isShortened ? View.VISIBLE : View.GONE);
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
