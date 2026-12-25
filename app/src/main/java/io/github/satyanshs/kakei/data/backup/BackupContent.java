package io.github.satyanshs.kakei.data.backup;

import android.util.JsonReader;
import android.util.JsonToken;
import android.util.JsonWriter;
import android.util.MalformedJsonException;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.io.BufferedWriter;
import java.io.EOFException;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.zip.Deflater;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import io.github.satyanshs.kakei.data.database.BuiltInLabels;
import io.github.satyanshs.kakei.data.database.Converters;
import io.github.satyanshs.kakei.data.model.Category;
import io.github.satyanshs.kakei.data.model.CurrencyRate;
import io.github.satyanshs.kakei.data.model.Expense;
import io.github.satyanshs.kakei.data.model.ExpenseGroup;
import io.github.satyanshs.kakei.data.model.ExpensePhoto;
import io.github.satyanshs.kakei.data.model.ExpenseTag;
import io.github.satyanshs.kakei.data.model.RecurringOccurrence;
import io.github.satyanshs.kakei.data.model.RecurringRule;
import io.github.satyanshs.kakei.data.model.RuleTag;
import io.github.satyanshs.kakei.data.model.SavedSearch;
import io.github.satyanshs.kakei.data.model.SpendType;
import io.github.satyanshs.kakei.data.model.Tag;
import io.github.satyanshs.kakei.logic.money.Money;
import io.github.satyanshs.kakei.logic.money.Rates;

/**
 * What is inside an encrypted backup: a ZIP stream with {@code data.json}, which must come first, and
 * one file for each photo. docs/DATA_FORMAT.md describes it. Photos are copied piece by piece and are
 * never in memory as a whole.
 *
 * <p>The names in the JSON do not follow the names of the tables, so that a new version of the
 * database can still read old backups. Unknown names are skipped. Raise {@link #FORMAT} only if an
 * older app would lose something important without noticing. Format 2 (v8) has currencies, which v7
 * would take for rupees; a backup with rupees only is still written as format 1. The link between the
 * parts of a split (v12) did not raise it: an older app loses only the link, and no amount. Neither did
 * tags and saved searches (v13), in lists of their own. They must not be lists inside an expense:
 * {@link #readRows} skips those.
 */
public final class BackupContent {
    static final int FORMAT = 2;
    public static final String DATA_FILE = "data.json";
    private static final String PHOTO_PREFIX = "photos/";
    private static final String PHOTO_SUFFIX = ".jpg";

    /** All rows, with the trash, and the settings. */
    static final class Data {
        final List<SpendType> types = new ArrayList<>();
        final List<Category> categories = new ArrayList<>();
        final List<ExpenseGroup> groups = new ArrayList<>();
        final List<Expense> expenses = new ArrayList<>();
        final List<ExpensePhoto> photos = new ArrayList<>();
        final List<RecurringRule> rules = new ArrayList<>();
        final List<RecurringOccurrence> occurrences = new ArrayList<>();
        final List<Tag> tags = new ArrayList<>();
        final List<ExpenseTag> expenseTags = new ArrayList<>();
        final List<RuleTag> ruleTags = new ArrayList<>();
        /** In the order of the list. If they come from a file, their positions say no more than that. */
        final List<SavedSearch> searches = new ArrayList<>();
        @NonNull Rates rates = Rates.NEW_APP;
        /** See {@link SettingsBackup}. Not checked if it comes from a file. */
        @NonNull Map<String, Object> settings = Collections.emptyMap();

        /** Whether an app from before v8 would understand every amount. */
        private boolean hasOnlyRupees() {
            if (!rates.main.equals(Rates.RUPEE)) return false;
            for (Expense e : expenses) if (!e.currency.equals(Rates.RUPEE)) return false;
            for (RecurringRule r : rules) if (!r.currency.equals(Rates.RUPEE)) return false;
            return true;
        }
    }

    /** Says where the photos of the app are. */
    interface PhotoFiles {
        @NonNull
        File file(@NonNull UUID id);
    }

    private BackupContent() {}

    // Writing

    /**
     * Writes the content. The caller closes the stream.
     *
     * @return the number of photos whose file is missing
     */
    static int write(@NonNull OutputStream out, @NonNull Data data, @NonNull PhotoFiles files,
                     @NonNull LocalDateTime now) throws IOException {
        ZipOutputStream zip = new ZipOutputStream(out);
        zip.putNextEntry(new ZipEntry(DATA_FILE));
        writeData(zip, data, now);
        zip.closeEntry();

        zip.setLevel(Deflater.NO_COMPRESSION); // a JPEG cannot be made any smaller
        int missing = 0;
        for (ExpensePhoto photo : data.photos) {
            try (InputStream in = new FileInputStream(files.file(photo.id))) {
                zip.putNextEntry(new ZipEntry(PHOTO_PREFIX + photo.id + PHOTO_SUFFIX));
                copy(in, zip);
                zip.closeEntry();
            } catch (FileNotFoundException e) {
                missing++; // also if the user deletes it at this moment
            }
        }
        zip.finish();
        return missing;
    }

    private static void copy(InputStream in, OutputStream out) throws IOException {
        byte[] buffer = new byte[64 * 1024];
        for (int n; (n = in.read(buffer)) != -1; ) out.write(buffer, 0, n);
    }

    private static void writeData(OutputStream out, Data data, LocalDateTime now)
        throws IOException {
        JsonWriter json = new JsonWriter(
            new BufferedWriter(new OutputStreamWriter(out, StandardCharsets.UTF_8)));
        json.beginObject();
        json.name("format").value(data.hasOnlyRupees() ? 1 : FORMAT);
        put(json, "created", Converters.fromDateTime(now));

        json.name("currencies").beginArray();
        for (CurrencyRate c : data.rates.toRows()) {
            json.beginObject();
            put(json, "code", c.code);
            put(json, "rate", c.rate);
            json.name("main").value(c.isMain);
            json.endObject();
        }
        json.endArray();

        json.name("types").beginArray();
        for (SpendType t : data.types) {
            json.beginObject();
            put(json, "id", t.id);
            put(json, "name", t.name);
            put(json, "colour", t.colour);
            json.name("position").value(t.position);
            json.endObject();
        }
        json.endArray();

        json.name("categories").beginArray();
        for (Category c : data.categories) {
            json.beginObject();
            put(json, "id", c.id);
            put(json, "name", c.name);
            put(json, "icon", c.icon);
            put(json, "colour", c.colour);
            put(json, "usualType", c.usualTypeId);
            json.name("position").value(c.position);
            json.name("flexible").value(c.flexible);
            json.endObject();
        }
        json.endArray();

        json.name("groups").beginArray();
        for (ExpenseGroup g : data.groups) {
            json.beginObject();
            put(json, "id", g.id);
            put(json, "name", g.name);
            put(json, "created", Converters.fromDateTime(g.createdAt));
            put(json, "kind", g.kind.name());
            put(json, "month", g.month);
            put(json, "from", g.startDate);
            put(json, "to", g.endDate);
            put(json, "trashed", Converters.fromDateTime(g.trashedAt));
            json.endObject();
        }
        json.endArray();

        json.name("expenses").beginArray();
        for (Expense e : data.expenses) {
            json.beginObject();
            put(json, "id", e.id);
            put(json, "group", e.groupId);
            put(json, "title", e.title);
            put(json, "date", Converters.fromDateTime(e.date));
            json.name("amount").value(e.amountMinor);
            put(json, "currency", e.currency);
            put(json, "rate", e.rate);
            put(json, "rateCurrency", e.rateCurrency);
            json.name("worth").value(e.mainMinor);
            put(json, "category", e.categoryId);
            put(json, "type", e.typeId);
            put(json, "note", e.note);
            put(json, "trashed", Converters.fromDateTime(e.trashedAt));
            if (e.flexible != null) json.name("flexible").value(e.flexible);
            if (e.splitId != null) put(json, "split", SplitLink.write(e.splitId));
            json.endObject();
        }
        json.endArray();

        json.name("photos").beginArray();
        for (ExpensePhoto p : data.photos) {
            json.beginObject();
            put(json, "id", p.id);
            put(json, "expense", p.expenseId);
            json.name("position").value(p.position);
            json.endObject();
        }
        json.endArray();

        json.name("rules").beginArray();
        for (RecurringRule r : data.rules) {
            json.beginObject();
            put(json, "id", r.id);
            put(json, "title", r.title);
            json.name("amount").value(r.amountMinor);
            put(json, "currency", r.currency);
            put(json, "category", r.categoryId);
            put(json, "type", r.typeId);
            put(json, "note", r.note);
            put(json, "group", r.groupId);
            put(json, "unit", r.unit.name());
            json.name("every").value(r.every);
            put(json, "start", r.startDate);
            put(json, "end", r.endDate);
            put(json, "activeFrom", r.activeFrom);
            json.name("paused").value(r.paused);
            put(json, "created", Converters.fromDateTime(r.createdAt));
            json.endObject();
        }
        json.endArray();

        json.name("occurrences").beginArray();
        for (RecurringOccurrence o : data.occurrences) {
            json.beginObject();
            put(json, "rule", o.ruleId);
            put(json, "day", o.day);
            put(json, "expense", o.expenseId);
            json.endObject();
        }
        json.endArray();

        json.name("tags").beginArray();
        for (Tag t : data.tags) {
            json.beginObject();
            put(json, "id", t.id);
            put(json, "name", t.name);
            json.endObject();
        }
        json.endArray();

        json.name("expenseTags").beginArray();
        for (ExpenseTag link : data.expenseTags) {
            json.beginObject();
            put(json, "expense", link.expenseId);
            put(json, "tag", link.tagId);
            json.endObject();
        }
        json.endArray();

        json.name("ruleTags").beginArray();
        for (RuleTag link : data.ruleTags) {
            json.beginObject();
            put(json, "rule", link.ruleId);
            put(json, "tag", link.tagId);
            json.endObject();
        }
        json.endArray();

        json.name("searches").beginArray();
        for (SavedSearch s : data.searches) {
            json.beginObject();
            put(json, "id", s.id);
            put(json, "name", s.name);
            put(json, "content", s.content);
            json.endObject();
        }
        json.endArray();

        if (!data.settings.isEmpty()) {
            json.name(SettingsBackup.NAME);
            SettingsBackup.write(json, data.settings);
        }
        json.endObject();
        json.flush();
    }

    /** Leaves the name out if there is no value. */
    private static void put(JsonWriter json, String name, @Nullable Object value)
        throws IOException {
        if (value != null) json.name(name).value(value.toString());
    }

    // Reading

    /** Reads a content from its beginning to its end. */
    static final class Reader {
        private final ZipInputStream mZip;

        Reader(@NonNull InputStream content) {
            mZip = new ZipInputStream(content);
        }

        /** Call this first. */
        @NonNull
        Data readData() throws IOException {
            try {
                ZipEntry first = mZip.getNextEntry();
                if (first == null || !first.getName().equals(DATA_FILE)) throw damaged();
                Data data = parse(new JsonReader(
                    new InputStreamReader(mZip, StandardCharsets.UTF_8)));
                mZip.closeEntry();
                return data;
            } catch (EOFException | MalformedJsonException | ZipException | RuntimeException e) {
                // It ends too early, or something is missing or is no number, date or id.
                throw damaged();
            }
        }

        /**
         * Copies the photos that are asked for, after {@link #readData}.
         *
         * @return the copies; photos that are not in the backup are missing
         */
        @NonNull
        Map<UUID, File> readPhotos(@NonNull Collection<UUID> wanted, @NonNull File directory)
            throws IOException {
            // By the names that are expected, so that no name in the file can lead anywhere else.
            Map<String, UUID> names = new HashMap<>();
            for (UUID id : wanted) names.put(PHOTO_PREFIX + id + PHOTO_SUFFIX, id);
            Map<UUID, File> copies = new HashMap<>();
            for (ZipEntry entry; (entry = mZip.getNextEntry()) != null; ) {
                UUID id = names.get(entry.getName());
                if (id == null) continue;
                File copy = new File(directory, id.toString());
                try (FileOutputStream out = new FileOutputStream(copy)) {
                    copy(mZip, out);
                    out.getFD().sync();
                }
                copies.put(id, copy);
            }
            return copies;
        }
    }

    private static BackupException damaged() {
        return new BackupException(BackupException.Reason.DAMAGED);
    }

    private interface RowReader {
        void read(Fields fields);
    }

    private static Data parse(JsonReader json) throws IOException {
        Data data = new Data();
        List<CurrencyRate> currencies = new ArrayList<>();
        int format = 0;
        json.beginObject();
        while (json.hasNext()) {
            String name = json.nextName();
            if (name.equals("format")) {
                format = json.nextInt();
                if (format > FORMAT) {
                    throw new BackupException(BackupException.Reason.UNSUPPORTED_VERSION);
                }
                continue;
            }
            switch (name) {
                case "currencies":
                    readRows(json, f -> currencies.add(new CurrencyRate(
                        currency(f.text("code")), rate(f.text("rate")),
                        Boolean.parseBoolean(f.text("main")))));
                    break;
                case "types":
                    readRows(json, f -> data.types.add(new SpendType(
                        f.id("id"), f.text("name"), f.text("colour"), f.number("position"))));
                    break;
                case "categories":
                    readRows(json, f -> data.categories.add(new Category(
                        f.id("id"), f.text("name"), f.text("icon"), f.text("colour"),
                        f.idOrNull("usualType"), f.number("position"),
                        // Missing in backups from before version 16.
                        f.values.containsKey("flexible")
                            ? Boolean.parseBoolean(f.text("flexible"))
                            : BuiltInLabels.isFlexibleAtFirst(f.text("name")))));
                    break;
                case "groups":
                    readRows(json, f -> data.groups.add(new ExpenseGroup(
                        f.id("id"), f.text("name"), Converters.toDateTime(f.text("created")),
                        ExpenseGroup.Kind.valueOf(f.text("kind")),
                        Converters.toMonth(f.textOrNull("month")),
                        Converters.toDay(f.textOrNull("from")), Converters.toDay(f.textOrNull("to")),
                        Converters.toDateTime(f.textOrNull("trashed")))));
                    break;
                case "expenses":
                    readRows(json, f -> data.expenses.add(new Expense(
                        f.id("id"), f.id("group"), f.text("title"),
                        Converters.toDateTime(f.text("date")), f.amount("amount"),
                        f.idOrNull("category"), f.idOrNull("type"),
                        Converters.toDateTime(f.textOrNull("trashed")), f.textOrNull("note"),
                        f.currency(), f.rate(), f.rate() == null ? null
                            : currency(f.text("rateCurrency")),
                        f.amount(f.values.containsKey("worth") ? "worth" : "amount"))
                        .withSplit(SplitLink.parse(f.textOrNull("split")))
                        .withFlexible(f.values.containsKey("flexible")
                            ? Boolean.valueOf(f.text("flexible")) : null)));
                    break;
                case "photos":
                    readRows(json, f -> data.photos.add(new ExpensePhoto(
                        f.id("id"), f.id("expense"), f.number("position"))));
                    break;
                case "rules":
                    readRows(json, f -> data.rules.add(new RecurringRule(
                        f.id("id"), f.text("title"), f.amount("amount"),
                        f.idOrNull("category"), f.idOrNull("type"), f.textOrNull("note"),
                        f.idOrNull("group"), RecurringRule.Unit.valueOf(f.text("unit")),
                        every(f.number("every")), start(f.text("start")),
                        Converters.toDay(f.textOrNull("end")), activeFrom(f.text("activeFrom")),
                        Boolean.parseBoolean(f.text("paused")),
                        Converters.toDateTime(f.text("created")), f.currency())));
                    break;
                case "occurrences":
                    readRows(json, f -> data.occurrences.add(new RecurringOccurrence(
                        f.id("rule"), Converters.toDay(f.text("day")), f.id("expense"))));
                    break;
                case "tags":
                    readExtras(json, f -> data.tags.add(new Tag(f.id("id"), f.text("name"))));
                    break;
                case "expenseTags":
                    readExtras(json, f -> data.expenseTags.add(
                        new ExpenseTag(f.id("expense"), f.id("tag"))));
                    break;
                case "ruleTags":
                    readExtras(json, f -> data.ruleTags.add(
                        new RuleTag(f.id("rule"), f.id("tag"))));
                    break;
                case "searches":
                    readExtras(json, f -> data.searches.add(new SavedSearch(f.id("id"),
                        f.text("name"), data.searches.size(), f.text("content"))));
                    break;
                case SettingsBackup.NAME:
                    data.settings = SettingsBackup.read(json);
                    break;
                default:
                    json.skipValue();
            }
        }
        json.endObject();
        if (format < 1) throw damaged();
        data.rates = Rates.of(currencies);
        return data;
    }

    private static String currency(String code) {
        if (!Rates.isCode(code)) throw new IllegalArgumentException();
        return code;
    }

    private static String rate(String text) {
        String rate = Rates.parse(text);
        if (rate == null) throw new IllegalArgumentException();
        return rate;
    }

    /** With 0, a rule would add expenses without end. */
    private static int every(int number) {
        if (number < 1 || number > RecurringRule.MAX_EVERY) throw new IllegalArgumentException();
        return number;
    }

    private static LocalDate start(String text) {
        LocalDate day = Converters.toDay(text);
        if (day.isBefore(RecurringRule.MIN_START) || day.isAfter(RecurringRule.MAX_START)) {
            throw new IllegalArgumentException();
        }
        return day;
    }

    /** Can be far away if the clock was wrong, but no clock has more than four digits for the year. */
    private static LocalDate activeFrom(String text) {
        LocalDate day = Converters.toDay(text);
        if (day.getYear() < 0 || day.getYear() > 9999) throw new IllegalArgumentException();
        return day;
    }

    private static void readRows(JsonReader json, RowReader reader) throws IOException {
        Fields fields = new Fields();
        json.beginArray();
        while (json.hasNext()) {
            fields.values.clear();
            json.beginObject();
            while (json.hasNext()) {
                String name = json.nextName();
                JsonToken token = json.peek();
                if (token == JsonToken.BOOLEAN) {
                    fields.values.put(name, String.valueOf(json.nextBoolean()));
                } else if (token == JsonToken.STRING || token == JsonToken.NUMBER) {
                    fields.values.put(name, json.nextString());
                } else {
                    json.skipValue();
                }
            }
            json.endObject();
            reader.read(fields);
        }
        json.endArray();
    }

    /**
     * As {@link #readRows}, for things that no expense depends on, and which have only texts. One that
     * is missing or wrong is left out: that is no reason to refuse the whole backup.
     */
    private static void readExtras(JsonReader json, RowReader reader) throws IOException {
        if (json.peek() != JsonToken.BEGIN_ARRAY) {
            json.skipValue();
            return;
        }
        Fields fields = new Fields();
        json.beginArray();
        while (json.hasNext()) {
            if (json.peek() != JsonToken.BEGIN_OBJECT) {
                json.skipValue();
                continue;
            }
            fields.values.clear();
            json.beginObject();
            while (json.hasNext()) {
                String name = json.nextName();
                if (json.peek() == JsonToken.STRING) fields.values.put(name, json.nextString());
                else json.skipValue();
            }
            json.endObject();
            try {
                reader.read(fields);
            } catch (IllegalArgumentException e) {
                // A value is missing, or is no id.
            }
        }
        json.endArray();
    }

    /**
     * The values of one row. Throws a RuntimeException if one is missing or wrong. A text that is too
     * long is cut: refusing it would make the whole backup useless.
     */
    private static final class Fields {
        final Map<String, String> values = new HashMap<>();

        @Nullable
        String textOrNull(String name) {
            String value = values.get(name);
            return value == null || value.length() <= CsvBackup.MAX_TEXT ? value
                : value.substring(0, CsvBackup.MAX_TEXT);
        }

        String text(String name) {
            String value = textOrNull(name);
            if (value == null) throw new IllegalArgumentException(name);
            return value;
        }

        UUID id(String name) {
            return UUID.fromString(text(name));
        }

        @Nullable
        UUID idOrNull(String name) {
            String value = values.get(name);
            return value == null ? null : UUID.fromString(value);
        }

        /** With more than this, the database could not add up the expenses of a group. */
        long amount(String name) {
            long amount = Long.parseLong(text(name));
            if (amount > Money.MAX_STORED_MINOR || amount < -Money.MAX_STORED_MINOR) {
                throw new IllegalArgumentException();
            }
            return amount;
        }

        /** Backups from before v8 have only rupees. */
        String currency() {
            String code = values.get("currency");
            return code == null ? Rates.RUPEE : BackupContent.currency(code);
        }

        @Nullable
        String rate() {
            String text = values.get("rate");
            return text == null ? null : BackupContent.rate(text);
        }

        int number(String name) {
            return Integer.parseInt(text(name));
        }
    }
}
