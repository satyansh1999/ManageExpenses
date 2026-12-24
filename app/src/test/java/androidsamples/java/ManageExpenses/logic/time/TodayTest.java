package androidsamples.java.ManageExpenses.logic.time;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.Application;
import android.content.Intent;
import android.os.Looper;

import androidx.lifecycle.Observer;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.TimeZone;

/** The date that moves on by itself. */
@RunWith(AndroidJUnit4.class)
public class TodayTest {
    private final Application mApp = ApplicationProvider.getApplicationContext();
    private final TimeZone mZone = TimeZone.getDefault();
    private final List<String> mDays = new ArrayList<>();
    private final Observer<LocalDate> mObserver = day -> mDays.add(day.toString());
    private LocalDateTime mNow = LocalDateTime.of(2026, 12, 31, 23, 59, 50);
    private final Today mToday = new Today(mApp, () -> mNow);

    @After
    public void stop() {
        mToday.removeObserver(mObserver);
        TimeZone.setDefault(mZone);
    }

    /** The clock of the phone and that of the test go on together. */
    private void pass(Duration time) {
        mNow = mNow.plus(time);
        shadowOf(Looper.getMainLooper()).idleFor(time);
    }

    private void send(String action) {
        mApp.sendBroadcast(new Intent(action));
        shadowOf(Looper.getMainLooper()).idle();
    }

    @Test
    public void midnight_isNoticed_everyDay() {
        mToday.observeForever(mObserver);
        assertEquals(List.of("2026-12-31"), mDays);
        pass(Duration.ofSeconds(9));
        assertEquals(List.of("2026-12-31"), mDays);
        pass(Duration.ofSeconds(2));
        assertEquals(List.of("2026-12-31", "2027-01-01"), mDays);
        pass(Duration.ofHours(23));
        assertEquals(2, mDays.size());
        pass(Duration.ofHours(1));
        assertEquals(List.of("2026-12-31", "2027-01-01", "2027-01-02"), mDays);
    }

    /** The clock of the phone may be a little behind the timer. */
    @Test
    public void aMomentTooEarly_itLooksAgain() {
        mToday.observeForever(mObserver);
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(11));
        assertEquals(List.of("2026-12-31"), mDays);
        mNow = LocalDateTime.of(2027, 1, 1, 0, 0);
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(11));
        assertEquals(List.of("2026-12-31", "2027-01-01"), mDays);
    }

    @Test
    public void aChangeOfDateTimeOrZone_isNoticedAtOnce() {
        mToday.observeForever(mObserver);
        mNow = LocalDateTime.of(2027, 3, 5, 12, 0);
        send(Intent.ACTION_DATE_CHANGED);
        mNow = LocalDateTime.of(2026, 5, 5, 12, 0);
        send(Intent.ACTION_TIME_CHANGED);
        mNow = LocalDateTime.of(2026, 5, 6, 1, 0);
        send(Intent.ACTION_TIMEZONE_CHANGED);
        send(Intent.ACTION_TIME_CHANGED);
        assertEquals("the same day is not said twice",
            List.of("2026-12-31", "2027-03-05", "2026-05-05", "2026-05-06"), mDays);
    }

    @Test
    public void inTheBackground_itRests_andLooksWhenSomebodyComesBack() {
        assertNull(mToday.getValue());
        int receivers = shadowOf(mApp).getRegisteredReceivers().size();
        mToday.observeForever(mObserver);
        assertEquals(receivers + 1, shadowOf(mApp).getRegisteredReceivers().size());
        mToday.removeObserver(mObserver);
        assertEquals(receivers, shadowOf(mApp).getRegisteredReceivers().size());
        pass(Duration.ofDays(3));
        assertEquals(LocalDate.of(2026, 12, 31), mToday.getValue());
        mToday.observeForever(mObserver);
        assertEquals("2027-01-03", mDays.get(mDays.size() - 1));
    }

    /** On the day that summer time ends in Paris, midnight is 25 hours after the last one. */
    @Test
    public void aDayWithSummerTime_isNotOver_tooEarlyOrTooLate() {
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/Paris"));
        for (String day : new String[] {"2026-10-25", "2026-03-29"}) {
            mNow = LocalDate.parse(day).atTime(0, 30);
            mToday.observeForever(mObserver);
            LocalDate next = mNow.toLocalDate().plusDays(1);
            Duration left = Duration.between(mNow.atZone(TimeZone.getDefault().toZoneId()),
                next.atStartOfDay(TimeZone.getDefault().toZoneId()));
            mNow = next.atStartOfDay();
            shadowOf(Looper.getMainLooper()).idleFor(left.plusSeconds(1));
            assertEquals(next, mToday.getValue());
            assertTrue(left.toHours() != 23 || day.equals("2026-03-29"));
            mToday.removeObserver(mObserver);
        }
    }
}
