package androidsamples.java.ManageExpenses.lock;

import static androidsamples.java.ManageExpenses.testing.LockTests.ANSWER;
import static androidsamples.java.ManageExpenses.testing.LockTests.PIN;
import static androidsamples.java.ManageExpenses.testing.LockTests.await;
import static androidsamples.java.ManageExpenses.testing.LockTests.enter;
import static androidsamples.java.ManageExpenses.testing.LockTests.idle;
import static androidsamples.java.ManageExpenses.testing.LockTests.isSecure;
import static androidsamples.java.ManageExpenses.testing.LockTests.turnOn;
import static androidsamples.java.ManageExpenses.testing.LockTests.type;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.Activity;
import android.os.Looper;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;

import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.FragmentActivity;
import androidx.lifecycle.ViewModelProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputLayout;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowToast;

import java.util.concurrent.TimeUnit;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.testing.FakeSecurityClock;
import androidsamples.java.ManageExpenses.testing.LockTests;
import androidsamples.java.ManageExpenses.testing.LockTests.PlainActivity;

/** The screens of the app lock, used as a user would. */
@RunWith(AndroidJUnit4.class)
public class LockScreensTest {
    private final FakeSecurityClock mClock = new FakeSecurityClock();

    @Before
    public void setUp() {
        LockTests.startProcess(mClock);
    }

    // The lock screen

    private static ActivityController<LockScreenActivity> openLockScreen() {
        return Robolectric.buildActivity(LockScreenActivity.class).setup();
    }

    private static PinPadView pad(ActivityController<LockScreenActivity> screen) {
        return screen.get().findViewById(R.id.lock_pad);
    }

    private static LockScreenActivity.Model model(ActivityController<LockScreenActivity> screen) {
        return new ViewModelProvider(screen.get()).get(LockScreenActivity.Model.class);
    }

    private static void tryPin(ActivityController<LockScreenActivity> screen, String pin) {
        enter(pad(screen), pin);
        await(() -> !model(screen).isBusy());
    }

    @Test
    public void rightPin_unlocks() {
        turnOn();
        ActivityController<LockScreenActivity> screen = openLockScreen();
        assertTrue(isSecure(screen.get().getWindow()));
        tryPin(screen, PIN);
        assertTrue(screen.get().isFinishing());
        assertFalse(AppLock.isLocked());
    }

    @Test
    public void wrongPin_doesNot_andAfterFiveItMustWait() {
        turnOn();
        ActivityController<LockScreenActivity> screen = openLockScreen();
        tryPin(screen, "11112");
        assertFalse(screen.get().isFinishing());
        assertEquals(text(R.string.security_incorrect_pin), ShadowToast.getTextOfLatestToast());
        for (int i = 0; i < 4; i++) tryPin(screen, "11112");
        tryPin(screen, PIN);
        assertTrue(AppLock.isLocked());
        assertFalse(screen.get().isFinishing());

        LockTests.startProcess(mClock); // the wait is stored
        screen = openLockScreen();
        tryPin(screen, PIN);
        assertTrue(AppLock.isLocked());
        mClock.advance(30_000);
        tryPin(screen, PIN);
        assertFalse(AppLock.isLocked());
    }

    @Test
    public void digits_areForgottenWhenTheUserLeaves_butNotOnRotation() {
        turnOn();
        ActivityController<LockScreenActivity> screen = openLockScreen();
        type(pad(screen), "52");
        screen.recreate();
        tryPin(screen, "463");
        assertTrue(screen.get().isFinishing());

        AppLock.lockNow();
        screen = openLockScreen();
        type(pad(screen), "52");
        screen.pause().stop().restart().start().resume();
        tryPin(screen, "463");
        assertFalse(screen.get().isFinishing());
        assertTrue(AppLock.isLocked());
    }

    @Test
    public void rightPin_checkedOnlyAfterTheUserHasLeft_doesNotUnlock() throws Exception {
        turnOn();
        ActivityController<LockScreenActivity> screen = openLockScreen();
        enter(pad(screen), PIN); // the result waits for the main thread
        screen.pause().stop();
        for (int i = 0; i < 20; i++) {
            Thread.sleep(10);
            idle();
        }
        screen.restart().start().resume();
        idle();
        assertTrue(AppLock.isLocked());
        assertFalse(screen.get().isFinishing());
    }

    @Test
    public void lockScreenThatIsNoLongerNeeded_closesItself() {
        turnOn();
        ActivityController<LockScreenActivity> screen = openLockScreen();
        screen.pause().stop();
        // Unlocked from another task
        ActivityController<LockScreenActivity> other = openLockScreen();
        tryPin(other, PIN);
        screen.restart().start();
        assertTrue(screen.get().isFinishing());
    }

    @Test
    public void back_leavesTheAppInsteadOfUnlocking() {
        turnOn();
        ActivityController<LockScreenActivity> screen = openLockScreen();
        screen.get().getOnBackPressedDispatcher().onBackPressed();
        assertFalse(screen.get().isFinishing());
        assertTrue(AppLock.isLocked());
    }

    private static SecurityQuestionSheet holdTheMiddle(
        ActivityController<LockScreenActivity> screen) {
        PinPadView pad = pad(screen);
        long now = SystemClock.uptimeMillis();
        pad.dispatchTouchEvent(MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN,
            pad.getWidth() / 2f, pad.getHeight() / 2f, 0));
        shadowOf(Looper.getMainLooper()).idleFor(PinPadView.HOLD_MS, TimeUnit.MILLISECONDS);
        return (SecurityQuestionSheet) sheet(screen.get());
    }

    private static DialogFragment sheet(FragmentActivity activity) {
        for (androidx.fragment.app.Fragment fragment
            : activity.getSupportFragmentManager().getFragments()) {
            if (fragment instanceof SecureBottomSheet) return (DialogFragment) fragment;
        }
        return null;
    }

    private static void run(DialogFragment sheet, SecureTaskViewModel model, Runnable action) {
        action.run();
        await(() -> !model.isBusy());
        assertNotNull(sheet);
    }

    @Test
    public void forgottenPin_answerAndNewPin_unlock() {
        turnOn();
        ActivityController<LockScreenActivity> screen = openLockScreen();
        SecurityQuestionSheet sheet = holdTheMiddle(screen);
        assertNotNull(sheet);
        SecureTaskViewModel model =
            new ViewModelProvider(sheet).get(SecurityQuestionSheet.Model.class);
        View view = sheet.requireView();
        assertTrue(isSecure(sheet.requireDialog().getWindow()));
        assertEquals("Pet?", textOf(view, R.id.question_text));

        EditText answer = view.findViewById(R.id.forgotten_answer);
        answer.setText("a cat");
        run(sheet, model, () -> view.findViewById(R.id.question_submit).performClick());
        assertEquals(View.VISIBLE, view.findViewById(R.id.question_part).getVisibility());
        assertTrue(AppLock.isLocked());

        answer.setText(ANSWER.toUpperCase(java.util.Locale.ROOT));
        run(sheet, model, () -> view.findViewById(R.id.question_submit).performClick());
        assertEquals(View.GONE, view.findViewById(R.id.question_part).getVisibility());
        assertTrue(AppLock.isLocked()); // the answer alone is not enough

        PinPadView newPin = view.findViewById(R.id.pin_entry_pad);
        enter(newPin, "31415");
        run(sheet, model, () -> enter(newPin, "31415"));
        assertFalse(AppLock.isLocked());
        assertTrue(screen.get().isFinishing());
        assertTrue(AppLock.pins().verifyPin("31415".toCharArray()).isOk());
    }

    @Test
    public void forgottenPin_alsoAfterSomeDigits_whichAreDropped() {
        turnOn();
        ActivityController<LockScreenActivity> screen = openLockScreen();
        model(screen).digits.append('1');
        assertNotNull(holdTheMiddle(screen));
        assertTrue(model(screen).digits.isEmpty());
    }

    @Test
    public void forgottenPin_wrongAnswer_isStillSaidAfterARotation() {
        turnOn();
        ActivityController<LockScreenActivity> screen = openLockScreen();
        SecurityQuestionSheet sheet = holdTheMiddle(screen);
        EditText answer = sheet.requireView().findViewById(R.id.forgotten_answer);
        answer.setText("a cat");
        run(sheet, new ViewModelProvider(sheet).get(SecurityQuestionSheet.Model.class),
            () -> sheet.requireView().findViewById(R.id.question_submit).performClick());
        screen.recreate();
        idle();
        TextInputLayout layout = sheet(screen.get()).requireView()
            .findViewById(R.id.forgotten_answer_layout);
        assertEquals("a cat", layout.getEditText().getText().toString());
        assertEquals(text(R.string.security_answer_wrong), String.valueOf(layout.getError()));
        layout.getEditText().setText("a dog");
        screen.recreate();
        idle();
        assertNull(((TextInputLayout) sheet(screen.get()).requireView()
            .findViewById(R.id.forgotten_answer_layout)).getError());
    }

    @Test
    public void forgottenPin_isClosedWhenTheUserLeaves() {
        turnOn();
        ActivityController<LockScreenActivity> screen = openLockScreen();
        assertNotNull(holdTheMiddle(screen));
        screen.pause().stop().restart().start().resume();
        idle();
        assertNull(sheet(screen.get()));
    }

    // Turning it on

    private static ActivityController<PinSetupActivity> openSetup() {
        ActivityController<PinSetupActivity> setup =
            Robolectric.buildActivity(PinSetupActivity.class);
        setup.get().setTheme(R.style.Theme_ManageExpenses);
        return setup.setup();
    }

    private static void next(ActivityController<PinSetupActivity> setup) {
        setup.get().findViewById(R.id.setup_next).performClick();
        idle();
    }

    private static PinPadView entry(ActivityController<PinSetupActivity> setup) {
        return setup.get().findViewById(R.id.pin_entry_pad);
    }

    private static void assertShown(ActivityController<PinSetupActivity> setup, int id) {
        assertEquals(View.VISIBLE, setup.get().findViewById(id).getVisibility());
    }

    private static ActivityController<PinSetupActivity> setUpToTheQuestion() {
        ActivityController<PinSetupActivity> setup = openSetup();
        assertShown(setup, R.id.setup_explain);
        next(setup);
        enter(entry(setup), "12345"); // too simple
        assertFalse(textOf(setup.get(), R.id.pin_entry_error).isEmpty());
        enter(entry(setup), PIN);
        enter(entry(setup), "52464"); // not the same
        assertEquals(text(R.string.security_pin_mismatch),
            textOf(setup.get(), R.id.pin_entry_error));
        enter(entry(setup), PIN);
        type(entry(setup), PIN.substring(0, 2));
        setup.recreate();
        enter(entry(setup), PIN.substring(2));
        assertShown(setup, R.id.setup_practise);
        PinPadView practise = setup.get().findViewById(R.id.setup_practise_pad);
        enter(practise, "11112");
        assertEquals(text(R.string.security_practise_wrong),
            textOf(setup.get(), R.id.setup_practise_feedback));
        enter(practise, PIN);
        assertEquals(text(R.string.security_practise_right),
            textOf(setup.get(), R.id.setup_practise_feedback));
        next(setup);
        assertShown(setup, R.id.setup_question);
        return setup;
    }

    private static void chooseQuestion(ActivityController<PinSetupActivity> setup) {
        MaterialAutoCompleteTextView menu = setup.get().findViewById(R.id.question_menu);
        menu.setText(setup.get().getResources()
            .getStringArray(R.array.security_questions)[0], false);
    }

    @Test
    public void setup_fromBeginningToEnd() {
        ActivityController<PinSetupActivity> setup = setUpToTheQuestion();
        next(setup); // without a question
        assertFalse(AppLock.isEnabled());
        chooseQuestion(setup);
        next(setup); // without an answer
        assertFalse(AppLock.isEnabled());
        assertEquals(0, LockTests.storedValues()); // nothing is stored before the end

        ((EditText) setup.get().findViewById(R.id.question_answer)).setText(ANSWER);
        next(setup);
        next(setup); // a double tap
        SecureTaskViewModel model =
            new ViewModelProvider(setup.get()).get(PinSetupActivity.Model.class);
        await(() -> !model.isBusy());
        assertShown(setup, R.id.setup_done);
        assertTrue(AppLock.isEnabled());
        assertFalse(AppLock.isLocked());
        setup.recreate();
        assertShown(setup, R.id.setup_done);
        next(setup);
        assertTrue(setup.get().isFinishing());

        assertTrue(AppLock.pins().verifyPin(PIN.toCharArray()).isOk());
        assertTrue(AppLock.pins().verifySecurityAnswer(ANSWER.toCharArray()).isOk());
        mClock.advance(1_000);
    }

    @Test
    public void setup_leftBeforeTheEnd_leavesTheLockOff() {
        ActivityController<PinSetupActivity> setup = setUpToTheQuestion();
        chooseQuestion(setup);
        setup.pause().stop().destroy();
        assertFalse(AppLock.isEnabled());
        assertEquals(0, LockTests.storedValues());
    }

    @Test
    public void setup_doesNotReplaceAPin() {
        turnOn();
        ActivityController<PinSetupActivity> setup =
            Robolectric.buildActivity(PinSetupActivity.class);
        setup.create();
        assertTrue(setup.get().isFinishing());
    }

    @Test
    @Config(qualifiers = "land", fontScale = 2f)
    public void setup_opensInLandscapeWithLargeText() {
        assertShown(openSetup(), R.id.setup_explain);
        assertNotNull(setUpToTheQuestion());
    }

    // Changing it and turning it off

    private static PlainActivity openSettings() {
        PlainActivity settings = Robolectric.buildActivity(PlainActivity.class).setup().get();
        AppLock.unlock();
        return settings;
    }

    private static void enterInSheet(DialogFragment sheet, String pin) {
        PinPadView pad = sheet.requireView().findViewById(R.id.pin_entry_pad);
        run(sheet, new ViewModelProvider(sheet).get(PinSheet.Model.class), () -> enter(pad, pin));
    }

    @Test
    public void turnOff_asksForThePin() {
        turnOn();
        PlainActivity settings = openSettings();
        AppLock.startTurnOff(settings);
        AppLock.startTurnOff(settings); // a double tap
        assertEquals(1, settings.getSupportFragmentManager().getFragments().size());
        DialogFragment sheet = sheet(settings);
        assertTrue(isSecure(sheet.requireDialog().getWindow()));
        enterInSheet(sheet, "11112");
        assertTrue(AppLock.isEnabled());
        assertEquals(text(R.string.security_incorrect_pin),
            textOf(sheet.requireView(), R.id.pin_entry_error));

        enterInSheet(sheet, PIN);
        assertFalse(AppLock.isEnabled());
        assertEquals(0, LockTests.storedValues());
        assertNull(sheet(settings));
        assertFalse(isSecure(settings.getWindow()));
    }

    @Test
    public void changePin() {
        turnOn();
        PlainActivity settings = openSettings();
        AppLock.startChangePin(settings);
        DialogFragment sheet = sheet(settings);
        enterInSheet(sheet, PIN);
        enterInSheet(sheet, "31415");
        enterInSheet(sheet, "31416"); // not the same
        assertEquals(text(R.string.security_pin_mismatch),
            textOf(sheet.requireView(), R.id.pin_entry_error));
        enterInSheet(sheet, "31415");
        enterInSheet(sheet, "31415");
        assertNull(sheet(settings));
        assertFalse(AppLock.pins().verifyPin(PIN.toCharArray()).isOk());
        assertTrue(AppLock.pins().verifyPin("31415".toCharArray()).isOk());
    }

    @Test
    public void changeQuestion_afterThePin() {
        turnOn();
        PlainActivity settings = openSettings();
        AppLock.startChangeQuestion(settings);
        enterInSheet(sheet(settings), PIN);
        idle();
        DialogFragment sheet = sheet(settings);
        assertTrue(sheet instanceof SecurityQuestionSheet);
        View view = sheet.requireView();
        assertEquals("Pet?", textOf(view, R.id.question_own));
        ((EditText) view.findViewById(R.id.question_own)).setText("Street?");
        ((EditText) view.findViewById(R.id.question_answer)).setText("Elm");
        run(sheet, new ViewModelProvider(sheet).get(SecurityQuestionSheet.Model.class),
            () -> view.findViewById(R.id.question_submit).performClick());
        assertNull(sheet(settings));
        assertEquals("Street?", AppLock.pins().getSecurityQuestion());
        assertTrue(AppLock.pins().verifySecurityAnswer("elm".toCharArray()).isOk());
    }

    @Test
    public void whileOff_thereIsNothingToChange() {
        PlainActivity settings = Robolectric.buildActivity(PlainActivity.class).setup().get();
        AppLock.startTurnOff(settings);
        AppLock.startChangePin(settings);
        AppLock.startChangeQuestion(settings);
        assertNull(sheet(settings));
        AppLock.startSetup(settings);
        assertEquals(PinSetupActivity.class.getName(), shadowOf(settings)
            .getNextStartedActivity().getComponent().getClassName());
    }

    private static String text(int id) {
        return LockTests.app().getString(id);
    }

    private static String textOf(View root, int id) {
        return ((TextView) root.findViewById(id)).getText().toString();
    }

    private static String textOf(Activity activity, int id) {
        return ((TextView) activity.findViewById(id)).getText().toString();
    }
}
