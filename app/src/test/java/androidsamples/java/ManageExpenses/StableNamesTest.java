package androidsamples.java.ManageExpenses;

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
        assertEquals("androidsamples.java.ManageExpenses.MainActivity",
            MainActivity.class.getName());
        assertEquals("androidsamples.java.ManageExpenses.QuickAddActivity",
            QuickAddActivity.class.getName());
        assertEquals("androidsamples.java.ManageExpenses.MonthWidget",
            MonthWidget.class.getName());
        assertEquals("androidsamples.java.ManageExpenses.Upkeep$UpkeepWorker",
            Upkeep.UpkeepWorker.class.getName());
    }
}
