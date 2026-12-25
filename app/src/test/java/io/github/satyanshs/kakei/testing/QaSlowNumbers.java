package io.github.satyanshs.kakei.testing;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.TreeMap;
import java.util.UUID;

import io.github.satyanshs.kakei.data.model.Category;
import io.github.satyanshs.kakei.data.model.RecurringOccurrence;
import io.github.satyanshs.kakei.data.model.RecurringRule;
import io.github.satyanshs.kakei.logic.insights.QaRandomNumbersTest;

/**
 * The numbers of the nine sections of v11 once more, straight from the product specification: slow
 * and simple, without any calculation of the app. {@link QaRandomNumbersTest} compares both. Each
 * section is a text, so that a difference can be read.
 */
public final class QaSlowNumbers {
    /** An expense, with all that decides whether and where it counts. */
    public static final class Row {
        public UUID id;
        public LocalDate day;
        public java.time.LocalDateTime date;
        public String currency;
        public long amount;
        public long worth;
        @Nullable public UUID category;
        public boolean recurring;
        /** By itself or with its group. */
        public boolean inTrash;
    }

    public final List<Row> rows = new ArrayList<>();
    public final List<RecurringRule> rules = new ArrayList<>();
    final List<RecurringOccurrence> records = new ArrayList<>();
    /** What one unit is worth now. */
    public final TreeMap<String, String> rates = new TreeMap<>();
    public String main = "INR";
    /** In the order of the user. */
    public List<Category> categories = new ArrayList<>();
    public LocalDate today;
    public LocalDate from;
    public LocalDate until;
    /** Chosen for Categories by weekday; null for all time. */
    @Nullable public LocalDate gridFrom;
    public LocalDate gridUntil;
    public boolean without;

    private List<Row> active() {
        List<Row> active = new ArrayList<>();
        for (Row row : rows) if (!row.inTrash) active.add(row);
        return active;
    }

    private static boolean within(LocalDate day, LocalDate a, LocalDate b) {
        return !day.isBefore(a) && !day.isAfter(b);
    }

    private long sum(LocalDate a, LocalDate b) {
        long sum = 0;
        for (Row row : active()) if (within(row.day, a, b)) sum += row.worth;
        return sum;
    }

    @Nullable
    public LocalDate first() {
        LocalDate first = null;
        for (Row row : active()) if (first == null || row.day.isBefore(first)) first = row.day;
        return first;
    }

    static long rounded(BigDecimal value) {
        return value.setScale(0, RoundingMode.HALF_UP).longValueExact();
    }

    private static BigDecimal divided(long sum, long by) {
        return BigDecimal.valueOf(sum).divide(BigDecimal.valueOf(by), 30, RoundingMode.HALF_UP);
    }

    /** Largest remainders; the earlier line first. */
    static int[] shares(long... amounts) {
        BigInteger all = BigInteger.ZERO;
        for (long a : amounts) if (a > 0) all = all.add(BigInteger.valueOf(a));
        int[] shares = new int[amounts.length];
        if (all.signum() == 0) return shares;
        BigInteger[] rest = new BigInteger[amounts.length];
        int given = 0;
        for (int i = 0; i < amounts.length; i++) {
            BigInteger hundred = BigInteger.valueOf(Math.max(0, amounts[i])).multiply(BigInteger.valueOf(100));
            shares[i] = hundred.divide(all).intValue();
            rest[i] = hundred.mod(all);
            given += shares[i];
        }
        for (; given < 100; given++) {
            int best = 0;
            for (int i = 1; i < rest.length; i++) if (rest[i].compareTo(rest[best]) > 0) best = i;
            shares[best]++;
            rest[best] = BigInteger.valueOf(-1);
        }
        return shares;
    }

    /** The chosen time after the cut to 36 months. */
    LocalDate cutFrom() {
        LocalDate latest = YearMonth.from(until).minusMonths(35).atDay(1);
        return from.isBefore(latest) ? latest : from;
    }

    private List<Row> inTime() {
        List<Row> in = new ArrayList<>();
        for (Row row : active()) if (within(row.day, cutFrom(), until)) in.add(row);
        return in;
    }

    // 2.1

    @NonNull
    public String estimate() {
        LocalDate one = today.withDayOfMonth(1);
        LocalDate end = YearMonth.from(today).atEndOfMonth();
        long spent = sum(one, today);
        long entered = today.equals(end) ? 0 : sum(today.plusDays(1), end);
        long due = 0;
        int leftOut = 0;
        for (RecurringRule rule : rules) {
            if (rule.paused) continue;
            int times = 0;
            for (LocalDate day = today.plusDays(1); !day.isAfter(end); day = day.plusDays(1)) {
                if (!comesOn(rule, day)) continue;
                boolean recorded = false;
                for (RecurringOccurrence record : records) {
                    recorded |= record.ruleId.equals(rule.id) && record.day.equals(day);
                }
                if (!recorded) times++;
            }
            String rate = rule.currency.equals(main) ? "1" : rates.get(rule.currency);
            if (rate == null) {
                if (times > 0) leftOut++;
            } else {
                due += times * rounded(BigDecimal.valueOf(rule.amountMinor).multiply(new BigDecimal(rate)));
            }
        }
        LocalDate first = first();
        LocalDate start = first.isAfter(one) ? first : one;
        int d = 0;
        long f = 0;
        long most = Long.MIN_VALUE;
        for (LocalDate day = start; !day.isAfter(today); day = day.plusDays(1)) {
            d++;
            long onDay = 0;
            for (Row row : active()) if (row.day.equals(day) && !row.recurring) onDay += row.worth;
            f += onDay;
            most = Math.max(most, onDay);
        }
        String text = "spent " + spent + " entered " + entered + " due " + due + " left out " + leftOut;
        if (d < 5) {
            LocalDate starts = start.plusDays(4);
            return text + " starts " + (starts.isAfter(end) ? "never" : starts);
        }
        f = Math.max(0, f - most);
        int r = end.getDayOfMonth() - today.getDayOfMonth();
        long pace = rounded(BigDecimal.valueOf(f).multiply(BigDecimal.valueOf(r))
            .divide(BigDecimal.valueOf(d - 1), 30, RoundingMode.HALF_UP));
        return text + " a day " + rounded(divided(f, d - 1)) + " days " + r + " pace " + pace
            + " total " + (spent + entered + due + pace);
    }

    private static boolean comesOn(RecurringRule rule, LocalDate day) {
        if (day.isBefore(rule.activeFrom) || rule.endDate != null && day.isAfter(rule.endDate)) return false;
        for (long n = 0; ; n += rule.every) {
            LocalDate date;
            switch (rule.unit) {
                case DAY: date = rule.startDate.plusDays(n); break;
                case WEEK: date = rule.startDate.plusDays(7 * n); break;
                case MONTH: date = rule.startDate.plusMonths(n); break;
                default: date = rule.startDate.plusYears(n);
            }
            if (date.equals(day)) return true;
            if (date.isAfter(day)) return false;
        }
    }

    // 2.2

    @NonNull
    String yearAgo() {
        YearMonth now = YearMonth.from(today);
        YearMonth firstMonth = YearMonth.from(first());
        List<YearMonth> months = new ArrayList<>();
        int past = 0;
        for (YearMonth m = YearMonth.from(cutFrom()); !m.isAfter(YearMonth.from(until)); m = m.plusMonths(1)) {
            if (!m.isAfter(now)) past++;
            // Nothing of the current month may be over yet.
            if (!m.isAfter(now) && !later(m.atDay(1), cutFrom()).isAfter(today)) months.add(m);
        }
        boolean cut = past > 12;
        while (months.size() > 12) months.remove(0);
        months.removeIf(m -> m.isBefore(firstMonth));
        StringBuilder text = new StringBuilder(cut ? "cut" : "all");
        long own = 0;
        long before = 0;
        boolean any = false;
        for (YearMonth m : months) {
            LocalDate a = later(m.atDay(1), cutFrom());
            LocalDate b = earlier(m.atEndOfMonth(), earlier(until, today));
            long amount = sum(a, b);
            text.append("\n").append(a).append(" ").append(b).append(" ").append(amount);
            YearMonth old = m.minusYears(1);
            if (old.isBefore(firstMonth)) {
                text.append(" no data");
                continue;
            }
            LocalDate oldA = old.atDay(Math.min(a.getDayOfMonth(), old.lengthOfMonth()));
            LocalDate oldB = b.equals(m.atEndOfMonth()) ? old.atEndOfMonth()
                : old.atDay(Math.min(b.getDayOfMonth(), old.lengthOfMonth()));
            long oldAmount = sum(oldA, oldB);
            text.append(" against ").append(oldA).append(" ").append(oldB).append(" ").append(oldAmount);
            own += amount;
            before += oldAmount;
            any = true;
        }
        return any ? text + "\n" + own + " against " + before : "no comparison";
    }

    private static LocalDate later(LocalDate a, LocalDate b) {
        return a.isAfter(b) ? a : b;
    }

    private static LocalDate earlier(LocalDate a, LocalDate b) {
        return a.isBefore(b) ? a : b;
    }

    // 2.3

    /** An amount for each category that has an expense, in the order of the user, "Not set" last. */
    private List<Object[]> byCategory(List<Row> counted) {
        List<UUID> ids = new ArrayList<>();
        for (Category category : categories) ids.add(category.id);
        ids.add(null);
        List<Object[]> amounts = new ArrayList<>();
        for (UUID id : ids) {
            long sum = 0;
            int count = 0;
            for (Row row : counted) {
                if (!Objects.equals(row.category, id)) continue;
                sum += row.worth;
                count++;
            }
            if (count > 0) amounts.add(new Object[] {id, sum});
        }
        // Largest first; equal ones stay in the order of the user.
        for (int i = 0; i < amounts.size(); i++) {
            for (int j = 0; j + 1 < amounts.size(); j++) {
                Object[] a = amounts.get(j);
                Object[] b = amounts.get(j + 1);
                if (b[0] != null && (Long) a[1] < (Long) b[1]) Collections.swap(amounts, j, j + 1);
            }
        }
        return amounts;
    }

    @NonNull
    String shares() {
        List<Object[]> lines = byCategory(inTime());
        long[] amounts = new long[lines.size()];
        for (int i = 0; i < amounts.length; i++) amounts[i] = (Long) lines.get(i)[1];
        int[] percents = shares(amounts);
        long total = 0;
        for (Row row : inTime()) total += row.worth;
        StringBuilder text = new StringBuilder("total " + total);
        for (int i = 0; i < amounts.length; i++) {
            text.append("\n").append(lines.get(i)[0]).append(" ").append(amounts[i]).append(" ")
                .append(percents[i]);
        }
        return text.toString();
    }

    // 2.4

    @NonNull
    String changes() {
        YearMonth month = YearMonth.from(today).minusMonths(1);
        YearMonth start = month.minusMonths(6);
        YearMonth firstMonth = YearMonth.from(first());
        if (firstMonth.isAfter(start)) start = firstMonth;
        int count = 0;
        for (YearMonth m = start; m.isBefore(month); m = m.plusMonths(1)) count++;
        if (count < 2) return "too short " + month;
        List<UUID> ids = new ArrayList<>();
        for (Category category : categories) ids.add(category.id);
        ids.add(null);
        List<Change> all = new ArrayList<>();
        for (UUID id : ids) {
            long before = 0;
            Change change = new Change();
            change.id = id;
            for (Category category : categories) if (category.id.equals(id)) change.name = category.name;
            for (Row row : active()) {
                if (!Objects.equals(row.category, id)) continue;
                YearMonth m = YearMonth.from(row.day);
                if (m.equals(month)) {
                    change.month += row.worth;
                    change.has = true;
                }
                if (!m.isBefore(start) && m.isBefore(month)) before += row.worth;
            }
            change.average = rounded(divided(before, count));
            all.add(change);
        }
        return month + " from " + start + "\nup" + three(all, 1) + "\ndown" + three(all, -1);
    }

    private static final class Change {
        UUID id;
        /** "Not set" comes after all names. */
        String name = "\uffff";
        long month;
        long average;
        boolean has;

        long by() {
            return month - average;
        }
    }

    private static String three(List<Change> all, int sign) {
        List<Change> left = new ArrayList<>();
        for (Change change : all) if (Long.signum(change.by()) == sign) left.add(change);
        StringBuilder text = new StringBuilder();
        for (int n = 0; n < 3 && !left.isEmpty(); n++) {
            Change best = left.get(0);
            for (Change c : left) {
                long more = sign * c.by() - sign * best.by();
                if (more > 0 || more == 0 && (c.month > best.month
                    || c.month == best.month && c.name.compareToIgnoreCase(best.name) < 0)) best = c;
            }
            left.remove(best);
            String percent = best.average <= 0 || best.month < 0 ? "none" : ""
                + rounded(BigDecimal.valueOf(best.by()).multiply(BigDecimal.valueOf(100))
                    .divide(BigDecimal.valueOf(best.average), 30, RoundingMode.HALF_UP));
            text.append("\n").append(best.id).append(" ").append(best.by()).append(" ").append(best.month)
                .append(" ").append(best.average).append(" ").append(percent)
                .append(best.average == 0 && best.month > 0 ? " new" : "").append(best.has ? "" : " nothing");
        }
        return text.toString();
    }

    // 2.5

    @NonNull
    String biggest() {
        List<Row> left = new ArrayList<>();
        boolean aboveZero = false;
        for (Row row : inTime()) {
            if (row.worth > 0) aboveZero = true;
            if (row.worth > 0 && !(without && row.recurring)) left.add(row);
        }
        if (left.isEmpty()) {
            return inTime().isEmpty() ? "no expenses" : aboveZero ? "only recurring" : "none above zero";
        }
        StringBuilder text = new StringBuilder();
        for (int n = 0; n < 10 && !left.isEmpty(); n++) {
            Row best = left.get(0);
            for (Row row : left) {
                int by = Long.compare(row.worth, best.worth);
                if (by == 0) by = row.date.compareTo(best.date);
                if (by == 0) by = best.id.toString().compareTo(row.id.toString());
                if (by > 0) best = row;
            }
            left.remove(best);
            text.append(best.id).append(" ").append(best.worth).append("\n");
        }
        return text.toString();
    }

    // 2.6

    @NonNull
    public String grid() {
        LocalDate a = gridFrom == null ? first() : later(gridFrom, first());
        LocalDate b = earlier(gridUntil, today);
        if (a.plusDays(6).isAfter(b)) {
            if (first().plusDays(6).isAfter(today)) return "first too recent";
            for (Row row : active()) if (within(row.day, gridFrom, gridUntil)) return "time too short";
            return "no rows, expenses false";
        }
        long[] counts = new long[7];
        for (LocalDate day = a; !day.isAfter(b); day = day.plusDays(1)) counts[day.getDayOfWeek().ordinal()]++;
        List<Row> all = new ArrayList<>();
        List<Row> counted = new ArrayList<>();
        for (Row row : active()) {
            if (!within(row.day, a, b)) continue;
            all.add(row);
            if (!(without && row.recurring)) counted.add(row);
        }
        List<Object[]> lines = byCategory(counted);
        lines.removeIf(line -> (Long) line[1] <= 0);
        if (lines.isEmpty()) return "no rows, expenses " + !all.isEmpty();
        StringBuilder text = new StringBuilder(a + " " + b);
        int own = lines.size() > 8 ? 7 : lines.size();
        for (int i = 0; i < own; i++) {
            text.append(gridRow(counted, counts, Collections.singletonList((UUID) lines.get(i)[0])));
        }
        if (own < lines.size()) {
            List<UUID> others = new ArrayList<>();
            for (Object[] line : lines.subList(own, lines.size())) others.add((UUID) line[0]);
            text.append(gridRow(counted, counts, others));
        }
        return text.toString();
    }

    private static String gridRow(List<Row> counted, long[] counts, List<UUID> ids) {
        BigDecimal[] cells = new BigDecimal[7];
        BigDecimal largest = BigDecimal.ZERO;
        for (DayOfWeek day : DayOfWeek.values()) {
            long sum = 0;
            for (Row row : counted) {
                if (ids.contains(row.category) && row.day.getDayOfWeek() == day) sum += row.worth;
            }
            // As it is shown, so that 0.00 has no shade.
            cells[day.ordinal()] = BigDecimal.valueOf(rounded(divided(sum, counts[day.ordinal()])));
            largest = largest.max(cells[day.ordinal()]);
        }
        StringBuilder text = new StringBuilder("\n" + ids + ":");
        for (BigDecimal cell : cells) {
            int shade = cell.signum() <= 0 ? 0 : cell.multiply(BigDecimal.valueOf(5))
                .divide(largest, 20, RoundingMode.HALF_UP).setScale(0, RoundingMode.CEILING).intValue();
            text.append(" ").append(rounded(cell)).append("(").append(shade).append(")");
        }
        return text.toString();
    }

    // 2.7

    @NonNull
    String noSpend() {
        LocalDate a = later(cutFrom(), first());
        LocalDate b = earlier(until, today.minusDays(1));
        if (cutFrom().plusDays(6).isAfter(b)) return "time too short";
        if (inTime().isEmpty()) return "no expenses"; // INS-7
        if (a.plusDays(6).isAfter(b)) {
            return first().plusDays(6).isAfter(today.minusDays(1)) ? "first too recent" : "time too short";
        }
        int count = 0;
        int free = 0;
        int run = 0;
        int longest = 0;
        LocalDate runEnd = null;
        for (LocalDate day = a; !day.isAfter(b); day = day.plusDays(1)) {
            boolean spent = false;
            for (Row row : active()) {
                spent |= row.day.equals(day) && row.worth > 0 && !(without && row.recurring);
            }
            count++;
            run = spent ? 0 : run + 1;
            if (!spent) free++;
            if (run > 0 && run >= longest) {
                longest = run;
                runEnd = day;
            }
        }
        return a + " " + b + ": " + free + " of " + count + " " + shares(free, count - free)[0] + "%"
            + (longest == 0 ? "" : " run " + longest + " " + runEnd.minusDays(longest - 1) + " " + runEnd
                + (runEnd.equals(today.minusDays(1)) ? " going on" : ""));
    }

    // 2.8

    @NonNull
    String fixed() {
        boolean any = false;
        StringBuilder text = new StringBuilder();
        long total = 0;
        for (YearMonth m = YearMonth.from(cutFrom()); !m.isAfter(YearMonth.from(until)); m = m.plusMonths(1)) {
            long fixed = 0;
            long flexible = 0;
            for (Row row : inTime()) {
                if (!YearMonth.from(row.day).equals(m)) continue;
                if (isFixed(row)) fixed += row.worth;
                else flexible += row.worth;
                any |= isFixed(row);
            }
            total += fixed + flexible;
            text.append("\n").append(m).append(" ").append(fixed).append(" ").append(flexible);
        }
        return any ? "total " + total + text : "no recurring, expenses " + !inTime().isEmpty();
    }

    private boolean isFixed(Row row) {
        if (row.recurring) return true;
        for (Category c : categories) if (c.id.equals(row.category)) return !c.flexible;
        return false;
    }

    // 2.9

    @NonNull
    String currencies() {
        TreeMap<String, long[]> sums = new TreeMap<>();
        long total = 0;
        for (Row row : inTime()) {
            long[] sum = sums.computeIfAbsent(row.currency, code -> new long[3]);
            sum[0] += row.amount;
            sum[1] += row.worth;
            sum[2]++;
            total += row.worth;
        }
        if (sums.isEmpty()) return "no expenses";
        if (sums.size() == 1 && sums.containsKey(main)) return "only " + main;
        List<String> codes = new ArrayList<>(sums.keySet());
        Collections.sort(codes, (x, y) -> Long.compare(sums.get(y)[1], sums.get(x)[1]));
        long[] worth = new long[codes.size()];
        for (int i = 0; i < worth.length; i++) worth[i] = sums.get(codes.get(i))[1];
        int[] percents = shares(worth);
        StringBuilder text = new StringBuilder("total " + total);
        for (int i = 0; i < worth.length; i++) {
            long[] sum = sums.get(codes.get(i));
            text.append("\n").append(codes.get(i)).append(" ").append(sum[0]).append(" ").append(sum[1])
                .append(" ").append(sum[2]).append(" ").append(percents[i]);
        }
        return text.toString();
    }
}
