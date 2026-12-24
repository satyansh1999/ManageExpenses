package androidsamples.java.ManageExpenses.ui.backup;

import static org.junit.Assert.assertTrue;

import android.graphics.Rect;
import android.net.Uri;
import android.view.View;

import androidx.fragment.app.DialogFragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.GraphicsMode;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.NavGraphDirections;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.theme.ColourTheme;
import androidsamples.java.ManageExpenses.ui.theme.ThemePrefs;

/** Pictures of a row to fix that has tags, in build/screens, to look at. */
@RunWith(AndroidJUnit4.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ImportRowTagsPicturesTest {
    @Rule public final Screens screens = new Screens();

    @Test
    public void light() throws Exception {
        Screens.use(ColourTheme.NAVY, ThemePrefs.Mode.LIGHT);
        picture("light");
    }

    @Test
    public void dark() throws Exception {
        Screens.use(ColourTheme.NAVY, ThemePrefs.Mode.DARK);
        picture("dark");
    }

    @Test
    public void landscape() throws Exception {
        RuntimeEnvironment.setQualifiers(Screens.LANDSCAPE);
        picture("landscape");
    }

    @Test
    public void largeFont() throws Exception {
        RuntimeEnvironment.setFontScale(2);
        picture("large_font");
    }

    private void picture(String name) throws Exception {
        MainActivity activity = Screens.open();
        Ui.navigate(Screens.screen(activity), NavGraphDirections.openSettings());
        Screens.settle();
        File file = new File(ApplicationProvider.getApplicationContext().getCacheDir(), "in.csv");
        Files.write(file.toPath(), ("Group,Date,Amount,Description,ID,Tags\n"
            + "Goa trip,someday in the spring,1250.00,Dinner at the harbour,,"
            + "\"Goa 2026, Work, Paid by the company, With friends\"\n")
            .getBytes(StandardCharsets.UTF_8));
        new ViewModelProvider(activity).get(TransferViewModel.class).importCsv(Uri.fromFile(file));
        Screens.waitUntil(() -> activity.findViewById(R.id.unreadable_rows).isShown());
        activity.findViewById(R.id.unreadable_rows).performClick();
        Screens.waitUntil(() -> {
            RecyclerView list = activity.findViewById(R.id.list);
            return list != null && list.findViewHolderForAdapterPosition(0) != null
                && list.getAdapter() instanceof ImportRowAdapter;
        });
        activity.<RecyclerView>findViewById(R.id.list).findViewHolderForAdapterPosition(0)
            .itemView.findViewById(R.id.keep).performClick();
        Screens.waitUntil(() -> Screens.screen(activity) instanceof ImportRowEditorFragment
            && sheet(activity).findViewById(R.id.save).isEnabled());
        Screens.picture(activity, "import_row_tags_" + name);
        View tags = sheet(activity).findViewById(R.id.tags);
        tags.requestRectangleOnScreen(new Rect(0, 0, tags.getWidth(), tags.getHeight()), true);
        Screens.picture(activity, "import_row_tags_" + name + "_end");
        assertTrue(tags.getGlobalVisibleRect(new Rect()));
    }

    private static View sheet(MainActivity activity) {
        return ((DialogFragment) Screens.screen(activity)).requireView();
    }
}
