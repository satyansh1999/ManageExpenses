package io.github.satyanshs.kakei;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;

import androidx.annotation.NonNull;

/**
 * The widget: a + that opens {@link QuickAddActivity}. It shows nothing of the user, so it is the same
 * with and without the app lock, and never has to follow the data.
 */
public class AddWidget extends AppWidgetProvider {
    @Override
    public void onUpdate(@NonNull Context context, @NonNull AppWidgetManager manager,
                         @NonNull int[] ids) {
        Intent add = new Intent(context, QuickAddActivity.class)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.add_widget);
        views.setOnClickPendingIntent(android.R.id.background, PendingIntent.getActivity(context, 0,
            add, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
        manager.updateAppWidget(ids, views);
    }
}
