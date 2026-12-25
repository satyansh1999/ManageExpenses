package kakei.expenses.ui.insights.cards;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.StringRes;
import androidx.lifecycle.LiveData;

import com.google.android.material.R.attr;
import com.google.android.material.color.MaterialColors;

import kakei.expenses.R;
import kakei.expenses.databinding.CardInsightsNoSpendBinding;
import kakei.expenses.logic.insights.InsightsChoice;
import kakei.expenses.logic.insights.InsightsData;
import kakei.expenses.logic.insights.InsightsSection;
import kakei.expenses.logic.insights.InsightsTime;
import kakei.expenses.logic.insights.NoSpendDays;
import kakei.expenses.logic.insights.SpendingHistory;
import kakei.expenses.ui.common.Ui;
import kakei.expenses.ui.insights.InsightsFragment;
import kakei.expenses.ui.motion.Entrance;

/** Days without spending, and the longest run of them. */
final class NoSpendCard extends InsightsCard<NoSpendDays> {
    private CardInsightsNoSpendBinding mCard;
    private InsightsLine mRun;

    NoSpendCard(@NonNull InsightsFragment screen) {
        super(screen);
    }

    @NonNull
    static LiveData<NoSpendDays> load(@NonNull InsightsData data) {
        return data.compute(() -> {
            SpendingHistory history = data.history.getValue();
            InsightsTime time = data.time.getValue();
            InsightsChoice choice = data.choice.getValue();
            return history == null || time == null || choice == null ? null
                : () -> NoSpendDays.of(history, time, choice.noSpendWithoutRecurring);
        }, data.history, data.time, data.choice);
    }

    @NonNull
    @Override
    public View inflate(@NonNull LayoutInflater inflater, @NonNull ViewGroup parent) {
        mCard = CardInsightsNoSpendBinding.inflate(inflater, parent, false);
        mRun = new InsightsLine(mCard.run);
        Entrance.onFirstSight(mCard.days, InsightsSection.NO_SPEND.key, mCard.days::grow);
        mCard.withoutRecurring.setSaveEnabled(false);
        mCard.withoutRecurring.setOnClickListener(v -> {
            boolean without = mCard.withoutRecurring.isChecked();
            model().change(choice -> choice.noSpendWithoutRecurring = without);
        });
        return mCard.getRoot();
    }

    @Override
    public void show(@NonNull NoSpendDays numbers) {
        mCard.withoutRecurring.setChecked(numbers.withoutRecurring);
        Context context = context();
        mCard.range.setVisibility(numbers.days == null ? View.GONE : View.VISIBLE);
        if (numbers.days != null) {
            mCard.range.setText(
                Ui.formatDateRange(context, numbers.days.from, numbers.days.until));
        }
        boolean hasFree = numbers.longest != null;
        mCard.numbers.setVisibility(hasFree ? View.VISIBLE : View.GONE);
        mCard.nothing.setVisibility(hasFree ? View.GONE : View.VISIBLE);
        if (!hasFree) {
            mCard.nothing.setText(reason(numbers.state));
            return;
        }
        String share = context.getString(R.string.compare_share,
            context.getString(R.string.insights_no_spend_free), numbers.percent);
        String count =
            context.getString(R.string.insights_no_spend_count, numbers.free, numbers.count);
        mCard.share.setText(share);
        mCard.count.setText(count);
        mCard.free.setContentDescription(
            context.getString(R.string.compare_group_bar, share, count));
        mCard.days.showPieces(new long[] {numbers.free, numbers.count - numbers.free}, new int[] {
            MaterialColors.getColor(mCard.days, androidx.appcompat.R.attr.colorPrimary),
            MaterialColors.getColor(mCard.days, attr.colorOutlineVariant)});

        String run = context.getString(R.string.insights_no_spend_run);
        int length = numbers.longestLength();
        String days = context.getResources().getQuantityString(
            R.plurals.insights_no_spend_days, length, length);
        String dates =
            Ui.formatDateRange(context, numbers.longest.from, numbers.longest.until);
        if (numbers.isGoingOn) {
            dates = context.getString(R.string.insights_no_spend_going_on, dates);
        }
        mRun.showTexts(run, days, dates);
        mRun.setSpoken(
            context.getString(R.string.insights_no_spend_run_spoken, run, days, dates));
    }

    @StringRes
    private static int reason(NoSpendDays.State state) {
        switch (state) {
            case TIME_TOO_SHORT: return R.string.insights_choose_longer;
            case NO_EXPENSES: return R.string.insights_no_expenses;
            case HISTORY_TOO_SHORT: return R.string.insights_weekdays_short;
            default: return R.string.insights_no_spend_none;
        }
    }
}
