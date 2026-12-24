package androidsamples.java.ManageExpenses.ui.common;

import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.net.Uri;
import android.os.Looper;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.widget.EditText;

import androidx.core.widget.NestedScrollView;
import androidx.exifinterface.media.ExifInterface;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.google.android.material.textfield.MaterialAutoCompleteTextView;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.GraphicsMode;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.NavGraphDirections;
import androidsamples.java.ManageExpenses.QuickAddActivity;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.backup.AutoBackup;
import androidsamples.java.ManageExpenses.data.database.BuiltInLabels;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.RecurringRule;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.data.repository.RecurringResult;
import androidsamples.java.ManageExpenses.lock.AppLock;
import androidsamples.java.ManageExpenses.lock.LockScreenActivity;
import androidsamples.java.ManageExpenses.lock.PinManager;
import androidsamples.java.ManageExpenses.lock.PinPadView;
import androidsamples.java.ManageExpenses.lock.PinSetupActivity;
import androidsamples.java.ManageExpenses.lock.PinSheet;
import androidsamples.java.ManageExpenses.lock.SecureTaskViewModel;
import androidsamples.java.ManageExpenses.lock.SecurityQuestionSheet;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.FakeFolder;
import androidsamples.java.ManageExpenses.testing.FakePasswordBox;
import androidsamples.java.ManageExpenses.testing.FakeSecurityClock;
import androidsamples.java.ManageExpenses.testing.LockTests;
import androidsamples.java.ManageExpenses.testing.NoWork;
import androidsamples.java.ManageExpenses.testing.PhotoTests;
import androidsamples.java.ManageExpenses.testing.ScreenScan;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.testing.Taps;
import androidsamples.java.ManageExpenses.ui.backup.BackupPasswordSheet;
import androidsamples.java.ManageExpenses.ui.editor.ExpenseEditorFragment;
import androidsamples.java.ManageExpenses.ui.groups.GroupsFragmentDirections;
import androidsamples.java.ManageExpenses.ui.theme.ColourTheme;
import androidsamples.java.ManageExpenses.ui.theme.ThemePrefs;

/**
 * Opens the screens of the app lock, the backups, recurring expenses, notes, photos and quick
 * adding, and measures them with {@link ScreenScan}. Those of one theme and those with a large font
 * are also saved in {@code app/build/screens/scan_*.png}.
 */
@RunWith(AndroidJUnit4.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class SecondScreenScanTest {
    private static final String PASSWORD = "correct horse";

    @Rule public final Screens screens = new Screens();

    private final Context mContext = ApplicationProvider.getApplicationContext();
    private final ScreenScan mScan = new ScreenScan();
    private LocalDateTime mNow = LocalDateTime.of(2026, 3, 1, 8, 30);
    private FakeFolder mFolder;
    private UUID mTrip;
    private UUID mLunch;
    private FragmentActivity mActivity;
    /** Null to save none. */
    private String mPictures;
    private int mPictureCount;

    @Before
    public void fillApp() throws Exception {
        NoWork.start(mContext);
        mFolder = FakeFolder.create();
        ExpenseRepository repository = ExpenseRepository.getInstance();
        mTrip = Screens.addGroup("Goa trip");
        List<UUID> photos = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            Uri picture = Uri.fromFile(PhotoTests.picture(
                mContext, i + ".jpg", 300, 450, ExifInterface.ORIENTATION_NORMAL));
            photos.add(Await.<UUID>result(done -> repository.photos().add(picture, done)));
        }
        Expense lunch = new Expense(UUID.randomUUID(), mTrip, "Lunch",
            LocalDateTime.of(2026, 2, 14, 12, 30), 1_250).withNote("from the beach");
        mLunch = lunch.id;
        Await.<Boolean>result(done -> repository.addExpense(lunch, photos, done));
        LocalDate today = LocalDate.now();
        for (RecurringRule rule : new RecurringRule[] {
            rule("Rent", today.plusDays(3), null), rule("Course", today, today)}) {
            Await.<RecurringResult>result(done -> repository.addRule(rule, done));
        }
        RecurringRule gym = rule("Gym", today.plusDays(1), null);
        Await.<RecurringResult>result(done -> repository.addRule(gym, done));
        Await.<RecurringResult>result(done -> repository.setRulePaused(gym.id, true, done));
    }

    private RecurringRule rule(String title, LocalDate start, LocalDate end) {
        return RecurringRule.create(title, 120_000, BuiltInLabels.CATEGORIES.get(3).id,
            BuiltInLabels.NEED, "", mTrip, RecurringRule.Unit.MONTH, 2, start, end);
    }

    @Test
    public void navy() {
        mPictures = "navy";
        lightAndDark(ColourTheme.NAVY);
    }

    @Test
    public void indigo() {
        lightAndDark(ColourTheme.INDIGO);
    }

    @Test
    public void nord() {
        lightAndDark(ColourTheme.NORD);
    }

    @Test
    public void solarized() {
        lightAndDark(ColourTheme.SOLARIZED);
    }

    @Test
    public void gruvbox() {
        lightAndDark(ColourTheme.GRUVBOX);
    }

    @Test
    public void catppuccin() {
        lightAndDark(ColourTheme.CATPPUCCIN);
    }

    @Test
    public void rosePine() {
        lightAndDark(ColourTheme.ROSE_PINE);
    }

    @Test
    public void dracula() {
        lightAndDark(ColourTheme.DRACULA);
    }

    private void lightAndDark(ColourTheme theme) {
        String pictures = mPictures;
        for (ThemePrefs.Mode mode : new ThemePrefs.Mode[] {
            ThemePrefs.Mode.LIGHT, ThemePrefs.Mode.DARK}) {
            Screens.use(theme, mode);
            mScan.setTheme(theme + " " + mode);
            if (pictures != null) mPictures = pictures + "_" + mode.key;
            allScreens();
        }
        mScan.assertNoProblems();
    }

    @Test
    public void largeFont() {
        RuntimeEnvironment.setFontScale(2);
        mScan.setTheme("font 2");
        mPictures = "font2";
        allScreens();
        mScan.assertNoProblems();
    }

    @Test
    public void largeFont_landscape() {
        RuntimeEnvironment.setQualifiers(Screens.LANDSCAPE);
        RuntimeEnvironment.setFontScale(2);
        mScan.setTheme("font 2 landscape");
        mPictures = "font2_landscape";
        allScreens();
        mScan.assertNoProblems();
    }

    @Test
    public void landscape() {
        RuntimeEnvironment.setQualifiers(Screens.LANDSCAPE);
        mScan.setTheme("landscape");
        mPictures = "landscape";
        allScreens();
        mScan.assertNoProblems();
    }

    private void allScreens() {
        mPictureCount = 0;
        LockTests.app().getSharedPreferences(PinManager.PREFS_NAME, Context.MODE_PRIVATE)
            .edit().clear().commit();
        LockTests.startProcess(new FakeSecurityClock());
        mFolder.gone = false;
        AutoBackup.setInstance(new AutoBackup(mContext, ExpenseRepository.getInstance(),
            new FakePasswordBox(), () -> mNow = mNow.plusMinutes(1)));
        quickAdd("quick add");
        setup();
        quickAdd("quick add, locked");
        lockScreen();
        expenses();
        settings();
        Screens.close();
    }

    // The screens

    private void quickAdd(String name) {
        ActivityController<QuickAddActivity> open =
            Robolectric.buildActivity(QuickAddActivity.class).setup();
        mActivity = open.get();
        View sheet = sheet(mActivity.getSupportFragmentManager().getFragments());
        scan(name);
        sheet.findViewById(R.id.amount).requestFocus();
        sheet.<EditText>findViewById(R.id.amount).setText("12+3");
        sheet.findViewById(R.id.save).performClick();
        scan(name + ", error");
        open.close();
    }

    private void setup() {
        ActivityController<PinSetupActivity> open =
            Robolectric.buildActivity(PinSetupActivity.class);
        open.get().setTheme(R.style.Theme_ManageExpenses);
        open.setup();
        mActivity = open.get();
        SecureTaskViewModel model =
            new ViewModelProvider(mActivity).get(PinSetupActivity.Model.class);
        PinPadView pad = mActivity.findViewById(R.id.pin_entry_pad);
        scan("setup, explanation");
        tap(R.id.setup_next);
        LockTests.enter(pad, "12345");
        LockTests.type(pad, "123");
        scan("setup, PIN");
        tap(R.id.setup_next);
        scan("setup, PIN error");
        LockTests.enter(pad, LockTests.PIN);
        scan("setup, repeat");
        LockTests.enter(pad, LockTests.PIN);
        scan("setup, practise");
        PinPadView practise = mActivity.findViewById(R.id.setup_practise_pad);
        LockTests.enter(practise, "11112");
        scan("setup, practise wrong");
        LockTests.enter(practise, LockTests.PIN);
        scan("setup, practise right");
        tap(R.id.setup_next);
        scan("setup, question");
        tap(R.id.setup_next);
        scan("setup, question error");
        MaterialAutoCompleteTextView menu = mActivity.findViewById(R.id.question_menu);
        menu.setText(mActivity.getString(R.string.security_question_write_own), false);
        menu.getOnItemClickListener().onItemClick(null, menu, 6, 6);
        tap(R.id.setup_next);
        scan("setup, own question");
        mActivity.<EditText>findViewById(R.id.question_own).setText("Pet?");
        tap(R.id.setup_next);
        scan("setup, answer missing");
        mActivity.<EditText>findViewById(R.id.question_answer).setText(LockTests.ANSWER);
        tap(R.id.setup_next);
        LockTests.await(() -> !model.isBusy());
        scan("setup, done");
        assertTrue(AppLock.isEnabled());
        open.close();
    }

    private void lockScreen() {
        AppLock.lockNow();
        ActivityController<LockScreenActivity> open =
            Robolectric.buildActivity(LockScreenActivity.class).setup();
        mActivity = open.get();
        PinPadView pad = mActivity.findViewById(R.id.lock_pad);
        long now = SystemClock.uptimeMillis();
        pad.dispatchTouchEvent(MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN,
            pad.getWidth() / 2f, pad.getHeight() / 2f, 0));
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(PinPadView.HOLD_MS, TimeUnit.MILLISECONDS);
        DialogFragment sheet =
            (DialogFragment) mActivity.getSupportFragmentManager().getFragments().get(0);
        SecureTaskViewModel model =
            new ViewModelProvider(sheet).get(SecurityQuestionSheet.Model.class);
        View root = sheet.requireView();
        scan("PIN forgotten");
        answer(root, model, "a cat");
        scan("PIN forgotten, wrong answer");
        answer(root, model, LockTests.ANSWER);
        LockTests.enter(root.findViewById(R.id.pin_entry_pad), "12345");
        scan("PIN forgotten, new PIN");
        open.close();
    }

    private static void answer(View sheet, SecureTaskViewModel model, String answer) {
        sheet.<EditText>findViewById(R.id.forgotten_answer).setText(answer);
        sheet.findViewById(R.id.question_submit).performClick();
        LockTests.await(() -> !model.isBusy());
    }

    private void expenses() {
        mActivity = Screens.open();
        AppLock.unlock();
        scan("menu with the padlock");
        Ui.navigate(screen(), GroupsFragmentDirections.openGroup(mTrip, "Goa trip"));
        Taps.rowIn(screen().requireView(), R.id.list, "Lunch");
        scan("rows with icons");
        Ui.navigate(screen(), NavGraphDirections.editExpense(mTrip).setExpenseId(mLunch));
        waitUntilReady(screen());
        View editor = screen().requireView();
        Screens.waitUntil(() -> editor.findViewById(R.id.photos).isShown());
        scan("expense with a note");
        scrollToEnd(editor.findViewById(R.id.fields));
        scan("expense with photos");
        editor.findViewById(R.id.add_photo).performClick();
        if (Taps.hasDialog(screen())) {
            scan("add photo");
            closeSheet();
        }
        RecyclerView photos = editor.findViewById(R.id.photos);
        photos.getChildAt(0).findViewById(R.id.photo).performClick();
        scan("large photo");
        closeSheet();
        editor.findViewById(R.id.repeat).performClick();
        Fragment repeat = Taps.dialogOf(screen());
        waitUntilReady(repeat);
        scan("repeat");
        closeSheet();
        Screens.navigation((MainActivity) mActivity).popBackStack();
        Ui.openTab(screen(), R.id.nav_search, null);
        Screens.settle();
        mActivity.<EditText>findViewById(R.id.text).setText("beach");
        Taps.rowIn(screen().requireView(), R.id.list, "Lunch");
        scan("found in a note");
    }

    private void settings() {
        Ui.navigate(screen(), NavGraphDirections.openSettings());
        Screens.settle();
        NestedScrollView settings = mActivity.findViewById(R.id.settings_scroll);
        for (int at = 0; at == settings.getScrollY(); at += settings.getHeight() / 2) {
            scan("settings at " + at);
            settings.scrollTo(0, at + settings.getHeight() / 2);
        }
        tap(R.id.change_question);
        DialogFragment pin = pinSheet();
        PinPadView pad = pin.requireView().findViewById(R.id.pin_entry_pad);
        SecureTaskViewModel model = new ViewModelProvider(pin).get(PinSheet.Model.class);
        LockTests.enter(pad, "11112");
        LockTests.await(() -> !model.isBusy());
        scan("PIN before the question");
        LockTests.enter(pad, LockTests.PIN);
        LockTests.await(() -> !model.isBusy());
        scan("change question");
        List<Fragment> sheets = mActivity.getSupportFragmentManager().getFragments();
        ((DialogFragment) sheets.get(sheets.size() - 1)).dismiss();
        Screens.settle();

        for (BackupPasswordSheet.Purpose purpose : BackupPasswordSheet.Purpose.values()) {
            BackupPasswordSheet.show(screen(), purpose, FakeFolder.uri());
            scan("password " + purpose);
            Taps.dialogOf(screen()).requireView().findViewById(R.id.save).performClick();
            scan("password error " + purpose);
            closeSheet();
        }

        tap(R.id.auto_backup);
        scan("automatic backup, off");
        tap(R.id.enabled);
        Screens.choose(FakeFolder.uri());
        View sheet = Taps.dialogOf(screen()).requireView();
        sheet.<EditText>findViewById(R.id.password).setText(PASSWORD);
        sheet.<EditText>findViewById(R.id.repeat).setText(PASSWORD);
        sheet.findViewById(R.id.save).performClick();
        closeMessage();
        scan("automatic backup, on");
        scrollToEnd(mActivity.findViewById(R.id.auto_backup_scroll));
        scan("automatic backup, end");
        tap(R.id.encrypted);
        scan("automatic backup, CSV");
        closeSheet();
        mFolder.gone = true;
        tap(R.id.back_up_now);
        Taps.message((MainActivity) mActivity);
        scan("automatic backup, message");
        closeMessage();
        mActivity.<NestedScrollView>findViewById(R.id.auto_backup_scroll).scrollTo(0, 0);
        scan("automatic backup, problem");
        Screens.navigation((MainActivity) mActivity).popBackStack();
        Screens.settle();
        AutoBackup.getInstance().turnOff(state -> {});
        Screens.waitUntil(() -> !AutoBackup.getInstance().getState().getValue().enabled);

        tap(R.id.recurring);
        Taps.rowIn(screen().requireView(), R.id.list, "Rent");
        scan("recurring expenses");
        tap(R.id.add);
        waitUntilReady(screen());
        View editor = screen().requireView();
        scan("new recurring expense");
        editor.<EditText>findViewById(R.id.every).setText("0");
        editor.findViewById(R.id.save).performClick();
        scan("recurring expense, errors");
        scrollToEnd(editor.findViewById(R.id.fields));
        scan("recurring expense, end");
        Taps.choose(screen(), editor.findViewById(R.id.unit), 0);
        editor.findViewById(R.id.group).performClick();
        scan("group of a recurring expense");
        closeSheet();
        Screens.navigation((MainActivity) mActivity).popBackStack();
    }

    // Helpers

    private void scan(String name) {
        Screens.settle();
        mScan.scan(mActivity, name);
        if (mPictures == null) return;
        Screens.picture(mActivity, String.format(Locale.ROOT, "scan_%s_%02d_%s",
            mPictures, mPictureCount++, name.replaceAll("[^A-Za-z]+", "_")));
    }

    private Fragment screen() {
        return Screens.screen((MainActivity) mActivity);
    }

    private static View sheet(List<Fragment> fragments) {
        Screens.settle();
        return fragments.get(0).requireView();
    }

    private DialogFragment pinSheet() {
        Screens.settle();
        return (DialogFragment)
            mActivity.getSupportFragmentManager().findFragmentByTag(PinSheet.TAG);
    }

    /** The group of an expense is read a moment after the rest, see {@link ScreenScanTest}. */
    private static void waitUntilReady(Fragment editor) {
        View root = editor.requireView();
        Screens.waitUntil(() -> root.findViewById(R.id.save).isEnabled()
            && (!(editor instanceof ExpenseEditorFragment)
                || root.findViewById(R.id.group).getContentDescription() != null));
    }

    private void tap(int view) {
        mActivity.findViewById(view).performClick();
        Screens.settle();
    }

    private void closeSheet() {
        Taps.dialogOf(screen()).dismiss();
        Screens.settle();
    }

    private void closeMessage() {
        Taps.message((MainActivity) mActivity);
        Screens.waitUntil(() -> !mActivity.findViewById(R.id.progress).isShown());
        Ui.dismissMessage(mActivity);
        Screens.waitUntil(() -> Taps.snackbar((MainActivity) mActivity) == null);
    }

    private static void scrollToEnd(NestedScrollView view) {
        Screens.settle();
        view.scrollTo(0, view.getChildAt(0).getHeight());
        Screens.settle();
    }
}
