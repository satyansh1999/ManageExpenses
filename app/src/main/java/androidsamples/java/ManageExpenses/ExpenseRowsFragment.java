package androidsamples.java.ManageExpenses;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Rect;
import android.os.Bundle;
import android.transition.ChangeBounds;
import android.transition.TransitionManager;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.OneShotPreDrawListener;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.textfield.TextInputLayout;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;

import androidsamples.java.ManageExpenses.databinding.FragmentExpenseRowsBinding;
import androidsamples.java.ManageExpenses.databinding.ViewOpenRowBinding;

/**
 * Adds several expenses to a group at once: rows below each other, of which one is open. What is typed
 * goes to the {@link RowsDraft} with every key; this shows it. {@link RowsColumn} has the closed rows,
 * {@link ReceiptCard} the receipt that they share.
 *
 * <p>There is one set of fields, which changes from row to row. Whatever opens or closes a row must
 * therefore call {@link #showOpenRow}, after it has told the draft.
 */
public class ExpenseRowsFragment extends EditorSheet implements RowsColumn.Listener {
    private static final String DATE_PICKER = "date_picker";
    private static final String GROUP_PICKER = "group_picker";
    private static final String ADD_RECEIPT = "add_receipt";
    /** In dp. With less, the top bar and the line for the status give way to the rows. */
    private static final int MIN_LIST_HEIGHT = 120;
    /** In dp. */
    private static final int MAX_CONTENT_WIDTH = 640;
    /** In dp at the normal size of text, for Add row, the keys for sums and Save in one line. */
    private static final int MIN_WIDTH_FOR_ONE_LINE = 560;
    private static final int OPEN_MILLIS = 200;
    /** Saving usually takes less, and then nothing should flicker. */
    private static final int SHOW_SAVING_AFTER_MILLIS = 300;

    private ExpenseRowsViewModel mViewModel;
    private RowsDraft mDraft;
    private FragmentExpenseRowsBinding mBinding;
    private ViewOpenRowBinding mRow;
    private PhotoSources mPhotoSources;
    private PhotoSources mReceiptSources;
    private ExpenseFields mFields;
    private NotePhotoFields mNotePhotoFields;
    private RowsColumn mColumn;
    private ReceiptCard mReceipt;
    private DatePicker mDatePicker;
    /** The message that is there now, or null. */
    @Nullable private ExpenseRowsViewModel.Message mShownMessage;
    private boolean mSavingTakesLong;
    private final Runnable mShowSaving = () -> {
        mSavingTakesLong = true;
        showStatus();
    };
    /** While it is hidden it cannot be measured. */
    private int mTopBarHeight;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        mViewModel = new ViewModelProvider(this).get(ExpenseRowsViewModel.class);
        mDraft = mViewModel.draft;
        // The answer of the camera finds its way by the order of these two.
        mPhotoSources = new PhotoSources(this, mViewModel::askedPhotos);
        mReceiptSources = new PhotoSources(this, () -> mDraft.receipt().photos());
    }

    @Override
    public void onResume() {
        super.onResume();
        mPhotoSources.onBackInFront();
        mReceiptSources.onBackInFront();
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        // As in ExpenseEditorFragment: not when Android only closes the activity for a while.
        if (isRemoving() || requireActivity().isFinishing()) mViewModel.onClosed();
    }

    @Override
    boolean fillsScreen() {
        return true;
    }

    @Override
    boolean opensKeyboard() {
        return true;
    }

    // Leaving

    @Override
    boolean guardsChanges() {
        return true;
    }

    /** Only whether there is something to lose: this goes into the saved state. */
    @NonNull
    @Override
    List<String> content() {
        return Collections.singletonList(String.valueOf(mDraft.hasContent()));
    }

    @Override
    boolean isSaving() {
        return mViewModel.isSaving();
    }

    @Override
    void askToDiscard(@NonNull String key) {
        int count = mDraft.count();
        if (count == 0) {
            ConfirmDialog.askToDiscard(this, key, getString(R.string.receipt_discard), null);
        } else {
            ConfirmDialog.askToDiscard(this, key,
                getResources().getQuantityString(R.plurals.rows_discard, count, count),
                getString(R.string.rows_discard_message));
        }
    }

    // The screen

    @NonNull
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        mBinding = FragmentExpenseRowsBinding.inflate(inflater, container, false);
        mRow = mBinding.openRow;
        return mBinding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        setUpSizes();
        mColumn = new RowsColumn(mBinding.rows, mRow.getRoot(), this);
        mReceipt = new ReceiptCard(this, mBinding.receipt, mDraft, this::showReady);
        setUpFields();
        setUpKeyboard();
        setUpPhotos();
        setUpGroup();
        showOpenRow();
        if (savedInstanceState == null) {
            mRow.expense.title.requestFocus();
            rememberContent();
        }

        mBinding.close.setOnClickListener(v -> onBack());
        mBinding.bottom.addRow.setOnClickListener(v -> addRow());
        mBinding.bottom.save.setOnClickListener(v -> save());
        mRow.number.setOnClickListener(v -> closeRow());
        ViewCompat.replaceAccessibilityAction(mRow.number, AccessibilityActionCompat.ACTION_CLICK,
            getString(R.string.rows_close_row), null);
        mRow.remove.setOnClickListener(v -> {
            RowsDraft.Row open = mDraft.open();
            if (open != null) onRemove(open);
        });

        mViewModel.rates.observe(getViewLifecycleOwner(), rates -> {
            mViewModel.onRates(rates, Undo.of(this));
            showReady();
        });
        mViewModel.categories.observe(getViewLifecycleOwner(), categories -> {
            mColumn.setCategories(categories);
            showReady();
        });
        mViewModel.types.observe(getViewLifecycleOwner(), types -> {
            mColumn.setTypes(types);
            showReady();
        });
        mViewModel.saving.observe(getViewLifecycleOwner(), this::onSaving);
        mViewModel.saved.observe(getViewLifecycleOwner(), saved -> {
            if (saved) dismiss();
        });
        mViewModel.message.observe(getViewLifecycleOwner(), this::showMessage);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        mBinding.getRoot().removeCallbacks(mShowSaving);
        mShownMessage = null;
        mBinding = null;
        mRow = null;
    }

    /** Shows what can be done by now, and all that depends on more than one row. */
    private void showReady() {
        boolean canType = !mViewModel.isSaving();
        mFields.setEnabled(canType);
        mNotePhotoFields.show();
        mRow.chips.date.setEnabled(canType && isDateKnown());
        mRow.number.setEnabled(canType);
        mRow.remove.setEnabled(canType);
        mReceipt.show(canType);
        SharedReceipt receipt = mDraft.receipt();
        mBinding.addReceipt.setEnabled(canType && !receipt.isAdding());
        mBinding.addReceipt.setContentDescription(getString(
            receipt.isActive() ? R.string.receipt_replace : R.string.receipt_for_all));
        mColumn.setEnabled(canType);
        mColumn.show(mDraft, group());
        showDate();
        showCount();
        showStatus();
        showKeyActions();
    }

    /** What a key can change besides the field itself. */
    private void showCount() {
        int count = mDraft.count();
        TextView save = mBinding.bottom.save;
        save.setText(count == 0 ? getString(R.string.save) : getString(R.string.rows_save, count));
        save.setContentDescription(count == 0 ? null
            : getResources().getQuantityString(R.plurals.rows_save_spoken, count, count));
        save.setEnabled(mViewModel.canSave());
        mBinding.bottom.addRow.setEnabled(!mViewModel.isSaving() && mDraft.canAdd());
        if (mDraft.receipt().isActive()) mReceipt.show(!mViewModel.isSaving());
    }

    private void showStatus() {
        boolean saving = mSavingTakesLong && mViewModel.isSaving();
        String text = saving ? getString(R.string.rows_saving)
            : mDraft.isAddingPhotos() ? getString(R.string.rows_adding_photo)
            : mDraft.isFull() ? getString(R.string.rows_full, RowsDraft.MAX_ROWS) : "";
        if (!text.contentEquals(mBinding.status.getText())) mBinding.status.setText(text);
        mBinding.savingProgress.setVisibility(saving ? View.VISIBLE : View.GONE);
        giveRoomToRows();
    }

    private Context context() {
        return mBinding.getRoot().getContext();
    }

    private int toPixels(int dp) {
        return Math.round(dp * getResources().getDisplayMetrics().density);
    }

    // Sizes

    private void setUpSizes() {
        Configuration screen = getResources().getConfiguration();
        boolean oneLine = mBinding.bottom.keys.getRoot().getParent() == mBinding.bottom.buttons;
        if (ExpenseFields.isTextLarge(context())
            || (oneLine && screen.screenWidthDp / screen.fontScale < MIN_WIDTH_FOR_ONE_LINE)) {
            mBinding.bottom.addRow.setText(null);
            mBinding.bottom.addRow.setIconPadding(0);
            mBinding.bottom.addRow.setIconSize(toPixels(24));
            mBinding.bottom.addRow.setContentDescription(getString(R.string.rows_add));
        }
        if (screen.orientation == Configuration.ORIENTATION_PORTRAIT
            && screen.screenWidthDp > MAX_CONTENT_WIDTH) {
            int side = toPixels((screen.screenWidthDp - MAX_CONTENT_WIDTH) / 2);
            mBinding.getRoot().setPadding(side, 0, side, 0);
        }
        // The strip of photos goes to the edges of a sheet. Here these are the edges of the row.
        RecyclerView photos = mRow.extras.photos;
        int edge = toPixels(12);
        ViewGroup.MarginLayoutParams size = (ViewGroup.MarginLayoutParams) photos.getLayoutParams();
        size.setMarginStart(-edge);
        size.setMarginEnd(-edge);
        photos.setPaddingRelative(edge, 0, toPixels(4), 0);

        keepFocusVisible(mBinding.scroll);
        mBinding.scroll.addOnLayoutChangeListener((v, left, top, right, bottom,
                                                   oldLeft, oldTop, oldRight, oldBottom) -> {
            // The keyboard has opened: more of the row than the field with the cursor, if possible.
            if (bottom - top < oldBottom - oldTop && isTypingInRow()) v.post(this::showWholeRow);
        });
        mBinding.getRoot().addOnLayoutChangeListener((v, left, top, right, bottom,
            oldLeft, oldTop, oldRight, oldBottom) -> v.post(this::giveRoomToRows));
    }

    /** On a phone on its side the keyboard leaves almost nothing. */
    private void giveRoomToRows() {
        if (mBinding == null) return;
        if (mBinding.topBar.getVisibility() == View.VISIBLE) {
            mTopBarHeight = mBinding.topBar.getHeight();
        }
        int room = mBinding.getRoot().getHeight() - mBinding.bottom.getRoot().getHeight()
            - mTopBarHeight;
        boolean hide = mBinding.getRoot().isLaidOut() && room < toPixels(MIN_LIST_HEIGHT)
            && mBinding.getRoot().findFocus() instanceof EditText;
        mBinding.topBar.setVisibility(hide ? View.GONE : View.VISIBLE);
        mBinding.status.setVisibility(
            hide || mBinding.status.length() == 0 ? View.GONE : View.VISIBLE);
    }

    private boolean isTypingInRow() {
        return mBinding != null && (mRow.expense.title.hasFocus() || mRow.expense.amount.hasFocus()
            || mRow.expense.rate.hasFocus());
    }

    /** Scrolls until all of the open row is there, or its top, but at least the field with the cursor. */
    private void showWholeRow() {
        if (mBinding == null || mDraft.open() == null) return;
        View row = mRow.getRoot();
        int height = mBinding.scroll.getHeight();
        int margin = toPixels(3);
        int top = mBinding.rows.getTop() + row.getTop() - margin;
        int bottom = mBinding.rows.getTop() + row.getBottom() + margin;
        int now = mBinding.scroll.getScrollY();
        int target = bottom - top > height || top < now ? top : Math.max(now, bottom - height);
        View field = isTypingInRow() ? findField(row.findFocus()) : null;
        if (field != null) {
            // If it does not fit below the top of the row, it comes to the top itself. Its result or
            // error is then there as well, and a message does not cover it.
            Rect place = new Rect(0, 0, field.getWidth(), field.getHeight());
            mBinding.scroll.offsetDescendantRectToMyCoords(field, place);
            place.offset(0, mBinding.scroll.getScrollY());
            if (place.bottom > target + height) target = place.top - margin;
        }
        if (field == null && ValueAnimator.areAnimatorsEnabled()) {
            mBinding.scroll.smoothScrollBy(0, target - now, OPEN_MILLIS);
        } else {
            mBinding.scroll.scrollTo(0, target);
        }
    }

    /** The whole field around the text, with its name and its error. */
    private static View findField(View text) {
        View field = text;
        while (!(field instanceof TextInputLayout)) field = (View) field.getParent();
        return field;
    }

    // The open row

    private void setUpFields() {
        mRow.chips.group.setVisibility(View.GONE);
        EditText[] fields = {
            mRow.expense.title, mRow.expense.amount, mRow.expense.rate, mRow.extras.note};
        for (EditText field : fields) field.setSaveEnabled(false); // the draft has the texts
        mFields = new ExpenseFields(this, mRow.getRoot(), mBinding.bottom.keys.getRoot(),
            mBinding.bottom.between, LabelChoice.forOne(null, null), new CurrencyChoice(null));
        mFields.suggestTitles(mViewModel.suggestions,
            () -> mDraft.open() != null && !mViewModel.isSaving());
        mFields.setOnLabelPicked(this::showReady);
        ExpenseFields.onTextChanged(mRow.expense.title, text -> {
            if (mDraft.open() == null) return;
            mDraft.open().title = text;
            showCount();
        });
        ExpenseFields.onTextChanged(mRow.expense.amount, text -> {
            if (mDraft.open() == null) return;
            mDraft.open().amount = text;
            showCount();
        });
        ExpenseFields.onTextChanged(mRow.expense.rate, text -> {
            if (mDraft.open() != null) mDraft.open().rate = text;
        });
        ExpenseFields.onTextChanged(mRow.extras.note, text -> {
            if (mDraft.open() == null) return;
            mDraft.open().note = text;
            showCount();
        });
        mDatePicker = new DatePicker(this, DATE_PICKER, date -> {
            RowsDraft.Row open = mDraft.open();
            if (open != null) open.setDay(date);
            showDate();
        });
        mRow.chips.date.setOnClickListener(v -> {
            RowsDraft.Row open = mDraft.open();
            if (open == null || open.date() == null) return;
            mDatePicker.show(open.date().toLocalDate());
        });
    }

    /** Fills the fields with the row that is open now, and shows all others closed. */
    private void showOpenRow() {
        RowsDraft.Row row = mDraft.open();
        // Also takes away the free line that an error of the row before would leave.
        mRow.expense.titleLayout.setErrorEnabled(false);
        mRow.expense.amountLayout.setErrorEnabled(false);
        mRow.expense.rateLayout.setErrorEnabled(false);
        if (row == null) {
            mFields.show(LabelChoice.forOne(null, null), new CurrencyChoice(null), "", "", "");
            mNotePhotoFields.show(new NoRow(), "");
        } else {
            // Read first: every text that is put in a field goes to the row again.
            String note = row.note;
            mFields.show(row.labels, row.currency, row.title, row.amount, row.rate);
            mNotePhotoFields.show(new RowContent(row), note);
            int number = mDraft.numberOf(row);
            mRow.number.setText(getString(R.string.rows_number, number));
            mRow.number.setContentDescription(
                getString(R.string.rows_number_open, number, mDraft.rows().size()));
            mRow.remove.setContentDescription(getString(R.string.rows_remove_number, number));
        }
        showReady();
    }

    private boolean isDateKnown() {
        RowsDraft.Row row = mDraft.open();
        return row != null && row.date() != null;
    }

    private void showDate() {
        RowsDraft.Row row = mDraft.open();
        LocalDateTime date = row == null ? null : row.date();
        if (date != null) ExpenseFields.showDate(mRow.chips.date, date);
        ExpenseGroup group = group();
        boolean outside = row != null && group != null && RowsDraft.isOutside(row, group);
        mRow.outside.setVisibility(outside ? View.VISIBLE : View.GONE);
        if (outside) mRow.outside.setText(RowsColumn.describeOutside(context(), group));
    }

    // Opening, closing, adding and removing

    @Override
    public void onOpen(@NonNull RowsDraft.Row row) {
        mDraft.open(row);
        changeRows();
        focusForScreenReader(mRow.number);
    }

    private void closeRow() {
        RowsDraft.Row row = mDraft.open();
        if (row == null) return;
        mDraft.open(null);
        changeRows();
        focusForScreenReader(mColumn.closedView(row));
    }

    /** Shows which row is open now, without the keyboard: often only a chip is to be changed. */
    private void changeRows() {
        stopTyping();
        // Before the transition, which moves the views back to where they were.
        OneShotPreDrawListener.add(mBinding.rows, this::showWholeRow);
        if (ValueAnimator.areAnimatorsEnabled()) {
            ChangeBounds change = new ChangeBounds();
            change.setDuration(OPEN_MILLIS);
            for (View view : mColumn.views()) change.addTarget(view);
            TransitionManager.beginDelayedTransition(mBinding.rows, change);
        }
        showOpenRow();
    }

    private void stopTyping() {
        mBinding.list.requestFocus();
        hideKeyboard();
    }

    /** Opens a new row at the end with the cursor in its title. The keyboard stays, if it is open. */
    private void addRow() {
        if (mViewModel.isSaving() || !mDraft.canAdd()) return;
        mViewModel.add();
        showOpenRow();
        showKeyboard(mRow.expense.title);
        OneShotPreDrawListener.add(mBinding.rows, this::showWholeRow);
    }

    @Override
    public void onRemove(@NonNull RowsDraft.Row row) {
        int index = mDraft.rows().indexOf(row);
        stopTyping();
        mViewModel.remove(row);
        showOpenRow();
        List<RowsDraft.Row> rows = mDraft.rows();
        View next = index >= rows.size() ? mBinding.bottom.addRow
            : rows.get(index) == mDraft.open() ? mRow.number : mColumn.closedView(rows.get(index));
        focusForScreenReader(next);
    }

    private void bringBack() {
        RowsDraft.Row row = mDraft.bringBack();
        showOpenRow();
        if (row != null) focusForScreenReader(mColumn.closedView(row));
    }

    /** Once the view has its place. Does nothing without a screen reader. */
    private static void focusForScreenReader(@Nullable View view) {
        if (view == null) return;
        view.post(() -> view.performAccessibilityAction(
            AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null));
    }

    // From the keyboard

    private void setUpKeyboard() {
        mRow.expense.amount.setOnEditorActionListener((v, action, event) -> {
            if (action != EditorInfo.IME_ACTION_NEXT) return false;
            if (mRow.expense.rateLayout.getVisibility() == View.VISIBLE) {
                showKeyboard(mRow.expense.rate);
            } else {
                addRow();
            }
            return true;
        });
        mRow.expense.rate.setOnEditorActionListener((v, action, event) -> {
            if (action != EditorInfo.IME_ACTION_NEXT) return false;
            addRow();
            return true;
        });
    }

    /**
     * In the last row the key goes on with the next expense, in others it closes the keyboard. Also
     * while the row is empty: the key would have to change with the first digit, and with it the
     * keyboard would start again.
     */
    private void showKeyActions() {
        RowsDraft.Row row = mDraft.open();
        int action = row != null && mDraft.isLast(row) && !mDraft.isFull()
            ? EditorInfo.IME_ACTION_NEXT : EditorInfo.IME_ACTION_DONE;
        setKeyAction(mRow.expense.amount, action);
        setKeyAction(mRow.expense.rate, action);
    }

    private static void setKeyAction(EditText field, int action) {
        int options = action | EditorInfo.IME_FLAG_NO_EXTRACT_UI;
        if (field.getImeOptions() == options) return;
        field.setImeOptions(options);
        if (field.hasFocus()) {
            field.getContext().getSystemService(InputMethodManager.class).restartInput(field);
        }
    }

    // Photos and the receipt

    private void setUpPhotos() {
        mNotePhotoFields = new NotePhotoFields(this, mRow.extras, mRow.addNote, mRow.addPhoto,
            new NoRow(), mPhotoSources, () -> {});
        mDraft.photoChanges().observe(getViewLifecycleOwner(), changes -> showReady());

        mBinding.addReceipt.setOnClickListener(v -> {
            if (!PhotoSources.hasCamera(context())) {
                mReceiptSources.openPicker();
                return;
            }
            ChoiceDialog.askWhatToDo(this, ADD_RECEIPT, getString(R.string.receipt_for_all),
                new String[] {
                    getString(R.string.take_photo), getString(R.string.receipt_choose_photo)});
        });
        ChoiceDialog.onChosen(this, ADD_RECEIPT, index -> {
            if (index == 0) mReceiptSources.openCamera();
            else mReceiptSources.openPicker();
        });
        mDraft.receipt().photos().problem().observe(getViewLifecycleOwner(), problem ->
            showError(mBinding.receiptProblem, problem == null ? null : problem.describe(context())));
    }

    /** Note and photos of one row. */
    private final class RowContent implements NotePhotoFields.Content {
        private final RowsDraft.Row mOfRow;

        RowContent(RowsDraft.Row row) {
            mOfRow = row;
        }

        @Override
        public boolean isNoteOpen() {
            return mOfRow.noteOpen;
        }

        @Override
        public void openNote() {
            mOfRow.noteOpen = true;
        }

        @Override
        public boolean canType() {
            return !mViewModel.isSaving();
        }

        @Override
        public boolean canChangePhotos() {
            return !mViewModel.isSaving();
        }

        @NonNull
        @Override
        public EditedPhotos photos() {
            return mOfRow.photos;
        }

        @Override
        public void onAddPhoto() {
            mViewModel.onAddPhoto(mOfRow);
        }

        @Nullable
        @Override
        public PhotoStrip.Receipt receipt() {
            if (!mDraft.showsReceipt(mOfRow)) return null;
            boolean attached = mDraft.hasReceipt(mOfRow);
            EditedPhotos.Item item =
                new EditedPhotos.Item(mDraft.receipt().id(), true, !attached, null);
            return new PhotoStrip.Receipt(item, R.drawable.ic_receipt,
                getString(R.string.receipt_for_all),
                getString(attached ? R.string.receipt_remove : R.string.receipt_bring_back), () -> {
                    mDraft.setReceipt(mOfRow, !attached);
                    showReady();
                });
        }

        @Nullable
        @Override
        public CharSequence photoHint() {
            return mDraft.hasNoRoomForReceipt(mOfRow) ? getString(R.string.receipt_no_room) : null;
        }
    }

    /** While all rows are closed. */
    private static final class NoRow implements NotePhotoFields.Content {
        private final EditedPhotos mPhotos =
            new EditedPhotos(ExpenseRepository.getInstance().photos());

        @Override
        public boolean isNoteOpen() {
            return false;
        }

        @Override
        public void openNote() {}

        @Override
        public boolean canType() {
            return false;
        }

        @Override
        public boolean canChangePhotos() {
            return false;
        }

        @NonNull
        @Override
        public EditedPhotos photos() {
            return mPhotos;
        }
    }

    // The group

    @Nullable
    private ExpenseGroup group() {
        return mViewModel.isGroupGone() ? null : mViewModel.group.getValue();
    }

    private void setUpGroup() {
        mViewModel.group.observe(getViewLifecycleOwner(), group -> {
            mViewModel.onGroup(group, LocalDateTime.now());
            if (group != null) {
                mBinding.heading.setText(getString(R.string.rows_heading, group.name));
                ViewCompat.setAccessibilityPaneTitle(
                    mBinding.getRoot(), mBinding.heading.getText());
            }
            showGroupGone();
            showReady();
        });
        PickerSheet.onPicked(this, GROUP_PICKER, picked -> {
            mViewModel.setGroup(picked.id());
            showGroupGone();
            showReady();
        });
        mBinding.chooseGroup.setOnClickListener(v -> PickerSheet.groups(GROUP_PICKER).show(this));
    }

    private void showGroupGone() {
        // While the rows are being saved, the answer of the repository counts.
        boolean gone = mViewModel.isGroupGone() && !mViewModel.isSaving();
        boolean wasThere = mBinding.groupGone.getVisibility() == View.VISIBLE;
        mBinding.groupGone.setVisibility(gone ? View.VISIBLE : View.GONE);
        if (gone && !wasThere) mBinding.scroll.post(() -> {
            if (mBinding != null) mBinding.scroll.scrollTo(0, 0);
        });
    }

    // Saving and messages

    private void save() {
        RowsDraft.Row incomplete = mViewModel.save(Undo.of(this));
        if (incomplete == null) return;
        mDraft.open(incomplete);
        showOpenRow();
        mFields.check(null, null); // puts the cursor in the first field that is wrong
        View field = mRow.getRoot().findFocus();
        if (field instanceof EditText) showKeyboard((EditText) field);
        OneShotPreDrawListener.add(mBinding.rows, this::showWholeRow);
    }

    private void onSaving(boolean saving) {
        mBinding.getRoot().removeCallbacks(mShowSaving);
        mSavingTakesLong = false;
        if (saving) mBinding.getRoot().postDelayed(mShowSaving, SHOW_SAVING_AFTER_MILLIS);
        showGroupGone();
        showReady();
    }

    private void showMessage(@Nullable ExpenseRowsViewModel.Message message) {
        if (message == mShownMessage) return;
        if (message == null) {
            Ui.dismissMessage(requireActivity(), describe(mShownMessage));
            mShownMessage = null;
            return;
        }
        if (message.millisLeft() <= 0) { // a rotation long after it had gone
            mViewModel.onMessageGone(message);
            return;
        }
        mShownMessage = message;
        boolean undo = message.removed > 0;
        Ui.showMessage(this, describe(message), message.millisLeft(),
            undo ? R.string.undo : android.R.string.ok, () -> {
                if (undo && mViewModel.message.getValue() == message) bringBack();
                mViewModel.onMessageGone(message);
            }, () -> mViewModel.onMessageGone(message));
    }

    private String describe(ExpenseRowsViewModel.Message message) {
        return message.removed > 0 ? getString(R.string.rows_removed, message.removed)
            : getResources().getQuantityString(
                R.plurals.rows_need_attention, message.incomplete, message.incomplete);
    }
}
