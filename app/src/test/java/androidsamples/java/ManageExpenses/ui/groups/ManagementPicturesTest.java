package androidsamples.java.ManageExpenses.ui.groups;

import android.net.Uri;
import android.view.View;

import androidx.core.widget.NestedScrollView;
import androidx.fragment.app.DialogFragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.GraphicsMode;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.NavGraphDirections;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.data.repository.UndoToken;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.ui.backup.TransferViewModel;
import androidsamples.java.ManageExpenses.ui.common.ScreenPicturesTest;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.theme.ColourTheme;
import androidsamples.java.ManageExpenses.ui.theme.ThemePrefs;

/**
 * As {@link ScreenPicturesTest}, for the screens opened from the settings: categories, types, trash
 * and unreadable rows, to app/build/screens/manage_*.png.
 */
@RunWith(AndroidJUnit4.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ManagementPicturesTest {
    @Rule public final Screens screens = new Screens();

    private MainActivity mActivity;

    @Before
    public void fillApp() throws Exception {
        LocalDateTime day = LocalDateTime.of(2026, 2, 14, 12, 30);
        UUID trip = Screens.addGroup("Goa trip");
        UUID old = Screens.addGroup("A group with a very long name that does not fit on one line");
        Screens.addExpense(trip, "Hotel with breakfast, two nights, sea view and late checkout",
            day, 1_249_999);
        Screens.addExpense(trip, "", day, -500);
        Screens.addExpense(old, "Flat", day, 99_999_999_999L);
        List<Expense> expenses = Await.value(
            ExpenseRepository.getInstance().getExpenses(trip), list -> list.size() == 2);
        for (Expense expense : expenses) {
            Await.<UndoToken>result(callback -> ExpenseRepository.getInstance().deleteExpenses(
                Collections.singletonList(expense.id), callback));
        }
        Await.<UndoToken>result(callback ->
            ExpenseRepository.getInstance().deleteGroup(old, callback));
    }

    private void importRows() throws Exception {
        File file = new File(ApplicationProvider.getApplicationContext().getCacheDir(), "in.csv");
        Files.write(file.toPath(), ("Group,Date,Amount,Description\n"
            + "Goa trip,someday in the spring,1250.00,Dinner at the harbour with all of us\n"
            + "Food,\"Mon, Mar 02, 2026 13:45:00\",12.5o,Tea\n"
            + "Food,\"Mon, Mar 02, 2026 13:45:00\",12.50,Bus\n"
            + "only this\n").getBytes(StandardCharsets.UTF_8));
        new ViewModelProvider(mActivity).get(TransferViewModel.class).importCsv(Uri.fromFile(file));
        Screens.waitUntil(() -> row(R.id.unreadable_rows).isShown());
    }

    @Test
    public void navy() throws Exception {
        for (ThemePrefs.Mode mode : new ThemePrefs.Mode[] {
            ThemePrefs.Mode.LIGHT, ThemePrefs.Mode.DARK}) {
            Screens.use(ColourTheme.NAVY, mode);
            allScreens("manage_navy_" + mode.key + "_");
            Screens.close();
        }
    }

    @Test
    public void solarizedLight() throws Exception {
        Screens.use(ColourTheme.SOLARIZED, ThemePrefs.Mode.LIGHT);
        allScreens("manage_solarized_light_");
    }

    @Test
    public void landscape() throws Exception {
        RuntimeEnvironment.setQualifiers(Screens.LANDSCAPE);
        allScreens("manage_landscape_");
    }

    @Test
    public void largeFont() throws Exception {
        RuntimeEnvironment.setFontScale(2);
        allScreens("manage_large_font_");
    }

    private void allScreens(String prefix) throws Exception {
        mActivity = Screens.open();
        Ui.navigate(Screens.screen(mActivity), NavGraphDirections.openSettings());
        Screens.settle();
        importRows();
        Screens.picture(mActivity, prefix + "settings");

        row(R.id.unreadable_rows).performClick();
        waitForRows(3);
        Screens.picture(mActivity, prefix + "import_rows");
        buttonOfRow(0, R.id.keep).performClick();
        Screens.waitUntil(() -> sheet().findViewById(R.id.save).isEnabled());
        Screens.picture(mActivity, prefix + "import_row_editor");
        sheet().findViewById(R.id.save).performClick();
        Screens.picture(mActivity, prefix + "import_row_error");
        back();
        back();

        row(R.id.trash).performClick();
        waitForRows(3);
        Screens.picture(mActivity, prefix + "trash");
        buttonOfRow(0, R.id.remove).performClick();
        Screens.picture(mActivity, prefix + "trash_delete");
        ((DialogFragment) Screens.screen(mActivity)
            .getChildFragmentManager().getFragments().get(0)).dismiss();
        back();

        row(R.id.categories).performClick();
        waitForRows(12);
        Screens.picture(mActivity, prefix + "categories");
        rowAt(0).performClick();
        Screens.waitUntil(() -> sheet().findViewById(R.id.save).isEnabled());
        Screens.picture(mActivity, prefix + "category_editor");
        NestedScrollView scroll = sheet().findViewById(R.id.editor_scroll);
        scroll.scrollTo(0, scroll.getChildAt(0).getHeight());
        Screens.picture(mActivity, prefix + "category_editor_end");
        back();
        back();

        row(R.id.types).performClick();
        waitForRows(3);
        Screens.picture(mActivity, prefix + "types");
        rowAt(0).performClick();
        Screens.waitUntil(() -> sheet().findViewById(R.id.save).isEnabled());
        Screens.picture(mActivity, prefix + "type_editor");
        sheet().findViewById(R.id.delete).performClick();
        Screens.waitUntil(() ->
            !Screens.screen(mActivity).getChildFragmentManager().getFragments().isEmpty());
        Screens.picture(mActivity, prefix + "type_delete");
    }

    private View row(int id) {
        return mActivity.findViewById(id);
    }

    private View sheet() {
        return ((DialogFragment) Screens.screen(mActivity)).requireView();
    }

    private void waitForRows(int count) {
        Screens.waitUntil(() -> {
            RecyclerView list = list();
            return list != null && list.getChildCount() > 0
                && list.getAdapter().getItemCount() == count;
        });
    }

    private RecyclerView list() {
        return Screens.screen(mActivity).requireView().findViewById(R.id.list);
    }

    private View rowAt(int position) {
        return list().findViewHolderForAdapterPosition(position).itemView;
    }

    private View buttonOfRow(int position, int button) {
        return rowAt(position).findViewById(button);
    }

    private void back() {
        Screens.navigation(mActivity).popBackStack();
        Screens.settle();
    }
}
