package androidsamples.java.ManageExpenses.data.repository;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import androidx.lifecycle.MutableLiveData;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

import androidsamples.java.ManageExpenses.data.model.CurrencySum;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.StoredExpense;
import androidsamples.java.ManageExpenses.logic.insights.Spending;
import androidsamples.java.ManageExpenses.logic.money.Calculator;
import androidsamples.java.ManageExpenses.logic.search.SearchFilter;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.RowsData;
import androidsamples.java.ManageExpenses.ui.editor.CurrencyChoice;
import androidsamples.java.ManageExpenses.ui.editor.LabelChoice;
import androidsamples.java.ManageExpenses.ui.photos.EditedPhotos;
import androidsamples.java.ManageExpenses.ui.rows.RowsDraft;
import androidsamples.java.ManageExpenses.ui.rows.SplitStart;

/**
 * Splits and rows with random sums, typed as on the screen, against a calculation of their own with
 * whole fractions: what is left, what is stored, what it is worth, and every total that shows it.
 */
@RunWith(AndroidJUnit4.class)
public class QaSplitAmountsTest {
    private static final BigInteger TWO = BigInteger.valueOf(2);
    private static final String[] RATES = {"84.5", "85.37", "0.0119", "1", "0.333333", "123.456"};

    @Rule public final RowsData data = new RowsData();

    private Random mRandom;

    // The slow calculation

    /** A text for the field of the amount, and what it comes to as a fraction. */
    private static final class Typed {
        final String text;
        final BigInteger top;
        final BigInteger bottom;

        Typed(String text, BigInteger top, BigInteger bottom) {
            this.text = text;
            this.top = bottom.signum() < 0 ? top.negate() : top;
            this.bottom = bottom.abs();
        }

        long minor() {
            return rounded(top.multiply(BigInteger.valueOf(100)), bottom);
        }
    }

    /** Half away from zero. */
    private static long rounded(BigInteger top, BigInteger bottom) {
        long size = top.abs().multiply(TWO).add(bottom).divide(bottom.multiply(TWO)).longValueExact();
        return top.signum() < 0 ? -size : size;
    }

    private static long worth(long minor, String rate) {
        int point = rate.indexOf('.');
        int decimals = point < 0 ? 0 : rate.length() - point - 1;
        return rounded(BigInteger.valueOf(minor).multiply(new BigInteger(rate.replace(".", ""))),
            BigInteger.TEN.pow(decimals));
    }

    private Typed number() {
        int decimals = mRandom.nextInt(4);
        long digits = mRandom.nextInt(mRandom.nextBoolean() ? 2_000 : 900_000);
        String text = String.format(Locale.ROOT, "%0" + (decimals + 1) + "d", digits);
        if (decimals > 0) {
            String sign = decimals < 3 && mRandom.nextInt(4) == 0 ? "," : ".";
            text = text.substring(0, text.length() - decimals) + sign
                + text.substring(text.length() - decimals);
        }
        return new Typed(text, BigInteger.valueOf(digits), BigInteger.TEN.pow(decimals));
    }

    private Typed product() {
        Typed left = mRandom.nextInt(6) == 0 ? inBrackets() : number();
        while (mRandom.nextInt(3) == 0) {
            Typed right = mRandom.nextInt(6) == 0 ? inBrackets() : number();
            boolean divide = mRandom.nextBoolean() && right.top.signum() != 0;
            String sign = divide ? mRandom.nextBoolean() ? "/" : "\u00F7"
                : mRandom.nextBoolean() ? "*" : " \u00D7 ";
            left = new Typed(left.text + sign + right.text,
                left.top.multiply(divide ? right.bottom : right.top),
                left.bottom.multiply(divide ? right.top : right.bottom));
        }
        return left;
    }

    private Typed inBrackets() {
        Typed inside = sum();
        return new Typed("(" + inside.text + ")", inside.top, inside.bottom);
    }

    private Typed sum() {
        Typed left = product();
        if (mRandom.nextInt(4) == 0) left = new Typed("-" + left.text, left.top.negate(), left.bottom);
        while (mRandom.nextInt(3) == 0) {
            Typed right = product();
            boolean minus = mRandom.nextBoolean();
            left = new Typed(left.text + (minus ? "\u2212" : "+") + right.text,
                left.top.multiply(right.bottom).add(
                    (minus ? right.top.negate() : right.top).multiply(left.bottom)),
                left.bottom.multiply(right.bottom));
        }
        return left;
    }

    /** An amount that the app accepts and whose worth is not too large either. */
    private Typed amount() {
        while (true) {
            Typed typed = sum();
            if (typed.text.length() > 200) continue;
            BigInteger limit = typed.bottom.multiply(BigInteger.valueOf(5_000_000));
            if (typed.top.abs().compareTo(limit) > 0 || typed.minor() == 0) continue;
            return typed;
        }
    }

    // Splits

    @Test
    public void parts_addUpToTheHundredth() {
        for (int seed = 0; seed < 150; seed++) split(seed);
    }

    private void split(int seed) {
        mRandom = new Random(seed);
        String at = "seed " + seed;
        PhotoStore photos = data.repository.photos();
        boolean isNew = mRandom.nextInt(3) == 0;
        boolean isForeign = mRandom.nextBoolean();
        String rate = RATES[mRandom.nextInt(RATES.length)];
        Typed total = amount();
        String latest = data.latestRate("USD");

        RowsDraft draft = new RowsDraft(photos, null, true);
        draft.setRates(data.database.currencyDao().rates());
        StoredExpense original = null;
        UUID id = UUID.randomUUID();
        if (isNew) {
            CurrencyChoice currency = new CurrencyChoice(null);
            if (isForeign) {
                currency.choose("USD");
                currency.fill(draft.rates(), "");
            }
            EditedPhotos none = new EditedPhotos(photos);
            none.start(Collections.emptyList());
            draft.startSplit(new SplitStart(id, "Bill", total.text, isForeign ? rate : "", null,
                RowsData.DAY, LabelChoice.forOne(RowsData.GROCERIES, null), currency, none.handOver()));
        } else {
            Expense e = new Expense(id, data.food, "Bill", RowsData.DAY, total.minor(),
                RowsData.GROCERIES, null).withNote("old");
            original = data.add(isForeign ? e.withCurrency("USD", rate, "INR") : e);
            data.saveRate("USD", latest); // not that of the expense
            draft.startSplit(original);
        }
        Map<String, List<String>> before = data.everything();
        long groupBefore = data.total(data.food);
        assertEquals(at, total.minor(), draft.bill().totalMinor());

        long left = total.minor();
        Map<UUID, Long> expected = new HashMap<>();
        int count = 2 + mRandom.nextInt(mRandom.nextInt(10) == 0 ? 28 : 5);
        for (int i = 0; i < count; i++) {
            RowsDraft.Row row = draft.open();
            if (i > 0) {
                boolean some = left != 0 && Long.signum(left) == Long.signum(total.minor());
                assertEquals(at, some ? left : 0, Calculator.evaluate(row.amount).amountMinor);
                assertEquals(at, "Bill", row.title);
            }
            Typed typed = amount();
            row.amount = typed.text;
            expected.put(row.id, typed.minor());
            left -= typed.minor();
            assertEquals(at + " " + typed.text, left, draft.divided().leftMinor);
            if (mRandom.nextInt(5) == 0) draft = again(draft, photos);
            if (i < count - 1) draft.add();
        }
        assertEquals(at, count, draft.rows().size());
        if (left != 0) {
            assertNotNull(at, draft.refusal());
            // Any row can take the rest, unless that would leave it with nothing.
            List<RowsDraft.Row> rows = new ArrayList<>(draft.rows());
            Collections.shuffle(rows, mRandom);
            RowsDraft.Row taker = null;
            for (RowsDraft.Row row : rows) if (expected.get(row.id) + left != 0) taker = row;
            assertNotNull(at, taker);
            assertTrue(at, draft.canTakeRest(taker));
            draft.takeRest(taker);
            expected.merge(taker.id, left, Long::sum);
        }
        assertEquals(at, 0, draft.divided().leftMinor);
        assertNull(at, draft.refusal());
        assertTrue(at, draft.markIncomplete().isEmpty() && draft.isBillRight());

        RowsUndo undo = data.save(draft.toRequest(data.food));
        long sum = 0;
        long worth = 0;
        UUID link = data.dao.findExpense(id).splitId;
        assertNotNull(at, link);
        for (Map.Entry<UUID, Long> part : expected.entrySet()) {
            Expense stored = data.dao.findExpense(part.getKey());
            assertEquals(at, part.getValue().longValue(), stored.amountMinor);
            assertEquals(at, isForeign ? rate : null, stored.rate);
            long slow = isForeign ? worth(part.getValue(), rate) : part.getValue();
            assertEquals(at, slow, stored.mainMinor);
            assertEquals(at, link, stored.splitId);
            sum += stored.amountMinor;
            worth += slow;
        }
        assertEquals(at, total.minor(), sum);
        assertEquals(at, isNew && isForeign ? rate : latest, data.latestRate("USD"));
        assertTotals(at, groupBefore - (isNew ? 0 : original.expense.mainMinor) + worth);

        assertTrue(at, data.undo(undo));
        if (isNew) assertTotals(at, groupBefore);
        else assertEquals(at, before, withoutTrash());
        assertTrue(Await.<Boolean>result(data.repository::emptyTrash));
        if (isNew) data.saveRate("USD", latest);
        else data.delete(id);
        assertTrue(Await.<Boolean>result(data.repository::emptyTrash));
    }

    /** As after the end of the process. */
    private static RowsDraft again(RowsDraft draft, PhotoStore photos) {
        RowsDraft again = new RowsDraft(photos, draft.toBundle(), draft.isSplit);
        again.setRates(draft.rates());
        return again;
    }

    /** All tables as if what is in the trash were not there. */
    private Map<String, List<String>> withoutTrash() {
        Map<String, List<String>> all = data.everything();
        for (Expense e : data.dao.allExpensesAndTrash()) {
            if (e.trashedAt != null) all.get("expenses").removeIf(row -> row.startsWith(e.id.toString()));
        }
        return all;
    }

    /** Everywhere that a total is made in its own way. */
    private void assertTotals(String at, long worth) {
        assertEquals(at, worth,
            Await.value(data.repository.getGroupSummary(data.food)).totalMinor);
        assertEquals(at, worth, Await.value(data.repository.getOverallTotal()).longValue());
        assertEquals(at, worth, Await.value(data.repository.search(
            new MutableLiveData<>(SearchFilter.ALL.withGroups(Collections.singleton(data.food))))).totalMinor);
        long spending = 0;
        for (Spending s : Await.value(data.dao.observeSpending())) spending += s.mainMinor;
        assertEquals(at, worth, spending);
        long sums = 0;
        for (CurrencySum s : Await.value(data.dao.observeCurrencySums(
            RowsData.DAY.minusYears(1), RowsData.DAY.plusYears(1)))) {
            sums += s.worthMinor;
        }
        assertEquals(at, worth, sums);
    }

    // Rows

    @Test
    public void rows_areSavedAsTheyAreTyped() {
        for (int seed = 0; seed < 100; seed++) rows(seed);
    }

    private void rows(int seed) {
        mRandom = new Random(seed);
        String at = "seed " + seed;
        PhotoStore photos = data.repository.photos();
        RowsDraft draft = new RowsDraft(photos, null);
        draft.setRates(data.database.currencyDao().rates());
        draft.start(RowsData.DAY);
        Map<UUID, Long> amounts = new HashMap<>();
        Map<UUID, String> rates = new HashMap<>();
        String latest = data.latestRate("USD");
        String latestAfter = latest;
        int count = 1 + mRandom.nextInt(mRandom.nextInt(4) == 0 ? 30 : 6);
        for (int i = 0; i < count; i++) {
            RowsDraft.Row row = draft.open();
            show(draft, row);
            if (mRandom.nextInt(3) == 0) {
                row.currency.choose(mRandom.nextBoolean() ? "USD" : "INR");
                show(draft, row);
            }
            Typed typed = amount();
            row.title = " Row " + i + " ";
            row.amount = typed.text;
            amounts.put(row.id, typed.minor());
            boolean isForeign = row.currency.currency(draft.rates()).equals("USD");
            if (isForeign && mRandom.nextInt(3) == 0) row.rate = RATES[mRandom.nextInt(RATES.length)];
            rates.put(row.id, isForeign ? row.rate : null);
            if (isForeign && row.currency.isRateByHand(row.rate)) latestAfter = row.rate;
            if (mRandom.nextInt(5) == 0) draft = again(draft, photos);
            if (i < count - 1) draft.add();
        }
        Map<String, List<String>> before = data.everything();
        assertTrue(at, draft.markIncomplete().isEmpty());
        RowsRequest request = draft.toRequest(data.food);
        RowsUndo undo = data.save(request);
        assertEquals(at, amounts.size(), data.dao.allExpenses().size());
        long worth = 0;
        for (Expense e : data.dao.allExpenses()) {
            assertEquals(at, amounts.get(e.id).longValue(), e.amountMinor);
            String rate = rates.get(e.id);
            assertEquals(at, rate, e.rate);
            assertEquals(at, rate == null ? e.amountMinor : worth(e.amountMinor, rate), e.mainMinor);
            assertEquals(at, e.title.trim(), e.title);
            worth += e.mainMinor;
        }
        assertEquals(at, latestAfter, data.latestRate("USD"));
        assertTotals(at, worth);
        Map<String, List<String>> saved = data.everything();
        data.save(request);
        assertEquals(at, saved, data.everything());
        assertTrue(at, data.undo(undo));
        data.saveRate("USD", latest);
        assertEquals(at, before, withoutTrash());
        assertTrue(Await.<Boolean>result(data.repository::emptyTrash));
    }

    /** What the field for the rate does when a row is opened or a currency is chosen. */
    private static void show(RowsDraft draft, RowsDraft.Row row) {
        String text = row.currency.fill(draft.rates(), row.rate);
        if (text != null) row.rate = text;
    }
}
