package androidsamples.java.ManageExpenses.testing;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.widget.NestedScrollView;

import com.google.android.material.chip.Chip;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.databinding.EditorButtonsBinding;
import androidsamples.java.ManageExpenses.databinding.ViewExpenseChipsBinding;
import androidsamples.java.ManageExpenses.databinding.ViewExpenseFieldsBinding;
import androidsamples.java.ManageExpenses.databinding.ViewTagsBinding;
import androidsamples.java.ManageExpenses.ui.common.EditorSheet;
import androidsamples.java.ManageExpenses.ui.editor.EditedTags;
import androidsamples.java.ManageExpenses.ui.editor.TagField;

/** For tests of {@link TagField}: a sheet with title, chips and tags, which outlive a rotation. */
public class TagSheet extends EditorSheet {
    public static EditedTags sTags = new EditedTags();
    public static boolean sForSeveral;

    public TagField field;
    public int changes;

    @NonNull
    public static TagSheet open(@NonNull MainActivity activity, @NonNull EditedTags tags) {
        sTags = tags;
        TagSheet sheet = new TagSheet();
        sheet.showNow(Screens.screen(activity).getParentFragmentManager(), "tags");
        Screens.settle();
        return sheet;
    }

    @Override
    protected boolean opensKeyboard() {
        return false;
    }

    @NonNull
    @Override
    protected List<String> content() {
        return Collections.singletonList(sTags.content());
    }

    @NonNull
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        LinearLayout content = new LinearLayout(requireContext());
        content.setOrientation(LinearLayout.VERTICAL);
        int padding = Math.round(24 * getResources().getDisplayMetrics().density);
        content.setPadding(padding, padding, padding, 0);
        content.addView(ViewExpenseFieldsBinding.inflate(inflater, content, false).getRoot());
        ViewExpenseChipsBinding chips = ViewExpenseChipsBinding.inflate(inflater, content, false);
        chips.category.setText(R.string.category);
        chips.type.setText(R.string.type);
        chips.date.setText(R.string.today);
        chips.group.setText("Dec 2026");
        content.addView(chips.getRoot());
        content.addView(ViewTagsBinding.inflate(inflater, content, false).getRoot());
        NestedScrollView scroll = new NestedScrollView(requireContext());
        scroll.addView(content);
        LinearLayout root = new LinearLayout(requireContext());
        root.setOrientation(LinearLayout.VERTICAL);
        root.addView(scroll, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        root.addView(EditorButtonsBinding.inflate(inflater, root, false).getRoot());
        return root;
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        View chips = (View) view.findViewById(R.id.category).getParent();
        View tags = (View) view.findViewById(R.id.tags_chosen).getParent();
        field = new TagField(this, ViewTagsBinding.bind(tags), sForSeveral ? null : (ViewGroup) chips,
            sTags, () -> title().getText().toString(), () -> changes++);
        if (savedInstanceState == null) rememberContent();
    }

    public TextView title() {
        return requireView().findViewById(R.id.title);
    }

    // What the user sees and does

    /** What the chips of the tags say. */
    @NonNull
    public static List<String> chosen(@NonNull View root) {
        ViewGroup chips = root.findViewById(R.id.tags_chosen);
        List<String> names = new ArrayList<>();
        if (chips.getVisibility() != View.VISIBLE) return names;
        for (int i = 0; i < chips.getChildCount(); i++) {
            if (chips.getChildAt(i) instanceof Chip) {
                names.add(((Chip) chips.getChildAt(i)).getText().toString());
            }
        }
        return names;
    }

    @NonNull
    public static List<String> suggested(@NonNull View root) {
        List<String> names = new ArrayList<>();
        if (root.findViewById(R.id.tags_scroll).getVisibility() != View.VISIBLE) return names;
        ViewGroup chips = root.findViewById(R.id.tags_suggestions);
        for (int i = 0; i < chips.getChildCount(); i++) {
            names.add(((Chip) chips.getChildAt(i)).getText().toString());
        }
        return names;
    }

    /** Taps the chip of a tag, or a suggestion. */
    public static void tap(@NonNull View root, int line, @NonNull String name) {
        ViewGroup chips = root.findViewById(line);
        for (int i = 0; i < chips.getChildCount(); i++) {
            View chip = chips.getChildAt(i);
            if (!(chip instanceof Chip) || !((Chip) chip).getText().toString().equals(name)) continue;
            chip.performClick();
            Screens.settle();
            return;
        }
        throw new AssertionError("no chip " + name);
    }

    /** Types letter by letter at the end, as a keyboard does. */
    public static void type(@NonNull View root, @NonNull String text) {
        TextView field = root.findViewById(R.id.tags_text);
        for (int i = 0; i < text.length(); i++) {
            field.getEditableText().append(text.charAt(i));
        }
        Screens.settle();
    }

    public static void pressEnter(@NonNull View root) {
        ((TextView) root.findViewById(R.id.tags_text))
            .onEditorAction(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        Screens.settle();
    }
}
