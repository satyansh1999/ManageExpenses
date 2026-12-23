package androidsamples.java.ManageExpenses;

import android.graphics.Color;
import android.os.Bundle;

import androidx.activity.EdgeToEdge;
import androidx.activity.SystemBarStyle;
import androidx.annotation.Nullable;
import androidx.appcompat.app.ActionBar;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.navigation.FloatingWindow;
import androidx.navigation.NavBackStackEntry;
import androidx.navigation.NavController;
import androidx.navigation.NavDestination;
import androidx.navigation.fragment.NavHostFragment;
import androidx.navigation.ui.AppBarConfiguration;
import androidx.navigation.ui.NavigationUI;

import androidsamples.java.ManageExpenses.databinding.ActivityMainBinding;

/** The only activity: a toolbar above the current screen. The screens are in nav_graph.xml. */
public class MainActivity extends AppCompatActivity {
    private NavController mNavController;
    private AppBarConfiguration mAppBarConfiguration;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        // Android 15 always draws the app behind the system bars; do the same on older versions, so
        // that there is one layout to maintain. "dark" gives light icons, for our dark background.
        SystemBarStyle bars = SystemBarStyle.dark(Color.TRANSPARENT);
        EdgeToEdge.enable(this, bars, bars);
        super.onCreate(savedInstanceState);
        ActivityMainBinding binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        // Keeps everything clear of the system bars and the camera cutout. The insets are consumed,
        // so the screens and snackbars must not (and do not) handle them again.
        ViewCompat.setOnApplyWindowInsetsListener(binding.getRoot(), (view, windowInsets) -> {
            Insets insets = windowInsets.getInsets(
                WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            view.setPadding(insets.left, insets.top, insets.right, insets.bottom);
            return WindowInsetsCompat.CONSUMED;
        });

        setSupportActionBar(binding.toolbar);
        mNavController = binding.navHost.<NavHostFragment>getFragment().getNavController();
        mAppBarConfiguration = new AppBarConfiguration.Builder(mNavController.getGraph()).build();
        NavigationUI.setupActionBarWithNavController(this, mNavController, mAppBarConfiguration);
        restoreToolbarBelowDialog();
    }

    /**
     * NavigationUI ignores dialogs, so after a rotation with a dialog open it does not set the
     * title and the Up arrow of the screen below.
     */
    private void restoreToolbarBelowDialog() {
        NavDestination current = mNavController.getCurrentDestination();
        NavBackStackEntry below = mNavController.getPreviousBackStackEntry();
        ActionBar actionBar = getSupportActionBar();
        if (!(current instanceof FloatingWindow) || below == null || actionBar == null) return;
        actionBar.setTitle(below.getDestination().fillInLabel(this, below.getArguments()));
        actionBar.setDisplayHomeAsUpEnabled(
            !mAppBarConfiguration.isTopLevelDestination(below.getDestination()));
    }

    @Override
    public boolean onSupportNavigateUp() {
        return NavigationUI.navigateUp(mNavController, mAppBarConfiguration)
            || super.onSupportNavigateUp();
    }
}
