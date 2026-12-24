package androidsamples.java.ManageExpenses.ui.settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.content.res.Configuration;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.Toolbar;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.google.android.material.chip.Chip;

import org.junit.After;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RuntimeEnvironment;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.NavGraphDirections;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.backup.AutoBackup;
import androidsamples.java.ManageExpenses.data.backup.BackupContent;
import androidsamples.java.ManageExpenses.data.backup.BackupCrypto;
import androidsamples.java.ManageExpenses.data.backup.SettingsBackup;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.lock.AppLock;
import androidsamples.java.ManageExpenses.logic.insights.CompareChoice;
import androidsamples.java.ManageExpenses.logic.insights.InsightsChoice;
import androidsamples.java.ManageExpenses.logic.insights.InsightsLayout;
import androidsamples.java.ManageExpenses.logic.insights.InsightsSection;
import androidsamples.java.ManageExpenses.testing.FakeSecurityClock;
import androidsamples.java.ManageExpenses.testing.LockTests;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.testing.Taps;
import androidsamples.java.ManageExpenses.ui.backup.BackupPasswordSheet;
import androidsamples.java.ManageExpenses.ui.backup.TransferViewModel;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.groups.HomeTotal;
import androidsamples.java.ManageExpenses.ui.insights.SectionAdapter;
import androidsamples.java.ManageExpenses.ui.theme.ColourTheme;
import androidsamples.java.ManageExpenses.ui.theme.ThemePrefs;

/** Things that happen while a backup with settings is being restored. */
@RunWith(AndroidJUnit4.class)
public class QaSettingsScreenTest {
    private static final String PASSWORD = "invented password";
    private static final String ID = "00000000-0000-4000-8000-00000000000";
    private static final String DATA = "\"groups\":[{\"id\":\"" + ID + "1\",\"name\":\"Food\","
        + "\"created\":\"2026-03-01 08:00:00\",\"kind\":\"CUSTOM\"}],\"expenses\":[{\"id\":\"" + ID
        + "2\",\"group\":\"" + ID + "1\",\"title\":\"Tea\",\"date\":\"2026-03-01 08:00:00\","
        + "\"amount\":500}]";
    private static final String DARK_DRACULA =
        "{\"mode\":\"dark\",\"colour_theme\":\"dracula\",\"home_total\":{\"home_total\":\"all\"}}";

    @Rule public final Screens screens = new Screens();

    private final Application mApp = ApplicationProvider.getApplicationContext();
    private final Uri mFile = Uri.fromFile(new File(mApp.getCacheDir(), "qa.mebackup"));
    private final FakeSecurityClock mClock = new FakeSecurityClock();
    private final CountDownLatch mHold = new CountDownLatch(1);
    private MainActivity mActivity;
    private int mCreated;

    @After
    public void letGo() {
        mHold.countDown();
    }

    private void newPhone() {
        for (String file : SettingsBackup.LEFT_OUT.keySet()) {
            mApp.getSharedPreferences(file, Context.MODE_PRIVATE).edit().clear().commit();
        }
        ThemePrefs.applyMode(mApp);
        AutoBackup.init(mApp);
    }

    private void write(String settings, String more) throws IOException {
        try (OutputStream out = Files.newOutputStream(new File(mFile.getPath()).toPath());
             BackupCrypto.Writer encrypted = BackupCrypto.encrypt(out, PASSWORD.toCharArray(), 1_000,
                 1024, new byte[16], new byte[7])) {
            ZipOutputStream zip = new ZipOutputStream(encrypted);
            zip.putNextEntry(new ZipEntry(BackupContent.DATA_FILE));
            zip.write(("{\"format\":1,\"settings\":" + settings + "," + DATA + more + "}")
                .getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
            zip.finish();
            encrypted.finish();
        }
    }

    private void openSettings() {
        mApp.registerActivityLifecycleCallbacks(new Counter());
        mActivity = Screens.open();
        Ui.navigate(Screens.screen(mActivity), NavGraphDirections.openSettings());
        Screens.settle();
    }

    private final class Counter implements Application.ActivityLifecycleCallbacks {
        @Override
        public void onActivityCreated(@NonNull Activity activity, @Nullable Bundle state) {
            if (activity instanceof MainActivity) mCreated++;
        }

        @Override public void onActivityStarted(@NonNull Activity activity) {}
        @Override public void onActivityResumed(@NonNull Activity activity) {}
        @Override public void onActivityPaused(@NonNull Activity activity) {}
        @Override public void onActivityStopped(@NonNull Activity activity) {}
        @Override public void onActivitySaveInstanceState(
            @NonNull Activity activity, @NonNull Bundle state) {}
        @Override public void onActivityDestroyed(@NonNull Activity activity) {}
    }

    /** The user has entered the password, but the file is slow. */
    private void startRestore() {
        ExpenseRepository.getInstance().backupExecutor().execute(() -> {
            try {
                mHold.await();
            } catch (InterruptedException e) {
                throw new AssertionError(e);
            }
        });
        BackupPasswordSheet.show(
            Screens.screen(mActivity), BackupPasswordSheet.Purpose.RESTORE, mFile);
        View sheet = Taps.dialogOf(Screens.screen(mActivity)).requireView();
        sheet.<EditText>findViewById(R.id.password).setText(PASSWORD);
        sheet.findViewById(R.id.save).performClick();
        Screens.settle();
        assertTrue(isBusy());
    }

    private boolean isBusy() {
        return Boolean.TRUE.equals(
            new ViewModelProvider(mActivity).get(TransferViewModel.class).busy.getValue());
    }

    /** The file has been read, the data and the settings are there. */
    private void finishRestore() {
        mHold.countDown();
        Screens.waitUntil(() -> mApp.getSharedPreferences(ThemePrefs.FILE, Context.MODE_PRIVATE)
            .contains(HomeTotal.KEY));
        Screens.settle();
    }

    private String summary(int row) {
        return mActivity.findViewById(row).<TextView>findViewById(R.id.setting_summary)
            .getText().toString();
    }

    private static boolean isDark(Activity activity) {
        return (activity.getResources().getConfiguration().uiMode
            & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    }

    private String expectedMessage() {
        return "Added 1 expense. " + mActivity.getString(R.string.restore_settings);
    }

    /** The message is there now, and not again after a rotation. */
    private void assertMessageOnce(String text) {
        assertEquals(text, Taps.message(mActivity));
        int created = mCreated;
        mActivity = Screens.recreate();
        assertNull(Taps.snackbar(mActivity));
        assertEquals("no more changes of the look", created + 1, mCreated);
    }

    private void assertDarkDracula() {
        assertEquals(ColourTheme.DRACULA, ThemePrefs.colourTheme(mActivity));
        assertEquals(ThemePrefs.Mode.DARK, ThemePrefs.mode(mActivity));
        assertTrue("AppCompat has the mode", ThemePrefs.isModeApplied(mActivity));
        assertTrue("and the screen, too", isDark(mActivity));
        assertEquals(mActivity.getString(R.string.mode_dark), summary(R.id.mode));
        assertEquals(mActivity.getString(R.string.period_all), summary(R.id.home_total));
        assertFalse("the sheet is gone", Taps.hasDialog(Screens.screen(mActivity)));
    }

    @Test
    public void turnedWhileItRuns_theNewLookAndTheMessageCome() throws IOException {
        newPhone();
        write(DARK_DRACULA, "");
        openSettings();
        startRestore();
        mActivity = Screens.recreate();
        mActivity = Screens.recreate();
        assertTrue(Taps.hasDialog(Screens.screen(mActivity)));
        assertFalse(Taps.dialogOf(Screens.screen(mActivity)).isCancelable());
        finishRestore();
        mActivity = Screens.current();
        assertDarkDracula();
        assertEquals("once more for the look", 4, mCreated);
        assertMessageOnce(expectedMessage());
    }

    @Test
    public void inAnotherAppWhileItRuns_theNewLookAndTheMessageCome() throws IOException {
        newPhone();
        write(DARK_DRACULA, "");
        openSettings();
        startRestore();
        Screens.leaveAndReturn(this::finishRestore);
        mActivity = Screens.current();
        assertDarkDracula();
        assertMessageOnce(expectedMessage());
    }

    @Test
    public void lockedWhileItRuns_theMessageWaitsForThePin() throws IOException {
        newPhone();
        LockTests.startProcess(mClock);
        LockTests.turnOn();
        write(DARK_DRACULA, "");
        AppLock.unlock();
        openSettings();
        AppLock.unlock();
        startRestore();
        Screens.leaveAndReturn(() -> {
            mClock.advance(60_000);
            finishRestore();
        });
        mActivity = Screens.current();
        assertTrue(AppLock.isLocked());
        assertTrue("nothing can be seen", LockTests.isCovered(mActivity));
        assertTrue(LockTests.isSecure(mActivity.getWindow()));
        assertNull(Taps.snackbar(mActivity));
        AppLock.unlock();
        Screens.settle();
        assertFalse(LockTests.isCovered(mActivity));
        assertDarkDracula();
        assertTrue("the lock is still on", AppLock.isEnabled());
        assertEquals(expectedMessage(), Taps.message(mActivity));
    }

    /** One that stays until it is closed survives the change of the look and a rotation. */
    @Test
    public void lastingMessage_staysUntilItIsClosed() throws IOException {
        newPhone();
        write(DARK_DRACULA, ",\"photos\":[{\"id\":\"" + ID + "3\",\"expense\":\"" + ID
            + "2\",\"position\":0}]");
        openSettings();
        startRestore();
        finishRestore();
        mActivity = Screens.current();
        assertDarkDracula();
        String text = Taps.message(mActivity);
        assertTrue(text, text.endsWith(mActivity.getString(R.string.restore_settings)));
        assertEquals(2, mCreated);
        mActivity = Screens.recreate();
        assertEquals(text, Taps.message(mActivity));
        assertEquals(3, mCreated);
        mActivity.findViewById(com.google.android.material.R.id.snackbar_action).performClick();
        Screens.waitUntil(() -> Taps.snackbar(mActivity) == null);
        mActivity = Screens.recreate();
        assertNull(Taps.snackbar(mActivity));
    }

    @Test
    public void lightModeOnADarkPhone_isThereAtOnce() throws IOException {
        newPhone();
        RuntimeEnvironment.setQualifiers("+night");
        write("{\"mode\":\"light\",\"home_total\":{\"home_total\":\"all\"}}", "");
        openSettings();
        assertTrue(isDark(mActivity));
        startRestore();
        finishRestore();
        mActivity = Screens.current();
        assertFalse(isDark(mActivity));
        assertEquals(2, mCreated);
        assertMessageOnce(expectedMessage());
    }

    // Android takes the activity away while another app is in front, but the process goes on. The
    // message is lost then, as in 10.0.

    @Test
    public void activityTakenAwayWhileItRuns_theNextOneHasTheNewLook() throws IOException {
        newPhone();
        write(DARK_DRACULA, "");
        openSettings();
        startRestore();
        mActivity = Screens.restart();
        finishRestore();
        mActivity = Screens.restart();
        assertEquals(mActivity.getString(R.string.mode_dark), summary(R.id.mode));
        assertTrue("the settings say dark", ThemePrefs.isModeApplied(mActivity));
        assertTrue(isDark(mActivity));
    }

    private void takenAwayAndBackBeforeTheEnd(String settings) throws IOException {
        newPhone();
        write(settings, "");
        openSettings();
        startRestore();
        mActivity = Screens.restart();
        assertEquals(2, mCreated);
        finishRestore();
        mActivity = Screens.current();
        assertEquals("once more for the look", 3, mCreated);
        Screens.leaveAndReturn(() -> {});
        assertEquals("and never again", 3, mCreated);
    }

    /** The next activity is already open when the settings come. */
    @Test
    public void activityTakenAwayWhileItRuns_theOpenOneGetsTheNewLookOnce() throws IOException {
        takenAwayAndBackBeforeTheEnd(DARK_DRACULA);
        assertTrue(ThemePrefs.isModeApplied(mActivity));
        assertTrue(isDark(mActivity));
        assertEquals(mActivity.getString(R.string.mode_dark), summary(R.id.mode));
    }

    @Test
    public void activityTakenAwayWhileItRuns_theOpenOneGetsTheColourThemeOnce() throws IOException {
        takenAwayAndBackBeforeTheEnd(
            "{\"colour_theme\":\"dracula\",\"home_total\":{\"home_total\":\"all\"}}");
        assertFalse(isDark(mActivity));
        assertEquals(
            mActivity.getString(ColourTheme.DRACULA.label), summary(R.id.colour_theme));
    }

    /** The new activity knows nothing of the restore, so the sheet can be closed. */
    private void leaveSheetFor(int tab) {
        startRestore();
        mActivity = Screens.restart();
        Taps.dialogOf(Screens.screen(mActivity)).requireView().findViewById(R.id.cancel)
            .performClick();
        Screens.settle();
        assertFalse(Taps.hasDialog(Screens.screen(mActivity)));
        mActivity.getOnBackPressedDispatcher().onBackPressed();
        Screens.settle();
        mActivity.findViewById(R.id.tabs).findViewById(tab).performClick();
        Screens.settle();
    }

    @Test
    public void insightsOpenWhenTheSettingsCome_doesNotBringBackTheOldOnes() throws IOException {
        newPhone();
        UUID trip = Screens.addGroup("Trip");
        Screens.addExpense(trip, "Bus", LocalDate.now().atTime(9, 0), 100);
        write("{\"home_total\":{\"home_total\":\"all\"},\"insights_choices\":{\"insights_span\":"
            + "\"12_months\",\"insights_shares\":true,\"insights_week_span\":\"all\"}}", "");
        openSettings();
        leaveSheetFor(R.id.nav_insights);
        Screens.waitUntil(() -> mActivity.findViewById(R.id.weekdays) != null
            && mActivity.findViewById(R.id.weekdays).isShown());
        finishRestore();
        assertTrue(InsightsChoice.load(mApp).shares);
        mActivity.findViewById(R.id.span_this_year).performClick();
        Screens.settle();
        InsightsChoice now = InsightsChoice.load(mApp);
        assertEquals(InsightsChoice.Span.THIS_YEAR, now.span);
        assertTrue("restored, and not changed by the user", now.shares);
        assertEquals(InsightsChoice.WeekSpan.ALL, now.weekSpan);
    }

    /** The tab shows the standard sections, and the settings come later. */
    private void openInsightsDuringRestore(String sections) throws IOException {
        newPhone();
        Screens.addExpense(
            Screens.addGroup("Trip"), "Bus", LocalDate.now().atTime(9, 0), 100);
        write("{\"home_total\":{\"home_total\":\"all\"},\"insights_sections\":\"" + sections
            + "\"}", "");
        openSettings();
        leaveSheetFor(R.id.nav_insights);
        Screens.waitUntil(() -> mActivity.findViewById(R.id.charts).isShown());
    }

    /** The cards on the screen, from top to bottom, by the keys of their sections. */
    private String cards() {
        Screens.waitUntil(() -> mActivity.findViewById(R.id.charts).isShown());
        ViewGroup column = mActivity.findViewById(R.id.column);
        List<String> keys = new ArrayList<>();
        for (int i = 0; i < column.getChildCount(); i++) {
            for (InsightsSection section : InsightsSection.values()) {
                if (column.getChildAt(i).getId() == section.viewId) keys.add(section.key);
            }
        }
        return String.join(",", keys);
    }

    private void scrollTo(int card, int beyond) {
        mActivity.findViewById(R.id.charts)
            .scrollTo(0, mActivity.findViewById(card).getTop() + beyond);
        Screens.settle();
    }

    /** How far the tab is scrolled beyond the top of a card. */
    private int beyond(int card) {
        return mActivity.findViewById(R.id.charts).getScrollY()
            - mActivity.findViewById(card).getTop();
    }

    @Test
    public void insightsOpenWhenALayoutComes_showsItInTheSamePlace() throws IOException {
        String restored = "types,biggest,calendar,months,weekdays";
        openInsightsDuringRestore(restored);
        assertEquals("months,categories,types,calendar,weekdays", cards());
        scrollTo(R.id.calendar, 20);
        int before = mActivity.<ViewGroup>findViewById(R.id.column).getChildCount();
        finishRestore();
        assertEquals(restored, cards());
        assertEquals("nothing is left of the old ones, and as many are hidden", before,
            mActivity.<ViewGroup>findViewById(R.id.column).getChildCount());
        assertEquals(20, beyond(R.id.calendar));

        // A card that was made while the tab was open works as any other.
        mActivity.findViewById(R.id.span_this_year).performClick();
        int months = LocalDate.now().getMonthValue();
        String total = mApp.getResources().getQuantityString(
            R.plurals.insights_total, months, months);
        Screens.waitUntil(() -> total.contentEquals(mActivity.findViewById(R.id.types)
            .<TextView>findViewById(R.id.time).getText()));
        assertEquals(restored, InsightsLayout.load(mApp).write());
        mActivity = Screens.recreate();
        assertEquals(restored, cards());
    }

    @Test
    public void insightsOpenWhenTheSectionAtTheTopGoes_showsTheTopOfTheTab() throws IOException {
        openInsightsDuringRestore("types,months,weekdays,biggest,changes");
        scrollTo(R.id.calendar, 20);
        finishRestore();
        assertEquals("types,months,weekdays,biggest,changes", cards());
        assertEquals(0, mActivity.findViewById(R.id.charts).getScrollY());
    }

    @Test
    public void insightsOpenWhenEverythingIsHidden_saysSo() throws IOException {
        openInsightsDuringRestore("");
        finishRestore();
        assertTrue(mActivity.findViewById(R.id.none_shown).isShown());
        assertFalse(mActivity.findViewById(R.id.charts).isShown());
    }

    @Test
    public void insightsInTheBackgroundWhenALayoutComes_showsItAfterwards() throws IOException {
        openInsightsDuringRestore("types,calendar");
        Screens.leaveAndReturn(this::finishRestore);
        assertEquals("types,calendar", cards());
    }

    @Test
    public void customiseOpenWhenALayoutComes_showsIt() throws IOException {
        openInsightsDuringRestore("types,calendar");
        mActivity.<Toolbar>findViewById(R.id.toolbar).getMenu()
            .performIdentifierAction(R.id.customise, 0);
        Screens.settle();
        finishRestore();
        RecyclerView list = (RecyclerView) Screens.screen(mActivity).requireView();
        assertEquals("types,calendar", ((SectionAdapter) list.getAdapter()).getLayout().write());
        mActivity.getOnBackPressedDispatcher().onBackPressed();
        Screens.settle();
        assertEquals("types,calendar", cards());
    }

    private void openCompareDuringRestore() throws IOException {
        newPhone();
        for (String name : new String[] {"Trip", "Fun", "Work"}) {
            Screens.addExpense(
                Screens.addGroup(name), "Bus", LocalDate.now().atTime(9, 0), 100);
        }
        write("{\"home_total\":{\"home_total\":\"all\"},\"compare_view\":\"types\"}", "");
        openSettings();
        leaveSheetFor(R.id.nav_compare);
        Screens.waitUntil(() -> mActivity.findViewById(R.id.content).isShown());
    }

    private void assertComparesTypes() {
        assertEquals(CompareChoice.View.TYPES, CompareChoice.view(mApp));
        assertTrue(mActivity.<Chip>findViewById(CompareChoice.View.TYPES.chip).isChecked());
    }

    @Test
    public void compareOpenWhenTheSettingsCome_showsThem() throws IOException {
        openCompareDuringRestore();
        finishRestore();
        assertComparesTypes();
    }

    @Test
    public void compareInTheBackgroundWhenTheSettingsCome_showsThemAfterwards() throws IOException {
        openCompareDuringRestore();
        Screens.leaveAndReturn(this::finishRestore);
        assertComparesTypes();
    }
}
