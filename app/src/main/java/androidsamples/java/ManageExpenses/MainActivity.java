package androidsamples.java.ManageExpenses;

import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;

import androidx.activity.EdgeToEdge;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.SystemBarStyle;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.ActionBar;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.MenuProvider;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.FloatingWindow;
import androidx.navigation.NavBackStackEntry;
import androidx.navigation.NavController;
import androidx.navigation.NavDestination;
import androidx.navigation.NavGraph;
import androidx.navigation.fragment.NavHostFragment;
import androidx.navigation.ui.AppBarConfiguration;
import androidx.navigation.ui.NavigationUI;

import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.color.MaterialColors;

import java.util.Objects;

import androidsamples.java.ManageExpenses.data.backup.SettingsBackup;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.databinding.ActivityMainBinding;
import androidsamples.java.ManageExpenses.lock.AppLock;
import androidsamples.java.ManageExpenses.ui.backup.AutoBackupMessages;
import androidsamples.java.ManageExpenses.ui.backup.TransferMessages;
import androidsamples.java.ManageExpenses.ui.backup.TransferViewModel;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.common.Undo;
import androidsamples.java.ManageExpenses.ui.editor.ExpenseFields;
import androidsamples.java.ManageExpenses.ui.motion.CardToScreen;
import androidsamples.java.ManageExpenses.ui.search.SearchFragment;
import androidsamples.java.ManageExpenses.ui.theme.ColourTheme;
import androidsamples.java.ManageExpenses.ui.theme.ThemePrefs;

/**
 * The only activity: a toolbar, the current screen, and the tabs below it, or beside it in a wide
 * window. The screens are in nav_graph.xml.
 */
public class MainActivity extends AppCompatActivity {
    /** The first screens of the tabs, which have no Up arrow. */
    private static final int[] TOP_LEVEL =
        {R.id.groups, R.id.insights, R.id.compare, R.id.search};

    private ActivityMainBinding mBinding;
    private NavController mNavController;
    private AppBarConfiguration mAppBarConfiguration;
    private Insets mBars = Insets.NONE;
    private Insets mKeyboard = Insets.NONE;
    /** What this activity was created with. */
    private ColourTheme mColourTheme;
    /** Whether {@link #showNewLook} is already creating this activity again. */
    private boolean mGetsNewLook;
    /** Whether the current screen belongs to a tab. The settings do not. */
    private boolean mInTab = true;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        mColourTheme = ThemePrefs.colourTheme(this);
        ThemePrefs.applyColourTheme(this);
        drawBehindSystemBars();
        super.onCreate(savedInstanceState);
        mBinding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(mBinding.getRoot());

        // The insets are consumed, so the screens and messages must not (and do not) handle them.
        ViewCompat.setOnApplyWindowInsetsListener(mBinding.getRoot(), (view, insets) -> {
            mBars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            mKeyboard = insets.getInsets(WindowInsetsCompat.Type.ime());
            arrange();
            return WindowInsetsCompat.CONSUMED;
        });
        // Replaces the listener of the bar itself, which would add the insets a second time.
        ViewCompat.setOnApplyWindowInsetsListener(mBinding.tabs, (view, insets) -> insets);

        setSupportActionBar(mBinding.toolbar);
        mNavController = mBinding.navHost.<NavHostFragment>getFragment().getNavController();
        mAppBarConfiguration = new AppBarConfiguration.Builder(TOP_LEVEL).build();
        NavigationUI.setupActionBarWithNavController(this, mNavController, mAppBarConfiguration);
        NavigationUI.setupWithNavController(mBinding.tabs, mNavController);
        mBinding.tabs.setOnItemSelectedListener(tab -> {
            Ui.openTab(mNavController, tab.getItemId(), null);
            return true;
        });
        mBinding.tabs.setOnItemReselectedListener(this::onTabReselected);
        addMenuProvider(new MainMenu());
        // Back from another tab leads to the first one the way a tap on it does. The navigation
        // itself would show its first screen, but remember the group that was open there and bring
        // it back at some later tap.
        OnBackPressedCallback backToFirstTab = new OnBackPressedCallback(false) {
            @Override
            public void handleOnBackPressed() {
                mBinding.tabs.setSelectedItemId(R.id.nav_groups);
            }
        };
        getOnBackPressedDispatcher().addCallback(this, backToFirstTab);
        mNavController.addOnDestinationChangedListener((controller, destination, arguments) -> {
            backToFirstTab.setEnabled(mAppBarConfiguration.isTopLevelDestination(destination)
                && destination.getId() != R.id.groups);
            if (!(destination instanceof FloatingWindow)) onScreenChanged(destination);
        });
        restoreScreenBelowDialog();
        FragmentManager screens = mBinding.navHost.<NavHostFragment>getFragment()
            .getChildFragmentManager();
        screens.addOnBackStackChangedListener(new FragmentManager.OnBackStackChangedListener() {
            @Override
            public void onBackStackChanged() {}

            @Override
            public void onBackStackChangeCancelled() {
                Fragment screen = screens.getPrimaryNavigationFragment();
                if (screen != null && screen.getView() != null) {
                    CardToScreen.putAtRest(screen.getView());
                }
            }
        });

        TransferMessages.observe(
            this, new ViewModelProvider(this).get(TransferViewModel.class), mNavController);
        // Also without a result: a restore goes on if Android takes the activity away meanwhile, but
        // the next one does not hear how it ended. Later, because that result also closes the sheet
        // for the password.
        SettingsBackup.restored().observe(this, count -> getWindow().getDecorView().post(() -> {
            if (!isDestroyed()) showNewLook();
        }));
        AutoBackupMessages.observe(this, mNavController);
        Undo.observe(this);
        AppLock.enabled().observe(this, on -> invalidateMenu());
        // A change that could not be saved, for example because the storage is full.
        ExpenseRepository repository = ExpenseRepository.getInstance();
        repository.getFailure().observe(this, error -> {
            if (error == null) return;
            Ui.showFailure(this, getString(ExpenseRepository.describeFailure(error)), () -> {
                if (repository.getFailure().getValue() == error) repository.failureShown();
            });
        });
    }

    /**
     * Creates the activity again if its colour theme, or light or dark, is no longer that of the
     * settings, which a backup can bring along. The new one has it, so this happens only once,
     * however often it is called.
     *
     * @return whether it will be created again
     */
    public boolean showNewLook() {
        if (mGetsNewLook) return true;
        boolean isModeNew = !ThemePrefs.isModeApplied(this);
        boolean changesMode = isModeNew && ThemePrefs.hasOtherMode(this);
        if (!changesMode && mColourTheme == ThemePrefs.colourTheme(this)) {
            if (isModeNew) ThemePrefs.applyMode(this); // "dark" on a phone that is dark anyway
            return false;
        }
        mGetsNewLook = true;
        // Later, when the sheet for the password is gone. Otherwise it would be there again.
        getWindow().getDecorView().post(() -> {
            if (isDestroyed()) return; // turned meanwhile: the new activity looks for itself
            if (isModeNew) ThemePrefs.applyMode(this);
            if (!changesMode) recreate(); // else AppCompat has done it
        });
        return true;
    }

    /**
     * Android 15 always draws the app behind the system bars; do the same on older versions, so that
     * there is one layout to maintain. "auto" gives dark icons in a light theme.
     */
    private void drawBehindSystemBars() {
        SystemBarStyle status = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT);
        // Before Android 8 the navigation bar cannot have dark icons and gets the second colour.
        SystemBarStyle navigation = SystemBarStyle.auto(
            Color.TRANSPARENT, getColor(R.color.navigation_bar_scrim));
        EdgeToEdge.enable(this, status, navigation);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            // No veil behind the buttons: the tabs below them have a plain background already.
            getWindow().setNavigationBarContrastEnforced(false);
        }
    }

    /** Keeps everything clear of the system bars, the camera cutout and the keyboard. */
    private void arrange() {
        boolean keyboardOpen = mKeyboard.bottom > 0;
        boolean tabsShown = mInTab && !keyboardOpen;
        boolean tabsBelow = mBinding.tabs instanceof BottomNavigationView;
        mBinding.tabs.setVisibility(tabsShown ? View.VISIBLE : View.GONE);
        // The bar at the bottom reaches behind the navigation bar, with its own colour.
        int bottom = Math.max(mBars.bottom, mKeyboard.bottom);
        mBinding.tabs.setPadding(0, 0, 0, tabsBelow ? mBars.bottom : 0);
        mBinding.getRoot().setPadding(
            mBars.left, mBars.top, mBars.right, tabsShown && tabsBelow ? 0 : bottom);
    }

    private void onScreenChanged(NavDestination screen) {
        mInTab = false;
        for (NavDestination place = screen; place != null; place = place.getParent()) {
            if (mBinding.tabs.getMenu().findItem(place.getId()) != null) mInTab = true;
        }
        arrange();
        invalidateMenu();
        if (ExpenseFields.isTextLarge(this)) shrinkTitle(screen.getId() == R.id.expenses);
    }

    /** Three buttons leave little room for the name of a group, and that of a month ends in its year. */
    private void shrinkTitle(boolean small) {
        TypedValue appearance = new TypedValue();
        getTheme().resolveAttribute(small
            ? com.google.android.material.R.attr.textAppearanceTitleMedium
            : com.google.android.material.R.attr.textAppearanceTitleLarge, appearance, true);
        mBinding.toolbar.setTitleTextAppearance(this, appearance.resourceId);
        mBinding.toolbar.setTitleTextColor(MaterialColors.getColor(
            mBinding.toolbar, com.google.android.material.R.attr.colorOnSurface));
    }

    /** Leads back to the first screen of the tab. In the search it also starts typing. */
    private void onTabReselected(MenuItem tab) {
        goToStartOf(tab.getItemId());
        Fragment screen = mBinding.navHost.<NavHostFragment>getFragment()
            .getChildFragmentManager().getPrimaryNavigationFragment();
        if (tab.getItemId() == R.id.nav_search && screen instanceof SearchFragment
            && screen.getView() != null) {
            ((SearchFragment) screen).startTyping();
        }
    }

    private void goToStartOf(int tab) {
        NavGraph graph = (NavGraph) Objects.requireNonNull(
            mNavController.getGraph().findNode(tab));
        mNavController.popBackStack(NavGraph.findStartDestination(graph).getId(), false);
    }

    /**
     * NavigationUI ignores dialogs, so after a rotation with a dialog open it does not set the
     * title and the Up arrow of the screen below.
     */
    private void restoreScreenBelowDialog() {
        NavDestination current = mNavController.getCurrentDestination();
        NavBackStackEntry below = mNavController.getPreviousBackStackEntry();
        ActionBar actionBar = getSupportActionBar();
        if (!(current instanceof FloatingWindow) || below == null || actionBar == null) return;
        String title = below.getDestination().fillInLabel(this, below.getArguments());
        if (title != null) actionBar.setTitle(title); // else the screen sets it
        actionBar.setDisplayHomeAsUpEnabled(
            !mAppBarConfiguration.isTopLevelDestination(below.getDestination()));
        onScreenChanged(below.getDestination());
    }

    @Override
    public boolean onSupportNavigateUp() {
        return NavigationUI.navigateUp(mNavController, mAppBarConfiguration)
            || super.onSupportNavigateUp();
    }

    /**
     * A back gesture can still be going on when a call or the lock comes in between, or the phone
     * is turned. The navigation has then left the screen by half and fails when its state is saved.
     */
    @Override
    protected void onPause() {
        getOnBackPressedDispatcher().dispatchOnBackCancelled();
        super.onPause();
    }

    /** The way to the settings and "Lock now", on the first screen of every tab. */
    private final class MainMenu implements MenuProvider {
        @Override
        public void onCreateMenu(@NonNull Menu menu, @NonNull MenuInflater inflater) {
            inflater.inflate(R.menu.main, menu);
        }

        @Override
        public void onPrepareMenu(@NonNull Menu menu) {
            menu.findItem(R.id.settings).setVisible(isOnFirstScreen());
            menu.findItem(R.id.menu_lock_now).setVisible(isOnFirstScreen() && AppLock.isEnabled());
        }

        @Override
        public boolean onMenuItemSelected(@NonNull MenuItem item) {
            if (item.getItemId() == R.id.menu_lock_now) {
                AppLock.lockNow();
                return true;
            }
            if (item.getItemId() != R.id.settings) return false;
            // Not on the second tap of a double tap.
            if (isOnFirstScreen()) mNavController.navigate(NavGraphDirections.openSettings());
            return true;
        }

        private boolean isOnFirstScreen() {
            NavDestination current = mNavController.getCurrentDestination();
            return current != null && mAppBarConfiguration.isTopLevelDestination(current);
        }
    }
}
