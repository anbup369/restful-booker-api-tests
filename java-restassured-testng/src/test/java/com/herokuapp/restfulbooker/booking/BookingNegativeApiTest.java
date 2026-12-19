package com.herokuapp.restfulbooker.booking;

import com.herokuapp.restfulbooker.auth.TokenManager;
import com.herokuapp.restfulbooker.base.BaseTest;
import com.herokuapp.restfulbooker.models.Booking;
import com.herokuapp.restfulbooker.utils.TestDataFactory;
import io.restassured.response.Response;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Negative, validation, and boundary tests for /booking
 * (RB-AUTH-004, RB-NEG-001 to RB-NEG-006, RB-BOUND-001, RB-BOUND-002).
 */
public class BookingNegativeApiTest extends BaseTest {

    @DataProvider(name = "invalidBookingPayloads")
    public Object[][] invalidBookingPayloads() {
        Map<String, Object> validDates = Map.of("checkin", "2026-06-01", "checkout", "2026-06-05");

        Map<String, Object> nullFirstname = new HashMap<>();
        nullFirstname.put("firstname", null);
        nullFirstname.put("lastname", "Brown");
        nullFirstname.put("totalprice", 100);
        nullFirstname.put("depositpaid", true);
        nullFirstname.put("bookingdates", validDates);

        return new Object[][]{
                {"missing-firstname", Map.of("lastname", "Brown", "totalprice", 100, "depositpaid", true, "bookingdates", validDates)},
                {"missing-lastname", Map.of("firstname", "Jim", "totalprice", 100, "depositpaid", true, "bookingdates", validDates)},
                {"missing-totalprice", Map.of("firstname", "Jim", "lastname", "Brown", "depositpaid", true, "bookingdates", validDates)},
                {"missing-depositpaid", Map.of("firstname", "Jim", "lastname", "Brown", "totalprice", 100, "bookingdates", validDates)},
                {"missing-bookingdates", Map.of("firstname", "Jim", "lastname", "Brown", "totalprice", 100, "depositpaid", true)},
                {"null-firstname", nullFirstname},
                {"non-numeric-totalprice", Map.of("firstname", "Jim", "lastname", "Brown", "totalprice", "abc", "depositpaid", true, "bookingdates", validDates)},
                {"negative-totalprice", Map.of("firstname", "Jim", "lastname", "Brown", "totalprice", -50, "depositpaid", true, "bookingdates", validDates)},
                {"string-depositpaid", Map.of("firstname", "Jim", "lastname", "Brown", "totalprice", 100, "depositpaid", "true", "bookingdates", validDates)},
                {"numeric-depositpaid", Map.of("firstname", "Jim", "lastname", "Brown", "totalprice", 100, "depositpaid", 1, "bookingdates", validDates)},
                {"inverted-dates", Map.of("firstname", "Jim", "lastname", "Brown", "totalprice", 100, "depositpaid", true,
                        "bookingdates", Map.of("checkin", "2026-06-10", "checkout", "2026-06-01"))},
                {"invalid-date-format", Map.of("firstname", "Jim", "lastname", "Brown", "totalprice", 100, "depositpaid", true,
                        "bookingdates", Map.of("checkin", "01-01-2026", "checkout", "05-01-2026"))}
        };
    }

    @DataProvider(name = "emptyAndWhitespaceStrings")
    public Object[][] emptyAndWhitespaceStrings() {
        return new Object[][]{
                {"empty-strings", "", ""},
                {"whitespace-only-strings", "   ", "   "}
        };
    }

    @Test(groups = {"negative", "security"},
            description = "RB-AUTH-004: Conflicting auth headers precedence on PUT/DELETE")
    public void testConflictingAuthHeadersPrecedence() {
        int id = createAndTrackBooking(TestDataFactory.uniqueBooking());
        String validToken = TokenManager.getToken();

        Map<String, String> validCookieInvalidBasic = Map.of(
                "Cookie", "token=" + validToken,
                "Authorization", "Basic aW52YWxpZDppbnZhbGlk"
        );
        Response resp1 = bookingService.updateBookingUnauthenticated(
                id, validCookieInvalidBasic, TestDataFactory.uniqueBooking());
        assertThat(resp1.statusCode()).isIn(200, 403);

        Map<String, String> invalidCookieValidBasic = Map.of(
                "Cookie", "token=badtoken123",
                "Authorization", TokenManager.getBasicAuthHeader()
        );
        Response resp2 = bookingService.deleteBookingUnauthenticated(id, invalidCookieValidBasic);
        assertThat(resp2.statusCode()).isIn(201, 403);
    }

    @Test(groups = {"negative", "security", "regression"},
            description = "RB-NEG-001: Unauthenticated, invalid, empty, or Bearer auth returns 403")
    public void testUnauthenticatedAndWrongSchemeRejectedWith403() {
        Booking initial = TestDataFactory.uniqueBooking();
        int id = createAndTrackBooking(initial);
        Booking updatePayload = TestDataFactory.uniqueBooking();

        List<Map<String, String>> invalidAuthHeaders = List.of(
                Map.of(),
                Map.of("Cookie", "token=invalid123"),
                Map.of("Cookie", "token="),
                Map.of("Authorization", "Basic aW52YWxpZDppbnZhbGlk"),
                Map.of("Authorization", "Bearer " + TokenManager.getToken())
        );

        for (Map<String, String> headers : invalidAuthHeaders) {
            assertThat(bookingService.updateBookingUnauthenticated(id, headers, updatePayload).statusCode())
                    .as("PUT should return 403 for invalid auth: " + headers)
                    .isEqualTo(403);
            assertThat(bookingService.partialUpdateBookingUnauthenticated(
                    id, headers, Map.of("firstname", "Hacker")).statusCode())
                    .as("PATCH should return 403 for invalid auth: " + headers)
                    .isEqualTo(403);
            assertThat(bookingService.deleteBookingUnauthenticated(id, headers).statusCode())
                    .as("DELETE should return 403 for invalid auth: " + headers)
                    .isEqualTo(403);
        }

        assertThat(bookingService.getBooking(id).as(Booking.class)).isEqualTo(initial);
    }

    @Test(dataProvider = "invalidBookingPayloads", groups = {"negative", "regression"},
            description = "RB-NEG-002: Missing/null fields, invalid types, negative price, and invalid dates return 400")
    public void testInvalidCreateBookingPayloadsRejected(String scenario, Map<String, Object> payload) {
        Response response = bookingService.createBooking(payload);
        if (response.statusCode() == 200) {
            trackBookingId(response.jsonPath().getInt("bookingid"));
        }
        assertThat(response.statusCode())
                .as("RB-NEG-002 [%s]: Expected 400 Bad Request", scenario)
                .isEqualTo(400);
    }

    @Test(groups = {"negative", "regression"},
            description = "RB-NEG-002: Extra unknown field handled safely (200 or 400, never 500)")
    public void testExtraUnknownFieldHandledSafely() {
        Response extraField = bookingService.createBooking(Map.of(
                "firstname", "Extra-" + TestDataFactory.uniqueSuffix(),
                "lastname", "Field",
                "totalprice", 120,
                "depositpaid", true,
                "bookingdates", Map.of("checkin", "2026-06-01", "checkout", "2026-06-05"),
                "vip", true
        ));
        assertThat(extraField.statusCode()).isIn(200, 400);
        if (extraField.statusCode() == 200) {
            trackBookingId(extraField.jsonPath().getInt("bookingid"));
        }
    }

    @Test(groups = {"negative", "regression"},
            description = "RB-NEG-002: Representative PUT /booking/{id} invalid payloads (null field & invalid date) return 400")
    public void testRepresentativeInvalidPutPayloadsRejected() {
        int id = createAndTrackBooking(TestDataFactory.uniqueBooking());

        Map<String, Object> nullFirstname = new HashMap<>();
        nullFirstname.put("firstname", null);
        nullFirstname.put("lastname", "Brown");
        nullFirstname.put("totalprice", 100);
        nullFirstname.put("depositpaid", true);
        nullFirstname.put("bookingdates", Map.of("checkin", "2026-06-01", "checkout", "2026-06-05"));
        assertThat(bookingService.updateBooking(id, nullFirstname).statusCode())
                .as("RB-NEG-002 [PUT null-firstname]: Expected 400 Bad Request")
                .isEqualTo(400);

        Response invalidDatePut = bookingService.updateBooking(id, Map.of(
                "firstname", "Jim",
                "lastname", "Brown",
                "totalprice", 100,
                "depositpaid", true,
                "bookingdates", Map.of("checkin", "01-01-2026", "checkout", "05-01-2026")
        ));
        assertThat(invalidDatePut.statusCode())
                .as("RB-NEG-002 [PUT invalid-date-format]: Expected 400 Bad Request")
                .isEqualTo(400);
    }

    @Test(groups = {"regression"},
            description = "RB-NEG-003: Optional additionalneeds omitted or empty succeeds with 200")
    public void testOptionalAdditionalNeedsOmittedOrEmpty() {
        Booking omitted = TestDataFactory.minimalBookingWithoutAdditionalNeeds();
        int id1 = createAndTrackBooking(omitted);
        assertThat(bookingService.getBooking(id1).statusCode()).isEqualTo(200);

        Booking emptyNeeds = TestDataFactory.uniqueBooking();
        emptyNeeds.setAdditionalneeds("");
        int id2 = createAndTrackBooking(emptyNeeds);
        assertThat(bookingService.getBooking(id2).statusCode()).isEqualTo(200);
    }

    @Test(groups = {"negative", "regression"},
            description = "RB-NEG-004: Malformed JSON returns 400 Bad Request")
    public void testMalformedJsonRejected() {
        Response malformedJson = bookingService.createBookingRaw(
                null, "application/json", "application/json", "{ \"firstname\": \"Jim\", ");
        assertThat(malformedJson.statusCode())
                .as("RB-NEG-004: Malformed JSON should return 400 Bad Request")
                .isEqualTo(400);
    }

    @Test(groups = {"negative", "regression"},
            description = "RB-NEG-004: Malformed XML returns 400 Bad Request")
    public void testMalformedXmlRejected() {
        Response malformedXml = bookingService.createBookingRaw(
                null, "text/xml", "application/xml", "<booking><firstname>Jim</booking>");
        assertThat(malformedXml.statusCode())
                .as("RB-NEG-004: Malformed XML should return 400 Bad Request")
                .isEqualTo(400);
    }

    @Test(groups = {"negative", "regression"},
            description = "RB-NEG-004: Empty {} PATCH returns 400 Bad Request")
    public void testEmptyPatchRejected() {
        int id = createAndTrackBooking(TestDataFactory.uniqueBooking());
        Response emptyPatch = bookingService.partialUpdateBooking(id, Map.of());
        assertThat(emptyPatch.statusCode())
                .as("RB-NEG-004: Empty {} PATCH should return 400 Bad Request")
                .isEqualTo(400);
    }

    @Test(groups = {"negative", "regression"},
            description = "RB-NEG-004: Unsupported Accept: text/plain returns 406 Not Acceptable")
    public void testUnsupportedAcceptHeaderRejected() {
        int id = createAndTrackBooking(TestDataFactory.uniqueBooking());
        Response unsupportedAccept = bookingService.getBookingRaw(id, null, "text/plain");
        assertThat(unsupportedAccept.statusCode())
                .as("RB-NEG-004: Unsupported Accept: text/plain should return 406 Not Acceptable")
                .isEqualTo(406);
    }

    @Test(groups = {"negative", "regression"},
            description = "RB-NEG-004: Unsupported Content-Type: text/plain returns 415 Unsupported Media Type")
    public void testUnsupportedContentTypeRejected() {
        Response unsupportedContentType = bookingService.createBookingRaw(
                null, "text/plain", "application/json", "firstname=Jim");
        assertThat(unsupportedContentType.statusCode())
                .as("RB-NEG-004: Unsupported Content-Type: text/plain should return 415 Unsupported Media Type")
                .isEqualTo(415);
    }

    @Test(groups = {"negative", "regression"},
            description = "RB-NEG-005: Non-existent, zero, negative, invalid IDs and double-delete")
    public void testInvalidIdsAndDoubleDelete() {
        assertThat(bookingService.getBooking(999999999).statusCode()).isEqualTo(404);
        assertThat(bookingService.getBooking(0).statusCode()).isEqualTo(404);
        assertThat(bookingService.getBooking(-1).statusCode()).isEqualTo(404);
        assertThat(bookingService.getBooking("abc").statusCode()).isIn(400, 404);

        int id = createAndTrackBooking(TestDataFactory.uniqueBooking());
        assertThat(bookingService.deleteBooking(id).statusCode()).isEqualTo(201);

        Response doubleDelete = bookingService.deleteBooking(id);
        assertThat(doubleDelete.statusCode())
                .as("RB-NEG-005: Second DELETE on already-deleted booking should return 404 Not Found")
                .isEqualTo(404);
    }

    @DataProvider(name = "nonExistentBookingWriteMethods")
    public Object[][] nonExistentBookingWriteMethods() {
        return new Object[][]{
                {"PUT"},
                {"PATCH"},
                {"DELETE"}
        };
    }

    @Test(dataProvider = "nonExistentBookingWriteMethods", groups = {"negative", "regression"},
            description = "RB-NEG-005: PUT, PATCH, and DELETE on non-existent booking ID return 404 Not Found")
    public void testNonExistentBookingWriteOperationsReturn404(String method) {
        Response response = switch (method) {
            case "PUT" -> bookingService.updateBooking(999999999, TestDataFactory.uniqueBooking());
            case "PATCH" -> bookingService.partialUpdateBooking(999999999, Map.of("firstname", "Ghost"));
            case "DELETE" -> bookingService.deleteBooking(999999999);
            default -> throw new IllegalArgumentException("Unsupported method: " + method);
        };
        assertThat(response.statusCode())
                .as("RB-NEG-005: %s on non-existent ID should return 404", method)
                .isEqualTo(404);
    }

    @Test(groups = {"negative", "regression"},
            description = "RB-NEG-006: Partial payload rejected on PUT /booking/{id} with 400 Bad Request")
    public void testPartialPayloadRejectedOnPut() {
        Booking initial = TestDataFactory.uniqueBooking();
        int id = createAndTrackBooking(initial);

        Response partialPut = bookingService.updateBooking(id, Map.of(
                "firstname", "OnlyFirst",
                "lastname", "OnlyLast"
        ));
        assertThat(partialPut.statusCode())
                .as("RB-NEG-006: Incomplete PUT payload should return 400 Bad Request")
                .isEqualTo(400);

        assertThat(bookingService.getBooking(id).as(Booking.class)).isEqualTo(initial);
    }

    @Test(dataProvider = "emptyAndWhitespaceStrings", groups = {"negative", "regression"},
            description = "RB-BOUND-001: Empty and whitespace-only strings rejected on POST with 400")
    public void testEmptyAndWhitespaceStringsRejectedOnPost(String scenario, String first, String last) {
        Response response = bookingService.createBooking(Map.of(
                "firstname", first,
                "lastname", last,
                "totalprice", 100,
                "depositpaid", true,
                "bookingdates", Map.of("checkin", "2026-06-01", "checkout", "2026-06-05")
        ));
        if (response.statusCode() == 200) {
            trackBookingId(response.jsonPath().getInt("bookingid"));
        }
        assertThat(response.statusCode())
                .as("RB-BOUND-001 [%s]: POST should return 400 Bad Request", scenario)
                .isEqualTo(400);
    }

    @Test(groups = {"negative", "regression"},
            description = "RB-BOUND-001: Empty strings rejected on PUT with 400")
    public void testEmptyStringsRejectedOnPut() {
        int id = createAndTrackBooking(TestDataFactory.uniqueBooking());
        Response response = bookingService.updateBooking(id, Map.of(
                "firstname", "",
                "lastname", "",
                "totalprice", 100,
                "depositpaid", true,
                "bookingdates", Map.of("checkin", "2026-06-01", "checkout", "2026-06-05")
        ));
        assertThat(response.statusCode())
                .as("RB-BOUND-001: PUT with empty firstname/lastname should return 400 Bad Request")
                .isEqualTo(400);
    }

    @Test(groups = {"negative", "regression"},
            description = "RB-BOUND-002: Zero totalprice accepted; decimal totalprice rejected or preserved (never silently truncated)")
    public void testZeroAndDecimalTotalPrice() {
        Booking zeroPrice = TestDataFactory.uniqueBooking();
        zeroPrice.setTotalprice(0);
        int zeroId = createAndTrackBooking(zeroPrice);
        assertThat(bookingService.getBooking(zeroId).as(Booking.class).getTotalprice()).isZero();

        Response decimalPrice = bookingService.createBooking(Map.of(
                "firstname", "Decimal-" + TestDataFactory.uniqueSuffix(),
                "lastname", "Price",
                "totalprice", 99.99,
                "depositpaid", true,
                "bookingdates", Map.of("checkin", "2026-06-01", "checkout", "2026-06-05")
        ));
        if (decimalPrice.statusCode() == 200) {
            trackBookingId(decimalPrice.jsonPath().getInt("bookingid"));
            double storedPrice = decimalPrice.jsonPath().getDouble("booking.totalprice");
            assertThat(storedPrice)
                    .as("RB-BOUND-002: Decimal totalprice must not be silently truncated to 99")
                    .isEqualTo(99.99);
        } else {
            assertThat(decimalPrice.statusCode()).isEqualTo(400);
        }
    }
}
