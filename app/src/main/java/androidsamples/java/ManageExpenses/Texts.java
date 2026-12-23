package androidsamples.java.ManageExpenses;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.text.Normalizer;
import java.util.Collection;
import java.util.Locale;

/** Compares texts the way people do. Pure Java. */
final class Texts {
    private Texts() {}

    /** Two names are the same if their keys are equal: ignores case and spaces around the name. */
    @NonNull
    static String nameKey(@NonNull String name) {
        // Upper case first: some letters, such as the Greek sigma, have two lower case forms.
        return name.trim().toUpperCase(Locale.ROOT).toLowerCase(Locale.ROOT);
    }

    /** For searching: without case and accents, so that "cafe" finds "Café". */
    @NonNull
    static String searchKey(@NonNull String text) {
        String lower = nameKey(text);
        boolean plain = true;
        for (int i = 0; i < lower.length() && plain; i++) plain = lower.charAt(i) < 0x80;
        if (plain) return lower;
        // Splits a letter from its accents. Only these accents are dropped: in other scripts, such
        // as Hindi, the marks that follow a letter are vowels and make a different word.
        String split = Normalizer.normalize(lower, Normalizer.Form.NFD);
        StringBuilder key = new StringBuilder(split.length());
        for (int i = 0; i < split.length(); i++) {
            char c = split.charAt(i);
            if (c >= '\u0300' && c <= '\u036F') continue;
            switch (c) { // letters that Unicode does not split
                case '\u00F8': key.append('o'); break; // o with stroke
                case '\u0142': key.append('l'); break; // l with stroke
                case '\u0111': key.append('d'); break; // d with stroke
                case '\u0131': key.append('i'); break; // i without dot
                case '\u00E6': key.append("ae"); break;
                case '\u0153': key.append("oe"); break;
                default: key.append(c);
            }
        }
        return key.toString();
    }

    /** @return the text, or as much of its beginning as is allowed */
    @Nullable
    static String cut(@Nullable String text, int maxLength) {
        if (text == null || text.length() <= maxLength) return text;
        // An emoji consists of two characters, and half of it is not valid text.
        boolean splits = Character.isHighSurrogate(text.charAt(maxLength - 1));
        return text.substring(0, splits ? maxLength - 1 : maxLength);
    }

    /** @return the name, or the first of "name (2)", "name (3)" and so on that is not taken */
    @NonNull
    static String uniqueName(@NonNull String name, @NonNull Collection<String> taken) {
        String result = name;
        for (int i = 2; taken.contains(result); i++) result = name + " (" + i + ")";
        return result;
    }
}
