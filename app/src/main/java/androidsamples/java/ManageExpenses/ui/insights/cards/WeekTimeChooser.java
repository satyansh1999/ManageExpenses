package androidsamples.java.ManageExpenses.ui.insights.cards;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.chip.Chip;

import java.util.function.Function;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.logic.insights.InsightsChoice;
import androidsamples.java.ManageExpenses.logic.insights.InsightsChoice.Days;
import androidsamples.java.ManageExpenses.logic.insights.InsightsChoice.WeekSpan;
import androidsamples.java.ManageExpenses.ui.common.ChoiceDialog;
import androidsamples.java.ManageExpenses.ui.common.DateRangePicker;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.insights.InsightsFragment;

/**
 * The chip with the time of a section by weekday, and its dialogs. Make it in {@link
 * InsightsCard#inflate}, so that it hears the answer to a dialog also after a rotation.
 */
final class WeekTimeChooser {
    /** Writes a time into a choice. */
    interface Setter {
        /** @param dates as they were, unless the user has chosen others */
        void set(@NonNull InsightsChoice choice, @NonNull WeekSpan span, @Nullable Days dates);
    }

    private final InsightsFragment mScreen;
    private final String mKey;
    private final Chip mChip;
    private final Function<InsightsChoice, WeekSpan> mSpan;
    private final Function<InsightsChoice, Days> mDates;

    /**
     * @param key names the dialogs; another one for each section
     * @param span where a choice has the time
     * @param dates where it has the dates, which can be null
     * @param setter writes both
     */
    WeekTimeChooser(@NonNull InsightsFragment screen, @NonNull String key, @NonNull Chip chip,
                    @NonNull Function<InsightsChoice, WeekSpan> span,
                    @NonNull Function<InsightsChoice, Days> dates, @NonNull Setter setter) {
        mScreen = screen;
        mKey = key + "_time";
        mChip = chip;
        mSpan = span;
        mDates = dates;
        DateRangePicker picker = new DateRangePicker(screen, key + "_dates", (from, until) ->
            screen.model().change(
                choice -> setter.set(choice, WeekSpan.DATES, new Days(from, until))));
        ChoiceDialog.onChosen(screen, mKey, index -> {
            WeekSpan chosen = WeekSpan.values()[index];
            Days before = dates.apply(screen.model().getChoice());
            if (chosen == WeekSpan.DATES) {
                picker.show(before == null ? null : before.from,
                    before == null ? null : before.until);
            } else {
                screen.model().change(choice -> setter.set(choice, chosen, before));
            }
        });
        chip.setOnClickListener(v -> ask());
        chip.setOnCloseIconClickListener(v -> ask());
    }

    private void ask() {
        WeekSpan[] spans = WeekSpan.values();
        String[] labels = new String[spans.length];
        for (int i = 0; i < labels.length; i++) labels[i] = mScreen.getString(spans[i].label);
        ChoiceDialog.ask(mScreen, mKey, mScreen.getString(R.string.insights_time), labels,
            mSpan.apply(mScreen.model().getChoice()).ordinal());
    }

    /** Says the time on the chip. */
    void show(@NonNull InsightsChoice choice) {
        Context context = mChip.getContext();
        WeekSpan span = mSpan.apply(choice);
        Days dates = mDates.apply(choice);
        InsightsCard.showChip(mChip, context.getString(R.string.insights_time),
            span == WeekSpan.DATES && dates != null
                ? Ui.formatDateRange(context, dates.from, dates.until)
                : context.getString(span.label));
    }
}
