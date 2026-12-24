package androidsamples.java.ManageExpenses.ui.insights.cards;

import android.content.Context;
import android.icu.text.NumberFormat;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;

import com.google.android.material.R.attr;
import com.google.android.material.color.MaterialColors;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.model.Category;
import androidsamples.java.ManageExpenses.databinding.CardInsightsChangesBinding;
import androidsamples.java.ManageExpenses.logic.insights.CategoryChanges;
import androidsamples.java.ManageExpenses.logic.insights.InsightsData;
import androidsamples.java.ManageExpenses.logic.insights.InsightsSection;
import androidsamples.java.ManageExpenses.logic.insights.SpendingHistory;
import androidsamples.java.ManageExpenses.logic.money.Currencies;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.insights.InsightsFragment;

/** Categories that went up or down most in the last full month. */
final class ChangesCard extends InsightsCard<CategoryChanges> {
    private CardInsightsChangesBinding mCard;
    private InsightsLine.Lines mUp;
    private InsightsLine.Lines mDown;

    ChangesCard(@NonNull InsightsFragment screen) {
        super(screen);
    }

    @NonNull
    static LiveData<CategoryChanges> load(@NonNull InsightsData data) {
        return data.compute(() -> {
            SpendingHistory history = data.history.getValue();
            List<Category> categories = data.categories.getValue();
            LocalDate today = data.today.getValue();
            return history == null || categories == null || today == null ? null
                : () -> CategoryChanges.of(history, categories, today);
        }, data.history, data.categories, data.today);
    }

    @NonNull
    @Override
    public View inflate(@NonNull LayoutInflater inflater, @NonNull ViewGroup parent) {
        mCard = CardInsightsChangesBinding.inflate(inflater, parent, false);
        mUp = new InsightsLine.Lines(mCard.up, InsightsSection.CHANGES.key + "_up");
        mDown = new InsightsLine.Lines(mCard.down, InsightsSection.CHANGES.key + "_down");
        return mCard.getRoot();
    }

    @Override
    public void show(@NonNull CategoryChanges changes) {
        Context context = context();
        mCard.range.setVisibility(changes.averagedFrom == null ? View.GONE : View.VISIBLE);
        if (changes.averagedFrom != null) {
            mCard.range.setText(context.getString(R.string.insights_changes_range,
                Ui.formatMonth(changes.month), Ui.formatMonthRange(context, changes.averagedFrom,
                    changes.month.minusMonths(1))));
        }
        boolean isEmpty = changes.up.isEmpty() && changes.down.isEmpty();
        mCard.nothing.setVisibility(isEmpty ? View.VISIBLE : View.GONE);
        mCard.nothing.setText(changes.isTooShort() ? R.string.insights_changes_short
            : R.string.insights_changes_none);
        mCard.wentUp.setVisibility(changes.up.isEmpty() ? View.GONE : View.VISIBLE);
        mCard.wentDown.setVisibility(changes.down.isEmpty() ? View.GONE : View.VISIBLE);
        showLines(changes, changes.up, mUp,
            MaterialColors.getColor(mCard.getRoot(), androidx.appcompat.R.attr.colorPrimary));
        showLines(changes, changes.down, mDown,
            MaterialColors.getColor(mCard.getRoot(), attr.colorTertiary));
    }

    private void showLines(CategoryChanges changes, List<CategoryChanges.Line> wanted,
                           InsightsLine.Lines all, int colour) {
        Context context = context();
        List<UUID> keys = new ArrayList<>();
        for (CategoryChanges.Line change : wanted) keys.add(change.category.filterId());
        List<InsightsLine> lines = all.show(keys);
        for (int i = 0; i < wanted.size(); i++) {
            CategoryChanges.Line change = wanted.get(i);
            InsightsLine line = lines.get(i);
            boolean isMore = change.change() > 0;
            String name = SharesCard.nameOf(context, change.category);
            String amount = Ui.formatAmount(context, change.change());
            String detail = describe(context, change);
            line.showTexts(name,
                isMore ? context.getString(R.string.insights_changes_plus, amount) : amount, detail);
            line.setSpoken(context.getString(
                isMore ? R.string.insights_changes_more : R.string.insights_changes_less,
                name, Ui.formatAmount(context, Math.abs(change.change())), detail));
            line.showIcon(change.category);
            line.showBar(change.change(), changes.range(), colour);
            line.setOnOpen(() -> mScreen.open(changes.expensesOf(change)));
        }
    }

    /** For example "₹8,000.00 instead of ₹500.00 (+1,500%)". */
    private static String describe(Context context, CategoryChanges.Line line) {
        String now = line.month == 0 ? context.getString(R.string.insights_changes_nothing)
            : Ui.formatAmount(context, line.month);
        String before = line.average == 0
            ? context.getString(R.string.insights_changes_nothing_before)
            : Ui.formatAmount(context, line.average);
        Long percent = line.percent();
        String note = line.isNew() ? context.getString(R.string.insights_changes_new)
            : percent == null ? null : formatPercent(context, percent);
        return note == null ? context.getString(R.string.insights_changes_instead, now, before)
            : context.getString(R.string.insights_changes_instead_note, now, before, note);
    }

    private static String formatPercent(Context context, long percent) {
        String text = NumberFormat.getPercentInstance(Currencies.locale(context))
            .format(BigDecimal.valueOf(percent, 2));
        return percent > 0 ? context.getString(R.string.insights_changes_plus, text) : text;
    }
}
