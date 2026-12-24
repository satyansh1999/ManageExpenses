package androidsamples.java.ManageExpenses.logic.insights;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.time.YearMonth;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * What is chosen in a chart by month. Pure Java. These are its rules:
 * <ul>
 * <li>A tap selects a month. A second tap on it takes that back, a tap on another selects that one.
 * <li>The arrow keys and a screen reader select as well, one month after the other.
 * <li>A finger that moves across reads the months and selects none. When it goes up, the month that
 *     was selected before is there again, or the total.
 * <li>One part can be followed, with or without a selected month. To follow it again ends that.
 * <li>A selection belongs to its month and not to a place, following to its part. When the time or
 *     the way to show it changes, both stay if they are still there. If not, they are gone, and do
 *     not come back with the old time.
 * <li>The screen tells about what is {@link #shown}. What it opens, and what it remembers when it is
 *     made anew, is what is {@link #selected}.
 * </ul>
 * Places count from 1, and 0 is none of them: the total.
 */
public final class MonthChoice {
    private List<YearMonth> mMonths = Collections.emptyList();
    private List<String> mParts = Collections.emptyList();
    @Nullable private YearMonth mSelected;
    private int mBelowFinger;
    @Nullable private String mFollowed;

    /** As it was before the screen was made anew. The first {@link #setMonths} checks it. */
    public void restore(@Nullable YearMonth selected, @Nullable String followed) {
        mSelected = selected;
        mFollowed = followed;
    }

    /** @param parts the keys of those that can be followed; a single one cannot */
    public void setMonths(@NonNull List<YearMonth> months, @NonNull List<String> parts) {
        if (!months.equals(mMonths)) mBelowFinger = 0; // it may be on another one now
        mMonths = months;
        mParts = parts;
        if (!months.contains(mSelected)) mSelected = null;
        if (!canFollow(mFollowed)) mFollowed = null;
    }

    /** The place that the texts are about. */
    public int shown() {
        return mBelowFinger > 0 ? mBelowFinger : selected();
    }

    public boolean isBeingRead() {
        return mBelowFinger > 0;
    }

    public int selected() {
        return mSelected == null ? 0 : mMonths.indexOf(mSelected) + 1;
    }

    @Nullable
    public YearMonth selectedMonth() {
        return mSelected;
    }

    public void select(int place) {
        mBelowFinger = 0;
        mSelected = place < 1 || place > mMonths.size() ? null : mMonths.get(place - 1);
    }

    public void tap(int place) {
        select(place == selected() ? 0 : place);
    }

    /** The finger has moved to a place. */
    public void read(int place) {
        mBelowFinger = Math.max(0, Math.min(mMonths.size(), place));
    }

    /** The finger has gone up after moving. */
    public void letGo() {
        mBelowFinger = 0;
    }

    /** The key of the part that is followed. */
    @Nullable
    public String followed() {
        return mFollowed;
    }

    public void follow(@NonNull String part) {
        mFollowed = canFollow(part) && !Objects.equals(part, mFollowed) ? part : null;
    }

    private boolean canFollow(@Nullable String part) {
        return mParts.size() > 1 && mParts.contains(part);
    }
}
