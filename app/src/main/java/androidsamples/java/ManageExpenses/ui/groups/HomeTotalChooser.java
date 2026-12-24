package androidsamples.java.ManageExpenses.ui.groups;

import androidx.annotation.NonNull;
import androidx.fragment.app.Fragment;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.ui.common.ChoiceDialog;
import androidsamples.java.ManageExpenses.ui.common.DatePicker;

/**
 * Lets the user choose which total the first screen shows. Used there and in the settings. Create it
 * in {@code onViewCreated}, so that it hears of the answer after a rotation.
 */
public final class HomeTotalChooser {
    private static final String CHOOSE = "home_total";
    private static final String CHOOSE_DATE = "home_total_since";

    private final Fragment mScreen;
    private final DatePicker mDate;
    private final Runnable mOnChosen;

    public HomeTotalChooser(@NonNull Fragment screen, @NonNull Runnable onChosen) {
        mScreen = screen;
        mOnChosen = onChosen;
        mDate = new DatePicker(screen, CHOOSE_DATE, date -> save(HomeTotal.since(date)));
        ChoiceDialog.onChosen(screen, CHOOSE, index -> {
            HomeTotal.Kind kind = HomeTotal.Kind.values()[index];
            if (kind == HomeTotal.Kind.SINCE) {
                mDate.show(HomeTotal.get(screen.requireContext()).sinceDate());
            } else {
                save(HomeTotal.of(kind));
            }
        });
    }

    public void show() {
        HomeTotal.Kind[] kinds = HomeTotal.Kind.values();
        String[] options = new String[kinds.length];
        for (int i = 0; i < kinds.length; i++) options[i] = mScreen.getString(kinds[i].name);
        ChoiceDialog.ask(mScreen, CHOOSE, mScreen.getString(R.string.home_total), options,
            HomeTotal.get(mScreen.requireContext()).kind.ordinal());
    }

    private void save(HomeTotal total) {
        total.save(mScreen.requireContext());
        mOnChosen.run();
    }
}
