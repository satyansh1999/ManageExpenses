package io.github.satyanshs.kakei.ui.labels;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.SavedStateHandle;
import androidx.lifecycle.ViewModel;

import java.util.List;
import java.util.UUID;

import io.github.satyanshs.kakei.data.model.Category;
import io.github.satyanshs.kakei.data.model.SpendType;
import io.github.satyanshs.kakei.data.repository.ExpenseRepository;
import io.github.satyanshs.kakei.data.repository.LabelResult;
import io.github.satyanshs.kakei.ui.common.CategoryLook;

/**
 * The category or type being added or edited. Its text field keeps the typed name; everything else
 * that must survive rotation and process death is in the {@link SavedStateHandle}.
 */
public class LabelEditorViewModel extends ViewModel {
    private static final String ICON = "icon";
    private static final String COLOUR = "colour";
    /** The id as text. */
    private static final String USUAL_TYPE = "usual_type";
    private static final String FLEXIBLE = "flexible";
    /** Name in the database; set once an existing category or type has been put in the fields. */
    private static final String STORED_NAME = "stored_name";

    private final ExpenseRepository mRepository = ExpenseRepository.getInstance();
    private final SavedStateHandle mState;
    private final LabelEditorFragmentArgs mArgs;

    final LiveData<List<Category>> categories = mRepository.getCategories();
    final LiveData<List<SpendType>> types = mRepository.getTypes();

    /** True while a change is being written, during which the buttons must do nothing. */
    final MutableLiveData<Boolean> busy = new MutableLiveData<>(false);
    // Set back to null once the screen has reacted.
    final MutableLiveData<LabelResult> saved = new MutableLiveData<>();
    /**
     * How many expenses use the category or type that the user wants to delete: first those outside
     * the trash, then those in it.
     */
    final MutableLiveData<int[]> affected = new MutableLiveData<>();
    final MutableLiveData<Boolean> deleted = new MutableLiveData<>();

    private final ExpenseRepository.Callback<LabelResult> mAfterSaving =
        new ExpenseRepository.Callback<>() {
            @Override
            public void onResult(LabelResult result) {
                // Once saved, the sheet closes, and a second tap must not save again.
                busy.setValue(result == LabelResult.SAVED);
                saved.setValue(result);
            }

            @Override
            public void onError(@NonNull Exception error) {
                busy.setValue(false);
            }
        };

    public LabelEditorViewModel(@NonNull SavedStateHandle state) {
        mState = state;
        mArgs = LabelEditorFragmentArgs.fromSavedStateHandle(state);
        if (isNew() && !state.contains(COLOUR)) {
            setIcon(CategoryLook.Icon.STAR);
            setColour(CategoryLook.Colour.BLUE);
        }
    }

    boolean isCategory() {
        return mArgs.getCategory();
    }

    boolean isNew() {
        return mArgs.getLabelId() == null;
    }

    /** False until what exists already has been loaded and put in the fields. */
    boolean isReady() {
        return mState.contains(COLOUR);
    }

    /** The category that is edited, or null if it is a type, new, deleted or not loaded yet. */
    @Nullable
    Category storedCategory() {
        List<Category> list = categories.getValue();
        if (list == null || !isCategory()) return null;
        for (Category category : list) if (category.id.equals(mArgs.getLabelId())) return category;
        return null;
    }

    /** As {@link #storedCategory}, for a type. */
    @Nullable
    SpendType storedType() {
        List<SpendType> list = types.getValue();
        if (list == null || isCategory()) return null;
        for (SpendType type : list) if (type.id.equals(mArgs.getLabelId())) return type;
        return null;
    }

    /** From now on the fields belong to the user and must not be filled again. */
    void onFieldsFilled(@NonNull Category category) {
        mState.set(STORED_NAME, category.name);
        setIcon(CategoryLook.Icon.of(category.icon));
        setColour(CategoryLook.Colour.of(category.colour));
        setUsualType(category.usualTypeId);
        setFlexible(category.flexible);
    }

    /** As above. */
    void onFieldsFilled(@NonNull SpendType type) {
        mState.set(STORED_NAME, type.name);
        setColour(CategoryLook.Colour.of(type.colour));
    }

    /** Null for a new one. */
    @Nullable
    String getStoredName() {
        return mState.get(STORED_NAME);
    }

    @NonNull
    CategoryLook.Icon getIcon() {
        return CategoryLook.Icon.of(mState.get(ICON));
    }

    void setIcon(@NonNull CategoryLook.Icon icon) {
        mState.set(ICON, icon.key);
    }

    @NonNull
    CategoryLook.Colour getColour() {
        return CategoryLook.Colour.of(mState.get(COLOUR));
    }

    void setColour(@NonNull CategoryLook.Colour colour) {
        mState.set(COLOUR, colour.key);
    }

    @Nullable
    UUID getUsualType() {
        String id = mState.get(USUAL_TYPE);
        return id == null ? null : UUID.fromString(id);
    }

    void setUsualType(@Nullable UUID typeId) {
        mState.set(USUAL_TYPE, typeId == null ? null : typeId.toString());
    }

    /** Whether the expenses of the category are flexible, as long as nothing else decides. */
    boolean isFlexible() {
        return !Boolean.FALSE.equals(mState.get(FLEXIBLE));
    }

    void setFlexible(boolean flexible) {
        mState.set(FLEXIBLE, flexible);
    }

    void save(@NonNull String name) {
        if (isBusy()) return;
        String icon = getIcon().key;
        String colour = getColour().key;
        if (isNew()) {
            busy.setValue(true);
            if (isCategory()) {
                mRepository.addCategory(name, icon, colour, getUsualType(), isFlexible(),
                    mAfterSaving);
            } else {
                mRepository.addType(name, colour, mAfterSaving);
            }
            return;
        }
        Category category = storedCategory();
        SpendType type = storedType();
        if (category != null) {
            busy.setValue(true);
            // A key that this version does not know must not be replaced by the look shown for it.
            if (getIcon() == CategoryLook.Icon.of(category.icon)) icon = category.icon;
            if (getColour() == CategoryLook.Colour.of(category.colour)) colour = category.colour;
            mRepository.updateCategory(new Category(category.id, name, icon, colour,
                getUsualType(), category.position, isFlexible()), mAfterSaving);
        } else if (type != null) {
            busy.setValue(true);
            if (getColour() == CategoryLook.Colour.of(type.colour)) colour = type.colour;
            mRepository.updateType(new SpendType(type.id, name, colour, type.position), mAfterSaving);
        }
    }

    /** {@link #affected} gets the answer. */
    void countAffected() {
        if (isBusy() || isNew()) return;
        busy.setValue(true);
        int[] counts = {0, -1};
        ExpenseRepository.Callback<Integer> callback = new ExpenseRepository.Callback<>() {
            @Override
            public void onResult(Integer all) {
                busy.setValue(false);
                if (counts[1] < 0) return; // the trash could not be counted
                counts[0] = all - counts[1];
                affected.setValue(counts);
            }

            @Override
            public void onError(@NonNull Exception error) {
                busy.setValue(false);
            }
        };
        mRepository.countInTrash(mArgs.getLabelId(), inTrash -> counts[1] = inTrash);
        if (isCategory()) mRepository.countExpensesWithCategory(mArgs.getLabelId(), callback);
        else mRepository.countExpensesWithType(mArgs.getLabelId(), callback);
    }

    /** How many categories have the type that is edited as their usual one. */
    int categoriesWithThisType() {
        int count = 0;
        if (isCategory() || categories.getValue() == null) return count;
        for (Category category : categories.getValue()) {
            if (mArgs.getLabelId() != null && mArgs.getLabelId().equals(category.usualTypeId)) {
                count++;
            }
        }
        return count;
    }

    void delete() {
        if (isBusy() || isNew()) return;
        busy.setValue(true);
        ExpenseRepository.Callback<Integer> callback = new ExpenseRepository.Callback<>() {
            @Override
            public void onResult(Integer count) {
                deleted.setValue(true);
            }

            @Override
            public void onError(@NonNull Exception error) {
                busy.setValue(false);
            }
        };
        if (isCategory()) mRepository.deleteCategory(mArgs.getLabelId(), callback);
        else mRepository.deleteType(mArgs.getLabelId(), callback);
    }

    boolean isBusy() {
        return Boolean.TRUE.equals(busy.getValue());
    }
}
