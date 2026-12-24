package androidsamples.java.ManageExpenses.testing;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.widget.NestedScrollView;
import androidx.lifecycle.SavedStateHandle;

import org.robolectric.util.ReflectionHelpers;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.databinding.ExpenseEditorBottomBinding;
import androidsamples.java.ManageExpenses.databinding.ViewExpenseChipsBinding;
import androidsamples.java.ManageExpenses.databinding.ViewExpenseFieldsBinding;
import androidsamples.java.ManageExpenses.databinding.ViewNotePhotosBinding;
import androidsamples.java.ManageExpenses.ui.common.EditorSheet;
import androidsamples.java.ManageExpenses.ui.editor.CurrencyChoice;
import androidsamples.java.ManageExpenses.ui.editor.ExpenseFields;
import androidsamples.java.ManageExpenses.ui.editor.LabelChoice;
import androidsamples.java.ManageExpenses.ui.editor.NotePhotoFields;
import androidsamples.java.ManageExpenses.ui.editor.TitleSuggestions;
import androidsamples.java.ManageExpenses.ui.photos.EditedPhotos;
import androidsamples.java.ManageExpenses.ui.photos.PhotoSources;
import androidsamples.java.ManageExpenses.ui.photos.PhotoStrip;

/**
 * For tests of the parts of an editor: a sheet with several expenses and one set of fields, which
 * shows the one that is open. The rows survive a rotation, as in a view model.
 */
public class RowsSheet extends EditorSheet {
    /** One expense, with what the user has typed. */
    public static final class Row implements NotePhotoFields.Content {
        public LabelChoice labels = LabelChoice.forOne(null, null);
        public CurrencyChoice currency = new CurrencyChoice(null);
        public String title = "";
        public String amount = "";
        public String rate = "";
        String note = "";
        boolean noteOpen;
        public final EditedPhotos photos = new EditedPhotos(ExpenseRepository.getInstance().photos());
        @Nullable public PhotoStrip.Receipt receipt;
        public boolean keepsSaved;
        @Nullable public String hint;

        public Row() {
            photos.start(Collections.emptyList());
        }

        @Override
        public boolean isNoteOpen() {
            return noteOpen;
        }

        @Override
        public void openNote() {
            noteOpen = true;
        }

        @Override
        public boolean canType() {
            return true;
        }

        @Override
        public boolean canChangePhotos() {
            return true;
        }

        @NonNull
        @Override
        public EditedPhotos photos() {
            return photos;
        }

        @Nullable
        @Override
        public PhotoStrip.Receipt receipt() {
            return receipt;
        }

        @Override
        public boolean keepsSavedPhotos() {
            return keepsSaved;
        }

        @Nullable
        @Override
        public CharSequence photoHint() {
            return hint;
        }

        /** Everything the user can choose. */
        public String choices() {
            return labels.category() + " " + labels.type() + " " + currency.chosen();
        }
    }

    public static final List<Row> sRows = new ArrayList<>();
    public static int sOpen;
    /** The row that the camera or the picker was opened for. */
    public static int sAsked;
    public static boolean sParts;
    public static boolean sFillsScreen;

    public ExpenseFields fields;
    public NotePhotoFields notePhotos;
    PhotoSources sources;
    TitleSuggestions suggestions;
    public View scroll;

    /** Shows it on top of the screen in front, with this many empty rows, the first one open. */
    @NonNull
    public static RowsSheet open(@NonNull MainActivity activity, int rows) {
        sRows.clear();
        for (int i = 0; i < rows; i++) sRows.add(new Row());
        sOpen = 0;
        sAsked = 0;
        RowsSheet sheet = new RowsSheet();
        sheet.showNow(Screens.screen(activity).getParentFragmentManager(), "rows");
        Screens.settle();
        return sheet;
    }

    public static Row row(int index) {
        return sRows.get(index);
    }

    public void openRow(int index) {
        sOpen = index;
        show();
        Screens.settle();
    }

    private void show() {
        Row row = row(sOpen);
        fields.show(row.labels, row.currency, row.title, row.amount, row.rate);
        notePhotos.show(row, row.note);
    }

    @Override
    protected boolean opensKeyboard() {
        return false;
    }

    @Override
    protected boolean fillsScreen() {
        return sFillsScreen;
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        sources = new PhotoSources(this, () -> row(sAsked).photos);
        suggestions = new TitleSuggestions(new SavedStateHandle());
    }

    /** @param below height in dp of what covers the lower end of the window, such as the keyboard */
    public void showBars(int below) {
        float dp = getResources().getDisplayMetrics().density;
        // With "adjust resize", Android reports the keyboard to the sheet like a system bar.
        WindowInsetsCompat bars = new WindowInsetsCompat.Builder()
            .setInsets(WindowInsetsCompat.Type.statusBars(),
                Insets.of(0, Math.round(24 * dp), 0, 0))
            .setInsets(WindowInsetsCompat.Type.navigationBars(),
                Insets.of(0, 0, 0, Math.round(below * dp))).build();
        ViewCompat.dispatchApplyWindowInsets(
            Objects.requireNonNull(requireDialog().getWindow()).getDecorView(), bars);
        // Material takes note of the status bar only before the first layout. Android tells it by
        // then, and Robolectric says that there is none.
        Object callback = ReflectionHelpers.getField(requireDialog(), "edgeToEdgeCallback");
        ReflectionHelpers.setField(callback, "insetsCompat", bars);
        requireDialog().findViewById(com.google.android.material.R.id.design_bottom_sheet)
            .requestLayout();
    }

    @Override
    public void onResume() {
        super.onResume();
        sources.onBackInFront();
    }

    @NonNull
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        LinearLayout open = new LinearLayout(requireContext());
        open.setOrientation(LinearLayout.VERTICAL);
        int padding = Math.round(24 * getResources().getDisplayMetrics().density);
        open.setPadding(padding, padding, padding, 0);
        open.addView(ViewExpenseFieldsBinding.inflate(inflater, open, false).getRoot());
        ViewExpenseChipsBinding chips = ViewExpenseChipsBinding.inflate(inflater, open, false);
        chips.group.setVisibility(View.GONE);
        open.addView(chips.getRoot());
        ViewNotePhotosBinding extras = ViewNotePhotosBinding.inflate(inflater, open, false);
        open.addView(extras.getRoot());
        NestedScrollView scroll = new NestedScrollView(requireContext());
        scroll.addView(open);
        this.scroll = scroll;
        LinearLayout root = new LinearLayout(requireContext());
        root.setOrientation(LinearLayout.VERTICAL);
        root.addView(scroll, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        ExpenseEditorBottomBinding bottom =
            ExpenseEditorBottomBinding.inflate(inflater, root, false);
        root.addView(bottom.getRoot());
        return root;
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        fields = new ExpenseFields(this, scroll, view.findViewById(R.id.keys),
            view.findViewById(R.id.add_buttons), row(sOpen).labels, row(sOpen).currency);
        if (sParts) fields.useForParts();
        fields.suggestTitles(suggestions, () -> true);
        ExpenseFields.onTextChanged(view.findViewById(R.id.title), t -> row(sOpen).title = t);
        ExpenseFields.onTextChanged(view.findViewById(R.id.amount), t -> row(sOpen).amount = t);
        ExpenseFields.onTextChanged(view.findViewById(R.id.rate), t -> row(sOpen).rate = t);
        ExpenseFields.onTextChanged(view.findViewById(R.id.note), t -> row(sOpen).note = t);
        for (int id : new int[] {R.id.title, R.id.amount, R.id.rate, R.id.note}) {
            ((EditText) view.findViewById(id)).setSaveEnabled(false); // the rows know the texts
        }
        notePhotos = new NotePhotoFields(this, ViewNotePhotosBinding.bind(
            (View) view.findViewById(R.id.photo_count).getParent()), view.findViewById(R.id.add_note),
            view.findViewById(R.id.add_photo), row(sOpen), sources, () -> notePhotos.show());
        show();
    }
}
