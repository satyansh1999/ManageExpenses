package androidsamples.java.ManageExpenses.ui.common;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.view.HapticFeedbackConstants;
import android.view.View;
import android.widget.TextView;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.time.LocalDateTime;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.testing.Taps;

/** What comes gently does so once, and is there in full from then on. */
@RunWith(AndroidJUnit4.class)
public class EntrancesTest {
    @Rule public final Screens screens = new Screens();

    private MainActivity mActivity;

    @Test
    public void emptyScreen_comesOnce_andLeadsOn() {
        mActivity = Screens.open();
        Screens.watchFrames();
        openTab(R.id.nav_compare);
        Screens.waitUntil(() -> view(R.id.empty).isShown());
        Screens.pass(32);
        assertTrue(view(R.id.empty_title).getAlpha() < 1);
        Screens.pass(500);
        assertThere();

        openTab(R.id.nav_groups);
        Screens.pass(500);
        openTab(R.id.nav_compare);
        Screens.waitUntil(() -> view(R.id.empty).isShown());
        Screens.pass(32);
        assertThere();
        Taps.find(view(R.id.empty), mActivity.getString(R.string.empty_open_groups)).performClick();
        assertEquals(R.id.groups,
            Screens.navigation(mActivity).getCurrentDestination().getId());
    }

    @Test
    public void withoutAnimations_anEmptyScreenIsThereAtOnce() {
        mActivity = Screens.open();
        Screens.setAnimations(false);
        Screens.watchFrames();
        openTab(R.id.nav_compare);
        Screens.waitUntil(() -> view(R.id.empty).isShown());
        Screens.pass(16);
        assertThere();
    }

    @Test
    public void aList_fadesInOnce() {
        Screens.addExpense(
            Screens.addGroup("Goa trip"), "Lunch", LocalDateTime.of(2026, 3, 1, 12, 0), 1_250);
        mActivity = Screens.open();
        Screens.watchFrames();
        assertTrue(leastAlphaOfTheListOf("Goa trip") < 1);
        mActivity.getOnBackPressedDispatcher().onBackPressed();
        Screens.pass(500);
        assertEquals(1, leastAlphaOfTheListOf("Goa trip"), 0);
    }

    @Test
    public void aTick_isAddedToWhatIsDone_andThePhoneVibrates() {
        for (boolean animations : new boolean[] {true, false}) {
            Screens.setAnimations(animations);
            mActivity = Screens.open();
            Ui.showDone(mActivity, "Backup saved");
            TextView[] text = new TextView[1];
            Screens.waitUntil(() -> {
                text[0] = mActivity.findViewById(com.google.android.material.R.id.snackbar_text);
                return text[0] != null && shadowOf(text[0]).lastHapticFeedbackPerformed()
                    == HapticFeedbackConstants.CONFIRM;
            });
            assertNotNull(text[0].getCompoundDrawablesRelative()[0]);
            Screens.close();
        }
    }

    @Test
    public void aCard_givesWayUnderTheFinger_andComesBack() {
        Screens.addGroup("Goa trip");
        mActivity = Screens.open();
        View card = Taps.rowIn(mActivity.getWindow().getDecorView(), R.id.list, "Goa trip");
        Screens.watchFrames();
        card.setPressed(true);
        Screens.pass(128);
        assertEquals(0.98f, card.getScaleX(), 0.001f);
        card.setPressed(false);
        Screens.pass(300);
        assertEquals(1, card.getScaleX(), 0);
    }

    // Helpers

    private float leastAlphaOfTheListOf(String group) {
        Taps.rowIn(mActivity.getWindow().getDecorView(), R.id.list, group).performClick();
        float least = 1;
        for (int i = 0; i < 40; i++) {
            Screens.waitUntil(() -> true); // lets the database answer
            Screens.pass(16);
            View list = Screens.screen(mActivity).requireView().findViewById(R.id.list);
            least = Math.min(least, list.getAlpha());
        }
        assertEquals("in the end", 1,
            Screens.screen(mActivity).requireView().findViewById(R.id.list).getAlpha(), 0);
        return least;
    }

    private void assertThere() {
        for (int part : new int[] {R.id.empty_icon, R.id.empty_title, R.id.empty_hint,
            R.id.empty_buttons}) {
            assertEquals(1, view(part).getAlpha(), 0);
            assertEquals(1, view(part).getScaleX(), 0);
            assertEquals(0, view(part).getTranslationY(), 0);
        }
    }

    private void openTab(int tab) {
        mActivity.findViewById(tab).performClick();
    }

    private View view(int id) {
        return Screens.screen(mActivity).requireView().findViewById(id);
    }
}
