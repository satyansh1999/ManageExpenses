package androidsamples.java.ManageExpenses.ui.rows;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.google.android.material.textfield.TextInputLayout;

import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.GraphicsMode;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.databinding.ViewSplitBandBinding;
import androidsamples.java.ManageExpenses.logic.money.SplitBill;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.testing.Taps;
import androidsamples.java.ManageExpenses.ui.editor.CurrencyChoice;
import androidsamples.java.ManageExpenses.ui.motion.Motion;
import androidsamples.java.ManageExpenses.ui.theme.ColourTheme;
import androidsamples.java.ManageExpenses.ui.theme.ThemePrefs;

/** The band with the total and what is left, and the sheet that changes the total. */
@RunWith(AndroidJUnit4.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class SplitBandTest {
    @Rule public final Screens screens = new Screens();

    private MainActivity mActivity;
    private ViewSplitBandBinding mBinding;
    private SplitBand mBand;
    private int mTotals;
    private int mRests;
    private int mHeard;

    // The band

    @Test
    public void itSaysWhatIsLeft_withoutASign() {
        open(false);
        show(1_200_00, 0, "1050");
        assertLeft("₹150.00 left", "Take the rest, ₹150.00 left", true);
        assertEquals("₹1,200.00", mBinding.billTotal.getText().toString());
        show(-500_00, 0, "-300", "-150");
        assertLeft("₹50.00 left", "Take the rest, ₹50.00 left", true);
        show(500_00, 1, "300", "250");
        assertLeft("₹50.00 too much", "Take the rest, ₹50.00 too much assigned", true);
        show(500_00, 0, "300", "200");
        assertLeft("All assigned", "All assigned", false);
        show(500_00, -1, "300");
        assertLeft("₹200.00 left", "₹200.00 left to assign", false);
    }

    @Test
    public void theMarks_areNotOnlyColours() {
        open(false);
        show(500_00, 0, "300");
        assertNull(mBinding.left.getCompoundDrawablesRelative()[0]);
        show(500_00, 0, "500");
        assertTrue(mBinding.left.getCompoundDrawablesRelative()[0] != null);
        show(500_00, 0, "600");
        assertTrue(mBinding.left.getCompoundDrawablesRelative()[0] != null);
    }

    @Test
    public void onlyWhatCanBeTapped_isAButton() {
        open(false);
        show(500_00, 0, "300");
        mBinding.leftPart.performClick();
        assertEquals(1, mRests);
        show(500_00, 0, "500");
        mBinding.leftPart.performClick();
        assertEquals("nothing is left", 1, mRests);
        assertFalse(mBinding.totalPart.isClickable());
        assertEquals(View.GONE, mBinding.totalEdit.getVisibility());
        open(true);
        show(500_00, 0, "300");
        mBinding.totalPart.performClick();
        assertEquals(1, mTotals);
        assertEquals(View.VISIBLE, mBinding.totalEdit.getVisibility());
        mBand.setEnabled(false);
        assertFalse(mBinding.leftPart.isEnabled());
        assertFalse(mBinding.totalPart.isEnabled());
    }

    @Test
    public void withoutATotal_nothingIsSaidAboutWhatIsLeft() {
        open(true);
        show(0, 0, "");
        assertEquals(View.GONE, mBinding.leftPart.getVisibility());
        show(500_00, 0, "");
        assertEquals(View.VISIBLE, mBinding.leftPart.getVisibility());
    }

    /** ALL-1: once the user has stopped typing, and only if it changed. */
    @Test
    public void whatIsLeft_isAnnounced_butNotAfterEveryKey() {
        open(false);
        AccessibilityManager manager = mActivity.getSystemService(AccessibilityManager.class);
        shadowOf(manager).setEnabled(true);
        show(500_00, 0, "500");
        wait(SplitBand.QUIET_MILLIS);
        assertEquals("nothing has changed yet", List.of(), announced(manager));
        show(500_00, 0, "3");
        wait(SplitBand.QUIET_MILLIS / 2);
        show(500_00, 0, "30");
        wait(SplitBand.QUIET_MILLIS / 2);
        show(500_00, 0, "300");
        wait(SplitBand.QUIET_MILLIS);
        assertEquals(List.of("₹200.00 left to assign"), announced(manager));
        show(500_00, 0, "3000");
        show(500_00, 0, "300");
        wait(SplitBand.QUIET_MILLIS);
        assertEquals(List.of(), announced(manager));
    }

    /** Not while the amount is typed, and not again: it is no reward for every correction. */
    @Test
    public void whenAllIsAssigned_theBandNodsOnce() {
        open(false);
        show(50_00, 0, "50");
        Screens.watchFrames();
        assertEquals("from the start", 1, bounce(), 0);
        show(50_00, 0, "5");
        show(50_00, 0, "50");
        show(50_00, 0, "500");
        assertEquals("only on the way to another amount", 1, bounce(), 0);
        show(50_00, 0, "50");
        assertEquals("All assigned", mBinding.left.getText().toString());
        assertTrue(bounce() < 1);
        Screens.pass(Motion.CHANGE + 50);
        assertEquals(1, mBinding.left.getScaleX(), 0);
        show(50_00, 0, "5");
        show(50_00, 0, "50");
        assertEquals("the second time", 1, bounce(), 0);
    }

    /** How small the text is shortly after the user has stopped typing. */
    private float bounce() {
        float smallest = 1;
        for (int i = 0; i < SplitBand.SETTLED_MILLIS + 60; i += 15) {
            Screens.pass(15);
            smallest = Math.min(smallest, mBinding.left.getScaleX());
        }
        return smallest;
    }

    @Test
    public void pictures() {
        for (float font : new float[] {1, 2}) {
            for (ThemePrefs.Mode mode : ThemePrefs.Mode.values()) {
                if (mode != ThemePrefs.Mode.LIGHT && mode != ThemePrefs.Mode.DARK) continue;
                Screens.close();
                RuntimeEnvironment.setFontScale(font);
                Screens.use(ColourTheme.NAVY, mode);
                mActivity = Screens.open();
                LinearLayout all = new LinearLayout(mActivity);
                all.setOrientation(LinearLayout.VERTICAL);
                picture(all, "INR", null, 1_200_00, 0, "1050");
                picture(all, "INR", null, 1_200_00, 0, "1200");
                picture(all, "INR", null, 1_200_00, 1, "1000", "250");
                picture(all, "USD", "84.5", 123_456_789_00L, 0, "1050");
                picture(all, "INR", null, 0, 0, "");
                Screens.picture(all, 360, "split_band" + (font == 2 ? "_large" : "")
                    + (mode == ThemePrefs.Mode.DARK ? "_dark" : ""));
                for (int i = 0; i < all.getChildCount(); i++) assertFits(all.getChildAt(i));
            }
        }
    }

    private void picture(LinearLayout all, String currency, @Nullable String rate, long total,
                         int open, String... amounts) {
        ViewSplitBandBinding binding =
            ViewSplitBandBinding.inflate(mActivity.getLayoutInflater(), all, true);
        ((ViewGroup.MarginLayoutParams) binding.getRoot().getLayoutParams()).bottomMargin = 16;
        SplitBill bill = new SplitBill(total, Arrays.asList(amounts));
        new SplitBand(binding, rate == null ? null : () -> {}, () -> {})
            .show(total, currency, rate, bill, bill.restFor(open) != null);
    }

    /** The whole of the amounts can be read, and both parts can be hit. */
    private static void assertFits(View band) {
        float dp = band.getResources().getDisplayMetrics().density;
        for (int id : new int[] {R.id.bill_total, R.id.left}) {
            TextView text = band.findViewById(id);
            if (!text.isShown() && text.getWidth() == 0) continue;
            assertTrue(text.getText().toString(), text.getLayout().getHeight() <= text.getHeight());
        }
        View left = band.findViewById(R.id.left_part);
        if (left.getVisibility() == View.VISIBLE) assertTrue(left.getHeight() >= 48 * dp);
        assertTrue(band.findViewById(R.id.total_part).getHeight() >= 48 * dp);
        assertTrue(band.getHeight() >= 64 * dp);
    }

    @Test
    public void compact_leavesOnlyWhatIsLeft() {
        RuntimeEnvironment.setFontScale(2);
        open(false);
        show(1_200_00, 0, "1050");
        Screens.picture(mBinding.getRoot(), 360, "split_band_whole");
        int whole = mBinding.getRoot().getHeight();
        mBand.setCompact(true);
        Screens.picture(mBinding.getRoot(), 360, "split_band_compact");
        assertTrue(mBinding.getRoot().getHeight() < whole);
        assertEquals(0, mBinding.totalPart.getHeight());
        assertTrue(mBinding.leftPart.getHeight() > 0);
    }

    // The sheet

    @Test
    public void theSheet_checksWhatIsTyped_andGivesItBack() {
        Await.<Boolean>result(d -> ExpenseRepository.getInstance().saveRate("USD", "84.5", d));
        mActivity = Screens.open();
        List<String> saved = new ArrayList<>();
        listen(saved);
        BillSheet.show(Screens.screen(mActivity), "", "", new CurrencyChoice(null));
        BillSheet.show(Screens.screen(mActivity), "", "", new CurrencyChoice(null));
        assertEquals("a double tap", 1,
            Screens.screen(mActivity).getChildFragmentManager().getFragments().size());
        Screens.picture(mActivity, "bill_sheet");
        view(R.id.save).performClick();
        assertEquals("Enter an amount", error(R.id.amount_layout));
        type(R.id.amount, "8-8");
        view(R.id.save).performClick();
        assertEquals("Enter an amount other than zero", error(R.id.amount_layout));
        type(R.id.amount, "100+20");
        assertEquals("= ₹120.00", helper(R.id.amount_layout));

        view(com.google.android.material.R.id.text_input_start_icon).performClick();
        Taps.pick(Taps.dialogOf(Screens.screen(mActivity)), "US Dollar");
        Screens.waitUntil(() -> view(R.id.rate_layout).isShown());
        assertEquals("84.5", text(R.id.rate));
        type(R.id.rate, "0");
        view(R.id.save).performClick();
        assertTrue(error(R.id.rate_layout) != null);
        type(R.id.rate, "85");
        mActivity = Screens.recreate();
        listen(saved);
        mActivity = Screens.restart();
        listen(saved);
        assertEquals("85", text(R.id.rate));
        assertEquals("= $120.00", helper(R.id.amount_layout));
        Screens.picture(mActivity, "bill_sheet_dollars");
        assertEquals(List.of(), saved);
        view(R.id.save).performClick();
        assertFalse(Taps.hasDialog(Screens.screen(mActivity)));
        assertEquals(List.of("100+20 85 USD true"), saved);
    }

    @Test
    public void theSheet_startsWithTheOldTotal_andCancelChangesNothing() {
        mActivity = Screens.open();
        List<String> saved = new ArrayList<>();
        listen(saved);
        BillSheet.show(Screens.screen(mActivity), "500.00", "", new CurrencyChoice(null));
        assertEquals("500.00", text(R.id.amount));
        type(R.id.amount, "7");
        view(R.id.cancel).performClick();
        assertFalse(Taps.hasDialog(Screens.screen(mActivity)));
        assertEquals(List.of(), saved);
    }

    private void listen(List<String> saved) {
        BillSheet.onSaved(Screens.screen(mActivity), (amount, rate, currency) -> saved.add(
            amount + " " + rate + " " + currency.chosen() + " " + currency.isRateByHand(rate)));
    }

    // Helpers

    private void open(boolean canChangeTotal) {
        if (mActivity == null) mActivity = Screens.open();
        FrameLayout parent = new FrameLayout(mActivity);
        mActivity.addContentView(parent, new ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        mBinding = ViewSplitBandBinding.inflate(mActivity.getLayoutInflater(), parent, true);
        mBand = new SplitBand(mBinding, canChangeTotal ? () -> mTotals++ : null, () -> mRests++);
        Screens.settle();
    }

    /** @param open the row that is open, or -1 */
    private void show(long total, int open, String... amounts) {
        SplitBill bill = new SplitBill(total, Arrays.asList(amounts));
        mBand.show(total, "INR", null, bill, open != -1 && bill.restFor(open) != null);
    }

    private void assertLeft(String text, String spoken, boolean canTake) {
        assertEquals(text, mBinding.left.getText().toString());
        assertEquals(spoken, mBinding.leftPart.getContentDescription().toString());
        assertEquals(canTake, mBinding.leftPart.isClickable());
        assertEquals(canTake ? View.VISIBLE : View.GONE, mBinding.takeRest.getVisibility());
    }

    private static void wait(int millis) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(millis));
    }

    /** What was announced since the last call. */
    private List<String> announced(AccessibilityManager manager) {
        List<String> texts = new ArrayList<>();
        List<AccessibilityEvent> events = shadowOf(manager).getSentAccessibilityEvents();
        for (AccessibilityEvent event : events.subList(mHeard, events.size())) {
            if (event.getEventType() == AccessibilityEvent.TYPE_ANNOUNCEMENT) {
                texts.add(event.getText().get(0).toString());
            }
        }
        mHeard = events.size();
        return texts;
    }

    private View view(int id) {
        return Taps.dialogOf(Screens.screen(mActivity)).requireView().findViewById(id);
    }

    private String text(int id) {
        return Screens.textOf(view(id));
    }

    private void type(int id, String text) {
        ((TextView) view(id)).setText(text);
        Screens.settle();
    }

    @Nullable
    private String error(int id) {
        CharSequence error = ((TextInputLayout) view(id)).getError();
        return error == null ? null : error.toString();
    }

    private String helper(int id) {
        return String.valueOf(((TextInputLayout) view(id)).getHelperText());
    }
}
