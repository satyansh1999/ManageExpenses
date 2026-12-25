package io.github.satyanshs.kakei;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.robolectric.Shadows.shadowOf;

import android.app.Application;
import android.appwidget.AppWidgetManager;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.RemoteViews;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.GraphicsMode;

@RunWith(AndroidJUnit4.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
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

    /** Cells of the home screen are higher than wide on most phones. */
    @Test
    public void itIsACircle_howeverTheCellIs() {
        Application context = ApplicationProvider.getApplicationContext();
        View widget = new RemoteViews(context.getPackageName(), R.layout.add_widget)
            .apply(context, new FrameLayout(context));
        widget.measure(View.MeasureSpec.makeMeasureSpec(200, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(300, View.MeasureSpec.EXACTLY));
        widget.layout(0, 0, 200, 300);
        Bitmap picture = Bitmap.createBitmap(200, 300, Bitmap.Config.ARGB_8888);
        widget.draw(new Canvas(picture));
        int colour = picture.getPixel(100, 60); // near the top of the circle, above the +
        assertEquals(255, Color.alpha(colour));
        for (int[] edge : new int[][] {{3, 150}, {196, 150}, {100, 53}, {100, 246}}) {
            assertEquals(colour, picture.getPixel(edge[0], edge[1]));
        }
        for (int[] outside : new int[][] {{100, 40}, {100, 260}, {10, 60}, {190, 240}}) {
            assertEquals(0, Color.alpha(picture.getPixel(outside[0], outside[1])));
        }
        assertNotEquals("the +", colour, picture.getPixel(100, 150));
    }
}
