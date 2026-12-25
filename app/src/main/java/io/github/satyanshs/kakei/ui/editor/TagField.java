package io.github.satyanshs.kakei.ui.editor;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Rect;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.AccessibilityDelegateCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat;
import androidx.core.widget.NestedScrollView;

import com.google.android.material.chip.Chip;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import io.github.satyanshs.kakei.QuickAddActivity;
import io.github.satyanshs.kakei.R;
import io.github.satyanshs.kakei.data.model.Tag;
import io.github.satyanshs.kakei.data.repository.ExpenseRepository;
import io.github.satyanshs.kakei.databinding.ItemTagBinding;
import io.github.satyanshs.kakei.databinding.ItemTagSuggestionBinding;
import io.github.satyanshs.kakei.databinding.ItemTagsOpenerBinding;
import io.github.satyanshs.kakei.databinding.ViewTagsBinding;
import io.github.satyanshs.kakei.logic.tags.TagInput;
import io.github.satyanshs.kakei.logic.tags.TagNames;
import io.github.satyanshs.kakei.logic.tags.Tags;
import io.github.satyanshs.kakei.logic.text.Texts;
import io.github.satyanshs.kakei.ui.common.EditorSheet;

/**
 * The tags of an expense in its editor, view_tags.xml: a chip for each, a field for more, and
 * suggestions. All of that is gone until the user needs it; before, there is only a chip "Tags" after
 * the others. Create it in {@code onViewCreated}. The screen keeps the {@link EditedTags}.
 *
 * <p>As with {@link ExpenseFields}, a screen with several expenses has one of these, and {@link #show}
 * changes to another expense.
 *
 * <p>In quick add over the app lock, it takes tags but tells nothing about those that exist: it neither
 * suggests them nor says that a name is one. Saving still finds the tag of that name.
 */
public final class TagField {
    private final EditorSheet mScreen;
    private final boolean mHidesData;
    private final ViewTagsBinding mBinding;
    /** The chip "Tags"; null if the field is for several expenses. */
    @Nullable private final View mOpener;
    private final Supplier<String> mTitle;
    private final Runnable mOnChanged;
    private EditedTags mEdited;
    /** Null until they are loaded. */
    @Nullable private Tags mTags;
    private List<TagInput> mSuggestions = Collections.emptyList();
    /** Counts the searches, so that only the answer to the last one is shown. */
    private int mSearches;
    /** Tags that need not be suggested, although they are not chosen here. */
    private List<UUID> mKnown = Collections.emptyList();
    private boolean mEnabled = true;
    /** While the app itself puts a text in the field. */
    private boolean mIsFilling;
    /** The end of the part of the text that has just been finished, or 0; see {@link #findEnd}. */
    private int mEnd;

    /**
     * @param chips of the expense; "Tags" becomes the last one. Null for several expenses: then the
     *     field is always there, and the screen itself shows which tags are chosen
     * @param title of the expense as it is typed now, whose tags are suggested first; or ""
     * @param onChanged runs whenever tags were added or removed, or something was typed
     */
    public TagField(@NonNull EditorSheet screen, @NonNull ViewTagsBinding binding,
                    @Nullable ViewGroup chips, @NonNull EditedTags tags, @NonNull Supplier<String> title,
                    @NonNull Runnable onChanged) {
        mScreen = screen;
        mHidesData = QuickAddActivity.hidesData(screen.requireActivity());
        mBinding = binding;
        mTitle = title;
        mOnChanged = onChanged;
        mEdited = tags;
        mOpener = chips == null ? null : addOpener(chips);
        setUpField();
        keepVisible();
        binding.tagsAdd.setOnClickListener(v -> open());
        if (mHidesData) {
            mTags = Tags.NONE;
        } else {
            ExpenseRepository.getInstance().getTags().observe(screen.getViewLifecycleOwner(), all -> {
                mTags = all;
                show();
            });
        }
        show(tags);
    }

    private View addOpener(ViewGroup chips) {
        View opener =
            ItemTagsOpenerBinding.inflate(LayoutInflater.from(chips.getContext()), chips).tags;
        opener.setOnClickListener(v -> open());
        return opener;
    }

    /** Changes to another expense. What is typed from now on goes there. */
    public void show(@NonNull EditedTags tags) {
        mEdited = tags;
        put(tags.text());
        mBinding.tagsLayout.setError(null);
        mSuggestions = Collections.emptyList();
        show();
        suggest();
    }

    public void setEnabled(boolean enabled) {
        if (mEnabled == enabled) return;
        mEnabled = enabled;
        show();
    }

    /** @param ids of tags that are never suggested, for example because all the expenses have them */
    public void setKnown(@NonNull List<UUID> ids) {
        if (mKnown.equals(ids)) return;
        mKnown = new ArrayList<>(ids);
        suggest();
    }

    /** Makes a tag of what is still in the field. Call this on Save. @return false if it cannot be */
    public boolean finish() {
        if (mEdited.text().isEmpty()) return true;
        EditedTags.Problem problem = add(mEdited.text(), "");
        if (problem == null) return true;
        mEdited.open();
        show();
        EditorSheet.showError(mBinding.tagsLayout, describe(problem));
        return false;
    }

    private Context context() {
        return mBinding.getRoot().getContext();
    }

    private Tags tags() {
        return mTags == null ? Tags.NONE : mTags;
    }

    private boolean isForSeveral() {
        return mOpener == null;
    }

    // What there is

    /** Shows the tags as they are now. Call this after changing the {@link EditedTags} from outside. */
    public void show() {
        boolean open = isForSeveral() || mEdited.isOpen();
        // Not before the names are known, or the wrong chips would be there for a moment.
        boolean loading = mTags == null && !mEdited.inputs().isEmpty();
        List<EditedTags.Named> tags = isForSeveral() || loading
            ? Collections.emptyList() : mEdited.named(tags());
        if (mOpener != null) {
            setVisible(mOpener, !open && !loading && tags.isEmpty());
            mOpener.setEnabled(mEnabled);
        }
        setVisible(mBinding.tagsChosen, !tags.isEmpty());
        setVisible(mBinding.tagsAdd, !open);
        mBinding.tagsAdd.setEnabled(mEnabled);
        mBinding.tagsChosen.removeViews(0, mBinding.tagsChosen.getChildCount() - 1);
        for (EditedTags.Named tag : tags) addChip(tag);
        setVisible(mBinding.tagsLayout, open);
        mBinding.tagsLayout.setEnabled(mEnabled);
        showHelp();
        showSuggestions();
    }

    private void addChip(EditedTags.Named tag) {
        Chip chip = ItemTagBinding.inflate(
            mScreen.getLayoutInflater(), mBinding.tagsChosen, false).getRoot();
        chip.setText(tag.name);
        chip.setContentDescription(context().getString(R.string.tags_chip, tag.name));
        chip.setSelected(true); // looks like a filter that is set
        chip.setEnabled(mEnabled);
        chip.setOnClickListener(v -> remove(tag));
        ViewCompat.setAccessibilityDelegate(chip, new AccessibilityDelegateCompat() {
            @Override
            public void onInitializeAccessibilityNodeInfo(
                @NonNull View host, @NonNull AccessibilityNodeInfoCompat info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setSelected(false); // all are, so it says nothing
                info.addAction(new AccessibilityActionCompat(AccessibilityNodeInfo.ACTION_CLICK,
                    context().getString(R.string.tags_chip_remove)));
            }
        });
        mBinding.tagsChosen.addView(chip, mBinding.tagsChosen.getChildCount() - 1);
    }

    private void remove(EditedTags.Named tag) {
        int place = 0;
        while (place < mBinding.tagsChosen.getChildCount()
            && !tag.name.contentEquals(textOfChip(place))) place++;
        mEdited.remove(tag.input);
        onTagsChanged();
        say(R.string.tags_removed, tag.name);
        // The next tag, or the button after the last one.
        View next = mBinding.tagsChosen.getChildAt(
            Math.min(place, mBinding.tagsChosen.getChildCount() - 1));
        focusForScreenReader(next.isShown() ? next
            : mOpener != null && mOpener.isShown() ? mOpener : mBinding.tagsText);
    }

    private CharSequence textOfChip(int place) {
        return ((TextView) mBinding.tagsChosen.getChildAt(place)).getText();
    }

    private void onTagsChanged() {
        mBinding.tagsLayout.setError(null);
        show();
        suggest();
        mOnChanged.run();
    }

    private void open() {
        mEdited.open();
        show();
        mScreen.showKeyboard(mBinding.tagsText);
    }

    // The field

    private void setUpField() {
        EditorSheet.prepareForErrors(mBinding.tagsLayout);
        mBinding.tagsText.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                mEnd = findEnd(s, start, start + count);
            }

            @Override
            public void afterTextChanged(Editable text) {
                if (!mIsFilling) onTyped(text.toString());
            }
        });
        mBinding.tagsText.setOnEditorActionListener((v, action, event) -> {
            // A real keyboard also reports that Enter goes up again, but only if this has used it
            // before. Otherwise the focus would move on.
            if (event != null && event.getAction() == KeyEvent.ACTION_UP) return true;
            if (mEdited.text().isEmpty()) return false; // closes the keyboard
            showProblem(add(mEdited.text(), ""));
            return true;
        });
        mBinding.tagsText.setOnFocusChangeListener((v, focused) -> {
            showSuggestions();
            if (focused) suggest(); // the title may be another one by now
        });
    }

    private void onTyped(String text) {
        mEdited.setText(text);
        if (mEnd > 0) {
            showProblem(add(text.substring(0, mEnd), text.substring(mEnd)));
            return;
        }
        showProblem(isTooLong(text) ? EditedTags.Problem.TOO_LONG : null);
        showHelp();
        suggest();
        mOnChanged.run();
    }

    /**
     * A comma that is typed ends what is before it. Of a text with several tags that is pasted, all are
     * finished.
     *
     * @param from where the part begins that was typed or pasted
     * @return 0 if nothing is finished
     */
    private static int findEnd(CharSequence text, int from, int until) {
        for (int i = from; i < until; i++) {
            if (TagNames.isSeparator(text.charAt(i))) return i == until - 1 ? until : text.length();
        }
        return 0;
    }

    private static boolean isTooLong(String text) {
        for (String name : TagNames.split(text)) {
            if (TagNames.problem(name) == TagNames.Problem.TOO_LONG) return true;
        }
        return false;
    }

    /**
     * Makes tags of a text. What cannot be one stays in the field.
     *
     * @param rest what stays there in any case
     */
    @Nullable
    private EditedTags.Problem add(String text, String rest) {
        EditedTags.Added added = mEdited.add(text, tags());
        String left = added.left.isEmpty() || rest.trim().isEmpty()
            ? added.left + rest : added.left + ", " + rest;
        mEdited.setText(left);
        put(left);
        mBinding.tagsText.setSelection(left.length() - rest.length());
        onTagsChanged();
        if (!added.names.isEmpty()) {
            say(R.string.tags_added, String.join(context().getString(R.string.list_separator),
                added.names));
        }
        return added.problem;
    }

    /** Puts a text in the field that the user has not typed there. */
    private void put(String text) {
        if (text.contentEquals(String.valueOf(mBinding.tagsText.getText()))) return;
        mIsFilling = true;
        mBinding.tagsText.setText(text);
        mBinding.tagsText.setSelection(text.length());
        mIsFilling = false;
    }

    private void showProblem(@Nullable EditedTags.Problem problem) {
        mBinding.tagsLayout.setError(problem == null ? null : describe(problem));
    }

    private String describe(EditedTags.Problem problem) {
        return problem == EditedTags.Problem.TOO_MANY
            ? context().getString(R.string.tags_too_many, TagNames.MAX_PER_EXPENSE)
            : context().getResources().getQuantityString(
                R.plurals.title_too_long, TagNames.MAX_LENGTH, TagNames.MAX_LENGTH);
    }

    /** Says what Enter would do. There is always a line, so that nothing jumps. */
    private void showHelp() {
        if (mBinding.tagsLayout.getError() != null) return; // or the help would take its place
        List<String> names = TagNames.split(mEdited.text());
        String help = context().getString(R.string.tags_field_help);
        if (names.size() == 1 && mTags != null) {
            String name = names.get(0);
            Tag tag = mTags.named(name);
            help = mEdited.has(name, mTags) ? context().getString(R.string.tags_field_already)
                : mHidesData ? help // whether it is new would tell which ones there are
                : tag != null ? context().getString(R.string.tags_field_existing, tag.name)
                : context().getString(R.string.tags_field_new, name);
        }
        // Only a change, or the screen reader would say it again.
        if (!help.contentEquals(String.valueOf(mBinding.tagsLayout.getHelperText()))) {
            mBinding.tagsLayout.setHelperText(help);
        }
    }

    // Suggestions

    private void suggest() {
        int search = ++mSearches;
        if (mHidesData || (!isForSeveral() && !mEdited.isOpen())) return;
        String typed = mEdited.text();
        List<UUID> known = new ArrayList<>(mEdited.ids());
        known.addAll(mKnown);
        ExpenseRepository.getInstance().suggestTags(typed, mTitle.get(), known, found -> {
            if (search != mSearches || mScreen.getView() == null) return;
            List<TagInput> suggestions = new ArrayList<>();
            // What was removed by mistake may be a new tag, or one that is far behind.
            TagInput removed = mEdited.removed();
            String name = removed == null ? null : removed.nameIn(tags());
            if (name != null && Texts.searchKey(name).contains(
                Texts.searchKey(TagNames.clean(typed)))) suggestions.add(removed);
            for (Tag tag : found) {
                TagInput input = TagInput.existing(tag.id);
                if (!suggestions.contains(input)) suggestions.add(input);
            }
            mSuggestions = suggestions;
            mBinding.tagsScroll.scrollTo(0, 0);
            showSuggestions();
        });
    }

    private void showSuggestions() {
        ViewGroup line = mBinding.tagsSuggestions;
        line.removeAllViews();
        boolean show = mEnabled
            && (isForSeveral() || (mEdited.isOpen() && mBinding.tagsText.hasFocus()));
        if (show) {
            for (TagInput tag : mSuggestions) {
                String name = tag.nameIn(tags());
                if (name == null || mEdited.has(name, tags())) continue;
                Chip chip = ItemTagSuggestionBinding.inflate(
                    mScreen.getLayoutInflater(), line, false).getRoot();
                chip.setText(name);
                chip.setContentDescription(context().getString(R.string.tags_suggestion, name));
                chip.setOnClickListener(v -> choose(tag, name));
                line.addView(chip);
            }
        }
        setVisible(mBinding.tagsScroll, line.getChildCount() > 0);
    }

    private void choose(TagInput tag, String name) {
        if (mEdited.has(name, tags())) return; // double tap
        if (!mEdited.add(tag, tags())) {
            showProblem(EditedTags.Problem.TOO_MANY);
            return;
        }
        mEdited.setText("");
        put("");
        onTagsChanged();
        say(R.string.tags_added, name);
        focusForScreenReader(mBinding.tagsText);
    }

    // On the screen

    /** While something is typed, the field and the suggestions should both be there. */
    private void keepVisible() {
        View root = mBinding.getRoot();
        View.OnLayoutChangeListener listener = (v, left, top, right, bottom,
                                                oldLeft, oldTop, oldRight, oldBottom) -> {
            if (bottom - top != oldBottom - oldTop) v.post(this::showWhole);
        };
        root.addOnLayoutChangeListener(listener);
        // The keyboard makes it smaller. After EditorSheet.keepFocusVisible, which knows the field.
        for (ViewParent v = root.getParent(); v instanceof View; v = v.getParent()) {
            if (v instanceof NestedScrollView) {
                ((View) v).addOnLayoutChangeListener(listener);
                return;
            }
        }
    }

    private void showWhole() {
        if (!mBinding.tagsText.hasFocus()) return;
        View last = mBinding.tagsScroll.getVisibility() == View.VISIBLE
            ? mBinding.tagsScroll : mBinding.tagsLayout;
        mBinding.getRoot().requestRectangleOnScreen(new Rect(
            0, mBinding.tagsLayout.getTop(), mBinding.getRoot().getWidth(), last.getBottom()));
    }

    private void say(int text, String name) {
        mBinding.getRoot().announceForAccessibility(context().getString(text, name));
    }

    /** Once the view has its place. Does nothing without a screen reader. */
    @SuppressLint("AccessibilityFocus") // what had the focus is gone, else it would start at the top
    private static void focusForScreenReader(View view) {
        view.post(() -> view.performAccessibilityAction(
            AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null));
    }

    private static void setVisible(View view, boolean visible) {
        view.setVisibility(visible ? View.VISIBLE : View.GONE);
    }
}
