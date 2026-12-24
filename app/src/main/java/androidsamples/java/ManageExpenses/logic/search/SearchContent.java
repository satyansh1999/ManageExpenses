package androidsamples.java.ManageExpenses.logic.search;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.json.JSONTokener;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

import androidsamples.java.ManageExpenses.data.model.SavedSearch;
import androidsamples.java.ManageExpenses.logic.time.Period;

/**
 * What a {@link SavedSearch} searches for, as a text that later versions can read and extend: a JSON
 * object with one value for each part of the filter that is set.
 *
 * <p>Reading never fails. A part that cannot be understood finds nothing, as if what it names had been
 * deleted: leaving it out would show more than was asked for. The user can take it out like any other
 * part of the filter. Names that are unknown altogether are ignored.
 */
public final class SearchContent {
    // The database and backups contain these names and values: never change them.
    private static final String TEXT = "text";
    private static final String PERIOD = "period";
    private static final String FROM = "from";
    private static final String TO = "to";
    private static final String MIN = "min";
    private static final String MAX = "max";
    private static final String CURRENCY = "currency";
    public static final String CATEGORIES = "categories";
    public static final String TYPES = "types";
    public static final String GROUPS = "groups";
    private static final String CURRENCIES = "currencies";
    public static final String TAGS = "tags";
    private static final String TAG_MODE = "tagMode";
    private static final String ORDER = "order";
    /** "Not set" or "No tag" in a list of ids. */
    private static final String NONE = "none";
    private static final String ANY = "any";
    private static final String ALL = "all";

    /** In place of an id that cannot be read. Nothing has it, so it counts as deleted. */
    static final UUID DAMAGED_ID = new UUID(0, 1);
    /** In place of a text that cannot be read: the sign that Unicode has for that. */
    private static final String DAMAGED_TEXT = "\uFFFD";
    /** In place of a currency that cannot be read. It has no rate. */
    private static final String DAMAGED_CURRENCY = "?";
    /** In place of a date that cannot be read: a last day before the first one. */
    private static final LocalDate DAMAGED_FROM = LocalDate.ofEpochDay(1);
    private static final LocalDate DAMAGED_TO = LocalDate.ofEpochDay(0);

    @NonNull public final SearchFilter filter;
    @NonNull public final SortOrder order;
    /** Whether a part could not be read. */
    public final boolean isDamaged;

    private SearchContent(SearchFilter filter, SortOrder order, boolean isDamaged) {
        this.filter = filter;
        this.order = order;
        this.isDamaged = isDamaged;
    }

    /** What a search on the screen would be if it were saved. */
    @NonNull
    public static SearchContent of(@NonNull SearchFilter filter, @NonNull SortOrder order) {
        return new SearchContent(filter, order, false);
    }

    // Writing

    /** The same search always gives the same text. */
    @NonNull
    public static String write(@NonNull SearchFilter filter, @NonNull SortOrder order) {
        try {
            JSONObject json = new JSONObject();
            if (!filter.text().isEmpty()) json.put(TEXT, filter.text());
            if (filter.period() != null) json.put(PERIOD, filter.period().name());
            if (filter.fromDate() != null) json.put(FROM, filter.fromDate().toString());
            if (filter.toDate() != null) json.put(TO, filter.toDate().toString());
            if (filter.minAmount() != null) json.put(MIN, (long) filter.minAmount());
            if (filter.maxAmount() != null) json.put(MAX, (long) filter.maxAmount());
            if (filter.amountCurrency() != null) json.put(CURRENCY, filter.amountCurrency());
            putIds(json, CATEGORIES, filter.categoryIds());
            putIds(json, TYPES, filter.typeIds());
            putIds(json, GROUPS, filter.groupIds());
            putList(json, CURRENCIES, filter.currencies());
            putIds(json, TAGS, filter.tagIds());
            if (!filter.tagIds().isEmpty()) json.put(TAG_MODE, filter.needsAllTags() ? ALL : ANY);
            json.put(ORDER, order.name());
            return json.toString();
        } catch (JSONException e) { // only for numbers that are not finite
            throw new IllegalStateException(e);
        }
    }

    private static void putIds(JSONObject json, String name, Set<UUID> ids) throws JSONException {
        List<String> texts = new ArrayList<>();
        for (UUID id : ids) texts.add(id.equals(SearchFilter.NOT_SET) ? NONE : id.toString());
        putList(json, name, texts);
    }

    private static void putList(JSONObject json, String name, Collection<String> values)
        throws JSONException {
        if (!values.isEmpty()) json.put(name, new JSONArray(new TreeSet<>(values)));
    }

    // Reading

    @NonNull
    public static SearchContent read(@NonNull String content) {
        JSONObject json = parse(content);
        if (json == null) {
            return new SearchContent(
                SearchFilter.ALL.withGroups(Collections.singleton(DAMAGED_ID)),
                SortOrder.NEWEST_FIRST, true);
        }
        return new Reader(json).read();
    }

    @Nullable
    private static JSONObject parse(String content) {
        try {
            Object value = new JSONTokener(content).nextValue();
            return value instanceof JSONObject ? (JSONObject) value : null;
        } catch (JSONException | StackOverflowError e) { // the latter for thousands of brackets
            return null;
        }
    }

    private static final class Reader {
        private final JSONObject mJson;
        private boolean mIsDamaged;

        Reader(JSONObject json) {
            mJson = json;
        }

        SearchContent read() {
            SearchFilter filter = SearchFilter.ALL;
            if (mJson.has(TEXT)) filter = filter.withText(text(TEXT, DAMAGED_TEXT));
            filter = readDates(filter);
            filter = readAmounts(filter);
            filter = filter.withCategories(ids(CATEGORIES)).withTypes(ids(TYPES))
                .withGroups(ids(GROUPS)).withCurrencies(texts(CURRENCIES, DAMAGED_CURRENCY));
            filter = readTags(filter);
            SortOrder order = SortOrder.NEWEST_FIRST;
            if (mJson.has(ORDER)) {
                SortOrder known = constant(SortOrder.values(), ORDER);
                if (known != null) order = known;
            }
            return new SearchContent(filter, order, mIsDamaged);
        }

        private SearchFilter readDates(SearchFilter filter) {
            if (mJson.has(PERIOD)) {
                Period period = constant(Period.values(), PERIOD);
                return period == null ? filter.withDates(DAMAGED_FROM, DAMAGED_TO)
                    : filter.withPeriod(period);
            }
            try {
                return filter.withDates(date(FROM), date(TO));
            } catch (DateTimeException e) {
                mIsDamaged = true;
                return filter.withDates(DAMAGED_FROM, DAMAGED_TO);
            }
        }

        @Nullable
        private LocalDate date(String name) {
            return mJson.has(name) ? LocalDate.parse(text(name, "")) : null;
        }

        private SearchFilter readAmounts(SearchFilter filter) {
            if (!mJson.has(MIN) && !mJson.has(MAX)) return filter;
            String currency = mJson.has(CURRENCY) ? text(CURRENCY, DAMAGED_CURRENCY) : null;
            Long min = number(MIN);
            Long max = number(MAX);
            boolean isMissing = mJson.has(MIN) && min == null || mJson.has(MAX) && max == null;
            // Without a rate, nothing is found.
            return isMissing ? filter.withAmounts(min == null && max == null ? Long.valueOf(0) : min,
                max, DAMAGED_CURRENCY) : filter.withAmounts(min, max, currency);
        }

        /** @return null also if it is no whole number */
        @Nullable
        private Long number(String name) {
            if (!mJson.has(name)) return null;
            Object value = mJson.opt(name);
            if (value instanceof Integer || value instanceof Long) return ((Number) value).longValue();
            mIsDamaged = true;
            return null;
        }

        private SearchFilter readTags(SearchFilter filter) {
            Set<UUID> ids = ids(TAGS);
            if (ids.isEmpty() || !mJson.has(TAG_MODE)) return filter.withTags(ids, false);
            String mode = text(TAG_MODE, "");
            boolean isKnown = mode.equals(ANY) || mode.equals(ALL);
            if (!isKnown) {
                mIsDamaged = true;
                ids.add(DAMAGED_ID); // which no expense has, and all are needed
            }
            return filter.withTags(ids, !mode.equals(ANY));
        }

        private Set<UUID> ids(String name) {
            Set<UUID> ids = new LinkedHashSet<>();
            for (String text : texts(name, "")) {
                UUID id = text.equals(NONE) ? SearchFilter.NOT_SET : parseId(text);
                if (id == null) mIsDamaged = true;
                ids.add(id == null ? DAMAGED_ID : id);
            }
            return ids;
        }

        /** The texts of a list. A value of another kind is read as one that is damaged. */
        private Set<String> texts(String name, String ifDamaged) {
            Set<String> texts = new LinkedHashSet<>();
            if (!mJson.has(name)) return texts;
            JSONArray list = mJson.optJSONArray(name);
            if (list == null) {
                mIsDamaged = true;
                texts.add(ifDamaged);
                return texts;
            }
            for (int i = 0; i < list.length(); i++) {
                Object value = list.opt(i);
                if (!(value instanceof String)) mIsDamaged = true;
                texts.add(value instanceof String ? (String) value : ifDamaged);
            }
            return texts;
        }

        private String text(String name, String ifDamaged) {
            Object value = mJson.opt(name);
            if (value instanceof String) return (String) value;
            mIsDamaged = true;
            return ifDamaged;
        }

        /** @return null if there is none with this name, for example because a later version has it */
        @Nullable
        private <T extends Enum<T>> T constant(T[] values, String name) {
            String text = text(name, "");
            for (T value : values) if (value.name().equals(text)) return value;
            mIsDamaged = true;
            return null;
        }
    }

    @Nullable
    private static UUID parseId(String text) {
        try {
            UUID id = UUID.fromString(text);
            return id.toString().equalsIgnoreCase(text) ? id : null; // Java accepts shorter ones, too
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    // Changing ids

    /**
     * The same content with other ids, each of them once. Everything else stays as it is, also what
     * this version does not know. For a tag that becomes another one, and for a restore.
     *
     * @param list {@link #CATEGORIES}, {@link #TYPES}, {@link #GROUPS} or {@link #TAGS}
     * @param newIds the new id for each old one; those that are not in it stay
     * @return the same object if nothing changes
     */
    @NonNull
    public static String withIds(@NonNull String content, @NonNull String list,
                                 @NonNull Map<UUID, UUID> newIds) {
        JSONObject json = parse(content);
        JSONArray old = json == null ? null : json.optJSONArray(list);
        if (old == null) return content;
        boolean isChanged = false;
        Set<Object> values = new LinkedHashSet<>();
        for (int i = 0; i < old.length(); i++) {
            Object value = old.opt(i);
            UUID id = value instanceof String ? parseId((String) value) : null;
            UUID newId = id == null ? null : newIds.get(id);
            if (newId != null && !newId.equals(id)) {
                isChanged = true;
                value = newId.toString();
            }
            values.add(value);
        }
        if (!isChanged) return content;
        try {
            return json.put(list, new JSONArray(values)).toString();
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Whether they search for the same in the same order. */
    @Override
    public boolean equals(Object o) {
        return o instanceof SearchContent && filter.equals(((SearchContent) o).filter)
            && order == ((SearchContent) o).order;
    }

    @Override
    public int hashCode() {
        return Objects.hash(filter, order);
    }
}
