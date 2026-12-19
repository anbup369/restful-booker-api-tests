package com.herokuapp.restfulbooker.base;

import com.herokuapp.restfulbooker.config.ConfigManager;
import com.herokuapp.restfulbooker.mock.LocalMockServer;
import com.herokuapp.restfulbooker.services.AuthService;
import com.herokuapp.restfulbooker.services.BookingService;
import com.herokuapp.restfulbooker.services.PingService;
import com.herokuapp.restfulbooker.utils.RetryUtils;
import io.restassured.response.Response;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.AfterSuite;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.BeforeSuite;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Base test class managing mock server lifecycle, pre-suite health check, and thread-safe booking cleanup.
 */
public abstract class BaseTest {

    private static LocalMockServer mockServer;
    private static final ThreadLocal<List<Integer>> CREATED_BOOKING_IDS = ThreadLocal.withInitial(ArrayList::new);

    protected PingService pingService;
    protected AuthService authService;
    protected BookingService bookingService;

    @BeforeSuite(alwaysRun = true)
    public void beforeSuite() {
        if ("mock".equalsIgnoreCase(ConfigManager.getEnv())) {
            int port = URI.create(ConfigManager.get("base.url")).getPort();
            mockServer = new LocalMockServer();
            mockServer.start(port > 0 ? port : 8080);
        }

        Response health = RetryUtils.executeWithRetry(() -> new PingService().ping(), 3, 1000);
        assertThat(health.statusCode())
                .as("Pre-suite health check GET /ping should return 201 Created")
                .isEqualTo(201);
    }

    @AfterSuite(alwaysRun = true)
    public void afterSuite() {
        if (mockServer != null) {
            mockServer.stop();
        }
    }

    @BeforeClass(alwaysRun = true)
    public void setUpServices() {
        pingService = new PingService();
        authService = new AuthService();
        bookingService = new BookingService();
    }

    protected void trackBookingId(int bookingId) {
        if (bookingId > 0) {
            CREATED_BOOKING_IDS.get().add(bookingId);
        }
    }

    protected int createAndTrackBooking(Object payload) {
        Response response = bookingService.createBooking(payload);
        assertThat(response.statusCode()).isEqualTo(200);
        int id = response.jsonPath().getInt("bookingid");
        trackBookingId(id);
        return id;
    }

    @AfterMethod(alwaysRun = true)
    public void cleanupCreatedBookings() {
        List<Integer> ids = CREATED_BOOKING_IDS.get();
        if (ids != null && !ids.isEmpty() && bookingService != null) {
            for (Integer id : ids) {
                try {
                    bookingService.deleteBooking(id);
                } catch (Exception ignored) {
                    // Best-effort cleanup if booking was already deleted by the test
                }
            }
            ids.clear();
        }
        CREATED_BOOKING_IDS.remove();
    }
}
