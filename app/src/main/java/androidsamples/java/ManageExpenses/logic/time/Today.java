package androidsamples.java.ManageExpenses.logic.time;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.LiveData;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.function.Supplier;

/**
 * The date of today, so that what depends on it moves on by itself while a screen is open. As long
 * as somebody observes it, it looks at the clock after midnight, and when the user changes the date,
 * the time or the time zone; and always when somebody starts to, such as after a night in the
 * background.
 */
public final class Today extends LiveData<LocalDate> {
    /** How long after midnight to look, so that it is not a moment too early. */
    private static final long LATER = 500;

    private final Context mContext;
    private final Supplier<LocalDateTime> mClock;
    private final Handler mMainThread = new Handler(Looper.getMainLooper());
    private final Runnable mLook = this::look;
    private final BroadcastReceiver mOnClockChanged = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            look();
        }
    };

    public Today(@NonNull Context context, @NonNull Supplier<LocalDateTime> clock) {
        mContext = context;
        mClock = clock;
    }

    @Override
    protected void onActive() {
        IntentFilter changes = new IntentFilter(Intent.ACTION_DATE_CHANGED);
        changes.addAction(Intent.ACTION_TIME_CHANGED);
        changes.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        ContextCompat.registerReceiver(
            mContext, mOnClockChanged, changes, ContextCompat.RECEIVER_NOT_EXPORTED);
        look();
    }

    @Override
    protected void onInactive() {
        mContext.unregisterReceiver(mOnClockChanged);
        mMainThread.removeCallbacks(mLook);
    }

    private void look() {
        LocalDateTime now = mClock.get();
        LocalDate today = now.toLocalDate();
        // With the zone, because the day on which summer time starts or ends is not 24 hours long.
        ZoneId zone = ZoneId.systemDefault();
        long left = Duration.between(
            now.atZone(zone), today.plusDays(1).atStartOfDay(zone)).toMillis();
        mMainThread.removeCallbacks(mLook);
        mMainThread.postDelayed(mLook, Math.max(0, left) + LATER);
        if (!today.equals(getValue())) setValue(today);
    }
}
