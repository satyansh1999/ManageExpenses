package androidsamples.java.ManageExpenses.ui.editor;

import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import androidsamples.java.ManageExpenses.logic.tags.TagInput;
import androidsamples.java.ManageExpenses.logic.tags.TagNames;
import androidsamples.java.ManageExpenses.logic.tags.Tags;
import androidsamples.java.ManageExpenses.logic.text.Texts;
import androidsamples.java.ManageExpenses.ui.common.EditorSheet;

/**
 * The tags of an expense while it is edited, and what is in the field for them. {@link TagField} shows
 * them; the screen keeps this, for example in a view model. Nothing is stored before the expense is
 * saved: pass {@link #inputs} to the repository then, after {@link TagField#finish}.
 */
public final class EditedTags {
    private static final String CHOSEN = "chosen";
    private static final String TEXT = "text";
    private static final String IS_OPEN = "is_open";

    /** Why a name that was typed did not become a tag. */
    public enum Problem {
        /** More than {@link TagNames#MAX_LENGTH}. */
        TOO_LONG,
        /** The expense has {@link TagNames#MAX_PER_EXPENSE} already. */
        TOO_MANY
    }

    /** One of the tags with its name. */
    public static final class Named {
        /** Alphabetical, as {@link Tags#BY_NAME}. */
        private static final Comparator<Named> BY_NAME = Comparator
            .comparing((Named tag) -> Texts.searchKey(tag.name))
            .thenComparing(tag -> Texts.nameKey(tag.name));

        @NonNull public final TagInput input;
        @NonNull public final String name;

        private Named(TagInput input, String name) {
            this.input = input;
            this.name = name;
        }
    }

    private final List<TagInput> mChosen = new ArrayList<>();
    /** As it is typed. It becomes a tag on Save. */
    @NonNull private String mText = "";
    private boolean mIsOpen;
    /** So that a slip of the finger can be taken back at once, also for a new tag. */
    @Nullable private TagInput mRemoved;

    /** None. */
    public EditedTags() {}

    /** @param saved from {@link #toBundle}, or null for none, as in the state of an older version */
    public EditedTags(@Nullable Bundle saved) {
        if (saved == null) return;
        mChosen.addAll(TagInput.fromStrings(saved.getStringArrayList(CHOSEN)));
        mText = saved.getString(TEXT, "");
        mIsOpen = saved.getBoolean(IS_OPEN);
    }

    @NonNull
    public Bundle toBundle() {
        Bundle bundle = new Bundle();
        bundle.putStringArrayList(CHOSEN, TagInput.toStrings(mChosen));
        bundle.putString(TEXT, mText);
        bundle.putBoolean(IS_OPEN, mIsOpen);
        return bundle;
    }

    /** Starts with the tags of an expense that exists. */
    public void start(@NonNull Collection<UUID> ids) {
        set(TagInput.existing(ids));
    }

    public void set(@NonNull Collection<TagInput> tags) {
        List<TagInput> copy = new ArrayList<>(tags);
        mChosen.clear();
        mChosen.addAll(copy);
    }

    /** What to save, in no particular order. Tags that have been deleted meanwhile may be among them. */
    @NonNull
    public List<TagInput> inputs() {
        return Collections.unmodifiableList(new ArrayList<>(mChosen));
    }

    /** The ids of those that exist. */
    @NonNull
    List<UUID> ids() {
        List<UUID> ids = new ArrayList<>();
        for (TagInput input : mChosen) if (input.id != null) ids.add(input.id);
        return ids;
    }

    /** The tags in alphabetical order, without those that have been deleted. */
    @NonNull
    public List<Named> named(@NonNull Tags tags) {
        List<Named> named = new ArrayList<>();
        for (TagInput input : mChosen) {
            String name = input.nameIn(tags);
            if (name != null) named.add(new Named(input, name));
        }
        named.sort(Named.BY_NAME);
        return named;
    }

    /** All that is a change if it differs, for {@link EditorSheet#content}. The order is none. */
    @NonNull
    public String content() {
        List<String> chosen = TagInput.toStrings(mChosen);
        Collections.sort(chosen);
        return chosen + " " + TagNames.clean(mText);
    }

    /** Whether there is no tag, and nothing typed that would become one. */
    public boolean isEmpty() {
        return mChosen.isEmpty() && TagNames.clean(mText).isEmpty();
    }

    @NonNull
    public String text() {
        return mText;
    }

    void setText(@NonNull String text) {
        mText = text;
    }

    /** Whether the field is there. Once it is, it stays. */
    boolean isOpen() {
        return mIsOpen;
    }

    void open() {
        mIsOpen = true;
    }

    // Adding and removing

    /** Whether the expense has a tag of this name. */
    boolean has(@NonNull String name, @NonNull Tags tags) {
        String key = TagNames.key(name);
        for (Named tag : named(tags)) if (TagNames.key(tag.name).equals(key)) return true;
        return false;
    }

    boolean isFull(@NonNull Tags tags) {
        return named(tags).size() >= TagNames.MAX_PER_EXPENSE;
    }

    /** What became of a text that was typed. */
    static final class Added {
        /** The names that are tags of the expense now, and were not before. */
        @NonNull final List<String> names = new ArrayList<>();
        /** The names that are not, one after the other, for the field to show; "" for none. */
        @NonNull String left = "";
        /** Why; null if nothing is left. */
        @Nullable Problem problem;
    }

    /** Makes tags of a text with one name or several. The field is not changed by this. */
    @NonNull
    Added add(@NonNull String text, @NonNull Tags tags) {
        Added added = new Added();
        List<String> left = new ArrayList<>();
        for (String name : TagNames.split(text)) {
            if (has(name, tags)) continue;
            Problem problem = TagNames.problem(name) != null ? Problem.TOO_LONG
                : isFull(tags) ? Problem.TOO_MANY : null;
            if (problem != null) {
                left.add(name);
                if (added.problem == null) added.problem = problem;
                continue;
            }
            TagInput input = TagInput.typed(name, tags);
            mChosen.add(input);
            added.names.add(input.id == null ? name : String.valueOf(input.nameIn(tags)));
        }
        added.left = String.join(", ", left);
        return added;
    }

    /** What {@link #add} would say of the text in the field; null if all of it can become tags. */
    @Nullable
    public Problem problem(@NonNull Tags tags) {
        if (TagNames.clean(mText).isEmpty()) return null;
        return new EditedTags(toBundle()).add(mText, tags).problem;
    }

    /** Makes tags of the text in the field, without a {@link TagField}. What cannot be one stays. */
    public void finish(@NonNull Tags tags) {
        if (!mText.isEmpty()) mText = add(mText, tags).left;
    }

    /** @return false if there is no room for it */
    boolean add(@NonNull TagInput tag, @NonNull Tags tags) {
        if (mChosen.contains(tag)) return true;
        if (isFull(tags)) return false;
        mChosen.add(tag);
        return true;
    }

    public void remove(@NonNull TagInput tag) {
        if (mChosen.remove(tag)) mRemoved = tag;
    }

    /** The tag that was removed last, if it still is, to be offered again; else null. */
    @Nullable
    TagInput removed() {
        return mRemoved == null || mChosen.contains(mRemoved) ? null : mRemoved;
    }
}
