package androidsamples.java.ManageExpenses.data.database;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.text.SimpleDateFormat;
import java.time.LocalDateTime;
import java.util.GregorianCalendar;
import java.util.Locale;
import java.util.TimeZone;

public class LegacyDateTest {
    private final Locale mLocale = Locale.getDefault();
    private final TimeZone mZone = TimeZone.getDefault();

    @Before
    public void useEnglishPhone() {
        Locale.setDefault(Locale.US);
    }

    @After
    public void restore() {
        Locale.setDefault(mLocale);
        TimeZone.setDefault(mZone);
    }

    @Test
    public void parse_readsBothFormats() {
        assertEquals(LocalDateTime.of(2024, 1, 1, 0, 0), LegacyDate.parse("Mon, Jan 01, 2024"));
        assertEquals(LocalDateTime.of(2024, 1, 1, 13, 45, 7),
            LegacyDate.parse(" Mon, Jan 01, 2024 13:45:07 "));
        assertEquals(LocalDateTime.of(2024, 2, 29, 23, 59, 59),
            LegacyDate.parse("Thu, Feb 29, 2024 23:59:59"));
    }

    @Test
    public void parse_readsEveryMonth() {
        for (int month = 1; month <= 12; month++) {
            String text = new SimpleDateFormat("EEE, MMM dd, yyyy", Locale.US)
                .format(new GregorianCalendar(2023, month - 1, 9).getTime());
            assertEquals(text, LocalDateTime.of(2023, month, 9, 0, 0), LegacyDate.parse(text));
        }
    }

    @Test
    public void parse_readsLongerEnglishMonths() {
        LocalDateTime expected = LocalDateTime.of(2023, 9, 5, 0, 0);
        assertEquals(expected, LegacyDate.parse("Tue, Sept 05, 2023"));
        assertEquals(expected, LegacyDate.parse("Tue, September 5, 2023"));
        assertEquals(expected, LegacyDate.parse("Tue., Sept. 05, 2023"));
    }

    @Test
    public void parse_rejectsWhatIsNotADate() {
        for (String text : new String[] {"", "yesterday", "2024-01-01", "Mon, Jan 32, 2024",
            "Fri, Feb 30, 2024", "Mon, Jan 01, 2024 25:00:00", "Mon, Jan 01, 2024 x",
            "Mon, Foo 01, 2024", " 00:00:00"}) {
            assertNull(text, LegacyDate.parse(text));
        }
    }

    /** v1 to v3 wrote dates in the phone's language. */
    @Test
    public void parse_readsThePhonesLanguage() {
        for (String language : new String[] {"fr", "de", "es", "pt", "fi", "hi", "ru"}) {
            Locale.setDefault(new Locale(language));
            for (int month = 1; month <= 12; month++) {
                String text = new SimpleDateFormat("EEE, MMM dd, yyyy", Locale.getDefault())
                    .format(new GregorianCalendar(2023, month - 1, 9).getTime());
                LocalDateTime expected = LocalDateTime.of(2023, month, 9, 0, 0);
                assertEquals(text, expected, LegacyDate.parse(text));
                assertEquals(text, expected, LegacyDate.parse(text + " 00:00:00"));
            }
        }
    }

    /** Clocks in Brazil went from 23:59 on October 14 to 01:00 on October 15. */
    @Test
    public void parse_readsMidnightThatDidNotExist() {
        TimeZone.setDefault(TimeZone.getTimeZone("America/Sao_Paulo"));
        Locale.setDefault(new Locale("pt", "BR"));
        String text = new SimpleDateFormat("EEE, MMM dd, yyyy", Locale.getDefault())
            .format(new GregorianCalendar(2017, 9, 15, 12, 0).getTime());
        assertEquals(text, LocalDateTime.of(2017, 10, 15, 0, 0), LegacyDate.parse(text));
    }

    @Test
    public void parse_doesNotTakeAForeignMonthForAnEnglishOne() {
        assertNull(LegacyDate.parse("ma, marrask. 06, 2023")); // Finnish for November.
    }
}
