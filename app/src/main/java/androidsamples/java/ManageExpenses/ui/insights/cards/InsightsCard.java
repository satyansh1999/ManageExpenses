package androidsamples.java.ManageExpenses.ui.insights.cards;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;

import com.google.android.material.chip.Chip;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.logic.insights.InsightsTime;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.insights.InsightsFragment;
import androidsamples.java.ManageExpenses.ui.insights.InsightsViewModel;

/**
 * One section of the tab Insights on the screen. Made anew with the view of the tab, so it needs no
 * cleaning up. What has to outlive it is in the {@link InsightsViewModel}.
 *
 * <p>Every card class also has {@code static LiveData<T> load(InsightsData)} for its numbers. It is
 * static because the numbers outlive the card, and must not hold on to a view. It has to emit
 * something in every case, also when there is nothing to show: the tab appears when all of its
 * sections have their numbers.
 *
 * @param <T> the numbers that it shows
 */
public abstract class InsightsCard<T> {
    @NonNull final InsightsFragment mScreen;

    InsightsCard(@NonNull InsightsFragment screen) {
        mScreen = screen;
    }

    /**
     * Makes the view. Called once, from {@code onViewCreated}, which is also where dialogs have to be
     * listened to. The tab gives the view its id and adds it.
     */
    @NonNull
    public abstract View inflate(@NonNull LayoutInflater inflater, @NonNull ViewGroup parent);

    /** Shows the numbers, at first and whenever they have changed. */
    public abstract void show(@NonNull T numbers);

    /** Whether it shows a chart by month now. Without enough expenses it has a sentence instead. */
    public boolean showsMonths() {
        return false;
    }

    /**
     * Shows or hides the sentence about moving the finger across the chart. The first card with
     * {@link #showsMonths} has it.
     */
    public void showHint(boolean shown) {}

    /** With the colours of the user. */
    @NonNull
    Context context() {
        return mScreen.requireContext();
    }

    @NonNull
    InsightsViewModel model() {
        return mScreen.model();
    }

    /** What stands before the total of a time: its number of months, or its dates if one is cut. */
    @NonNull
    static String describeTotal(@NonNull Context context, @NonNull InsightsTime time) {
        int months = time.months.size();
        return time.isWholeMonths()
            ? context.getResources().getQuantityString(R.plurals.insights_total, months, months)
            : Ui.formatDateRange(context, time.days.from, time.days.until);
    }

    /** A chip that opens choices and says what is chosen. */
    static void showChip(@NonNull Chip chip, @NonNull String name, @NonNull String value) {
        Context context = chip.getContext();
        chip.setText(value);
        chip.setContentDescription(context.getString(R.string.filter_chip_set, name, value));
        chip.setCloseIconContentDescription(context.getString(R.string.filter_choose, name));
    }
}
