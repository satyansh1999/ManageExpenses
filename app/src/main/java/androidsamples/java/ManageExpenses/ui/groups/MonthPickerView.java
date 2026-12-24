package androidsamples.java.ManageExpenses.ui.groups;

import android.content.Context;
import android.util.AttributeSet;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.button.MaterialButton;

import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.databinding.ItemMonthBinding;
import androidsamples.java.ManageExpenses.databinding.ViewMonthPickerBinding;
import androidsamples.java.ManageExpenses.logic.time.Months;

/**
 * The months of a year to choose one from, with buttons for the years before and after. The names
 * are in English, like those of the groups; see {@link Months#format}.
 */
public class MonthPickerView extends LinearLayout {
    private static final DateTimeFormatter SHORT = DateTimeFormatter.ofPattern("MMM", Locale.US);
    private static final DateTimeFormatter SPOKEN = DateTimeFormatter.ofPattern("MMMM uuuu", Locale.US);
    private static final int COLUMNS = 4;

    private final ViewMonthPickerBinding mBinding;
    private final MaterialButton[] mButtons = new MaterialButton[12];
    @Nullable private YearMonth mMonth;
    private int mYear = YearMonth.now().getYear();
    private Set<YearMonth> mTaken = Collections.emptySet();
    private Consumer<YearMonth> mOnChosen = month -> {};
    private Consumer<Integer> mOnYearShown = year -> {};

    public MonthPickerView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        setOrientation(VERTICAL);
        LayoutInflater inflater = LayoutInflater.from(context);
        mBinding = ViewMonthPickerBinding.inflate(inflater, this);
        LinearLayout row = null;
        for (int i = 0; i < mButtons.length; i++) {
            if (i % COLUMNS == 0) {
                row = new LinearLayout(context);
                mBinding.months.addView(row,
                    new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
            }
            int number = i + 1;
            mButtons[i] = ItemMonthBinding.inflate(inflater, row, true).getRoot();
            mButtons[i].setOnClickListener(v -> {
                mMonth = YearMonth.of(mYear, number);
                show(); // also when it was chosen already: the tap has switched it off
                mOnChosen.accept(mMonth);
            });
        }
        mBinding.previousYear.setOnClickListener(v -> turnTo(mYear - 1));
        mBinding.nextYear.setOnClickListener(v -> turnTo(mYear + 1));
        show();
    }

    void setOnChosen(@NonNull Consumer<YearMonth> listener) {
        mOnChosen = listener;
    }

    /** Tells which year is shown, so that the screen can come back to it after a rotation. */
    void setOnYearShown(@NonNull Consumer<Integer> listener) {
        mOnYearShown = listener;
    }

    /** Chooses a month and shows its year. */
    void setMonth(@NonNull YearMonth month) {
        mMonth = month;
        mYear = month.getYear();
        show();
    }

    void setYear(int year) {
        mYear = year;
        show();
    }

    /** These months cannot be chosen. */
    void setTaken(@NonNull Set<YearMonth> months) {
        mTaken = months;
        show();
    }

    private void turnTo(int year) {
        setYear(year);
        mOnYearShown.accept(year);
    }

    private void show() {
        mBinding.year.setText(String.valueOf(mYear));
        // The same range as Months.recognise.
        mBinding.previousYear.setEnabled(mYear > 1970);
        mBinding.nextYear.setEnabled(mYear < 2099);
        boolean anyTaken = false;
        for (int i = 0; i < mButtons.length; i++) {
            YearMonth month = YearMonth.of(mYear, i + 1);
            boolean taken = mTaken.contains(month);
            anyTaken |= taken;
            MaterialButton button = mButtons[i];
            button.setText(SHORT.format(month));
            button.setContentDescription(taken
                ? getContext().getString(R.string.month_with_group, SPOKEN.format(month))
                : SPOKEN.format(month));
            button.setEnabled(true); // a disabled button ignores setChecked
            button.setChecked(month.equals(mMonth) && !taken);
            button.setEnabled(!taken);
        }
        // Keeps its place, so that nothing jumps when the year changes.
        mBinding.takenHint.setVisibility(
            anyTaken ? View.VISIBLE : mTaken.isEmpty() ? View.GONE : View.INVISIBLE);
    }
}
