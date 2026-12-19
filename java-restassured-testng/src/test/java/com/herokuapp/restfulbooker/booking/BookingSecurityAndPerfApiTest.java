package com.herokuapp.restfulbooker.booking;

import com.herokuapp.restfulbooker.auth.TokenManager;
import com.herokuapp.restfulbooker.base.BaseTest;
import com.herokuapp.restfulbooker.config.ConfigManager;
import com.herokuapp.restfulbooker.models.Booking;
import com.herokuapp.restfulbooker.models.BookingDates;
import com.herokuapp.restfulbooker.specs.SpecFactory;
import com.herokuapp.restfulbooker.utils.RetryUtils;
import com.herokuapp.restfulbooker.utils.TestDataFactory;
import io.restassured.RestAssured;
import io.restassured.config.LogConfig;
import io.restassured.response.Response;
import org.testng.annotations.Test;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Security, i18n, concurrency, resilience, and performance SLA tests
 * (RB-SEC-001 to RB-SEC-005, RB-I18N-001, RB-I18N-002, RB-CONC-001, RB-CONC-002, RB-RES-001, RB-PERF-001).
 */
public class BookingSecurityAndPerfApiTest extends BaseTest {

    @Test(groups = {"security", "regression"},
            description = "RB-SEC-001: SQL injection payload on POST /auth never issues a token")
    public void testSqlInjectionOnAuthRejected() {
        Response sqlAuth = authService.createToken("' OR 1=1 --", "' OR 1=1 --");
        assertThat(sqlAuth.statusCode()).isIn(400, 401);
        assertThat(sqlAuth.jsonPath().getString("token")).isNull();
    }

    @Test(groups = {"security", "regression"},
            description = "RB-SEC-001: NoSQL injection payload on POST /auth never issues a token")
    public void testNoSqlInjectionOnAuthRejected() {
        Response nosqlAuth = authService.createToken(Map.of(
                "username", Map.of("$ne", ""),
                "password", Map.of("$ne", "")
        ));
        assertThat(nosqlAuth.statusCode()).isIn(400, 401);
        assertThat(nosqlAuth.jsonPath().getString("token")).isNull();
    }

    @Test(groups = {"security", "regression"},
            description = "RB-SEC-001: SQL injection payload on GET /booking does not leak records or return 500")
    public void testSqlInjectionOnSearchDoesNotLeakRecords() {
        Response sqlSearch = bookingService.getBookingIds(Map.of("firstname", "' OR '1'='1"));
        assertThat(sqlSearch.statusCode()).isIn(200, 400);
        if (sqlSearch.statusCode() == 200) {
            assertThat(sqlSearch.jsonPath().getList("$")).isEmpty();
        }
    }

    @Test(groups = {"security", "regression"},
            description = "RB-SEC-001: SQL injection payload on POST /booking is handled safely without 500")
    public void testSqlInjectionOnCreateBookingHandledSafely() {
        Booking sqlBooking = TestDataFactory.uniqueBooking();
        sqlBooking.setFirstname("' OR '1'='1");
        Response sqlCreate = bookingService.createBooking(sqlBooking);
        assertThat(sqlCreate.statusCode()).isIn(200, 400);
        if (sqlCreate.statusCode() == 200) {
            trackBookingId(sqlCreate.jsonPath().getInt("bookingid"));
        }
    }

    @Test(groups = {"security", "regression"},
            description = "RB-SEC-002: XSS payload handled safely as JSON without 500 or text/html")
    public void testXssPayloadHandledAsJson() {
        Booking xssBooking = TestDataFactory.uniqueBooking();
        xssBooking.setFirstname("<script>alert(1)</script>");
        int id = createAndTrackBooking(xssBooking);

        Response getResp = bookingService.getBooking(id);
        getResp.then().spec(SpecFactory.jsonResponseSpec(200));
        assertThat(getResp.contentType()).contains("application/json").doesNotContain("text/html");
    }

    @Test(groups = {"security", "regression"},
            description = "RB-SEC-003: Oversized 10KB+ payload handled gracefully without 500")
    public void testOversizedPayloadHandledGracefully() {
        Booking large = TestDataFactory.uniqueBooking();
        large.setAdditionalneeds("A".repeat(10_240));

        Response response = bookingService.createBooking(large);
        assertThat(response.statusCode()).isIn(200, 400, 413);
        if (response.statusCode() == 200) {
            trackBookingId(response.jsonPath().getInt("bookingid"));
        }
    }

    @Test(groups = {"security", "regression"},
            description = "RB-SEC-004: Sensitive data redaction config and X-Correlation-ID propagation")
    public void testCorrelationIdAndRedaction() {
        String correlationId = UUID.randomUUID().toString();
        String token = TokenManager.getToken();
        int id = createAndTrackBooking(TestDataFactory.uniqueBooking());

        ByteArrayOutputStream logBuffer = new ByteArrayOutputStream();
        PrintStream captureStream = new PrintStream(logBuffer, true, StandardCharsets.UTF_8);

        Response resp = RestAssured.given()
                .baseUri(ConfigManager.get("base.url"))
                .config(RestAssured.config().logConfig(
                        LogConfig.logConfig()
                                .defaultStream(captureStream)
                                .blacklistHeaders(java.util.Set.of("Authorization", "Cookie"))))
                .header("X-Correlation-ID", correlationId)
                .header("Cookie", "token=" + token)
                .contentType("application/json")
                .accept("application/json")
                .body(TestDataFactory.uniqueBooking())
                .log().all()
                .when()
                .put("/booking/" + id)
                .andReturn();

        assertThat(resp.statusCode()).isEqualTo(200);
        String logged = logBuffer.toString(StandardCharsets.UTF_8);
        assertThat(logged)
                .contains("X-Correlation-ID=" + correlationId)
                .contains("Cookie=[ BLACKLISTED ]")
                .doesNotContain(token);
    }

    @Test(groups = {"security"},
            description = "RB-SEC-005: Auth response is not marked publicly cacheable")
    public void testAuthResponseCacheHeaders() {
        Response response = authService.createToken(
                ConfigManager.get("auth.username", "admin"),
                ConfigManager.get("auth.password", "password123")
        );
        assertThat(response.statusCode()).isEqualTo(200);
        String cacheControl = response.getHeader("Cache-Control");
        if (cacheControl != null) {
            assertThat(cacheControl.toLowerCase()).doesNotContain("public");
        }
    }

    @Test(groups = {"security", "regression"},
            description = "RB-SEC-006: Sequential POST /booking calls should not issue predictable auto-incrementing IDs")
    public void testBookingIdsNotPredictablySequential() {
        int id1 = createAndTrackBooking(TestDataFactory.uniqueBooking());
        int id2 = createAndTrackBooking(TestDataFactory.uniqueBooking());

        assertThat(Math.abs(id2 - id1))
                .as("RB-SEC-006: Booking IDs should not be predictable sequential integers (id1=%d, id2=%d)", id1, id2)
                .isGreaterThan(10);
    }

    @Test(groups = {"regression"},
            description = "RB-I18N-001: Unicode, accented characters, and emojis round-trip accurately")
    public void testUnicodeAndEmojiRoundTrip() {
        Booking i18n = TestDataFactory.i18nBooking();
        int id = createAndTrackBooking(i18n);

        Booking fetched = bookingService.getBooking(id).as(Booking.class);
        assertThat(fetched).isEqualTo(i18n);
    }

    @Test(groups = {"regression"},
            description = "RB-I18N-002: URL-reserved characters and extreme date/price boundaries")
    public void testUrlReservedCharsAndExtremeBoundaries() {
        Booking extreme = new Booking(
                "A&B=C?D#E",
                "Smith/Jr",
                999_999,
                true,
                new BookingDates("2026-01-01", "2099-12-31"),
                "Special?Chars&More"
        );
        int id = createAndTrackBooking(extreme);

        List<Integer> found = bookingService.getBookingIds(Map.of("firstname", "A&B=C?D#E"))
                .jsonPath().getList("bookingid");
        assertThat(found).contains(id);
        assertThat(bookingService.getBooking(id).as(Booking.class).getTotalprice()).isEqualTo(999_999);
    }

    @Test(groups = {"regression"},
            description = "RB-CONC-001: Parallel booking creation yields unique IDs without 5xx")
    public void testConcurrentBookingCreation() throws Exception {
        int count = "mock".equalsIgnoreCase(ConfigManager.getEnv()) ? 8 : 4;
        ExecutorService pool = Executors.newFixedThreadPool(count);
        List<Callable<Integer>> tasks = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            tasks.add(() -> {
                Response r = bookingService.createBooking(TestDataFactory.uniqueBooking());
                assertThat(r.statusCode()).isEqualTo(200);
                return r.jsonPath().getInt("bookingid");
            });
        }
        try {
            List<Future<Integer>> futures = pool.invokeAll(tasks);
            List<Integer> createdIds = new ArrayList<>();
            for (Future<Integer> f : futures) {
                int id = f.get();
                trackBookingId(id);
                createdIds.add(id);
            }
            assertThat(createdIds).doesNotHaveDuplicates().hasSize(count);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test(groups = {"regression"},
            description = "RB-CONC-002: Concurrent PUT and DELETE on same booking never returns 5xx")
    public void testConcurrentPutAndDeleteOnSameBooking() throws Exception {
        int id = createAndTrackBooking(TestDataFactory.uniqueBooking());
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<Integer> putFuture = pool.submit(
                    () -> bookingService.updateBooking(id, TestDataFactory.uniqueBooking()).statusCode());
            Future<Integer> deleteFuture = pool.submit(
                    () -> bookingService.deleteBooking(id).statusCode());

            int putStatus = putFuture.get();
            int deleteStatus = deleteFuture.get();

            assertThat(putStatus).isIn(200, 404, 405, 409).isLessThan(500);
            assertThat(deleteStatus).isIn(201, 404).isLessThan(500);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test(groups = {"mock", "regression"},
            description = "RB-RES-001: RetryUtils recovers from transient 503 responses")
    public void testRetryResilienceOnTransient503() {
        Response response = RetryUtils.executeWithRetry(
                () -> pingService.pingWithHeaders(Map.of("X-Mock-Scenario", "transient-503")),
                4,
                100
        );
        assertThat(response.statusCode()).isEqualTo(201);
    }

    @Test(groups = {"performance", "mock"},
            description = "RB-PERF-001: Response time SLA checks across /ping, /auth, /booking")
    public void testResponseTimeSla() {
        long slaMs = "mock".equalsIgnoreCase(ConfigManager.getEnv()) ? 500L : 5000L;

        Response ping = pingService.ping();
        assertThat(ping.statusCode()).isEqualTo(201);
        assertThat(ping.time()).isLessThan(slaMs);

        Response auth = authService.createToken(
                ConfigManager.get("auth.username", "admin"),
                ConfigManager.get("auth.password", "password123")
        );
        assertThat(auth.statusCode()).isEqualTo(200);
        assertThat(auth.time()).isLessThan(slaMs);

        int id = createAndTrackBooking(TestDataFactory.uniqueBooking());
        Response get = bookingService.getBooking(id);
        assertThat(get.statusCode()).isEqualTo(200);
        assertThat(get.time()).isLessThan(slaMs);
    }
}
