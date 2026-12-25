package io.github.satyanshs.kakei;

import static org.junit.Assert.assertEquals;
import static org.robolectric.Shadows.shadowOf;

import android.app.Application;
import android.appwidget.AppWidgetManager;
import android.content.Intent;
import android.view.View;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class AddWidgetTest {
    @Test
    public void aTapAnywhere_opensOnlyQuickAdd() {
        Application context = ApplicationProvider.getApplicationContext();
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        int id = shadowOf(manager).createWidget(AddWidget.class, R.layout.add_widget);
        View widget = shadowOf(manager).getViewFor(id);
        View button = widget.findViewById(android.R.id.background);
        assertEquals("New expense", button.getContentDescription());
        button.performClick();
        Intent intent = shadowOf(context).getNextStartedActivity();
        assertEquals(QuickAddActivity.class.getName(), intent.getComponent().getClassName());
    }
}
