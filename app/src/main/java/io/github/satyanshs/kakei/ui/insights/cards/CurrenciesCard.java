package io.github.satyanshs.kakei.ui.insights.cards;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.Transformations;

import com.google.android.material.color.MaterialColors;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import io.github.satyanshs.kakei.R;
import io.github.satyanshs.kakei.data.model.CurrencySum;
import io.github.satyanshs.kakei.databinding.CardInsightsCurrenciesBinding;
import io.github.satyanshs.kakei.logic.insights.CurrencyTotals;
import io.github.satyanshs.kakei.logic.insights.InsightsData;
import io.github.satyanshs.kakei.logic.insights.InsightsSection;
import io.github.satyanshs.kakei.logic.money.Rates;
import io.github.satyanshs.kakei.logic.search.SearchFilter;
import io.github.satyanshs.kakei.ui.common.Ui;
import io.github.satyanshs.kakei.ui.insights.InsightsFragment;

/** What was spent in each currency. */
final class CurrenciesCard extends InsightsCard<CurrencyTotals> {
    private CardInsightsCurrenciesBinding mCard;
    private InsightsLine.Lines mLines;
    private CardAmount mTotal;

    CurrenciesCard(@NonNull InsightsFragment screen) {
        super(screen);
    }

    @NonNull
    static LiveData<CurrencyTotals> load(@NonNull InsightsData data) {
        return Transformations.switchMap(data.time, time -> {
            LiveData<List<CurrencySum>> sums = data.currencySums(time.from(), time.before());
            return data.compute(() -> {
                List<CurrencySum> currencies = sums.getValue();
                Rates rates = data.rates.getValue();
                return currencies == null || rates == null ? null
                    : () -> CurrencyTotals.of(currencies, rates.main, time);
            }, sums, data.rates);
        });
    }

    @NonNull
    @Override
    public View inflate(@NonNull LayoutInflater inflater, @NonNull ViewGroup parent) {
        mCard = CardInsightsCurrenciesBinding.inflate(inflater, parent, false);
        mLines = new InsightsLine.Lines(mCard.lines, InsightsSection.CURRENCIES.key);
        mTotal = new CardAmount(mCard.amount);
        return mCard.getRoot();
    }

    @Override
    public void show(@NonNull CurrencyTotals totals) {
        Context context = context();
        boolean hasLines = !totals.currencies.isEmpty() && !totals.isOnlyMain();
        mCard.total.setVisibility(hasLines ? View.VISIBLE : View.GONE);
        mCard.nothing.setVisibility(hasLines ? View.GONE : View.VISIBLE);
        mCard.nothing.setText(totals.currencies.isEmpty()
            ? context.getString(R.string.insights_no_expenses)
            : context.getString(R.string.insights_currencies_only_main, totals.main));
        mCard.note.setVisibility(hasLines && totals.hasBelowZero() ? View.VISIBLE : View.GONE);
        mCard.time.setText(describeTotal(context, totals.time));
        mTotal.show(totals.total, false);

        List<String> keys = new ArrayList<>();
        if (hasLines) for (CurrencySum sum : totals.currencies) keys.add(sum.currency);
        List<InsightsLine> lines = mLines.show(keys);
        int colour =
            MaterialColors.getColor(mCard.getRoot(), androidx.appcompat.R.attr.colorPrimary);
        for (int i = 0; i < lines.size(); i++) {
            CurrencySum sum = totals.currencies.get(i);
            InsightsLine line = lines.get(i);
            String count = context.getResources().getQuantityString(
                R.plurals.expense_count, sum.expenseCount, sum.expenseCount);
            line.showTexts(sum.worthMinor <= 0 ? sum.currency : context.getString(
                    R.string.compare_share, sum.currency, totals.percents[i]),
                Ui.formatAmount(context, sum.sumMinor, sum.currency),
                sum.currency.equals(totals.main) ? count : context.getString(
                    R.string.insights_currency_worth, Ui.formatAmount(context, sum.worthMinor),
                    count));
            line.showBar(sum.worthMinor, totals.range, colour);
            line.setOnOpen(() -> mScreen.open(totals.time.during(-1,
                SearchFilter.ALL.withCurrencies(Collections.singleton(sum.currency)))));
        }
    }
}
