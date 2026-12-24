package androidsamples.java.ManageExpenses;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.SavedStateHandle;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Objects;
import java.util.function.Consumer;

public class InsightsViewModel extends AndroidViewModel {
    private static final String CALENDAR_MONTH = "calendar_month";
    private static final String PLACE = "place_";

    private final SavedStateHandle mState;
    private final MutableLiveData<InsightsChoice> mChoice;
    /** Null for the current month. */
    private final MutableLiveData<YearMonth> mCalendarMonth;

    final LiveData<Insights> insights;

    public InsightsViewModel(@NonNull Application application, @NonNull SavedStateHandle state) {
        super(application);
        mState = state;
        mChoice = new MutableLiveData<>(InsightsChoice.load(application));
        String month = state.get(CALENDAR_MONTH);
        mCalendarMonth = new MutableLiveData<>(month == null ? null : YearMonth.parse(month));
        insights = ExpenseRepository.getInstance().getInsights(mChoice, mCalendarMonth,
            Week.weekend(application.getResources().getConfiguration().getLocales().get(0)));
    }

    @NonNull
    InsightsChoice getChoice() {
        return Objects.requireNonNull(mChoice.getValue());
    }

    /** Changes what the charts show, and remembers it. */
    void change(@NonNull Consumer<InsightsChoice> change) {
        InsightsChoice choice = getChoice().with(change);
        choice.save(getApplication());
        mChoice.setValue(choice);
    }

    /** Works everything out again if the day has changed, because "this month" may be another. */
    void refresh() {
        Insights shown = insights.getValue();
        if (shown != null && !shown.today.equals(LocalDate.now())) {
            mChoice.setValue(getChoice());
        }
    }

    /** @return the month that is chosen in a chart, counted from 1, or 0 for none */
    int getPlace(@NonNull String chart) {
        Integer place = mState.get(PLACE + chart);
        return place == null ? 0 : place;
    }

    void setPlace(@NonNull String chart, int place) {
        mState.set(PLACE + chart, place);
    }

    /** @param month null for the current one */
    void setCalendarMonth(@Nullable YearMonth month) {
        mState.set(CALENDAR_MONTH, month == null ? null : month.toString());
        mCalendarMonth.setValue(month);
    }
}
