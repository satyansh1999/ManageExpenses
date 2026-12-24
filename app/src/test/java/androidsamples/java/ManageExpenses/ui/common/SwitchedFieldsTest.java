package androidsamples.java.ManageExpenses.ui.common;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Application;
import android.net.Uri;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;

import androidx.core.content.FileProvider;
import androidx.exifinterface.media.ExifInterface;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.google.android.material.textfield.TextInputLayout;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.util.ReflectionHelpers;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.model.Category;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.SpendType;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.PhotoTests;
import androidsamples.java.ManageExpenses.testing.RowsSheet;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.testing.Taps;
import androidsamples.java.ManageExpenses.ui.editor.CurrencyChoice;
import androidsamples.java.ManageExpenses.ui.photos.EditedPhotos;
import androidsamples.java.ManageExpenses.ui.photos.PhotoStrip;
import androidsamples.java.ManageExpenses.ui.theme.ColourTheme;
import androidsamples.java.ManageExpenses.ui.theme.ThemePrefs;

/** One set of fields that shows one expense after the other; see {@link RowsSheet}. */
@RunWith(AndroidJUnit4.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class SwitchedFieldsTest {
    @Rule public final Screens screens = new Screens();

    private final Application mApp = ApplicationProvider.getApplicationContext();
    private MainActivity mActivity;
    private int mPictures;

    @Before
    public void openApp() {
        // It remembers the directories of the test before.
        ReflectionHelpers.<Map<?, ?>>getStaticField(FileProvider.class, "sCache").clear();
        ExpenseRepository repository = ExpenseRepository.getInstance();
        UUID trip = Screens.addGroup("Goa trip");
        Await.<Boolean>result(done -> repository.addExpense(new Expense(UUID.randomUUID(), trip,
            "Taxi", LocalDateTime.of(2026, 2, 14, 12, 0), 10_00, category("Travel").id, null)
            .withCurrency("USD", "84.5", "INR"), done));
        mActivity = Screens.open();
    }

    @After
    public void forgetRows() {
        RowsSheet.sParts = false;
        RowsSheet.sRows.clear();
    }

    // What the user picks

    @Test
    public void afterFiveChanges_aPickReachesExactlyOneRow_alsoAfterARotation() {
        RowsSheet.open(mActivity, 3);
        for (int row : new int[] {1, 2, 0, 2, 1}) sheet().openRow(row);
        pickOnlyFor(1, "Food", "Want", "US Dollar", "USD");

        mActivity = Screens.recreate();
        for (int row : new int[] {0, 1, 0, 1, 2}) sheet().openRow(row);
        pickOnlyFor(2, "Health", "Need", "Euro", "EUR");
        pickOnlyFor(2, "Travel", "Want", "US Dollar", "USD");
        sheet().openRow(1);
        assertTrue(Screens.textOf(view(R.id.category)).contains("Food"));
        assertTrue(Screens.textOf(view(R.id.type)).contains("Want"));
    }

    private void pickOnlyFor(int row, String category, String type, String currency, String code) {
        List<String> before = choices();
        view(R.id.category).performClick();
        Taps.pick(sheet(), category);
        view(R.id.type).performClick();
        Taps.pick(sheet(), type);
        pickCurrency(currency);
        List<String> after = choices();
        for (int i = 0; i < 3; i++) {
            if (i != row) assertEquals("row " + i, before.get(i), after.get(i));
        }
        assertNotEquals(before.get(row), after.get(row));
        assertEquals(category(category).id, RowsSheet.row(row).labels.category());
        assertEquals(type(type), RowsSheet.row(row).labels.type());
        assertEquals(code, RowsSheet.row(row).currency.chosen());
    }

    @Test
    public void aListThatIsOpenDuringARotation_answersTheRowThatAsked() {
        RowsSheet.open(mActivity, 3);
        sheet().openRow(2);
        view(R.id.category).performClick();
        mActivity = Screens.recreate();
        Taps.pick(sheet(), "Food");
        assertNull(RowsSheet.row(0).labels.category());
        assertNull(RowsSheet.row(1).labels.category());
        assertEquals(category("Food").id, RowsSheet.row(2).labels.category());
    }

    // What the fields show

    @Test
    public void eachRow_keepsItsTextsAndItsRate() {
        RowsSheet.open(mActivity, 3);
        type(R.id.title, "Hotel");
        type(R.id.amount, "10+2");
        pickCurrency("US Dollar");
        assertEquals("84.5", text(R.id.rate));
        type(R.id.rate, "85");
        assertEquals("= ₹1,020.00", helper(R.id.rate_layout));

        sheet().openRow(1);
        assertEquals("", text(R.id.title));
        assertEquals("", text(R.id.amount));
        assertNull(helper(R.id.amount_layout));
        assertGone(R.id.rate_layout);
        type(R.id.title, "Lunch");
        type(R.id.amount, "3");

        // The next row copies the rate that the first one shows.
        RowsSheet.row(2).currency = RowsSheet.row(0).currency.copyForNextRow("85");
        RowsSheet.row(2).rate = "85";
        sheet().openRow(2);
        assertEquals("85", text(R.id.rate));
        type(R.id.rate, "84.5");
        type(R.id.amount, "10");

        for (int i = 0; i < 2; i++) {
            sheet().openRow(0);
            assertEquals("Hotel", text(R.id.title));
            assertEquals("10+2", text(R.id.amount));
            assertEquals("= $12.00", helper(R.id.amount_layout));
            assertEquals("85", text(R.id.rate));
            sheet().openRow(1);
            assertEquals("Lunch", text(R.id.title));
            assertGone(R.id.rate_layout);
            sheet().openRow(2);
            assertEquals("84.5", text(R.id.rate));
            assertEquals("= ₹845.00", helper(R.id.rate_layout));
            mActivity = Screens.recreate();
        }
        assertTrue(RowsSheet.row(2).currency.isRateByHand("84.5"));
    }

    @Test
    public void errors_stayWithTheRowThatHasThem() {
        RowsSheet.open(mActivity, 2);
        pickCurrency("Euro"); // which has no rate yet
        assertNull(sheet().fields.check(null, null));
        assertEquals(mActivity.getString(R.string.title_missing), error(R.id.title_layout));
        assertEquals(mActivity.getString(R.string.amount_missing), error(R.id.amount_layout));
        assertEquals(mActivity.getString(R.string.rate_needed), error(R.id.rate_layout));
        assertTrue(view(R.id.title).hasFocus());
        sheet().openRow(1);
        for (int id : new int[] {R.id.title_layout, R.id.amount_layout, R.id.rate_layout}) {
            assertNull(error(id));
        }
        type(R.id.title, "Lunch");
        type(R.id.amount, "3");
        assertEquals(3_00L, (long) sheet().fields.check(null, null));
    }

    /** The cursor may still be in the amount of the row before. */
    @Test
    public void amount_isSelectedOnce_alsoIfItHasTheFocusAlready() {
        RowsSheet.open(mActivity, 2);
        EditText amount = (EditText) view(R.id.amount);
        amount.requestFocus();
        type(R.id.amount, "12");
        RowsSheet.row(1).amount = "400";
        sheet().openRow(1);
        AtomicInteger focused = new AtomicInteger();
        sheet().fields.selectAmountOnFirstFocus(focused::incrementAndGet);
        assertEquals(1, focused.get());
        assertEquals(0, amount.getSelectionStart());
        assertEquals(3, amount.getSelectionEnd());

        view(R.id.title).requestFocus();
        sheet().fields.selectAmountOnFirstFocus(focused::incrementAndGet);
        sheet().openRow(0); // what was meant for the other row does not count here
        amount.requestFocus();
        assertEquals(1, focused.get());
        assertEquals("the cursor is at the end", 2, amount.getSelectionStart());
    }

    @Test
    public void keys_areThereOnlyWhileTheAmountHasTheCursor() {
        RowsSheet.open(mActivity, 2);
        assertGone(R.id.keys);
        view(R.id.amount).requestFocus();
        assertEquals(View.VISIBLE, view(R.id.keys).getVisibility());
        view(R.id.key_minus).performClick();
        assertEquals("\u2212", RowsSheet.row(0).amount);
        view(R.id.title).requestFocus();
        assertGone(R.id.keys);
    }

    // Suggestions

    @Test
    public void suggestion_fillsOnlyTheOpenRow_andDoesNotStayForTheNext() {
        RowsSheet.open(mActivity, 2);
        sheet().openRow(1);
        suggest();
        sheet().openRow(0);
        assertGone(R.id.suggestions_card);
        sheet().openRow(1);
        assertGone(R.id.suggestions_card);
        type(R.id.title, "");
        suggest();
        suggestions().getChildAt(0).performClick();
        Screens.settle();
        RowsSheet.Row row = RowsSheet.row(1);
        assertEquals("Taxi", row.title);
        assertEquals("10.00", row.amount);
        assertEquals("USD", row.currency.chosen());
        assertEquals("84.5", row.rate);
        assertEquals(category("Travel").id, row.labels.category());
        assertEquals("", RowsSheet.row(0).title);
        assertEquals(new RowsSheet.Row().choices(), RowsSheet.row(0).choices());
    }

    // Parts of a bill

    @Test
    public void part_hasNoCurrencyAndNoRate_andSuggestionsBringNoAmount() {
        RowsSheet.sParts = true;
        RowsSheet.open(mActivity, 2);
        CurrencyChoice bill = new CurrencyChoice(null);
        bill.choose("USD");
        for (int i = 0; i < 2; i++) RowsSheet.row(i).currency = bill;
        sheet().openRow(1);
        Await.value(ExpenseRepository.getInstance().getRates());
        Screens.settle();
        assertGone(R.id.rate_layout);
        assertNull(((TextInputLayout) view(R.id.amount_layout)).getStartIconDrawable());
        suggest();
        suggestions().getChildAt(0).performClick();
        Screens.settle();
        assertEquals("Taxi", text(R.id.title));
        assertEquals("", text(R.id.amount));
        assertEquals(category("Travel").id, RowsSheet.row(1).labels.category());
        assertTrue(view(R.id.amount).hasFocus());

        type(R.id.amount, "100/3");
        assertEquals("in the currency of the bill", "= $33.33", helper(R.id.amount_layout));
        bill.choose("EUR");
        sheet().fields.currency.show();
        assertEquals("= €33.33", helper(R.id.amount_layout));
        assertGone(R.id.rate_layout);
        assertEquals("the rate is a matter of the bill",
            33_33L, (long) sheet().fields.check(null, null));
        assertEquals("the bill is only read", "INR", bill.settledCurrency());
        type(R.id.amount, "1000000000");
        assertNull(sheet().fields.check(null, null));
        assertTrue(error(R.id.amount_layout).contains("€999,999,999.99"));
    }

    // Note and photos

    @Test
    public void noteAndPhotos_areThoseOfTheOpenRow() throws Exception {
        RowsSheet.open(mActivity, 3);
        view(R.id.add_note).performClick();
        type(R.id.note, "with Asha");
        RowsSheet.row(0).photos.add(List.of(picture(), picture()));
        waitForPhotos(2);

        sheet().openRow(1);
        assertGone(R.id.note_layout);
        assertGone(R.id.photos);
        assertGone(R.id.photo_count);
        assertEquals(View.VISIBLE, view(R.id.add_note).getVisibility());
        RowsSheet.row(1).photos.add(List.of(picture()));
        waitForPhotos(1);
        RowsSheet.row(0).photos.add(List.of(picture())); // arrives while another row is open
        Screens.waitUntil(() -> !RowsSheet.row(0).photos.isAdding());
        assertEquals("Photos: 1 of 5", text(R.id.photo_count));
        view(R.id.add_note).performClick();
        assertEquals("", text(R.id.note));

        sheet().openRow(0);
        waitForPhotos(3);
        assertEquals("with Asha", text(R.id.note));
        photoAt(0, R.id.change).performClick();
        Screens.settle();
        assertEquals(2, RowsSheet.row(0).photos.count());
        assertEquals(1, RowsSheet.row(1).photos.count());
        mActivity = Screens.recreate();
        waitForPhotos(2);
        assertEquals("with Asha", text(R.id.note));
        sheet().openRow(2);
        assertGone(R.id.photos);
        assertGone(R.id.removed_hint);
    }

    @Test
    public void aPictureThatFails_isExplainedInItsOwnRow() {
        RowsSheet.open(mActivity, 2);
        RowsSheet.row(0).photos.add(List.of(Uri.parse("file:///gone.jpg")));
        Screens.waitUntil(() -> !RowsSheet.row(0).photos.isAdding());
        assertEquals(View.VISIBLE, view(R.id.photo_problem).getVisibility());
        sheet().openRow(1);
        assertGone(R.id.photo_problem);
        sheet().openRow(0);
        assertEquals(View.VISIBLE, view(R.id.photo_problem).getVisibility());
    }

    @Test
    public void aPictureFromAnotherApp_goesToTheRowThatAsked() throws Exception {
        RowsSheet.open(mActivity, 3);
        sheet().openRow(1);
        RowsSheet.sAsked = 1;
        view(R.id.add_photo).performClick(); // there is no camera app
        mActivity = Screens.recreate();
        RowsSheet.sOpen = 2;
        Screens.choose(picture());
        Screens.waitUntil(() -> RowsSheet.row(1).photos.idsToSave().size() == 1);
        assertEquals(0, RowsSheet.row(0).photos.count());
        assertEquals(0, RowsSheet.row(2).photos.count());
    }

    @Test
    public void thumbnails_areKeptOnlyForTheOpenRow() throws Exception {
        RowsSheet.open(mActivity, 2);
        EditedPhotos photos = RowsSheet.row(0).photos;
        photos.add(List.of(picture()));
        waitForPhotos(1);
        UUID id = photos.idsToSave().get(0);
        Screens.waitUntil(() -> photos.hasThumbnail(id));
        sheet().openRow(1);
        assertFalse(photos.hasThumbnail(id));
        sheet().openRow(0);
        Screens.waitUntil(() -> photos.hasThumbnail(id));
    }

    // A receipt that several rows share

    @Test
    public void receipt_isTheLastPicture_andHasItsOwnButton() throws Exception {
        RowsSheet.open(mActivity, 2);
        EditedPhotos photos = RowsSheet.row(0).photos;
        photos.add(List.of(picture()));
        waitForPhotos(1);
        AtomicInteger taps = new AtomicInteger();
        showReceipt(false, taps);
        assertEquals(2, strip().getChildCount());
        assertEquals("Photo 1 of 2", description(0, R.id.photo));
        assertEquals("Photo 2 of 2, receipt for all", description(1, R.id.photo));
        assertEquals("Remove receipt", description(1, R.id.change));
        assertGone(photoAt(0, R.id.mark));
        assertEquals(View.VISIBLE, photoAt(1, R.id.mark).getVisibility());
        assertEquals("Photos: 2 of 5", text(R.id.photo_count));
        photoAt(1, R.id.change).performClick();
        assertEquals(1, taps.get());
        assertEquals("the photos do not know it", 1, photos.count());

        showReceipt(true, taps);
        assertEquals("Photo 2 of 2, removed, receipt for all", description(1, R.id.photo));
        assertEquals("Bring back receipt", description(1, R.id.change));
        assertEquals("Photos: 1 of 5", text(R.id.photo_count));
        assertGone(R.id.removed_hint);

        photos.add(List.of(picture()));
        waitForPhotos(3);
        assertEquals("Photo 3 of 3, removed, receipt for all", description(2, R.id.photo));
        sheet().openRow(1);
        assertGone(R.id.photos);
        sheet().openRow(0);
        waitForPhotos(3);
        RowsSheet.row(0).receipt = null;
        sheet().notePhotos.show();
        waitForPhotos(2);
        assertGone(photoAt(1, R.id.mark));
        photoAt(1, R.id.change).performClick();
        Screens.settle();
        assertEquals("the button is that of the photo again", 1, photos.count());
    }

    @Test
    public void savedPhotos_canBeKept_whileNewOnesCanGo() throws Exception {
        RowsSheet.open(mActivity, 2);
        RowsSheet.Row row = RowsSheet.row(1);
        row.photos.start(List.of(UUID.randomUUID()));
        row.photos.add(List.of(picture()));
        row.keepsSaved = true;
        row.hint = "Photos saved earlier can be removed in the expense itself.";
        sheet().openRow(1);
        waitForPhotos(2);
        assertGone(photoAt(0, R.id.change));
        assertEquals(View.VISIBLE, photoAt(1, R.id.change).getVisibility());
        assertEquals(row.hint, text(R.id.photo_hint));
        assertEquals(View.VISIBLE, view(R.id.photo_hint).getVisibility());
        sheet().openRow(0);
        assertGone(R.id.photo_hint);
        RowsSheet.row(0).photos.start(List.of(UUID.randomUUID()));
        waitForPhotos(1);
        assertEquals(View.VISIBLE, photoAt(0, R.id.change).getVisibility());
    }

    // Pictures to look at

    @Test
    public void pictures() throws Exception {
        for (String name : new String[] {"light", "dark", "large_font", "landscape"}) {
            Screens.close();
            RuntimeEnvironment.setQualifiers(
                name.equals("landscape") ? Screens.LANDSCAPE : Screens.PHONE);
            RuntimeEnvironment.setFontScale(name.equals("large_font") ? 2 : 1);
            Screens.use(ColourTheme.NAVY,
                name.equals("dark") ? ThemePrefs.Mode.DARK : ThemePrefs.Mode.LIGHT);
            mActivity = Screens.open();
            RowsSheet.open(mActivity, 1);
            RowsSheet.Row row = RowsSheet.row(0);
            row.photos.start(List.of());
            row.photos.add(List.of(picture()));
            row.title = "Hotel";
            row.amount = "10+2";
            row.hint = "Photos saved earlier can be removed in the expense itself.";
            row.currency.choose("USD");
            sheet().openRow(0);
            waitForPhotos(1);
            showReceipt(false, new AtomicInteger());
            waitForThumbnails();
            Screens.picture(mActivity, "rows_receipt_" + name);
            sheet().scroll.scrollTo(0, 100_000);
            Screens.picture(mActivity, "rows_receipt_end_" + name);
            showReceipt(true, new AtomicInteger());
            Screens.picture(mActivity, "rows_receipt_removed_" + name);
        }
    }

    // Helpers

    /** The receipt is a file like any photo; here that of the first one. */
    private void showReceipt(boolean removed, AtomicInteger taps) {
        RowsSheet.Row row = RowsSheet.row(0);
        UUID id = UUID.nameUUIDFromBytes(new byte[] {1});
        if (!ExpenseRepository.getInstance().photos().file(id).exists()) {
            try {
                Await.<UUID>result(done ->
                    ExpenseRepository.getInstance().photos().add(newPicture(), id, done));
            } catch (AssertionError e) {
                throw new AssertionError("no receipt", e);
            }
        }
        row.receipt = new PhotoStrip.Receipt(new EditedPhotos.Item(id, true, removed, null),
            R.drawable.ic_expense, "receipt for all",
            removed ? "Bring back receipt" : "Remove receipt", taps::incrementAndGet);
        row.photos.setReserved(removed ? 0 : 1);
        sheet().notePhotos.show();
        Screens.settle();
    }

    private Uri newPicture() {
        try {
            return picture();
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    private Uri picture() throws IOException {
        return Uri.fromFile(PhotoTests.picture(mApp, "row" + mPictures++ + ".jpg", 600, 900,
            ExifInterface.ORIENTATION_NORMAL));
    }

    private RowsSheet sheet() {
        return (RowsSheet) Screens.screen(mActivity);
    }

    private View view(int id) {
        return sheet().requireView().findViewById(id);
    }

    private String text(int id) {
        return Screens.textOf(view(id));
    }

    private void type(int field, String text) {
        ((TextView) view(field)).setText(text);
        Screens.settle();
    }

    private String helper(int layout) {
        CharSequence text = ((TextInputLayout) view(layout)).getHelperText();
        return text == null ? null : text.toString();
    }

    private String error(int layout) {
        CharSequence text = ((TextInputLayout) view(layout)).getError();
        return text == null ? null : text.toString();
    }

    private void assertGone(int id) {
        assertGone(view(id));
    }

    private static void assertGone(View view) {
        assertEquals(View.GONE, view.getVisibility());
    }

    /** Types the start of a title that there is, and waits for it to be suggested. */
    private void suggest() {
        view(R.id.title).requestFocus();
        type(R.id.title, "ta");
        Screens.waitUntil(() -> suggestions().getChildCount() == 1);
        assertEquals(View.VISIBLE, view(R.id.suggestions_card).getVisibility());
    }

    private ViewGroup suggestions() {
        return (ViewGroup) view(R.id.suggestions);
    }

    /** The sign does nothing until the app has read the rates, and the list is long. */
    private void pickCurrency(String name) {
        Screens.waitUntil(() -> {
            view(R.id.amount_layout)
                .findViewById(com.google.android.material.R.id.text_input_start_icon).performClick();
            return Taps.hasDialog(sheet());
        });
        ((TextView) Taps.dialogOf(sheet()).requireView().findViewById(R.id.search)).setText(name);
        Taps.pick(sheet(), name);
    }

    private static List<String> choices() {
        List<String> choices = new ArrayList<>();
        for (RowsSheet.Row row : RowsSheet.sRows) choices.add(row.choices());
        return choices;
    }

    private static Category category(String name) {
        for (Category category : Await.value(ExpenseRepository.getInstance().getCategories(),
            list -> !list.isEmpty())) {
            if (category.name.equals(name)) return category;
        }
        throw new AssertionError(name);
    }

    private static UUID type(String name) {
        for (SpendType type : Await.value(ExpenseRepository.getInstance().getTypes(),
            list -> !list.isEmpty())) {
            if (type.name.equals(name)) return type.id;
        }
        throw new AssertionError(name);
    }

    private RecyclerView strip() {
        return (RecyclerView) view(R.id.photos);
    }

    private View photoAt(int index, int id) {
        RecyclerView.ViewHolder holder = strip().findViewHolderForAdapterPosition(index);
        return holder == null ? null : holder.itemView.findViewById(id);
    }

    private String description(int index, int id) {
        return photoAt(index, id).getContentDescription().toString();
    }

    /** Waits until this many pictures are in the strip and none is being copied. */
    private void waitForPhotos(int count) {
        Screens.waitUntil(() -> strip().getAdapter().getItemCount() >= count
            && !RowsSheet.row(RowsSheet.sOpen).photos.isAdding()
            && photoAt(0, R.id.photo) != null);
    }

    private void waitForThumbnails() {
        Screens.waitUntil(() -> {
            for (int i = 0; i < strip().getChildCount(); i++) {
                if (((android.widget.ImageView) photoAt(i, R.id.photo)).getDrawable() == null) {
                    return false;
                }
            }
            return true;
        });
    }
}
