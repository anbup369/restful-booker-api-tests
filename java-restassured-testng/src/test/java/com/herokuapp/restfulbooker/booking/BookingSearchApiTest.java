package com.herokuapp.restfulbooker.booking;

import com.herokuapp.restfulbooker.base.BaseTest;
import com.herokuapp.restfulbooker.models.Booking;
import com.herokuapp.restfulbooker.specs.SpecFactory;
import com.herokuapp.restfulbooker.utils.TestDataFactory;
import io.restassured.module.jsv.JsonSchemaValidator;
import io.restassured.response.Response;
import org.testng.annotations.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Search and query filter tests for GET /booking (RB-SRCH-001 to RB-SRCH-004).
 */
public class BookingSearchApiTest extends BaseTest {

    @Test(groups = {"regression"},
            description = "RB-SRCH-001 & RB-CONTRACT-001: List all booking IDs and validate schema")
    public void testListAllBookingIds() {
        int id = createAndTrackBooking(TestDataFactory.uniqueBooking());

        Response response = bookingService.getBookingIds();
        response.then()
                .spec(SpecFactory.jsonResponseSpec(200))
                .body(JsonSchemaValidator.matchesJsonSchemaInClasspath("schemas/booking-ids-schema.json"));

        List<Integer> ids = response.jsonPath().getList("bookingid");
        assertThat(ids).contains(id);
    }

    @Test(groups = {"regression"},
            description = "RB-SRCH-002: Filter by firstname, lastname, checkin, checkout, and combined")
    public void testFilterBookingsByNameAndDates() {
        String suffix = TestDataFactory.uniqueSuffix();
        String first = "SrchF-" + suffix;
        String last = "SrchL-" + suffix;
        int id = createAndTrackBooking(
                TestDataFactory.bookingWithDates(first, last, "2026-10-10", "2026-10-15"));

        List<Integer> byFirst = bookingService.getBookingIds(Map.of("firstname", first))
                .jsonPath().getList("bookingid");
        assertThat(byFirst).containsExactly(id);

        List<Integer> byLast = bookingService.getBookingIds(Map.of("lastname", last))
                .jsonPath().getList("bookingid");
        assertThat(byLast).containsExactly(id);

        List<Integer> byCombined = bookingService.getBookingIds(Map.of(
                        "firstname", first,
                        "lastname", last,
                        "checkin", "2026-10-01",
                        "checkout", "2026-10-20"))
                .jsonPath().getList("bookingid");
        assertThat(byCombined).contains(id);
    }

    @Test(groups = {"negative", "regression"},
            description = "RB-SRCH-003: Non-matching filter returns [] and invalid date filter returns 400")
    public void testNoMatchAndInvalidDateFilter() {
        Response noMatch = bookingService.getBookingIds(
                Map.of("firstname", "NoSuchGuest-" + TestDataFactory.uniqueSuffix()));
        noMatch.then().spec(SpecFactory.jsonResponseSpec(200));
        assertThat(noMatch.jsonPath().getList("$")).isEmpty();

        Response invalidDate = bookingService.getBookingIds(Map.of("checkin", "not-a-date"));
        assertThat(invalidDate.statusCode())
                .as("RB-SRCH-003: Invalid date query parameter should return 400 Bad Request")
                .isEqualTo(400);
    }

    @Test(groups = {"regression"},
            description = "RB-SRCH-004: Multiple matches, case sensitivity, and date exclusion boundary")
    public void testMultipleMatchesAndDateExclusionBoundary() {
        String sharedFirst = "Multi-" + TestDataFactory.uniqueSuffix();
        Booking b1 = TestDataFactory.bookingWithDates(sharedFirst, "One", "2026-11-05", "2026-11-10");
        Booking b2 = TestDataFactory.bookingWithDates(sharedFirst, "Two", "2026-11-05", "2026-11-10");
        int id1 = createAndTrackBooking(b1);
        int id2 = createAndTrackBooking(b2);

        List<Integer> multi = bookingService.getBookingIds(Map.of("firstname", sharedFirst))
                .jsonPath().getList("bookingid");
        assertThat(multi).contains(id1, id2);

        List<Integer> wrongCase = bookingService.getBookingIds(Map.of("firstname", sharedFirst.toLowerCase()))
                .jsonPath().getList("bookingid");
        assertThat(wrongCase).doesNotContain(id1, id2);

        List<Integer> futureCheckinFilter = bookingService.getBookingIds(Map.of(
                        "firstname", sharedFirst,
                        "checkin", "2026-12-01"))
                .jsonPath().getList("bookingid");
        assertThat(futureCheckinFilter).doesNotContain(id1, id2);
    }

    @Test(groups = {"regression"},
            description = "RB-SRCH-002 & RB-SRCH-004: Isolated ?checkout= filter returns matching booking")
    public void testIsolatedCheckoutDateFilter() {
        String uniqueCheckout = "2028-04-21";
        int id = createAndTrackBooking(TestDataFactory.bookingWithDates(
                "ChkOut-" + TestDataFactory.uniqueSuffix(), "Guest", "2028-04-15", uniqueCheckout));

        Response response = bookingService.getBookingIds(Map.of("checkout", uniqueCheckout));
        response.then().spec(SpecFactory.jsonResponseSpec(200));

        List<Integer> ids = response.jsonPath().getList("bookingid");
        assertThat(ids)
                .as("RB-SRCH-002: Isolated ?checkout=%s filter should include booking %d", uniqueCheckout, id)
                .contains(id);

        List<Integer> earlierCheckout = bookingService.getBookingIds(Map.of("checkout", "2028-04-01"))
                .jsonPath().getList("bookingid");
        assertThat(earlierCheckout)
                .as("RB-SRCH-004: Earlier ?checkout=2028-04-01 filter should not include 2028-04-21 booking %d", id)
                .doesNotContain(id);
    }

    @Test(groups = {"regression"},
            description = "RB-SRCH-002 & RB-SRCH-004: Isolated ?checkin= filter and future exclusion")
    public void testIsolatedCheckinDateFilter() {
        String uniqueCheckin = "2028-05-10";
        int id = createAndTrackBooking(TestDataFactory.bookingWithDates(
                "ChkIn-" + TestDataFactory.uniqueSuffix(), "Guest", uniqueCheckin, "2028-05-15"));

        Response response = bookingService.getBookingIds(Map.of("checkin", uniqueCheckin));
        response.then().spec(SpecFactory.jsonResponseSpec(200));
        assertThat(response.jsonPath().getList("bookingid")).contains(id);

        List<Integer> futureCheckin = bookingService.getBookingIds(Map.of("checkin", "2028-06-01"))
                .jsonPath().getList("bookingid");
        assertThat(futureCheckin).doesNotContain(id);
    }
}
