package androidsamples.java.ManageExpenses.testing;

import static org.junit.Assert.assertEquals;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.test.core.app.ApplicationProvider;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Random;
import java.util.UUID;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.database.ExpenseDao;
import androidsamples.java.ManageExpenses.data.database.ExpenseDatabase;
import androidsamples.java.ManageExpenses.data.model.Category;
import androidsamples.java.ManageExpenses.data.model.CurrencySum;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.ExpenseGroup;
import androidsamples.java.ManageExpenses.data.model.ExpenseItem;
import androidsamples.java.ManageExpenses.data.model.RecurringOccurrence;
import androidsamples.java.ManageExpenses.data.model.RecurringRule;
import androidsamples.java.ManageExpenses.logic.insights.CategoryChanges;
import androidsamples.java.ManageExpenses.logic.insights.CategoryShares;
import androidsamples.java.ManageExpenses.logic.insights.CategoryWeekdays;
import androidsamples.java.ManageExpenses.logic.insights.Comparison;
import androidsamples.java.ManageExpenses.logic.insights.CurrencyTotals;
import androidsamples.java.ManageExpenses.logic.insights.FixedSpending;
import androidsamples.java.ManageExpenses.logic.insights.InsightsChoice;
import androidsamples.java.ManageExpenses.logic.insights.InsightsData;
import androidsamples.java.ManageExpenses.logic.insights.InsightsLayout;
import androidsamples.java.ManageExpenses.logic.insights.InsightsSection;
import androidsamples.java.ManageExpenses.logic.insights.MonthEstimate;
import androidsamples.java.ManageExpenses.logic.insights.NoSpendDays;
import androidsamples.java.ManageExpenses.logic.insights.YearAgo;
import androidsamples.java.ManageExpenses.logic.money.Money;
import androidsamples.java.ManageExpenses.logic.money.Rates;
import androidsamples.java.ManageExpenses.logic.search.SearchFilter;
import androidsamples.java.ManageExpenses.ui.insights.cards.BiggestCard;
import androidsamples.java.ManageExpenses.ui.insights.cards.InsightsCards;

/** One set of expenses, in the database and in the slow calculation. */
public final class QaWorld {
    public static final InsightsSection[] SECTIONS = {InsightsSection.ESTIMATE, InsightsSection.YEAR_AGO,
        InsightsSection.SHARES, InsightsSection.CHANGES, InsightsSection.BIGGEST,
        InsightsSection.CATEGORY_WEEKDAYS, InsightsSection.NO_SPEND, InsightsSection.FIXED,
        InsightsSection.CURRENCIES};

    private ExpenseGroup mGroup;
    final Random random;
    public final QaSlowNumbers slow = new QaSlowNumbers();
    public final ExpenseDatabase database;
    public Rates rates = Rates.NEW_APP;

    public QaWorld(long seed) {
        this(seed, ExpenseDatabase.builder(ApplicationProvider.getApplicationContext(), null)
            .allowMainThreadQueries().build());
    }

    public QaWorld(long seed, ExpenseDatabase database) {
        this.database = database;
        random = new Random(seed);
    }

    boolean chance(int percent) {
        return random.nextInt(100) < percent;
    }

    public <T> T any(List<T> of) {
        return of.get(random.nextInt(of.size()));
    }

    UUID id() {
        return new UUID(random.nextLong(), random.nextLong());
    }

    public void fill() {
        slow.today = LocalDate.of(2023 + random.nextInt(6), 1 + random.nextInt(12), 1)
            .plusDays(random.nextInt(31));
        if (chance(10)) slow.today = any(Arrays.asList(LocalDate.of(2024, 2, 29),
            LocalDate.of(2025, 2, 28), LocalDate.of(2024, 2, 28), LocalDate.of(2025, 12, 31),
            LocalDate.of(2026, 1, 1), LocalDate.of(2025, 3, 1), LocalDate.of(2024, 3, 31)));
        fill(slow.today);
    }

    public void fill(LocalDate today) {
        slow.today = today;
        for (String[] each : new String[][] {{"USD", "84.5"}, {"JPY", "0.56"}, {"EUR", "91.237"},
            {"KWD", "275.333333"}}) {
            rates = rates.with(each[0], each[1]);
            slow.rates.put(each[0], each[1]);
        }
        database.runInTransaction(() -> {
            database.currencyDao().save(rates);
            addAll();
        });
    }

    private void addAll() {
        ExpenseDao dao = database.expenseDao();
        slow.categories = dao.allCategories();
        List<UUID> used = new ArrayList<>();
        int categories = 1 + random.nextInt(14);
        for (Category category : slow.categories) if (used.size() < categories) used.add(category.id);
        if (chance(80)) used.add(null);

        List<ExpenseGroup> groups = new ArrayList<>();
        LocalDateTime created = LocalDateTime.of(2020, 1, 1, 0, 0);
        groups.add(ExpenseGroup.custom(id(), "Home", created, null, null));
        groups.add(ExpenseGroup.custom(id(), "Trip", created, slow.today.minusYears(2),
            slow.today.minusYears(2).plusDays(9)));
        groups.add(ExpenseGroup.month(id(), "Month", created, YearMonth.from(slow.today).minusMonths(2)));
        groups.add(new ExpenseGroup(id(), "Gone", created, ExpenseGroup.Kind.CUSTOM, null, null, null,
            created));
        for (ExpenseGroup group : groups) dao.insertGroup(group);

        int back = any(Arrays.asList(3, 8, 20, 40, 75, 100, 200, 400, 800, 1500));
        int ahead = chance(50) ? 40 : 0;
        int count = 1 + random.nextInt(any(Arrays.asList(5, 40, 150)));
        boolean huge = chance(8);
        int unit = any(Arrays.asList(1, 100, 100, 5_000));
        int most = any(Arrays.asList(3, 50, 2_000));
        List<Expense> expenses = new ArrayList<>();
        List<RecurringOccurrence> records = new ArrayList<>();
        addRules(any(used), groups.get(0).id);
        for (int i = 0; i < count; i++) {
            LocalDate day = slow.today.plusDays(ahead - random.nextInt(back + ahead + 1));
            if (chance(10)) day = slow.today.minusDays(random.nextInt(3));
            if (chance(5)) day = YearMonth.from(day).atEndOfMonth();
            LocalDateTime date = day.atTime(any(Arrays.asList(0, 12, 23)), any(Arrays.asList(0, 59)),
                any(Arrays.asList(0, 59)));
            long amount = (long) unit * (1 + random.nextInt(most));
            if (huge && chance(30)) amount = Money.MAX_STORED_MINOR - random.nextInt(100);
            if (chance(12)) amount = -amount;
            if (chance(4)) amount = 0;
            String currency = chance(70) ? "INR" : any(Arrays.asList("USD", "JPY", "EUR", "KWD"));
            String rate = currency.equals("INR") ? null
                : chance(50) ? slow.rates.get(currency) : "" + (1 + random.nextInt(9_999)) / 100.0;
            // The slow way: amount times rate, rounded half away from zero.
            long worth = rate == null ? amount : BigDecimal.valueOf(amount).multiply(new BigDecimal(rate))
                .setScale(0, java.math.RoundingMode.HALF_UP).min(BigDecimal.valueOf(Money.MAX_STORED_MINOR))
                .max(BigDecimal.valueOf(-Money.MAX_STORED_MINOR)).longValueExact();
            ExpenseGroup group = chance(8) ? groups.get(3) : groups.get(random.nextInt(3));
            LocalDateTime trashed = chance(8) ? created : null;
            Expense expense = new Expense(id(), group.id, "x", date, amount, any(used), null, trashed,
                null, currency, rate, rate == null ? null : "INR", worth);
            try {
                assertEquals(worth, expense.settled(rates, null).mainMinor);
            } catch (Rates.MissingException e) {
                throw new AssertionError(e);
            }
            expenses.add(expense);
            QaSlowNumbers.Row row = new QaSlowNumbers.Row();
            row.id = expense.id;
            row.date = date;
            row.day = day;
            row.currency = currency;
            row.amount = amount;
            row.worth = worth;
            row.category = expense.categoryId;
            row.inTrash = trashed != null || group == groups.get(3);
            row.recurring = chance(25);
            slow.rows.add(row);
            // Added by a rule that is there, or by one that was deleted; possibly moved to another day.
            if (row.recurring) {
                UUID rule = !slow.rules.isEmpty() && chance(60) ? any(slow.rules).id : id();
                LocalDate of = chance(80) ? day : day.plusDays(random.nextInt(9) - 4);
                RecurringOccurrence record = new RecurringOccurrence(rule, of, expense.id);
                boolean twice = false;
                for (RecurringOccurrence other : records) {
                    twice |= other.ruleId.equals(rule) && other.day.equals(of);
                }
                if (twice) row.recurring = false;
                else records.add(record);
            }
        }
        // Days that were added already, but whose expense was deleted for good.
        for (RecurringRule rule : slow.rules) {
            if (!chance(40)) continue;
            LocalDate next = rule.nextDate(slow.today);
            if (next == null) continue;
            boolean twice = false;
            for (RecurringOccurrence other : records) {
                twice |= other.ruleId.equals(rule.id) && other.day.equals(next);
            }
            if (!twice) records.add(new RecurringOccurrence(rule.id, next, id()));
        }
        dao.insertExpenses(expenses);
        database.recurringDao().insertRules(slow.rules);
        database.recurringDao().insertOccurrences(records);
        slow.records.addAll(records);
    }

    private void addRules(UUID category, UUID group) {
        for (int i = random.nextInt(5); i > 0; i--) {
            LocalDate start = slow.today.plusDays(35 - random.nextInt(900));
            if (chance(35)) start = LocalDate.of(2023, 1 + 2 * random.nextInt(4), 31);
            if (chance(10)) start = LocalDate.of(2024, 2, 29);
            RecurringRule.Unit unit = any(Arrays.asList(RecurringRule.Unit.values()));
            LocalDate end = chance(30) ? slow.today.plusDays(random.nextInt(40) - 5) : null;
            if (end != null && end.isBefore(start)) end = start;
            LocalDate active = chance(30) ? slow.today.plusDays(random.nextInt(30) - 10) : start;
            long amount = 1 + random.nextInt(500_000);
            if (chance(10)) amount = -amount;
            // GBP has no rate.
            String currency = chance(60) ? "INR" : any(Arrays.asList("USD", "JPY", "KWD", "GBP"));
            slow.rules.add(new RecurringRule(id(), "Rule", amount, category, null, null,
                chance(50) ? group : null, unit, 1 + random.nextInt(3), start, end, active, chance(20),
                start.atStartOfDay(), currency));
        }
    }

    /** Chooses all times and switches, here and in the slow calculation. */
    public InsightsChoice choose() {
        slow.without = chance(50);
        LocalDate today = slow.today;
        YearMonth month = YearMonth.from(today);
        InsightsChoice.Days dates = days();
        InsightsChoice.Days gridDates = days();
        InsightsChoice.Span span = any(Arrays.asList(InsightsChoice.Span.values()));
        InsightsChoice.WeekSpan gridSpan = any(Arrays.asList(InsightsChoice.WeekSpan.values()));
        slow.until = month.atEndOfMonth();
        switch (span) {
            case SIX_MONTHS: slow.from = month.minusMonths(5).atDay(1); break;
            case TWELVE_MONTHS: slow.from = month.minusMonths(11).atDay(1); break;
            case THIS_YEAR: slow.from = LocalDate.of(today.getYear(), 1, 1); break;
            default:
                slow.from = dates.from;
                slow.until = dates.until;
        }
        slow.gridUntil = today;
        switch (gridSpan) {
            case FOUR_WEEKS: slow.gridFrom = today.minusDays(27); break;
            case THREE_MONTHS: slow.gridFrom = today.minusMonths(3).plusDays(1); break;
            case TWELVE_MONTHS: slow.gridFrom = today.minusMonths(12).plusDays(1); break;
            case THIS_YEAR: slow.gridFrom = LocalDate.of(today.getYear(), 1, 1); break;
            case ALL: slow.gridFrom = null; break;
            default:
                slow.gridFrom = gridDates.from;
                slow.gridUntil = gridDates.until;
        }
        return new InsightsChoice().with(choice -> {
            choice.span = span;
            choice.dates = dates;
            choice.gridSpan = gridSpan;
            choice.gridDates = gridDates;
            choice.biggestWithoutRecurring = slow.without;
            choice.gridWithoutRecurring = slow.without;
            choice.noSpendWithoutRecurring = slow.without;
        });
    }

    /** Often inside a month, sometimes in the future, sometimes more than 36 months. */
    private InsightsChoice.Days days() {
        LocalDate from = slow.today.plusDays(20 - random.nextInt(any(Arrays.asList(30, 100, 500, 1700))));
        LocalDate until = from.plusDays(random.nextInt(any(Arrays.asList(12, 60, 500, 1700))));
        return new InsightsChoice.Days(from, until);
    }

    /** For chosen examples, in place of {@link #fill}. */
    public void start(String today) {
        slow.today = LocalDate.parse(today);
        rates = rates.with("USD", "84.5");
        slow.rates.put("USD", "84.5");
        slow.categories = database.expenseDao().allCategories();
        mGroup = ExpenseGroup.custom(id(), "Home", LocalDateTime.of(2020, 1, 1, 0, 0), null, null);
        database.expenseDao().insertGroup(mGroup);
        time(slow.today.withDayOfMonth(1).minusMonths(5).toString(),
            YearMonth.from(slow.today).atEndOfMonth().toString());
    }

    /** The shared time, and that of the categories by weekday. */
    public void time(String from, String until) {
        slow.from = LocalDate.parse(from);
        slow.until = LocalDate.parse(until);
        slow.gridFrom = slow.from;
        slow.gridUntil = slow.until;
    }

    public Expense add(String date, double amount, String category, boolean recurring) {
        return add(date, amount, category, recurring, "INR", null);
    }

    /** @param category its name, or null for "Not set" */
    public Expense add(String date, double amount, String category, boolean recurring, String currency,
                       String rate) {
        QaSlowNumbers.Row row = new QaSlowNumbers.Row();
        for (Category each : slow.categories) if (each.name.equals(category)) row.category = each.id;
        row.id = id();
        row.day = LocalDate.parse(date);
        row.date = row.day.atTime(12, 0);
        row.currency = currency;
        row.amount = Math.round(amount * 100);
        row.worth = rate == null ? row.amount
            : QaSlowNumbers.rounded(BigDecimal.valueOf(row.amount).multiply(new BigDecimal(rate)));
        row.recurring = recurring;
        slow.rows.add(row);
        Expense expense = new Expense(row.id, mGroup.id, date, row.date, row.amount, row.category, null,
            null, null, currency, rate, rate == null ? null : "INR", row.worth);
        database.expenseDao().insertExpenses(Collections.singletonList(expense));
        if (recurring) record(id(), date, row.id);
        return expense;
    }

    public void record(UUID rule, String day, UUID expense) {
        RecurringOccurrence record = new RecurringOccurrence(rule, LocalDate.parse(day), expense);
        slow.records.add(record);
        database.recurringDao().insertOccurrences(Collections.singletonList(record));
    }

    public RecurringRule addRule(double amount, String currency, RecurringRule.Unit unit, String start,
                                 String end, boolean paused) {
        LocalDate first = LocalDate.parse(start);
        RecurringRule rule = new RecurringRule(id(), "Rule", Math.round(amount * 100), null, null, null,
            null, unit, 1, first, end == null ? null : LocalDate.parse(end), first, paused,
            first.atStartOfDay(), currency);
        slow.rules.add(rule);
        database.recurringDao().insertRule(rule);
        return rule;
    }

    /** What a section says for the chosen time, after checking that the slow calculation agrees. */
    public String text(InsightsSection section) {
        InsightsChoice choice = new InsightsChoice().with(c -> {
            c.span = InsightsChoice.Span.DATES;
            c.dates = new InsightsChoice.Days(slow.from, slow.until);
            c.gridSpan = InsightsChoice.WeekSpan.DATES;
            c.gridDates = new InsightsChoice.Days(slow.gridFrom, slow.gridUntil);
            c.biggestWithoutRecurring = slow.without;
            c.gridWithoutRecurring = slow.without;
            c.noSpendWithoutRecurring = slow.without;
        });
        String fast = fast(section, numbers(choice).get(Arrays.asList(SECTIONS).indexOf(section)));
        assertEquals(slow(section, slow), fast);
        return fast;
    }

    // What the app says, as the same text

    public static String fast(InsightsSection section, Object numbers) {
        StringBuilder text = new StringBuilder();
        switch (section) {
            case ESTIMATE: {
                MonthEstimate e = (MonthEstimate) numbers;
                text.append("spent ").append(e.spent).append(" entered ").append(e.entered).append(" due ")
                    .append(e.due).append(" left out ").append(e.leftOut);
                return e.hasEstimate ? text + " a day " + e.perDay + " days " + e.daysLeft + " pace " + e.pace
                    + " total " + e.total : text + " starts " + (e.startsOn == null ? "never" : e.startsOn);
            }
            case YEAR_AGO: {
                YearAgo y = (YearAgo) numbers;
                if (!y.hasComparison()) return "no comparison";
                text.append(y.isShortened ? "cut" : "all");
                for (int i = 0; i < y.months.size(); i++) {
                    text.append("\n").append(y.ownDays(i).from).append(" ").append(y.ownDays(i).until)
                        .append(" ").append(y.own[i]);
                    if (y.isCompared(i)) {
                        text.append(" against ").append(y.beforeDays(i).from).append(" ")
                            .append(y.beforeDays(i).until).append(" ").append(y.before[i]);
                    } else {
                        text.append(" no data");
                    }
                }
                return text + "\n" + y.ownTotal + " against " + y.beforeTotal;
            }
            case SHARES: {
                CategoryShares s = (CategoryShares) numbers;
                text.append("total ").append(s.total);
                for (Comparison.Part part : s.categories) {
                    text.append("\n").append(part.id).append(" ").append(part.total).append(" ")
                        .append(part.percents[0]);
                }
                return text.toString();
            }
            case CHANGES: {
                CategoryChanges c = (CategoryChanges) numbers;
                if (c.isTooShort()) return "too short " + c.month;
                return c.month + " from " + c.averagedFrom + "\nup" + lines(c.up) + "\ndown" + lines(c.down);
            }
            case BIGGEST: {
                BiggestCard.Biggest b = (BiggestCard.Biggest) numbers;
                if (b.expenses.isEmpty()) {
                    return b.nothing == R.string.insights_no_expenses ? "no expenses"
                        : b.nothing == R.string.insights_only_recurring ? "only recurring"
                            : "none above zero";
                }
                for (ExpenseItem item : b.expenses) {
                    text.append(item.expense.id).append(" ").append(item.expense.mainMinor).append("\n");
                }
                return text.toString();
            }
            case CATEGORY_WEEKDAYS: {
                CategoryWeekdays w = (CategoryWeekdays) numbers;
                if (w.state == CategoryWeekdays.State.HISTORY_TOO_SHORT) return "first too recent";
                if (w.state == CategoryWeekdays.State.TIME_TOO_SHORT) return "time too short";
                if (w.state != CategoryWeekdays.State.ROWS) {
                    return "no rows, expenses " + (w.state != CategoryWeekdays.State.NO_EXPENSES);
                }
                text.append(w.days.from).append(" ").append(w.days.until);
                for (CategoryWeekdays.Row row : w.rows) {
                    List<UUID> ids = new ArrayList<>();
                    for (UUID id : row.categories) ids.add(SearchFilter.NOT_SET.equals(id) ? null : id);
                    text.append("\n").append(ids).append(":");
                    for (DayOfWeek day : DayOfWeek.values()) {
                        text.append(" ").append(row.average(day)).append("(").append(row.level(day)).append(")");
                    }
                }
                return text.toString();
            }
            case NO_SPEND: {
                NoSpendDays n = (NoSpendDays) numbers;
                if (n.state != NoSpendDays.State.NUMBERS) {
                    return n.state == NoSpendDays.State.NO_EXPENSES ? "no expenses"
                        : n.state == NoSpendDays.State.TIME_TOO_SHORT ? "time too short" : "first too recent";
                }
                text.append(n.days.from).append(" ").append(n.days.until).append(": ").append(n.free)
                    .append(" of ").append(n.count).append(" ").append(n.percent).append("%");
                if (n.longest != null) {
                    text.append(" run ").append(n.longestLength()).append(" ").append(n.longest.from)
                        .append(" ").append(n.longest.until).append(n.isGoingOn ? " going on" : "");
                }
                return text.toString();
            }
            case FIXED: {
                FixedSpending f = (FixedSpending) numbers;
                if (!f.hasRecurring) return "no recurring, expenses " + f.hasExpenses;
                text.append("total ").append(f.all.total);
                for (int i = 0; i < f.time.months.size(); i++) {
                    text.append("\n").append(f.time.months.get(i)).append(" ").append(f.fixed[i]).append(" ")
                        .append(f.flexible[i]);
                    assertEquals(f.fixed[i] + f.flexible[i], f.all.amounts[i]);
                }
                return text.toString();
            }
            default: {
                CurrencyTotals c = (CurrencyTotals) numbers;
                if (c.currencies.isEmpty()) return "no expenses";
                if (c.isOnlyMain()) return "only " + c.main;
                text.append("total ").append(c.total);
                for (int i = 0; i < c.currencies.size(); i++) {
                    CurrencySum sum = c.currencies.get(i);
                    text.append("\n").append(sum.currency).append(" ").append(sum.sumMinor).append(" ")
                        .append(sum.worthMinor).append(" ").append(sum.expenseCount).append(" ")
                        .append(c.percents[i]);
                }
                return text.toString();
            }
        }
    }

    private static String lines(List<CategoryChanges.Line> lines) {
        StringBuilder text = new StringBuilder();
        for (CategoryChanges.Line line : lines) {
            Long percent = line.percent();
            text.append("\n").append(line.category.id).append(" ").append(line.change()).append(" ")
                .append(line.month).append(" ").append(line.average).append(" ")
                .append(percent == null ? "none" : percent).append(line.isNew() ? " new" : "")
                .append(line.isInMonth ? "" : " nothing");
        }
        return text.toString();
    }

    public static String slow(InsightsSection section, QaSlowNumbers slow) {
        switch (section) {
            case ESTIMATE: return slow.estimate();
            case YEAR_AGO: return slow.yearAgo();
            case SHARES: return slow.shares();
            case CHANGES: return slow.changes();
            case BIGGEST: return slow.biggest();
            case CATEGORY_WEEKDAYS: return slow.grid();
            case NO_SPEND: return slow.noSpend();
            case FIXED: return slow.fixed();
            default: return slow.currencies();
        }
    }

    /** What every section says at first, read and worked out anew. */
    public List<Object> numbers(InsightsChoice choice) {
        InsightsData data = new InsightsData(database.expenseDao(), database.recurringDao(),
            new MutableLiveData<>(rates), Runnable::run, new MutableLiveData<>(choice),
            new MutableLiveData<>(null), new MutableLiveData<>(slow.today),
            new MutableLiveData<>(InsightsLayout.DEFAULT),
            EnumSet.of(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY));
        Object[] numbers = new Object[SECTIONS.length];
        List<Runnable> stop = new ArrayList<>();
        for (int i = 0; i < SECTIONS.length; i++) {
            int index = i;
            @SuppressWarnings("unchecked") LiveData<Object> section =
                (LiveData<Object>) InsightsCards.load(SECTIONS[i], data);
            androidx.lifecycle.Observer<Object> observer = value -> numbers[index] = value;
            section.observeForever(observer);
            stop.add(() -> section.removeObserver(observer));
        }
        Screens.waitUntil(() -> !Arrays.asList(numbers).contains(null));
        for (Runnable each : stop) each.run();
        return Arrays.asList(numbers);
    }
}
