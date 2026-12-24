package androidsamples.java.ManageExpenses;

import android.app.AlarmManager;
import android.app.Application;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.res.Resources;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.icu.text.CompactDecimalFormat;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.View;
import android.widget.RemoteViews;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.VisibleForTesting;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.function.Supplier;

import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.lock.AppLock;
import androidsamples.java.ManageExpenses.logic.money.AppCurrency;
import androidsamples.java.ManageExpenses.logic.money.Currencies;
import androidsamples.java.ManageExpenses.logic.time.Months;
import androidsamples.java.ManageExpenses.ui.common.Ui;

/**
 * The widget with the total of this month and a button to add an expense. While the app lock is on
 * it shows no amount.
 *
 * <p>It is updated whenever something may have changed what it shows: the data and the lock (see
 * {@link #init}), and by broadcast the day, the time, the time zone, the language and its size.
 */
public class MonthWidget extends AppWidgetProvider {
    @VisibleForTesting
    static final String ACTION_NEW_DAY = "androidsamples.java.ManageExpenses.NEW_DAY";

    private static final float LABEL_SP = 12;
    private static final float MAX_AMOUNT_SP = 24;
    /** Smaller than this it could not be read. Whatever the font size: the widget cannot grow. */
    private static final float MIN_AMOUNT_DP = 12;
    /** Launchers may use another font or a little less room than they say. */
    private static final float SAFETY = 0.92f;
    /** The smallest size in month_widget_info.xml, for launchers that do not tell the real one. */
    private static final int MIN_WIDTH_DP = 110;
    private static final int MIN_HEIGHT_DP = 40;

    @VisibleForTesting
    static Supplier<LocalDateTime> sClock = LocalDateTime::now;

    /** Call once, when the app starts, after the repository and {@link AppLock}. */
    static void init(@NonNull Application app) {
        // Also emits at once, in case the app was closed right after the lock was turned on.
        AppLock.enabled().observeForever(enabled -> update(app, () -> {}));
        ExpenseRepository.getInstance().onTotalsChanged(() -> update(app, () -> {}));
    }

    @Override
    public void onReceive(@NonNull Context context, @NonNull Intent intent) {
        super.onReceive(context, intent); // calls the methods below
        String action = intent.getAction();
        if (ACTION_NEW_DAY.equals(action) || Intent.ACTION_TIME_CHANGED.equals(action)
            || Intent.ACTION_TIMEZONE_CHANGED.equals(action)
            || Intent.ACTION_LOCALE_CHANGED.equals(action)) {
            updateBeforeEnd(context);
        }
    }

    @Override
    public void onUpdate(@NonNull Context context, @NonNull AppWidgetManager manager,
                         @NonNull int[] ids) {
        updateBeforeEnd(context);
    }

    @Override
    public void onAppWidgetOptionsChanged(@NonNull Context context,
                                          @NonNull AppWidgetManager manager, int id,
                                          @NonNull Bundle options) {
        updateBeforeEnd(context);
    }

    @Override
    public void onDisabled(@NonNull Context context) {
        alarms(context).cancel(newDay(context));
    }

    /** Keeps the process alive until the database has answered. */
    private void updateBeforeEnd(Context context) {
        PendingResult result = goAsync();
        update(context.getApplicationContext(), () -> {
            if (result != null) result.finish();
        });
    }

    private static void update(Context context, Runnable whenDone) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        // Null on devices without widgets.
        int[] ids = manager == null ? new int[0]
            : manager.getAppWidgetIds(new ComponentName(context, MonthWidget.class));
        if (ids.length == 0) {
            whenDone.run();
            return;
        }
        LocalDateTime now = sClock.get();
        YearMonth month = YearMonth.from(now);
        wakeUpTomorrow(context, now);
        if (AppLock.isEnabled()) {
            show(context, manager, ids, month, null);
            whenDone.run();
            return;
        }
        ExpenseRepository repository = ExpenseRepository.getInstance();
        repository.loadMonthTotal(month, new ExpenseRepository.Callback<>() {
            @Override
            public void onResult(Long total) {
                // The lock may have been turned on in the meantime.
                show(context, manager, ids, month, AppLock.isEnabled() ? null : total);
                whenDone.run();
            }

            @Override
            public void onError(@NonNull Exception error) {
                repository.failureShown(); // about nothing that the user has done
                whenDone.run();
            }
        });
    }

    // The next day

    private static void wakeUpTomorrow(Context context, LocalDateTime now) {
        long midnight = now.toLocalDate().plusDays(1).atStartOfDay(ZoneId.systemDefault())
            .toInstant().toEpochMilli();
        // Without waking up the phone: nobody sees the widget while the screen is off.
        alarms(context).setWindow(
            AlarmManager.RTC, midnight, AlarmManager.INTERVAL_FIFTEEN_MINUTES, newDay(context));
    }

    private static AlarmManager alarms(Context context) {
        return context.getSystemService(AlarmManager.class);
    }

    private static PendingIntent newDay(Context context) {
        return PendingIntent.getBroadcast(context, 0,
            new Intent(context, MonthWidget.class).setAction(ACTION_NEW_DAY),
            PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    // What it shows

    /** @param total null to show no amount */
    private static void show(Context context, AppWidgetManager manager, int[] ids, YearMonth month,
                             @Nullable Long total) {
        for (int id : ids) {
            Bundle options = manager.getAppWidgetOptions(id);
            RemoteViews landscape = views(context, month, total,
                options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH),
                options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT));
            RemoteViews portrait = views(context, month, total,
                options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH),
                options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT));
            manager.updateAppWidget(id, new RemoteViews(landscape, portrait));
        }
    }

    /** @param widthDp the size of the widget; 0 if the launcher does not tell */
    @NonNull
    @VisibleForTesting
    static RemoteViews views(@NonNull Context context, @NonNull YearMonth month,
                             @Nullable Long total, int widthDp, int heightDp) {
        Resources resources = context.getResources();
        float dp = resources.getDisplayMetrics().density;
        float width = SAFETY * ((widthDp > 0 ? widthDp : MIN_WIDTH_DP) * dp
            - resources.getDimension(R.dimen.widget_padding_side)
            - resources.getDimension(R.dimen.widget_button));
        float height = SAFETY * ((heightDp > 0 ? heightDp : MIN_HEIGHT_DP) * dp
            - 2 * resources.getDimension(R.dimen.widget_padding_top));

        String label = Months.format(month);
        String full = total == null
            ? context.getString(R.string.widget_hidden) : Ui.formatAmount(context, total);
        String text = full;
        Paint paint = new Paint();
        paint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        float smallest = MIN_AMOUNT_DP * dp;
        paint.setTextSize(smallest);
        if (paint.measureText(full) > width) {
            // Better "1.2M" than an amount whose end is missing.
            text = total == null ? context.getString(R.string.widget_hidden_short)
                : formatShort(context, total);
        }
        float labelHeight = lineHeight(paint, sp(resources, LABEL_SP));
        boolean showLabel = labelHeight + lineHeight(paint, smallest) <= height;
        if (showLabel) height -= labelHeight;
        float size = sp(resources, MAX_AMOUNT_SP);
        paint.setTextSize(size);
        size *= Math.min(1, Math.min(
            width / paint.measureText(text), height / lineHeight(paint, size)));

        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.month_widget);
        views.setTextViewText(R.id.widget_month, label);
        views.setViewVisibility(R.id.widget_month, showLabel ? View.VISIBLE : View.GONE);
        views.setTextViewText(R.id.widget_amount, text);
        views.setTextViewTextSize(
            R.id.widget_amount, TypedValue.COMPLEX_UNIT_PX, Math.max(size, smallest));
        // Read as one, with the whole amount, whatever there is room for.
        views.setContentDescription(R.id.widget_texts, total == null ? label + ", " + full
            : context.getString(R.string.widget_total, label, full));
        views.setOnClickPendingIntent(android.R.id.background, activity(context,
            new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                .setClass(context, MainActivity.class)));
        views.setOnClickPendingIntent(R.id.widget_add,
            activity(context, new Intent(context, QuickAddActivity.class)));
        return views;
    }

    private static String formatShort(Context context, long total) {
        return Currencies.symbol(context, AppCurrency.get(context)) + CompactDecimalFormat.getInstance(
            Currencies.locale(context), CompactDecimalFormat.CompactStyle.SHORT)
            .format(BigDecimal.valueOf(total, 2));
    }

    private static float sp(Resources resources, float size) {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_SP, size, resources.getDisplayMetrics());
    }

    private static float lineHeight(Paint paint, float size) {
        paint.setTextSize(size);
        Paint.FontMetrics metrics = paint.getFontMetrics();
        return metrics.descent - metrics.ascent;
    }

    private static PendingIntent activity(Context context, Intent intent) {
        return PendingIntent.getActivity(context, 0, intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }
}
