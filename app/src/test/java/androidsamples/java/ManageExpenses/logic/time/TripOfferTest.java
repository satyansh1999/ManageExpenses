package androidsamples.java.ManageExpenses.logic.time;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Arrays;
import java.util.Collections;
import java.util.UUID;

import androidsamples.java.ManageExpenses.data.model.ExpenseGroup;

public class TripOfferTest {
    private static final LocalDate DAY = LocalDate.of(2026, 3, 10);

    private static ExpenseGroup group(String name, LocalDate start, LocalDate end) {
        return ExpenseGroup.custom(UUID.randomUUID(), name, DAY.atStartOfDay(), start, end);
    }

    @Test
    public void bothDaysOfTheTrip_belongToIt() {
        ExpenseGroup trip = group("Goa", DAY, DAY.plusDays(3));
        assertEquals(trip, TripOffer.find(Collections.singletonList(trip), DAY, null));
        assertEquals(trip, TripOffer.find(Collections.singletonList(trip), DAY.plusDays(3), null));
        assertNull(TripOffer.find(Collections.singletonList(trip), DAY.minusDays(1), null));
        assertNull(TripOffer.find(Collections.singletonList(trip), DAY.plusDays(4), null));
    }

    @Test
    public void groupsWithoutBothDays_andMonths_areNotOffered() {
        ExpenseGroup month = ExpenseGroup.month(
            UUID.randomUUID(), "Mar 2026", DAY.atStartOfDay(), YearMonth.from(DAY));
        assertNull(TripOffer.find(Arrays.asList(month, group("House", null, null),
            group("Car", DAY, null), group("Garden", null, DAY)), DAY, null));
        assertNull(TripOffer.find(null, DAY, null));
        assertNull(TripOffer.find(Collections.emptyList(), DAY, null));
    }

    @Test
    public void ofSeveral_theLatestStartCounts_whateverTheOrder() {
        ExpenseGroup year = group("Year abroad", DAY.minusDays(200), DAY.plusDays(100));
        ExpenseGroup trip = group("Goa", DAY.minusDays(2), DAY.plusDays(5));
        assertEquals(trip, TripOffer.find(Arrays.asList(year, trip), DAY, null));
        assertEquals(trip, TripOffer.find(Arrays.asList(trip, year), DAY, null));
        // The one around it is not offered instead once the trip is chosen.
        assertNull(TripOffer.find(Arrays.asList(year, trip), DAY, trip.id));
        assertEquals(trip, TripOffer.find(Arrays.asList(year, trip), DAY, year.id));
    }
}
