package com.herokuapp.restfulbooker.booking;

import com.fasterxml.jackson.core.type.TypeReference;
import com.herokuapp.restfulbooker.auth.TokenManager;
import com.herokuapp.restfulbooker.base.BaseTest;
import com.herokuapp.restfulbooker.config.ConfigManager;
import com.herokuapp.restfulbooker.models.Booking;
import com.herokuapp.restfulbooker.models.BookingDates;
import com.herokuapp.restfulbooker.models.CreateBookingResponse;
import com.herokuapp.restfulbooker.specs.SpecFactory;
import com.herokuapp.restfulbooker.utils.JsonUtils;
import com.herokuapp.restfulbooker.utils.TestDataFactory;
import io.restassured.module.jsv.JsonSchemaValidator;
import io.restassured.response.Response;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Functional, contract, DDT, XML negotiation, and E2E lifecycle tests for /booking
 * (RB-BOOK-001 to RB-BOOK-009, RB-CONTRACT-001, RB-CONTRACT-002, RB-DDT-001, RB-BOUND-003, RB-BOUND-004).
 */
public class BookingCrudApiTest extends BaseTest {

    @DataProvider(name = "bookingProfiles")
    public Object[][] bookingProfiles() {
        List<Booking> profiles = JsonUtils.readResourceAs(
                "testdata/bookings-data.json", new TypeReference<>() {});
        Object[][] data = new Object[profiles.size()][1];
        for (int i = 0; i < profiles.size(); i++) {
            data[i][0] = profiles.get(i);
        }
        return data;
    }

    @Test(groups = {"smoke", "regression"},
            description = "RB-BOOK-001 & RB-CONTRACT-001: Create booking (JSON) and validate schema")
    public void testCreateBookingJson() {
        Booking payload = TestDataFactory.uniqueBooking();
        Response response = bookingService.createBooking(payload);

        response.then()
                .spec(SpecFactory.jsonResponseSpec(200))
                .body(JsonSchemaValidator.matchesJsonSchemaInClasspath("schemas/create-booking-schema.json"));

        CreateBookingResponse created = response.as(CreateBookingResponse.class);
        trackBookingId(created.getBookingid());

        assertThat(created.getBookingid()).isPositive();
        assertThat(created.getBooking()).isEqualTo(payload);
    }

    @Test(groups = {"smoke", "regression"},
            description = "RB-BOOK-002 & RB-CONTRACT-001: Get booking by ID (JSON) and validate schema")
    public void testGetBookingByIdJson() {
        Booking payload = TestDataFactory.uniqueBooking();
        int id = createAndTrackBooking(payload);

        Response response = bookingService.getBooking(id);
        response.then()
                .spec(SpecFactory.jsonResponseSpec(200))
                .body(JsonSchemaValidator.matchesJsonSchemaInClasspath("schemas/booking-schema.json"));

        Booking fetched = response.as(Booking.class);
        assertThat(fetched).isEqualTo(payload);
    }

    @Test(groups = {"regression"},
            description = "RB-BOOK-003: Full update via PUT using Cookie auth and Basic auth")
    public void testFullUpdateViaPutWithCookieAndBasicAuth() {
        int id = createAndTrackBooking(TestDataFactory.uniqueBooking());

        Booking firstUpdate = TestDataFactory.uniqueBooking();
        Response cookiePut = bookingService.updateBooking(id, firstUpdate);
        cookiePut.then().spec(SpecFactory.jsonResponseSpec(200));
        assertThat(cookiePut.as(Booking.class)).isEqualTo(firstUpdate);

        Booking secondUpdate = TestDataFactory.uniqueBooking();
        Map<String, String> basicHeader = Map.of("Authorization", TokenManager.getBasicAuthHeader());
        Response basicPut = bookingService.updateBookingUnauthenticated(id, basicHeader, secondUpdate);
        basicPut.then().spec(SpecFactory.jsonResponseSpec(200));
        assertThat(basicPut.as(Booking.class)).isEqualTo(secondUpdate);

        Booking persisted = bookingService.getBooking(id).as(Booking.class);
        assertThat(persisted).isEqualTo(secondUpdate);
    }

    @Test(groups = {"regression"},
            description = "RB-BOOK-004: Partial update via PATCH (top-level, nested dates, single sub-field)")
    public void testPartialUpdateViaPatch() {
        Booking initial = TestDataFactory.uniqueBooking();
        int id = createAndTrackBooking(initial);

        Response topLevelPatch = bookingService.partialUpdateBooking(id, Map.of(
                "firstname", "PatchedFirst",
                "additionalneeds", "Early Check-in"
        ));
        topLevelPatch.then().spec(SpecFactory.jsonResponseSpec(200));
        Booking afterTopLevel = topLevelPatch.as(Booking.class);
        assertThat(afterTopLevel.getFirstname()).isEqualTo("PatchedFirst");
        assertThat(afterTopLevel.getAdditionalneeds()).isEqualTo("Early Check-in");
        assertThat(afterTopLevel.getLastname()).isEqualTo(initial.getLastname());

        Response basicPatch = bookingService.partialUpdateBookingUnauthenticated(
                id,
                Map.of("Authorization", TokenManager.getBasicAuthHeader()),
                Map.of("lastname", "BasicPatched"));
        basicPatch.then().spec(SpecFactory.jsonResponseSpec(200));
        assertThat(basicPatch.as(Booking.class).getLastname()).isEqualTo("BasicPatched");

        Response singleSubFieldPatch = bookingService.partialUpdateBooking(id, Map.of(
                "bookingdates", Map.of("checkin", "2026-06-02")
        ));
        singleSubFieldPatch.then().spec(SpecFactory.jsonResponseSpec(200));
        Booking afterDatePatch = singleSubFieldPatch.as(Booking.class);
        assertThat(afterDatePatch.getBookingdates().getCheckin()).isEqualTo("2026-06-02");
        assertThat(afterDatePatch.getBookingdates().getCheckout())
                .isEqualTo(initial.getBookingdates().getCheckout());
    }

    @Test(groups = {"smoke", "regression"},
            description = "RB-BOOK-005: Delete booking returns 201, subsequent GET returns 404, absent from list")
    public void testDeleteBookingAndVerifyRemoval() {
        int id = createAndTrackBooking(TestDataFactory.uniqueBooking());

        Response deleteResponse = bookingService.deleteBooking(id);
        assertThat(deleteResponse.statusCode()).isEqualTo(201);

        Response getAfterDelete = bookingService.getBooking(id);
        assertThat(getAfterDelete.statusCode()).isEqualTo(404);

        List<Integer> allIds = bookingService.getBookingIds().jsonPath().getList("bookingid");
        assertThat(allIds).doesNotContain(id);

        int idForBasicDelete = createAndTrackBooking(TestDataFactory.uniqueBooking());
        Response basicDeleteResp = bookingService.deleteBookingUnauthenticated(
                idForBasicDelete, Map.of("Authorization", TokenManager.getBasicAuthHeader()));
        assertThat(basicDeleteResp.statusCode())
                .as("RB-BOOK-005: DELETE with Basic auth should return 201 Created")
                .isEqualTo(201);
        assertThat(bookingService.getBooking(idForBasicDelete).statusCode()).isEqualTo(404);
    }

    @Test(groups = {"regression"},
            description = "RB-BOOK-006: Chained E2E booking lifecycle across all endpoints")
    public void testEndToEndBookingLifecycle() {
        assertThat(pingService.ping().statusCode()).isEqualTo(201);

        String token = authService.createToken(
                ConfigManager.get("auth.username", "admin"),
                ConfigManager.get("auth.password", "password123")
        ).jsonPath().getString("token");
        assertThat(token).isNotBlank();
        Map<String, String> cookieAuth = Map.of("Cookie", "token=" + token);

        Booking initial = TestDataFactory.uniqueBooking();
        int id = createAndTrackBooking(initial);
        assertThat(bookingService.getBooking(id).as(Booking.class)).isEqualTo(initial);

        Booking fullUpdate = TestDataFactory.uniqueBooking();
        assertThat(bookingService.updateBookingWithHeaders(id, cookieAuth, fullUpdate).statusCode()).isEqualTo(200);

        Response patched = bookingService.partialUpdateBookingWithHeaders(
                id, cookieAuth, Map.of("lastname", "LifecyclePatched"));
        assertThat(patched.statusCode()).isEqualTo(200);
        assertThat(patched.jsonPath().getString("lastname")).isEqualTo("LifecyclePatched");

        assertThat(bookingService.deleteBookingWithHeaders(id, cookieAuth).statusCode()).isEqualTo(201);
        assertThat(bookingService.getBooking(id).statusCode()).isEqualTo(404);
    }

    @Test(groups = {"regression"},
            description = "RB-BOOK-007: XML content negotiation across POST, GET, PUT, PATCH")
    public void testXmlContentNegotiation() {
        Booking initial = TestDataFactory.uniqueBooking();
        String xmlPayload = TestDataFactory.xmlBookingPayload(initial);

        Response createResp = bookingService.createBookingRaw(
                null, "text/xml", "application/xml", xmlPayload);
        createResp.then().spec(SpecFactory.xmlResponseSpec(200));
        int id = createResp.xmlPath().getInt("created-booking.bookingid");
        trackBookingId(id);

        Response getResp = bookingService.getBookingXml(id, "application/xml");
        getResp.then().spec(SpecFactory.xmlResponseSpec(200));
        assertThat(getResp.xmlPath().getString("booking.firstname")).isEqualTo(initial.getFirstname());

        Booking updated = TestDataFactory.uniqueBooking();
        Response putResp = bookingService.updateBookingRaw(
                id, null, "text/xml", "application/xml",
                TestDataFactory.xmlBookingPayload(updated), true);
        putResp.then().spec(SpecFactory.xmlResponseSpec(200));
        assertThat(putResp.xmlPath().getString("booking.firstname")).isEqualTo(updated.getFirstname());

        Response patchResp = bookingService.partialUpdateBookingRaw(
                id, null, "text/xml", "application/xml",
                TestDataFactory.xmlPartialUpdatePayload("XmlPatched", "XmlLast"), true);
        patchResp.then().spec(SpecFactory.xmlResponseSpec(200));
        assertThat(patchResp.xmlPath().getString("booking.firstname")).isEqualTo("XmlPatched");
    }

    @Test(groups = {"regression"},
            description = "RB-BOOK-008: Mixed JSON <-> XML content negotiation")
    public void testMixedJsonAndXmlNegotiation() {
        Booking initial = TestDataFactory.uniqueBooking();
        int id = createAndTrackBooking(initial);

        Response getXml = bookingService.getBookingXml(id, "application/xml");
        getXml.then().spec(SpecFactory.xmlResponseSpec(200));
        assertThat(getXml.xmlPath().getString("booking.firstname")).isEqualTo(initial.getFirstname());

        Booking xmlUpdated = TestDataFactory.uniqueBooking();
        Response putXml = bookingService.updateBookingRaw(
                id, null, "text/xml", "application/xml",
                TestDataFactory.xmlBookingPayload(xmlUpdated), true);
        putXml.then().spec(SpecFactory.xmlResponseSpec(200));

        Response getJson = bookingService.getBooking(id);
        getJson.then().spec(SpecFactory.jsonResponseSpec(200));
        assertThat(getJson.as(Booking.class).getFirstname()).isEqualTo(xmlUpdated.getFirstname());

        Booking jsonToXml = TestDataFactory.uniqueBooking();
        Response postJsonAcceptXml = bookingService.createBookingRaw(
                null, "application/json", "application/xml", jsonToXml);
        postJsonAcceptXml.then().spec(SpecFactory.xmlResponseSpec(200));
        trackBookingId(postJsonAcceptXml.xmlPath().getInt("created-booking.bookingid"));

        Booking xmlToJson = TestDataFactory.uniqueBooking();
        Response postXmlAcceptJson = bookingService.createBookingRaw(
                null, "text/xml", "application/json", TestDataFactory.xmlBookingPayload(xmlToJson));
        postXmlAcceptJson.then().spec(SpecFactory.jsonResponseSpec(200));
        trackBookingId(postXmlAcceptJson.jsonPath().getInt("bookingid"));
    }

    @Test(groups = {"regression"},
            description = "RB-BOOK-009: Non-idempotent POST /booking duplicate payloads create distinct IDs")
    public void testDuplicatePostCreatesDistinctBookingIds() {
        Booking payload = TestDataFactory.uniqueBooking();
        int id1 = createAndTrackBooking(payload);
        int id2 = createAndTrackBooking(payload);

        assertThat(id1).isPositive();
        assertThat(id2).isPositive().isNotEqualTo(id1);
    }

    @Test(groups = {"regression"},
            description = "RB-CONTRACT-002: Response headers and error payload hygiene")
    public void testResponseHeadersAndErrorPayloadHygiene() {
        Response notFound = bookingService.getBooking(999999999);
        assertThat(notFound.statusCode()).isEqualTo(404);
        assertThat(notFound.asString())
                .doesNotContain("Exception")
                .doesNotContain("at com.")
                .doesNotContain("node_modules");

        Response forbidden = bookingService.deleteBookingUnauthenticated(1, null);
        assertThat(forbidden.statusCode()).isEqualTo(403);
        assertThat(forbidden.asString())
                .doesNotContain("Exception")
                .doesNotContain("node_modules");
    }

    @Test(dataProvider = "bookingProfiles", groups = {"regression"},
            description = "RB-DDT-001: Data-driven booking profiles from bookings-data.json")
    public void testDataDrivenBookingCreation(Booking profile) {
        int id = createAndTrackBooking(profile);
        Response fetched = bookingService.getBooking(id);
        fetched.then().spec(SpecFactory.jsonResponseSpec(200));
        assertThat(fetched.as(Booking.class)).isEqualTo(profile);
    }

    @Test(groups = {"regression"},
            description = "RB-BOUND-003: Same-day and historical date bookings persist accurately")
    public void testSameDayAndHistoricalDateBookings() {
        Booking sameDay = TestDataFactory.bookingWithDates(
                "Same-" + TestDataFactory.uniqueSuffix(), "Day", "2026-07-01", "2026-07-01");
        int sameDayId = createAndTrackBooking(sameDay);
        assertThat(bookingService.getBooking(sameDayId).as(Booking.class).getBookingdates())
                .isEqualTo(new BookingDates("2026-07-01", "2026-07-01"));

        Booking historical = TestDataFactory.bookingWithDates(
                "Hist-" + TestDataFactory.uniqueSuffix(), "Guest", "2015-01-01", "2015-01-05");
        int histId = createAndTrackBooking(historical);
        assertThat(bookingService.getBooking(histId).as(Booking.class).getBookingdates())
                .isEqualTo(new BookingDates("2015-01-01", "2015-01-05"));
    }

    @Test(groups = {"regression"},
            description = "RB-BOUND-004: XML special character and entity escaping round-trip")
    public void testXmlEntityEscapingRoundTrip() {
        String xml = TestDataFactory.rawXmlBookingPayload(
                "Ann &amp; Bob &lt;VIP&gt;",
                "Escaped",
                180,
                true,
                "2026-09-01",
                "2026-09-03",
                "Kosher &amp; Gluten-Free"
        );
        Response createResp = bookingService.createBookingRaw(null, "text/xml", "application/xml", xml);
        createResp.then().spec(SpecFactory.xmlResponseSpec(200));
        int id = createResp.xmlPath().getInt("created-booking.bookingid");
        trackBookingId(id);

        Response getResp = bookingService.getBookingXml(id, "application/xml");
        getResp.then().spec(SpecFactory.xmlResponseSpec(200));
        assertThat(getResp.xmlPath().getString("booking.firstname")).isEqualTo("Ann & Bob <VIP>");
    }
}
