package androidsamples.java.ManageExpenses.ui.insights;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.VisibleForTesting;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.SavedStateHandle;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;

import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.logic.insights.InsightsChoice;
import androidsamples.java.ManageExpenses.logic.insights.InsightsData;
import androidsamples.java.ManageExpenses.logic.insights.InsightsLayout;
import androidsamples.java.ManageExpenses.logic.insights.InsightsSection;
import androidsamples.java.ManageExpenses.logic.insights.InsightsTime;
import androidsamples.java.ManageExpenses.logic.money.Currencies;
import androidsamples.java.ManageExpenses.logic.time.Week;
import androidsamples.java.ManageExpenses.ui.insights.cards.InsightsCards;

public class InsightsViewModel extends AndroidViewModel {
    private static final String CALENDAR_MONTH = "calendar_month";
    private static final String PLACE = "place_";
    private static final String MONTH = "month_";
    private static final String FOLLOWED = "followed_";
    private static final String LEFT_LAYOUT = "left_layout";
    private static final String LEFT_SECTION = "left_section";
    private static final String LEFT_OFFSET = "left_offset";

    private final SavedStateHandle mState;
    private final MutableLiveData<InsightsChoice> mChoice;
    private final MutableLiveData<InsightsLayout> mLayout;
    private final MutableLiveData<LocalDate> mToday = new MutableLiveData<>(LocalDate.now());
    /** Null for the current month. */
    private final MutableLiveData<YearMonth> mCalendarMonth;
    private final Map<InsightsSection, LiveData<?>> mNumbers = new EnumMap<>(InsightsSection.class);

    /** Where the numbers come from. A card gets its own from {@link #numbers}. */
    @VisibleForTesting public final InsightsData data;

    public final LiveData<InsightsChoice> choice;
    public final LiveData<InsightsLayout> layout;
    /** Whether the app has any expenses at all. */
    public final LiveData<Boolean> hasExpenses;
    /** The time that several sections share. */
    final LiveData<InsightsTime> time;

    public InsightsViewModel(@NonNull Application application, @NonNull SavedStateHandle state) {
        super(application);
        mState = state;
        mChoice = new MutableLiveData<>(InsightsChoice.load(application));
        mLayout = new MutableLiveData<>(InsightsLayout.load(application));
        String month = state.get(CALENDAR_MONTH);
        mCalendarMonth = new MutableLiveData<>(month == null ? null : YearMonth.parse(month));
        data = ExpenseRepository.getInstance().insightsData(mChoice, mCalendarMonth, mToday, mLayout,
            Week.weekend(Currencies.locale(application)));
        choice = mChoice;
        layout = mLayout;
        hasExpenses = data.hasExpenses;
        time = data.time;
    }

    /**
     * What a section shows. Always the same object, so that its last value is there at once when the
     * user comes back to the tab.
     */
    @NonNull
    public LiveData<?> numbers(@NonNull InsightsSection section) {
        return mNumbers.computeIfAbsent(section, wanted -> InsightsCards.load(wanted, data));
    }

    @NonNull
    public InsightsChoice getChoice() {
        return Objects.requireNonNull(mChoice.getValue());
    }

    @NonNull
    public InsightsLayout getLayout() {
        return Objects.requireNonNull(mLayout.getValue());
    }

    /** Changes what the sections show, and remembers it. */
    public void change(@NonNull Consumer<InsightsChoice> change) {
        InsightsChoice changed = getChoice().with(change);
        changed.save(getApplication());
        mChoice.setValue(changed);
    }

    /** Reads the settings again, which another screen or a restored backup may have changed. */
    public void reload() {
        InsightsChoice storedChoice = InsightsChoice.load(getApplication());
        if (!storedChoice.equals(mChoice.getValue())) mChoice.setValue(storedChoice);
        InsightsLayout storedLayout = InsightsLayout.load(getApplication());
        if (!storedLayout.equals(mLayout.getValue())) mLayout.setValue(storedLayout);
    }

    /** Works everything out again if the day has changed, because "this month" may be another. */
    void refresh() {
        LocalDate today = LocalDate.now();
        if (!today.equals(mToday.getValue())) mToday.setValue(today);
    }

    /**
     * Small things that have to outlive the view, such as whether a long list is open.
     *
     * @param name its own for each thing
     * @return 0 if it was never set
     */
    public int getPlace(@NonNull String name) {
        Integer place = mState.get(PLACE + name);
        return place == null ? 0 : place;
    }

    public void setPlace(@NonNull String name, int place) {
        mState.set(PLACE + name, place);
    }

    /** The month that is selected in the chart of a section, or null for none. */
    @Nullable
    public YearMonth getMonth(@NonNull InsightsSection section) {
        String month = mState.get(MONTH + section.key);
        return month == null ? null : YearMonth.parse(month);
    }

    /** The part that is followed in the chart of a section, by its key there, or null for none. */
    @Nullable
    public String getFollowed(@NonNull InsightsSection section) {
        return mState.get(FOLLOWED + section.key);
    }

    /** Lets both outlive the view, which goes when the expenses of the month are opened. */
    public void keepChosen(@NonNull InsightsSection section, @Nullable YearMonth month,
                           @Nullable String followed) {
        mState.set(MONTH + section.key, month == null ? null : month.toString());
        mState.set(FOLLOWED + section.key, followed);
    }

    // Where the user was when the tab was left, in case the sections are in another order later

    /**
     * @param section the one at the top of the screen; null at the top of the tab
     * @param offset how far it was scrolled out of the screen
     */
    void setLeftAt(@Nullable InsightsSection section, int offset) {
        mState.set(LEFT_LAYOUT, getLayout().write());
        mState.set(LEFT_SECTION, section == null ? null : section.key);
        mState.set(LEFT_OFFSET, offset);
    }

    /** Whether the user has customised the tab since then. */
    boolean isArrangedAnew() {
        String layout = mState.get(LEFT_LAYOUT);
        return layout != null && !layout.equals(getLayout().write());
    }

    /** @return null if it was at the top of the tab, or if the section is hidden now */
    @Nullable
    InsightsSection getLeftSection() {
        InsightsSection section = InsightsSection.of(mState.get(LEFT_SECTION));
        return getLayout().shown().contains(section) ? section : null;
    }

    int getLeftOffset() {
        Integer offset = mState.get(LEFT_OFFSET);
        return offset == null ? 0 : offset;
    }

    void forgetLeft() {
        mState.set(LEFT_LAYOUT, null);
    }

    /** What the calendar shows, or will as soon as it has the numbers. Null for the current month. */
    @Nullable
    public YearMonth getCalendarMonth() {
        return mCalendarMonth.getValue();
    }

    /** @param month null for the current one */
    public void setCalendarMonth(@Nullable YearMonth month) {
        mState.set(CALENDAR_MONTH, month == null ? null : month.toString());
        mCalendarMonth.setValue(month);
    }
}
