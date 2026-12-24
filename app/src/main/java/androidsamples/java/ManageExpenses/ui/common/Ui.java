package androidsamples.java.ManageExpenses.ui.common;

import android.app.Activity;
import android.content.Context;
import android.os.Bundle;
import android.text.format.DateFormat;
import android.text.format.DateUtils;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.IdRes;
import androidx.annotation.NonNull;
import androidx.annotation.PluralsRes;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;
import androidx.navigation.NavController;
import androidx.navigation.NavDestination;
import androidx.navigation.NavDirections;
import androidx.navigation.NavGraph;
import androidx.navigation.NavOptions;
import androidx.navigation.fragment.DialogFragmentNavigator;
import androidx.navigation.fragment.FragmentNavigator;
import androidx.navigation.fragment.NavHostFragment;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.snackbar.Snackbar;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.lock.AppLock;
import androidsamples.java.ManageExpenses.lock.ShowsWhileLocked;
import androidsamples.java.ManageExpenses.logic.money.AppCurrency;
import androidsamples.java.ManageExpenses.logic.money.Currencies;
import androidsamples.java.ManageExpenses.logic.money.Money;
import androidsamples.java.ManageExpenses.ui.motion.Entrance;
import androidsamples.java.ManageExpenses.ui.motion.RowAnimator;

/** Small things that several screens need. */
public final class Ui {
    private Ui() {}

    /**
     * Opens a screen. Does nothing on the second tap of a double tap, or if the user opened something
     * else at the same moment: {@code from} is then no longer the screen in front.
     */
    public static void navigate(@NonNull Fragment from, @NonNull NavDirections action) {
        NavController navController = NavHostFragment.findNavController(from);
        if (isInFront(from, navController)) navController.navigate(action);
    }

    /** As above, but in place of {@code from}, which closes: Back then leads to what is below it. */
    public static void navigateInstead(@NonNull Fragment from, @NonNull NavDirections action) {
        if (!isInFront(from)) return;
        NavController navController = NavHostFragment.findNavController(from);
        int current = Objects.requireNonNull(navController.getCurrentDestination()).getId();
        navController.navigate(action, new NavOptions.Builder().setPopUpTo(current, true).build());
    }

    /** Whether {@link #navigate} would open anything. */
    public static boolean isInFront(@NonNull Fragment from) {
        return isInFront(from, NavHostFragment.findNavController(from));
    }

    /**
     * Opens another tab.
     *
     * @param tab id of its navigation graph, for example {@code R.id.nav_compare}
     * @param args for the first screen of the tab, which then starts afresh. Null to find the tab the
     *     way the user left it
     */
    public static void openTab(@NonNull Fragment from, @IdRes int tab, @Nullable Bundle args) {
        NavController navController = NavHostFragment.findNavController(from);
        if (!isInFront(from, navController)) return;
        // Else the next tap on the tab would bring back what was there before.
        if (args != null) navController.clearBackStack(tab);
        openTab(navController, tab, args);
    }

    /** As above, for the bar with the tabs, which is always in front. */
    public static void openTab(@NonNull NavController navController, @IdRes int tab,
                               @Nullable Bundle args) {
        int start = NavGraph.findStartDestination(navController.getGraph()).getId();
        // The same as NavigationUI does for a tap on the tab, with another fade.
        navController.navigate(tab, args, new NavOptions.Builder()
            .setPopUpTo(start, false, true)
            .setLaunchSingleTop(true)
            .setRestoreState(args == null)
            .setEnterAnim(R.animator.fade_enter)
            .setExitAnim(R.animator.fade_exit)
            .setPopEnterAnim(R.animator.fade_enter)
            .setPopExitAnim(R.animator.fade_exit)
            .build());
    }

    private static boolean isInFront(Fragment fragment, NavController navController) {
        Fragment screen = fragment;
        while (!(screen.getParentFragment() instanceof NavHostFragment)) {
            screen = screen.requireParentFragment(); // a fragment inside a screen
        }
        String name = screen.getClass().getName();
        NavDestination current = navController.getCurrentDestination();
        if (current instanceof FragmentNavigator.Destination) {
            return ((FragmentNavigator.Destination) current).getClassName().equals(name);
        }
        return current instanceof DialogFragmentNavigator.Destination
            && ((DialogFragmentNavigator.Destination) current).getClassName().equals(name);
    }

    /** Shows a short message for some seconds. It stays when the screen changes. */
    public static void showMessage(@NonNull Activity activity, @NonNull CharSequence text) {
        showSnackbar(activity, text, Snackbar.LENGTH_LONG, 0, null, null, null, null, null);
    }

    /** The same with a tick that draws itself, for the few things worth a small celebration. */
    public static void showDone(@NonNull Activity activity, @NonNull CharSequence text) {
        showSnackbar(activity, text, Snackbar.LENGTH_LONG, 0, null, null, null, null, null,
            MessageBar::addTick);
    }

    /**
     * Shows a message until the user closes it.
     *
     * @param onGone forgets what the message tells; see {@link #showSnackbar}. Until then the caller
     *     must keep it and show it again when the activity is created again
     */
    public static void showLastingMessage(@NonNull Activity activity, @NonNull CharSequence text,
                                          @NonNull Runnable onGone) {
        showLastingMessage(activity, text, android.R.string.ok, () -> {}, onGone);
    }

    /** As above, with another button, and a cross to close it. */
    public static void showLastingMessage(@NonNull Activity activity, @NonNull CharSequence text,
                                          @StringRes int button, @NonNull Runnable action,
                                          @NonNull Runnable onGone) {
        showSnackbar(activity, text, Snackbar.LENGTH_INDEFINITE, button, action, onGone, null, null,
            null);
    }

    /** A lasting message about what the user has just tried, inside the open sheet if there is one. */
    public static void showFailure(@NonNull FragmentActivity activity, @NonNull CharSequence text,
                                   @NonNull Runnable onGone) {
        showSnackbar(activity, text, Snackbar.LENGTH_INDEFINITE, android.R.string.ok, () -> {},
            onGone, null, () -> EditorSheet.inFront(activity), null);
    }

    /** Takes away the message that is shown, if any, because it no longer matters. */
    public static void dismissMessage(@NonNull Activity activity) {
        Object message = activity.findViewById(R.id.content).getTag();
        if (message instanceof Snackbar) ((Snackbar) message).dismiss();
    }

    /** As above, but only if it is the message with this text, on the screen or in a sheet. */
    public static void dismissMessage(@NonNull Activity activity, @NonNull CharSequence text) {
        Object message = activity.findViewById(R.id.content).getTag();
        if (!(message instanceof Snackbar)) return;
        TextView shown = ((Snackbar) message).getView()
            .findViewById(com.google.android.material.R.id.snackbar_text);
        if (text.toString().contentEquals(shown.getText())) ((Snackbar) message).dismiss();
    }

    /** Shows a message with a button, for example to undo what it tells, and a cross to close it. */
    public static void showMessage(@NonNull Activity activity, @NonNull CharSequence text,
                                   @StringRes int button, @NonNull Runnable action) {
        showSnackbar(activity, text, Snackbar.LENGTH_LONG, button, action, null, null, null, null);
    }

    /** The same for a given time. */
    public static void showMessage(@NonNull Activity activity, @NonNull CharSequence text, int millis,
                                   @StringRes int button, @NonNull Runnable action,
                                   @Nullable Runnable onGone) {
        showSnackbar(activity, text, millis, button, action, onGone, null, null, null);
    }

    /** As {@link #showMessage(Activity, CharSequence)}, but where {@code place} says. */
    public static void showMessage(@NonNull Activity activity, @NonNull CharSequence text,
                                   @NonNull Supplier<BottomSheetDialogFragment> place) {
        showSnackbar(activity, text, Snackbar.LENGTH_LONG, 0, null, null, null, place, null);
    }

    /**
     * Shows a message with a button for a given time, on the screen or in a sheet.
     *
     * @param place gives the sheet, or null for the screen. Asked when the message is about to come
     * @param onSheetClosed is called when its sheet closes, also if the message had gone before. If it
     *     goes only because of that, {@code onGone} is not called
     */
    public static void showMessage(@NonNull Activity activity, @NonNull CharSequence text, int millis,
                                   @StringRes int button, @NonNull Runnable action,
                                   @NonNull Runnable onGone,
                                   @NonNull Supplier<BottomSheetDialogFragment> place,
                                   @NonNull Runnable onSheetClosed) {
        showSnackbar(activity, text, millis, button, action, onGone, onSheetClosed, place, null);
    }

    /**
     * The same inside a sheet, above its view {@code buttons}, for what matters only there. It goes
     * with the sheet, and does not come at all if the sheet has closed while the app was locked.
     */
    public static void showMessage(@NonNull EditorSheet sheet, @NonNull CharSequence text, int millis,
                                   @StringRes int button, @NonNull Runnable action,
                                   @Nullable Runnable onGone) {
        showSnackbar(sheet.requireActivity(), text, millis, button, action, onGone, null, () -> sheet,
            sheet);
    }

    private static void showSnackbar(Activity activity, CharSequence text, int duration,
                                     @StringRes int button, @Nullable Runnable action,
                                     @Nullable Runnable onGone, @Nullable Runnable onSheetClosed,
                                     @Nullable Supplier<? extends BottomSheetDialogFragment> place,
                                     @Nullable EditorSheet only) {
        showSnackbar(activity, text, duration, button, action, onGone, onSheetClosed, place, only,
            message -> {});
    }

    /**
     * @param onGone is called when the message was closed, replaced or shown long enough, but not
     *     when it only goes because the activity is created again, for example after a rotation
     * @param onSheetClosed is called when the sheet that it was shown in closes, even if it had gone
     *     before. If not null, a message that goes with its sheet does not count as gone
     * @param place gives the sheet that it is shown in, or null for the screen. Null: the screen
     * @param only the only sheet that it may be shown in, or null
     * @param extra adds what only this message has
     */
    private static void showSnackbar(Activity activity, CharSequence text, int duration,
                                     @StringRes int button, @Nullable Runnable action,
                                     @Nullable Runnable onGone, @Nullable Runnable onSheetClosed,
                                     @Nullable Supplier<? extends BottomSheetDialogFragment> place,
                                     @Nullable EditorSheet only,
                                     @NonNull Consumer<Snackbar> extra) {
        ViewGroup content = activity.findViewById(R.id.content);
        // Posted, so that a screen that is just being opened or closed is there or gone.
        Runnable show = () -> {
            if (activity.isDestroyed()) return; // while it waited for the PIN
            if (only != null && only.getView() == null) return;
            BottomSheetDialogFragment sheet = place == null ? null : place.get();
            Snackbar message = Snackbar.make(
                sheet == null ? content : sheet.requireView(), text, duration);
            if (sheet != null && onSheetClosed != null) {
                // Not left to the message: the sheet may close before that has appeared.
                sheet.getViewLifecycleOwner().getLifecycle().addObserver(
                    new DefaultLifecycleObserver() {
                        @Override
                        public void onDestroy(@NonNull LifecycleOwner view) {
                            onSheetClosed.run();
                        }
                    });
            }
            // The default of two lines cuts off an import result in a large font.
            message.setTextMaxLines(6);
            if (action != null) message.setAction(button, v -> action.run());
            if (onGone != null) {
                message.addCallback(new Snackbar.Callback() {
                    @Override
                    public void onDismissed(Snackbar bar, int event) {
                        if (activity.isDestroyed()) return;
                        boolean wentWithSheet = onSheetClosed != null && sheet != null
                            && !EditorSheet.isOpen(sheet);
                        if (!wentWithSheet) onGone.run();
                    }
                });
            }
            MessageBar.swipeBothWays(message);
            if (action != null && button != android.R.string.ok) MessageBar.addClose(message);
            if (sheet == null) {
                MessageBar.liftAdd(content, message);
            } else {
                // Not over the buttons of the sheet, which the keyboard moves.
                View buttons = sheet.requireView().findViewById(R.id.buttons);
                if (buttons != null && buttons.isShown()) message.setAnchorView(buttons);
                message.setAnchorViewLayoutListenerEnabled(true);
            }
            extra.accept(message);
            content.setTag(message); // for dismissMessage
            message.show();
        };
        // An activity that may show while the app is locked has nothing to wait for.
        content.post(activity instanceof ShowsWhileLocked ? show : () -> AppLock.whenUnlocked(show));
    }

    /** An amount in the currency of the app, to read; see {@link Money#display}. */
    @NonNull
    public static String formatAmount(@NonNull Context context, long amountMinor) {
        return formatAmount(context, amountMinor, AppCurrency.get(context));
    }

    /** For example "12 expenses", or "12 expenses, 2 converted" if some are in another currency. */
    @NonNull
    public static String describeCount(@NonNull Context context, @PluralsRes int plural, int count,
                                       int converted) {
        String text = context.getResources().getQuantityString(plural, count, count);
        return converted == 0 ? text : context.getString(R.string.count_and_converted, text,
            context.getResources().getQuantityString(
                R.plurals.converted_count, converted, converted));
    }

    /** An amount in any currency. */
    @NonNull
    public static String formatAmount(@NonNull Context context, long amountMinor,
                                      @NonNull String currency) {
        return Money.display(amountMinor, Currencies.locale(context), currency);
    }

    /** For example "Mon, Jan 1, 2024", in the phone's language. */
    @NonNull
    public static String formatDate(@NonNull Context context, @NonNull LocalDateTime date) {
        long millis = date.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        return DateUtils.formatDateTime(context, millis, DateUtils.FORMAT_SHOW_DATE
            | DateUtils.FORMAT_SHOW_WEEKDAY | DateUtils.FORMAT_SHOW_YEAR
            | DateUtils.FORMAT_ABBREV_ALL);
    }

    /** For example "Jan 1, 2024", in the phone's language. */
    @NonNull
    public static String formatShortDate(@NonNull Context context, @NonNull LocalDateTime date) {
        long millis = date.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        return DateUtils.formatDateTime(context, millis, DateUtils.FORMAT_SHOW_DATE
            | DateUtils.FORMAT_SHOW_YEAR | DateUtils.FORMAT_ABBREV_ALL);
    }

    @NonNull
    public static String formatShortDate(@NonNull Context context, @NonNull LocalDate date) {
        // Noon: midnight does not exist on some days in some countries.
        return formatShortDate(context, date.atTime(12, 0));
    }

    /** For example "Jan 1", or "Jan 1, 2024" if it is not in this year, in the phone's language. */
    @NonNull
    public static String formatDayAndMonth(@NonNull Context context, @NonNull LocalDateTime date) {
        long millis = date.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        boolean thisYear = date.getYear() == LocalDate.now().getYear();
        return DateUtils.formatDateTime(context, millis, DateUtils.FORMAT_SHOW_DATE
            | (thisYear ? DateUtils.FORMAT_NO_YEAR : DateUtils.FORMAT_SHOW_YEAR)
            | DateUtils.FORMAT_ABBREV_ALL);
    }

    /** For example "Nov 1 – Dec 24, 2025", in the phone's language. */
    @NonNull
    public static String formatDateRange(@NonNull Context context, @NonNull LocalDate from,
                                         @NonNull LocalDate until) {
        return formatRange(context, from, until, 0);
    }

    /** For example "Oct – Dec 2025", in the phone's language. */
    @NonNull
    public static String formatMonthRange(@NonNull Context context, @NonNull YearMonth from,
                                          @NonNull YearMonth until) {
        return formatRange(context, from.atDay(1), until.atDay(1), DateUtils.FORMAT_NO_MONTH_DAY);
    }

    private static String formatRange(Context context, LocalDate from, LocalDate until, int flags) {
        // Noon: midnight at the end would count as the end of the day before.
        ZoneId zone = ZoneId.systemDefault();
        return DateUtils.formatDateRange(context,
            from.atTime(12, 0).atZone(zone).toInstant().toEpochMilli(),
            until.atTime(12, 0).atZone(zone).toInstant().toEpochMilli(),
            flags | DateUtils.FORMAT_SHOW_DATE | DateUtils.FORMAT_SHOW_YEAR
                | DateUtils.FORMAT_ABBREV_MONTH);
    }

    /** For example "Jan 1, 2024, 13:45", in the phone's language. */
    @NonNull
    public static String formatDateTime(@NonNull Context context, @NonNull LocalDateTime date) {
        long millis = date.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        return DateUtils.formatDateTime(context, millis, DateUtils.FORMAT_SHOW_DATE
            | DateUtils.FORMAT_SHOW_YEAR | DateUtils.FORMAT_SHOW_TIME
            | DateUtils.FORMAT_ABBREV_ALL);
    }

    /** For example "January 2024", in the phone's language. */
    @NonNull
    public static String formatMonth(@NonNull YearMonth month) {
        Locale locale = Locale.getDefault();
        return DateTimeFormatter.ofPattern(
            DateFormat.getBestDateTimePattern(locale, "yMMMM"), locale).format(month);
    }

    /** For where the month is known: for example "1 Mon", in the phone's language. */
    @NonNull
    public static String formatDay(@NonNull LocalDateTime date) {
        Locale locale = Locale.getDefault();
        return DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "EEEd"), locale)
            .format(date);
    }

    /**
     * Shows a new version of a list. If the user was at the top, the list stays there: otherwise a
     * row added at the top would be out of sight above the first visible row. The first list of its
     * kind after the start of the app fades in.
     */
    public static <T> void showList(@NonNull RecyclerView view, @NonNull ListAdapter<T, ?> adapter,
                                    @NonNull List<T> list) {
        adapter.submitList(list, beforeList(view, adapter, list));
    }

    /** The same for a list that can be long. */
    public static <T> void showList(@NonNull RecyclerView view,
                                    @NonNull RowListAdapter<T, ?> adapter, @NonNull List<T> list) {
        adapter.submitList(list, beforeList(view, adapter, list));
    }

    /** @return what to do when it is there */
    private static Runnable beforeList(RecyclerView view, RecyclerView.Adapter<?> adapter,
                                       List<?> list) {
        boolean wasAtTop = adapter.getItemCount() > 0 && !view.canScrollVertically(-1);
        RowAnimator.onList(view);
        // Not when the first row is added to an empty list: then that row moves.
        boolean isFirst = view.getTag(R.id.list) == null;
        view.setTag(R.id.list, true);
        if (isFirst && !list.isEmpty()) {
            Entrance.fadeIn(view, "list " + adapter.getClass().getName());
        }
        return () -> {
            if (wasAtTop) view.scrollToPosition(0);
        };
    }
}
