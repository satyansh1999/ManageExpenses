package kakei.expenses;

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
        assertEquals("kakei.expenses.MainActivity",
            MainActivity.class.getName());
        assertEquals("kakei.expenses.QuickAddActivity",
            QuickAddActivity.class.getName());
        assertEquals("kakei.expenses.AddWidget",
            AddWidget.class.getName());
        assertEquals("kakei.expenses.Upkeep$UpkeepWorker",
            Upkeep.UpkeepWorker.class.getName());
    }
}
