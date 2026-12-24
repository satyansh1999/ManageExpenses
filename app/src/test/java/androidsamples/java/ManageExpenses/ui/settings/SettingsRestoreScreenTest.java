package androidsamples.java.ManageExpenses.ui.settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.google.android.material.chip.Chip;
import com.google.android.material.color.MaterialColors;

import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RuntimeEnvironment;

import java.io.File;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.UUID;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.NavGraphDirections;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.backup.AutoBackup;
import androidsamples.java.ManageExpenses.data.backup.BackupResult;
import androidsamples.java.ManageExpenses.data.backup.SettingsBackup;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.data.repository.UndoToken;
import androidsamples.java.ManageExpenses.lock.AppLock;
import androidsamples.java.ManageExpenses.logic.insights.CompareChoice;
import androidsamples.java.ManageExpenses.logic.insights.InsightsChoice;
import androidsamples.java.ManageExpenses.logic.insights.InsightsLayout;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.testing.Taps;
import androidsamples.java.ManageExpenses.ui.backup.BackupPasswordSheet;
import androidsamples.java.ManageExpenses.ui.backup.TransferViewModel;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.groups.HomeTotal;
import androidsamples.java.ManageExpenses.ui.theme.ColourTheme;
import androidsamples.java.ManageExpenses.ui.theme.ThemePrefs;

/** What the user sees when a backup brings settings along: at once, on every screen. */
@RunWith(AndroidJUnit4.class)
public class SettingsRestoreScreenTest {
    private static final String PASSWORD = "correct horse";
    private static final int NORD_LIGHT = 0xFFECEFF4;

    @Rule public final Screens screens = new Screens();

    private final Application mApp = ApplicationProvider.getApplicationContext();
    private final Uri mFile = Uri.fromFile(new File(mApp.getCacheDir(), "a.mebackup"));
    private MainActivity mActivity;
    private int mCreated;

    /** Nothing is set, and the phone is light. {@link Screens} has set the theme and the mode. */
    private void newPhone() {
        for (String file : SettingsBackup.LEFT_OUT.keySet()) {
            mApp.getSharedPreferences(file, Context.MODE_PRIVATE).edit().clear().commit();
        }
        ThemePrefs.applyMode(mApp);
        RuntimeEnvironment.setQualifiers("+notnight");
        AutoBackup.init(mApp);
    }

    /** Makes a backup of an app with these settings, and then clears them. */
    private void backUp(Runnable settings) {
        newPhone();
        settings.run();
        BackupResult result = Await.result(c ->
            ExpenseRepository.getInstance().createBackup(mFile, PASSWORD.toCharArray(), c));
        assertNull(result.error);
        newPhone();
    }

    private void deleteEverything() {
        Await.<UndoToken>result(c -> ExpenseRepository.getInstance().deleteAll(c));
        Await.<Boolean>result(c -> ExpenseRepository.getInstance().emptyTrash(c));
    }

    private void open() {
        mApp.registerActivityLifecycleCallbacks(new Counter());
        mActivity = Screens.open();
    }

    private void openSettings() {
        Ui.navigate(Screens.screen(mActivity), NavGraphDirections.openSettings());
        Screens.settle();
    }

    /** As the user does it, in the sheet that asks for the password. */
    private void restore() {
        BackupPasswordSheet.show(
            Screens.screen(mActivity), BackupPasswordSheet.Purpose.RESTORE, mFile);
        View sheet = Taps.dialogOf(Screens.screen(mActivity)).requireView();
        sheet.<EditText>findViewById(R.id.password).setText(PASSWORD);
        sheet.findViewById(R.id.save).performClick();
        TransferViewModel transfers =
            new ViewModelProvider(mActivity).get(TransferViewModel.class);
        Screens.waitUntil(() -> Boolean.FALSE.equals(transfers.busy.getValue()));
        mActivity = Screens.current();
    }

    private String message(int added) {
        return "Added " + added + " expenses. " + mActivity.getString(R.string.restore_settings);
    }

    private String summary(int row) {
        return mActivity.findViewById(row).<TextView>findViewById(R.id.setting_summary)
            .getText().toString();
    }

    private void tapTab(int tab) {
        mActivity.findViewById(R.id.tabs).findViewById(tab).performClick();
        Screens.settle();
    }

    private int surface() {
        return MaterialColors.getColor(
            mActivity, com.google.android.material.R.attr.colorSurface, 0);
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

    @Test
    public void newColourTheme_isThereAtOnce_andTheMessageCanBeRead() {
        backUp(() -> {
            ThemePrefs.setColourTheme(mApp, ColourTheme.NORD);
            HomeTotal.of(HomeTotal.Kind.THIS_YEAR).save(mApp);
        });
        open();
        openSettings();
        assertEquals(mActivity.getString(R.string.colour_theme_navy), summary(R.id.colour_theme));
        restore();
        assertEquals(message(0), Taps.message(mActivity));
        assertEquals("created again once, not without end", 2, mCreated);
        assertEquals(NORD_LIGHT, surface());
        assertEquals("the user stays in the settings", R.id.settings_screen,
            Screens.navigation(mActivity).getCurrentDestination().getId());
        assertFalse("without the sheet", Taps.hasDialog(Screens.screen(mActivity)));
        assertEquals(mActivity.getString(R.string.colour_theme_nord), summary(R.id.colour_theme));
        assertEquals(mActivity.getString(R.string.period_this_year), summary(R.id.home_total));

        // The message was shown, so the next activity does not repeat it.
        mActivity = Screens.recreate();
        assertNull(Taps.snackbar(mActivity));
        assertEquals(3, mCreated);
    }

    @Test
    public void darkMode_andColourTheme_createTheScreenOnce() {
        backUp(() -> {
            ThemePrefs.setMode(mApp, ThemePrefs.Mode.DARK);
            ThemePrefs.setColourTheme(mApp, ColourTheme.DRACULA);
        });
        open();
        openSettings();
        assertTrue(mActivity.getResources().getBoolean(R.bool.light_bars));
        restore();
        assertEquals(message(0), Taps.message(mActivity));
        assertFalse(mActivity.getResources().getBoolean(R.bool.light_bars));
        assertEquals(mActivity.getString(R.string.mode_dark), summary(R.id.mode));
        assertEquals(2, mCreated);
    }

    /** Nothing changes that could be seen, so the screen stays. */
    @Test
    public void modeThatThePhoneHasAnyway_createsNothingAgain() {
        backUp(() -> ThemePrefs.setMode(mApp, ThemePrefs.Mode.LIGHT));
        open();
        openSettings();
        restore();
        assertEquals(message(0), Taps.message(mActivity));
        assertEquals(1, mCreated);
        assertEquals(mActivity.getString(R.string.mode_light), summary(R.id.mode));
        assertTrue("also after the phone turns dark", ThemePrefs.isModeApplied(mActivity));
    }

    @Test
    public void withoutNewSettings_theMessageDoesNotMentionThem() {
        backUp(() -> ThemePrefs.setColourTheme(mApp, ColourTheme.NORD));
        ThemePrefs.setColourTheme(mApp, ColourTheme.NAVY);
        open();
        openSettings();
        restore();
        assertEquals("Added 0 expenses.", Taps.message(mActivity));
        assertEquals(1, mCreated);
    }

    /** On a new phone the first screen offers the import. It stays open. */
    @Test
    public void firstScreen_showsTheRestoredTotal() {
        UUID trip = Screens.addGroup("Goa trip");
        Screens.addExpense(trip, "Taxi", LocalDate.now().atTime(9, 0), 100);
        backUp(() -> HomeTotal.of(HomeTotal.Kind.ALL).save(mApp));
        deleteEverything();
        open();
        restore();
        assertEquals("Added 1 expense. " + mActivity.getString(R.string.restore_settings),
            Taps.message(mActivity));
        String title = HomeTotal.of(HomeTotal.Kind.ALL).title(mActivity);
        Screens.waitUntil(() -> mActivity.findViewById(R.id.total_header).isShown()
            && Taps.find(mActivity.findViewById(R.id.total_header), title) != null);
    }

    /** The tab was open before, and keeps its view model. */
    @Test
    public void compare_showsTheRestoredViewAndGroups() {
        UUID food = Screens.addGroup("Food");
        UUID fun = Screens.addGroup("Fun");
        UUID trip = Screens.addGroup("Trip");
        for (UUID group : new UUID[] {food, fun, trip}) {
            Screens.addExpense(group, "Tea", LocalDate.now().atTime(9, 0), 100);
        }
        backUp(() -> {
            CompareChoice.setGroups(mApp, Arrays.asList(trip, food));
            CompareChoice.setView(mApp, CompareChoice.View.TYPES);
        });
        open();
        tapTab(R.id.nav_compare);
        Screens.waitUntil(() -> chip(CompareChoice.View.TOTALS).isChecked()
            && mActivity.findViewById(R.id.content).isShown());
        openSettings();
        restore();
        assertEquals("Added 0 expenses. 3 were already in the app. "
            + mActivity.getString(R.string.restore_settings), Taps.message(mActivity));
        mActivity.getOnBackPressedDispatcher().onBackPressed();
        Screens.waitUntil(() -> chip(CompareChoice.View.TYPES).isChecked());
        String groups = mActivity.getString(R.string.compare_groups_button, "Food, Trip");
        Screens.waitUntil(() -> groups.contentEquals(
            mActivity.findViewById(R.id.groups).getContentDescription()));
    }

    private Chip chip(CompareChoice.View view) {
        return mActivity.findViewById(view.chip);
    }

    @Test
    public void automaticBackup_showsTheRestoredOptions_andIsOff() {
        backUp(() -> mApp.getSharedPreferences(AutoBackup.PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString("frequency", "monthly").putInt("keep", 10).commit());
        open();
        openSettings();
        restore();
        assertEquals(message(0), Taps.message(mActivity));
        assertEquals(mActivity.getString(R.string.auto_backup_off), summary(R.id.auto_backup));
        AutoBackup.State state = Await.value(AutoBackup.getInstance().getState());
        assertFalse(state.enabled);
        assertEquals(AutoBackup.Frequency.MONTHLY, state.frequency);
        assertEquals(10, state.keep);
        assertFalse("nor is the lock on", AppLock.isEnabled());
    }

    /**
     * The tab was open before, and keeps its view model. It must not write its old choices over the
     * restored ones when the user changes something.
     */
    @Test
    public void insights_showsTheRestoredChoices_andDoesNotBringBackTheOldOnes() {
        UUID trip = Screens.addGroup("Trip");
        Screens.addExpense(trip, "Tea", LocalDate.now().atTime(9, 0), 100);
        InsightsChoice restored = new InsightsChoice();
        restored.span = InsightsChoice.Span.TWELVE_MONTHS;
        restored.shares = true;
        restored.gridWithoutRecurring = false;
        backUp(() -> {
            restored.save(mApp);
            InsightsLayout.parse("types,months").save(mApp);
            ThemePrefs.setColourTheme(mApp, ColourTheme.NORD);
        });
        open();
        tapTab(R.id.nav_insights);
        Screens.waitUntil(() -> mActivity.findViewById(R.id.weekdays).isShown());
        openSettings();
        restore();
        assertEquals("Added 0 expenses. 1 was already in the app. "
            + mActivity.getString(R.string.restore_settings), Taps.message(mActivity));
        mActivity.getOnBackPressedDispatcher().onBackPressed();
        Screens.waitUntil(() -> mActivity.findViewById(R.id.types) != null
            && mActivity.findViewById(R.id.types).isShown());
        assertFalse(isShown(R.id.weekdays));
        assertFalse(isShown(R.id.calendar));
        assertTrue(mActivity.<Chip>findViewById(R.id.span_twelve_months).isChecked());

        mActivity.findViewById(R.id.span_this_year).performClick();
        Screens.settle();
        assertEquals(restored.with(choice -> choice.span = InsightsChoice.Span.THIS_YEAR),
            InsightsChoice.load(mApp));
        assertEquals("types,months", InsightsLayout.load(mApp).write());
    }

    private boolean isShown(int id) {
        View view = mActivity.findViewById(id);
        return view != null && view.isShown();
    }
}
