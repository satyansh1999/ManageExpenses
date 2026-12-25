package io.github.satyanshs.kakei;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/**
 * Android remembers these names outside the app: for the icon on the first screen of the phone, for
 * widgets and shortcuts that are placed there, and for the background work. If one of them changes,
 * an update removes the icon or the widget, or stops the work. So these classes cannot be moved.
 */
public class StableNamesTest {
    @Test
    public void namesThatAndroidRemembers_neverChange() {
        assertEquals("io.github.satyanshs.kakei.MainActivity",
            MainActivity.class.getName());
        assertEquals("io.github.satyanshs.kakei.QuickAddActivity",
            QuickAddActivity.class.getName());
        assertEquals("io.github.satyanshs.kakei.AddWidget",
            AddWidget.class.getName());
        assertEquals("io.github.satyanshs.kakei.Upkeep$UpkeepWorker",
            Upkeep.UpkeepWorker.class.getName());
    }
}
