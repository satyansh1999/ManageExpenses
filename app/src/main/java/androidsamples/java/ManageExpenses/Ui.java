package androidsamples.java.ManageExpenses;

import android.content.Context;
import android.text.format.DateUtils;

import androidx.annotation.NonNull;
import androidx.fragment.app.Fragment;
import androidx.navigation.NavController;
import androidx.navigation.NavDestination;
import androidx.navigation.NavDirections;
import androidx.navigation.fragment.NavHostFragment;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

/** Small things that several screens need. */
final class Ui {
    private Ui() {}

    /**
     * Opens a screen. Does nothing on the second tap of a double tap: the app is then already at the
     * new screen, which does not have this action, and navigating again would crash.
     */
    static void navigate(@NonNull Fragment from, @NonNull NavDirections action) {
        NavController navController = NavHostFragment.findNavController(from);
        NavDestination current = navController.getCurrentDestination();
        if (current != null && current.getAction(action.getActionId()) != null) {
            navController.navigate(action);
        }
    }

    /** For example "Mon, Jan 1, 2024", in the phone's language. */
    @NonNull
    static String formatDate(@NonNull Context context, @NonNull LocalDateTime date) {
        long millis = date.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        return DateUtils.formatDateTime(context, millis, DateUtils.FORMAT_SHOW_DATE
            | DateUtils.FORMAT_SHOW_WEEKDAY | DateUtils.FORMAT_SHOW_YEAR
            | DateUtils.FORMAT_ABBREV_ALL);
    }

    /**
     * Shows a new version of a list. If the user was at the top, the list stays there: otherwise a
     * row added at the top would be out of sight above the first visible row.
     */
    static <T> void showList(@NonNull RecyclerView view, @NonNull ListAdapter<T, ?> adapter,
                             @NonNull List<T> list) {
        boolean wasAtTop = adapter.getItemCount() > 0 && !view.canScrollVertically(-1);
        adapter.submitList(list, () -> {
            if (wasAtTop) view.scrollToPosition(0);
        });
    }
}
