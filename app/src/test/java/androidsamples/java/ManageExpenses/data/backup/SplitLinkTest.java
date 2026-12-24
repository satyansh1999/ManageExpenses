package androidsamples.java.ManageExpenses.data.backup;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Random;
import java.util.UUID;

public class SplitLinkTest {
    private static final UUID ID = UUID.fromString("0a1b2c3d-4e5f-4a6b-8c7d-9e0f1a2b3c4d");

    @Test
    public void write() {
        assertEquals("0a1b2c3d4e5f4a6b8c7d9e0f1a2b3c4d", SplitLink.write(ID));
        assertEquals("with zeros in front", "00000000000000010000000000000002",
            SplitLink.write(new UUID(1, 2)));
    }

    @Test
    public void whatIsWritten_isRead_andIsNoIdForTheCsvFile() {
        Random random = new Random(1);
        for (int i = 0; i < 1000; i++) {
            UUID id = new UUID(random.nextLong(), random.nextLong());
            String text = SplitLink.write(id);
            assertTrue(text, text.matches("[0-9a-f]{32}"));
            assertEquals(id, SplitLink.parse(text));
            assertEquals(id, SplitLink.parse(text.toUpperCase()));
            assertEquals(id, SplitLink.parse(id.toString()));
        }
        for (UUID id : new UUID[] {new UUID(0, 0), new UUID(-1, -1), new UUID(Long.MIN_VALUE, 1)}) {
            assertEquals(id, SplitLink.parse(SplitLink.write(id)));
        }
    }

    @Test
    public void parse_acceptsSpacesAround() {
        assertEquals(ID, SplitLink.parse(" 0a1b2c3d4e5f4a6b8c7d9e0f1a2b3c4d\n"));
    }

    @Test
    public void parse_anythingElseIsNone() {
        String[] bad = {null, "", " ", "x", "null", "0", "1-1-1-1-1", "-", "--------------------------------",
            "0a1b2c3d4e5f4a6b8c7d9e0f1a2b3c4", "0a1b2c3d4e5f4a6b8c7d9e0f1a2b3c4d5",
            "0a1b2c3d4e5f4a6b8c7d9e0f1a2b3c4g", "+a1b2c3d4e5f4a6b8c7d9e0f1a2b3c4d",
            "0a1b2c3d 4e5f4a6b8c7d9e0f1a2b3c4d", "0a1b2c3d4e5f-4a6b-8c7d-9e0f1a2b3c4d",
            "0a1b2c3d-4e5f-4a6b-8c7d9e0f1a2b3c4d", "{0a1b2c3d-4e5f-4a6b-8c7d-9e0f1a2b3c4d}",
            // digits, but not those of the file
            "\u0660\u0661\u0662\u0663\u0664\u0665\u0666\u0667\u0660\u0661\u0662\u0663\u0664\u0665"
                + "\u0666\u0667\u0660\u0661\u0662\u0663\u0664\u0665\u0666\u0667\u0660\u0661\u0662"
                + "\u0663\u0664\u0665\u0666\u0667"};
        for (String text : bad) assertNull(text, SplitLink.parse(text));
    }
}
