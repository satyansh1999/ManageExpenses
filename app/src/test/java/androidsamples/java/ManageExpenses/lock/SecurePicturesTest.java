package androidsamples.java.ManageExpenses.lock;

import android.content.Context;
import android.graphics.Rect;
import android.view.View;
import android.widget.EditText;

import androidx.core.widget.NestedScrollView;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.Fragment;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.GraphicsMode;

import java.time.LocalDateTime;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.NavGraphDirections;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.backup.AutoBackup;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.testing.FakeFolder;
import androidsamples.java.ManageExpenses.testing.FakePasswordBox;
import androidsamples.java.ManageExpenses.testing.FakeSecurityClock;
import androidsamples.java.ManageExpenses.testing.LockTests;
import androidsamples.java.ManageExpenses.testing.NoWork;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.testing.Taps;
import androidsamples.java.ManageExpenses.ui.backup.BackupPasswordSheet;
import androidsamples.java.ManageExpenses.ui.common.ScreenPicturesTest;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.theme.ColourTheme;
import androidsamples.java.ManageExpenses.ui.theme.ThemePrefs;

/**
 * As {@link ScreenPicturesTest}, for the app lock and the backups in the settings, to
 * app/build/screens/secure_*.png. The PIN screens are in {@link LockScreensTest}.
 */
@RunWith(AndroidJUnit4.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class SecurePicturesTest {
    private static final String PASSWORD = "correct horse";

    @Rule public final Screens screens = new Screens();

    private final Context mContext = ApplicationProvider.getApplicationContext();
    /** Goes on, because the names of the backups contain the minute. */
    private LocalDateTime mNow = LocalDateTime.of(2026, 3, 1, 8, 30);
    private FakeFolder mFolder;
    private MainActivity mActivity;

    @Before
    public void prepare() {
        NoWork.start(mContext);
        mFolder = FakeFolder.create();
        LockTests.startProcess(new FakeSecurityClock());
    }

    @Test
    public void navy() {
        for (ThemePrefs.Mode mode : new ThemePrefs.Mode[] {
            ThemePrefs.Mode.LIGHT, ThemePrefs.Mode.DARK}) {
            Screens.use(ColourTheme.NAVY, mode);
            allScreens("secure_navy_" + mode.key + "_");
            Screens.close();
        }
    }

    @Test
    public void solarizedLight() {
        Screens.use(ColourTheme.SOLARIZED, ThemePrefs.Mode.LIGHT);
        allScreens("secure_solarized_light_");
    }

    @Test
    public void landscape() {
        RuntimeEnvironment.setQualifiers(Screens.LANDSCAPE);
        allScreens("secure_landscape_");
    }

    @Test
    public void largeFont() {
        RuntimeEnvironment.setFontScale(2);
        allScreens("secure_large_font_");
    }

    private void allScreens(String prefix) {
        mFolder.gone = false;
        AutoBackup.setInstance(new AutoBackup(mContext, ExpenseRepository.getInstance(),
            new FakePasswordBox(), () -> mNow = mNow.plusMinutes(1)));
        if (!Boolean.TRUE.equals(AppLock.enabled().getValue())) LockTests.turnOn();
        mActivity = Screens.open();
        AppLock.unlock();
        Screens.settle();
        Screens.picture(mActivity, prefix + "menu");
        Ui.navigate(Screens.screen(mActivity), NavGraphDirections.openSettings());
        scrollTo(R.id.settings_scroll, R.id.app_lock);
        Screens.picture(mActivity, prefix + "settings_lock");
        scrollToEnd(R.id.settings_scroll);
        Screens.picture(mActivity, prefix + "settings_end");

        BackupPasswordSheet.show(screen(), BackupPasswordSheet.Purpose.SAVE, FakeFolder.uri());
        Screens.picture(mActivity, prefix + "backup_password");
        sheet().findViewById(R.id.save).performClick();
        Screens.picture(mActivity, prefix + "backup_password_error");
        closeSheet();
        BackupPasswordSheet.show(screen(), BackupPasswordSheet.Purpose.RESTORE, FakeFolder.uri());
        Screens.picture(mActivity, prefix + "restore_password");
        closeSheet();

        tap(R.id.auto_backup);
        Screens.picture(mActivity, prefix + "auto_off");
        tap(R.id.enabled);
        Screens.choose(FakeFolder.uri());
        Screens.picture(mActivity, prefix + "auto_password");
        ((EditText) sheet().findViewById(R.id.password)).setText(PASSWORD);
        ((EditText) sheet().findViewById(R.id.repeat)).setText(PASSWORD);
        sheet().findViewById(R.id.save).performClick();
        Taps.message(mActivity);
        waitUntilIdle();
        Ui.dismissMessage(mActivity);
        Screens.waitUntil(() -> Taps.snackbar(mActivity) == null);
        Screens.picture(mActivity, prefix + "auto_on");
        scrollToEnd(R.id.auto_backup_scroll);
        Screens.picture(mActivity, prefix + "auto_on_end");
        tap(R.id.encrypted);
        Screens.picture(mActivity, prefix + "auto_csv");
        closeSheet();

        mFolder.gone = true;
        tap(R.id.back_up_now);
        Taps.message(mActivity);
        waitUntilIdle();
        scrollTo(R.id.auto_backup_scroll, R.id.problem);
        Screens.picture(mActivity, prefix + "auto_problem");
        Ui.dismissMessage(mActivity);
        Screens.navigation(mActivity).popBackStack();
        scrollToEnd(R.id.settings_scroll);
        Screens.picture(mActivity, prefix + "settings_problem");
        AutoBackup.getInstance().turnOff(state -> {});
        Screens.waitUntil(() -> !AutoBackup.getInstance().getState().getValue().enabled);
    }

    private Fragment screen() {
        return Screens.screen(mActivity);
    }

    private View sheet() {
        return Taps.dialogOf(screen()).requireView();
    }

    private void closeSheet() {
        ((DialogFragment) Taps.dialogOf(screen())).dismiss();
        Screens.settle();
    }

    private void tap(int view) {
        mActivity.findViewById(view).performClick();
        Screens.settle();
    }

    private void waitUntilIdle() {
        Screens.waitUntil(() -> !mActivity.findViewById(R.id.progress).isShown());
    }

    private void scrollTo(int scroll, int view) {
        Screens.settle();
        NestedScrollView scroller = mActivity.findViewById(scroll);
        Rect bounds = new Rect();
        View target = mActivity.findViewById(view);
        target.getDrawingRect(bounds);
        scroller.offsetDescendantRectToMyCoords(target, bounds);
        scroller.scrollTo(0, bounds.top);
    }

    private void scrollToEnd(int scroll) {
        Screens.settle();
        NestedScrollView scroller = mActivity.findViewById(scroll);
        scroller.scrollTo(0, scroller.getChildAt(0).getHeight());
    }
}
