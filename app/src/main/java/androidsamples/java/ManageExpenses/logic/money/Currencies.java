package androidsamples.java.ManageExpenses.logic.money;

import android.content.Context;
import android.icu.text.Collator;
import android.icu.util.Currency;

import androidx.annotation.NonNull;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Names and signs of currencies, in the phone's language. Android knows them; nothing is loaded. */
public final class Currencies {
    /** Units for accounting that nobody pays with. */
    private static final Set<String> NOT_MONEY = new HashSet<>(Arrays.asList("BOV", "CHE", "CHW",
        "CLF", "COU", "MXV", "USN", "USS", "UYI", "UYW"));
    /** Codes with an X are gold, test codes and such, except for these. */
    private static final Set<String> SHARED_BY_COUNTRIES =
        new HashSet<>(Arrays.asList("XAF", "XCD", "XCG", "XOF", "XPF"));

    private Currencies() {}

    @NonNull
    public static Locale locale(@NonNull Context context) {
        return context.getResources().getConfiguration().getLocales().get(0);
    }

    /** For example "US Dollar". */
    @NonNull
    public static String name(@NonNull Context context, @NonNull String code) {
        return Currency.getInstance(code).getDisplayName(locale(context));
    }

    /** For example "$", or the code if the currency has no sign of its own. */
    @NonNull
    public static String symbol(@NonNull Context context, @NonNull String code) {
        return Currency.getInstance(code).getSymbol(locale(context));
    }

    /** The codes of all currencies that are in use somewhere in the world, by name. */
    @NonNull
    public static List<String> all(@NonNull Context context) {
        Date now = new Date();
        List<String> codes = new ArrayList<>();
        for (Currency currency : Currency.getAvailableCurrencies()) {
            String code = currency.getCurrencyCode();
            boolean isMoney = code.startsWith("X")
                ? SHARED_BY_COUNTRIES.contains(code) : !NOT_MONEY.contains(code);
            if (isMoney && Currency.isAvailable(code, now, now)) codes.add(code);
        }
        Collator order = Collator.getInstance(locale(context));
        codes.sort((a, b) -> order.compare(name(context, a), name(context, b)));
        return codes;
    }
}
