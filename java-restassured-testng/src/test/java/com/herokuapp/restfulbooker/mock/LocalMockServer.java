package com.herokuapp.restfulbooker.mock;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.herokuapp.restfulbooker.models.Booking;
import com.herokuapp.restfulbooker.models.BookingDates;
import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.StringReader;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Stateful in-memory mock server for Restful-Booker implementing standard HTTP/REST semantics.
 */
public final class LocalMockServer {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String VALID_BASIC_AUTH = "Basic " + Base64.getEncoder()
            .encodeToString("admin:password123".getBytes(StandardCharsets.UTF_8));

    private HttpServer server;
    private final Map<Integer, Booking> bookings = new ConcurrentHashMap<>();
    private final Set<String> validTokens = ConcurrentHashMap.newKeySet();
    private final AtomicInteger idSequence = new AtomicInteger(1);
    private final AtomicInteger transientFailCounter = new AtomicInteger(0);

    public synchronized void start(int port) {
        if (server != null) {
            return;
        }
        seedBaselineData();
        try {
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 0);
            server.createContext("/ping", this::handlePing);
            server.createContext("/auth", this::handleAuth);
            server.createContext("/booking", this::handleBooking);
            server.setExecutor(Executors.newFixedThreadPool(8));
            server.start();
        } catch (IOException e) {
            throw new IllegalStateException("Failed to start LocalMockServer on port " + port, e);
        }
    }

    public synchronized void stop() {
        if (server != null) {
            server.stop(0);
            server = null;
            bookings.clear();
            validTokens.clear();
        }
    }

    private void seedBaselineData() {
        bookings.clear();
        validTokens.clear();
        idSequence.set(1);
        transientFailCounter.set(0);
        bookings.put(idSequence.getAndIncrement(), new Booking(
                "Sally", "Brown", 111, true,
                new BookingDates("2026-02-01", "2026-02-05"), "Breakfast"));
        bookings.put(idSequence.getAndIncrement(), new Booking(
                "Mark", "Winteringham", 222, false,
                new BookingDates("2026-03-10", "2026-03-15"), "Lunch"));
    }

    private void handlePing(HttpExchange exchange) throws IOException {
        if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
            exchange.getResponseHeaders().set("Allow", "GET");
            sendText(exchange, 405, "Method Not Allowed");
            return;
        }
        String scenario = exchange.getRequestHeaders().getFirst("X-Mock-Scenario");
        if ("transient-503".equalsIgnoreCase(scenario)) {
            int count = transientFailCounter.incrementAndGet();
            if (count <= 2) {
                sendText(exchange, 503, "Service Unavailable");
                return;
            }
            transientFailCounter.set(0);
        }
        sendText(exchange, 201, "Created");
    }

    private void handleAuth(HttpExchange exchange) throws IOException {
        if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendText(exchange, 405, "Method Not Allowed");
            return;
        }
        String contentType = headerValue(exchange.getRequestHeaders(), "Content-Type");
        if (contentType == null || !contentType.toLowerCase(Locale.ROOT).contains("application/json")) {
            sendJson(exchange, 415, Map.of("error", "Unsupported Media Type"));
            return;
        }
        String body = readBody(exchange.getRequestBody());
        Map<String, Object> payload;
        try {
            payload = MAPPER.readValue(body, new TypeReference<>() {});
        } catch (Exception e) {
            sendJson(exchange, 400, Map.of("error", "Malformed JSON"));
            return;
        }
        Object rawUser = payload.get("username");
        Object rawPass = payload.get("password");
        if (!(rawUser instanceof String username) || !(rawPass instanceof String password)
                || username.isBlank() || password.isBlank()) {
            sendJson(exchange, 400, Map.of("error", "username and password are required"));
            return;
        }
        if ("admin".equals(username) && "password123".equals(password)) {
            String token = UUID.randomUUID().toString().replace("-", "").substring(0, 15);
            validTokens.add(token);
            exchange.getResponseHeaders().set("Cache-Control", "no-store");
            sendJson(exchange, 200, Map.of("token", token));
            return;
        }
        sendJson(exchange, 401, Map.of("reason", "Bad credentials"));
    }

    private void handleBooking(HttpExchange exchange) throws IOException {
        String path = exchange.getRequestURI().getPath();
        String method = exchange.getRequestMethod().toUpperCase(Locale.ROOT);

        if ("/booking".equals(path) || "/booking/".equals(path)) {
            if ("GET".equals(method)) {
                handleListBookings(exchange);
            } else if ("POST".equals(method)) {
                handleCreateBooking(exchange);
            } else {
                sendText(exchange, 405, "Method Not Allowed");
            }
            return;
        }

        if (!path.startsWith("/booking/")) {
            sendText(exchange, 404, "Not Found");
            return;
        }

        String rawId = path.substring("/booking/".length());
        int id;
        try {
            id = Integer.parseInt(rawId);
        } catch (NumberFormatException e) {
            sendJson(exchange, 400, Map.of("error", "Invalid booking ID"));
            return;
        }
        if (id <= 0) {
            sendJson(exchange, 404, Map.of("error", "Not Found"));
            return;
        }

        switch (method) {
            case "GET" -> handleGetBooking(exchange, id);
            case "PUT" -> handlePutBooking(exchange, id);
            case "PATCH" -> handlePatchBooking(exchange, id);
            case "DELETE" -> handleDeleteBooking(exchange, id);
            default -> sendText(exchange, 405, "Method Not Allowed");
        }
    }

    private void handleListBookings(HttpExchange exchange) throws IOException {
        Map<String, String> query = parseQuery(exchange.getRequestURI().getRawQuery());
        String checkinFilter = query.get("checkin");
        String checkoutFilter = query.get("checkout");
        if ((checkinFilter != null && !isValidDate(checkinFilter))
                || (checkoutFilter != null && !isValidDate(checkoutFilter))) {
            sendJson(exchange, 400, Map.of("error", "Invalid date filter"));
            return;
        }

        String firstnameFilter = query.get("firstname");
        String lastnameFilter = query.get("lastname");

        List<Map<String, Integer>> result = new ArrayList<>();
        for (Map.Entry<Integer, Booking> entry : bookings.entrySet()) {
            Booking b = entry.getValue();
            if (firstnameFilter != null && !firstnameFilter.equals(b.getFirstname())) {
                continue;
            }
            if (lastnameFilter != null && !lastnameFilter.equals(b.getLastname())) {
                continue;
            }
            if (checkinFilter != null && b.getBookingdates().getCheckin().compareTo(checkinFilter) < 0) {
                continue;
            }
            if (checkoutFilter != null && b.getBookingdates().getCheckout().compareTo(checkoutFilter) > 0) {
                continue;
            }
            result.add(Map.of("bookingid", entry.getKey()));
        }
        sendJson(exchange, 200, result);
    }

    private void handleGetBooking(HttpExchange exchange, int id) throws IOException {
        String accept = headerValue(exchange.getRequestHeaders(), "Accept");
        if (!isAcceptable(accept)) {
            sendText(exchange, 406, "Not Acceptable");
            return;
        }
        Booking booking = bookings.get(id);
        if (booking == null) {
            sendText(exchange, 404, "Not Found");
            return;
        }
        if (wantsXml(accept)) {
            sendXml(exchange, 200, toXml(booking));
        } else {
            sendJson(exchange, 200, booking);
        }
    }

    private void handleCreateBooking(HttpExchange exchange) throws IOException {
        String accept = headerValue(exchange.getRequestHeaders(), "Accept");
        if (!isAcceptable(accept)) {
            sendText(exchange, 406, "Not Acceptable");
            return;
        }
        String contentType = headerValue(exchange.getRequestHeaders(), "Content-Type");
        if (!isSupportedRequestType(contentType)) {
            sendText(exchange, 415, "Unsupported Media Type");
            return;
        }
        String rawBody = readBody(exchange.getRequestBody());
        Booking parsed;
        try {
            parsed = isXmlType(contentType) ? parseXmlBooking(rawBody, true) : parseJsonBooking(rawBody, true);
        } catch (IllegalArgumentException e) {
            sendJson(exchange, 400, Map.of("error", e.getMessage()));
            return;
        }
        int id = generateNonSequentialId();
        bookings.put(id, parsed);

        if (wantsXml(accept)) {
            String xml = "<created-booking><bookingid>" + id + "</bookingid>" + toXml(parsed) + "</created-booking>";
            sendXml(exchange, 200, xml);
        } else {
            Map<String, Object> response = new HashMap<>();
            response.put("bookingid", id);
            response.put("booking", parsed);
            sendJson(exchange, 200, response);
        }
    }

    private void handlePutBooking(HttpExchange exchange, int id) throws IOException {
        if (!isAuthorized(exchange.getRequestHeaders())) {
            sendText(exchange, 403, "Forbidden");
            return;
        }
        String accept = headerValue(exchange.getRequestHeaders(), "Accept");
        if (!isAcceptable(accept)) {
            sendText(exchange, 406, "Not Acceptable");
            return;
        }
        String contentType = headerValue(exchange.getRequestHeaders(), "Content-Type");
        if (!isSupportedRequestType(contentType)) {
            sendText(exchange, 415, "Unsupported Media Type");
            return;
        }
        if (!bookings.containsKey(id)) {
            sendText(exchange, 404, "Not Found");
            return;
        }
        String rawBody = readBody(exchange.getRequestBody());
        Booking updated;
        try {
            updated = isXmlType(contentType) ? parseXmlBooking(rawBody, true) : parseJsonBooking(rawBody, true);
        } catch (IllegalArgumentException e) {
            sendJson(exchange, 400, Map.of("error", e.getMessage()));
            return;
        }
        bookings.put(id, updated);
        if (wantsXml(accept)) {
            sendXml(exchange, 200, toXml(updated));
        } else {
            sendJson(exchange, 200, updated);
        }
    }

    private void handlePatchBooking(HttpExchange exchange, int id) throws IOException {
        if (!isAuthorized(exchange.getRequestHeaders())) {
            sendText(exchange, 403, "Forbidden");
            return;
        }
        String accept = headerValue(exchange.getRequestHeaders(), "Accept");
        if (!isAcceptable(accept)) {
            sendText(exchange, 406, "Not Acceptable");
            return;
        }
        String contentType = headerValue(exchange.getRequestHeaders(), "Content-Type");
        if (!isSupportedRequestType(contentType)) {
            sendText(exchange, 415, "Unsupported Media Type");
            return;
        }
        Booking existing = bookings.get(id);
        if (existing == null) {
            sendText(exchange, 404, "Not Found");
            return;
        }
        String rawBody = readBody(exchange.getRequestBody());
        Booking merged;
        try {
            merged = isXmlType(contentType)
                    ? mergeXmlBooking(existing, rawBody)
                    : mergeJsonBooking(existing, rawBody);
        } catch (IllegalArgumentException e) {
            sendJson(exchange, 400, Map.of("error", e.getMessage()));
            return;
        }
        bookings.put(id, merged);
        if (wantsXml(accept)) {
            sendXml(exchange, 200, toXml(merged));
        } else {
            sendJson(exchange, 200, merged);
        }
    }

    private void handleDeleteBooking(HttpExchange exchange, int id) throws IOException {
        if (!isAuthorized(exchange.getRequestHeaders())) {
            sendText(exchange, 403, "Forbidden");
            return;
        }
        Booking removed = bookings.remove(id);
        if (removed == null) {
            sendText(exchange, 404, "Not Found");
            return;
        }
        sendText(exchange, 201, "Created");
    }

    private boolean isAuthorized(Headers headers) {
        String cookie = headerValue(headers, "Cookie");
        if (cookie != null) {
            String token = extractCookieToken(cookie);
            return token != null && validTokens.contains(token);
        }
        String auth = headerValue(headers, "Authorization");
        return VALID_BASIC_AUTH.equals(auth);
    }

    private static String extractCookieToken(String cookieHeader) {
        for (String part : cookieHeader.split(";")) {
            String trimmed = part.trim();
            if (trimmed.startsWith("token=")) {
                return trimmed.substring("token=".length()).trim();
            }
        }
        return null;
    }

    private Booking parseJsonBooking(String rawBody, boolean requireAllFields) {
        Map<String, Object> map;
        try {
            map = MAPPER.readValue(rawBody, new TypeReference<>() {});
        } catch (Exception e) {
            throw new IllegalArgumentException("Malformed JSON");
        }
        if (requireAllFields) {
            String firstname = requireNonBlankString(map, "firstname");
            String lastname = requireNonBlankString(map, "lastname");
            int totalprice = requireNonNegativeInt(map, "totalprice");
            boolean depositpaid = requireBoolean(map, "depositpaid");
            BookingDates dates = requireBookingDates(map.get("bookingdates"));
            String additionalneeds = map.get("additionalneeds") instanceof String s ? s : null;
            return new Booking(firstname, lastname, totalprice, depositpaid, dates, additionalneeds);
        }
        throw new IllegalArgumentException("Unsupported mode");
    }

    @SuppressWarnings("unchecked")
    private Booking mergeJsonBooking(Booking existing, String rawBody) {
        Map<String, Object> patch;
        try {
            patch = MAPPER.readValue(rawBody, new TypeReference<>() {});
        } catch (Exception e) {
            throw new IllegalArgumentException("Malformed JSON");
        }
        if (patch.isEmpty()) {
            throw new IllegalArgumentException("Empty PATCH payload");
        }
        String firstname = patch.containsKey("firstname") ? requireNonBlankString(patch, "firstname") : existing.getFirstname();
        String lastname = patch.containsKey("lastname") ? requireNonBlankString(patch, "lastname") : existing.getLastname();
        Integer totalprice = patch.containsKey("totalprice") ? requireNonNegativeInt(patch, "totalprice") : existing.getTotalprice();
        Boolean depositpaid = patch.containsKey("depositpaid") ? requireBoolean(patch, "depositpaid") : existing.getDepositpaid();
        BookingDates dates = new BookingDates(existing.getBookingdates().getCheckin(), existing.getBookingdates().getCheckout());
        if (patch.containsKey("bookingdates") && patch.get("bookingdates") instanceof Map<?, ?> datePatchRaw) {
            Map<String, Object> datePatch = (Map<String, Object>) datePatchRaw;
            if (datePatch.containsKey("checkin")) {
                dates.setCheckin(requireDateString(datePatch, "checkin"));
            }
            if (datePatch.containsKey("checkout")) {
                dates.setCheckout(requireDateString(datePatch, "checkout"));
            }
            validateDateOrder(dates.getCheckin(), dates.getCheckout());
        }
        String additionalneeds = patch.containsKey("additionalneeds")
                ? (patch.get("additionalneeds") instanceof String s ? s : null)
                : existing.getAdditionalneeds();
        return new Booking(firstname, lastname, totalprice, depositpaid, dates, additionalneeds);
    }

    private Booking parseXmlBooking(String rawBody, boolean requireAllFields) {
        Element root = parseXmlRoot(rawBody);
        String firstname = xmlText(root, "firstname");
        String lastname = xmlText(root, "lastname");
        String priceText = xmlText(root, "totalprice");
        String depositText = xmlText(root, "depositpaid");
        String checkin = xmlText(root, "checkin");
        String checkout = xmlText(root, "checkout");
        String additionalneeds = xmlText(root, "additionalneeds");
        if (requireAllFields && (isBlank(firstname) || isBlank(lastname) || isBlank(priceText)
                || isBlank(depositText) || isBlank(checkin) || isBlank(checkout))) {
            throw new IllegalArgumentException("Missing required XML fields");
        }
        int totalprice;
        try {
            totalprice = Integer.parseInt(priceText);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Invalid totalprice");
        }
        validateDateOrder(checkin, checkout);
        return new Booking(firstname, lastname, totalprice, Boolean.parseBoolean(depositText),
                new BookingDates(checkin, checkout), additionalneeds);
    }

    private Booking mergeXmlBooking(Booking existing, String rawBody) {
        Element root = parseXmlRoot(rawBody);
        String firstname = orDefault(xmlText(root, "firstname"), existing.getFirstname());
        String lastname = orDefault(xmlText(root, "lastname"), existing.getLastname());
        String priceText = xmlText(root, "totalprice");
        Integer totalprice = priceText != null ? Integer.parseInt(priceText) : existing.getTotalprice();
        String depositText = xmlText(root, "depositpaid");
        Boolean depositpaid = depositText != null ? Boolean.parseBoolean(depositText) : existing.getDepositpaid();
        String checkin = orDefault(xmlText(root, "checkin"), existing.getBookingdates().getCheckin());
        String checkout = orDefault(xmlText(root, "checkout"), existing.getBookingdates().getCheckout());
        validateDateOrder(checkin, checkout);
        String additionalneeds = orDefault(xmlText(root, "additionalneeds"), existing.getAdditionalneeds());
        return new Booking(firstname, lastname, totalprice, depositpaid,
                new BookingDates(checkin, checkout), additionalneeds);
    }

    private static Element parseXmlRoot(String rawBody) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            Document doc = factory.newDocumentBuilder().parse(new InputSource(new StringReader(rawBody)));
            return doc.getDocumentElement();
        } catch (Exception e) {
            throw new IllegalArgumentException("Malformed XML");
        }
    }

    private static String xmlText(Element root, String tag) {
        NodeList nodes = root.getElementsByTagName(tag);
        if (nodes.getLength() == 0) {
            return null;
        }
        return nodes.item(0).getTextContent();
    }

    private static String requireNonBlankString(Map<String, Object> map, String key) {
        Object val = map.get(key);
        if (!(val instanceof String s) || s.isBlank()) {
            throw new IllegalArgumentException("Invalid or missing string: " + key);
        }
        return s;
    }

    private static int requireNonNegativeInt(Map<String, Object> map, String key) {
        Object val = map.get(key);
        if (!(val instanceof Number num) || (num instanceof Double) || (num instanceof Float)) {
            throw new IllegalArgumentException("Invalid integer: " + key);
        }
        int intVal = num.intValue();
        if (intVal < 0) {
            throw new IllegalArgumentException("Negative totalprice");
        }
        return intVal;
    }

    private static boolean requireBoolean(Map<String, Object> map, String key) {
        Object val = map.get(key);
        if (!(val instanceof Boolean b)) {
            throw new IllegalArgumentException("Invalid boolean: " + key);
        }
        return b;
    }

    @SuppressWarnings("unchecked")
    private static BookingDates requireBookingDates(Object raw) {
        if (!(raw instanceof Map<?, ?> rawMap)) {
            throw new IllegalArgumentException("Missing bookingdates");
        }
        Map<String, Object> map = (Map<String, Object>) rawMap;
        String checkin = requireDateString(map, "checkin");
        String checkout = requireDateString(map, "checkout");
        validateDateOrder(checkin, checkout);
        return new BookingDates(checkin, checkout);
    }

    private static String requireDateString(Map<String, Object> map, String key) {
        String date = requireNonBlankString(map, key);
        if (!isValidDate(date)) {
            throw new IllegalArgumentException("Invalid date format: " + key);
        }
        return date;
    }

    private static boolean isValidDate(String date) {
        try {
            LocalDate.parse(date);
            return true;
        } catch (DateTimeParseException e) {
            return false;
        }
    }

    private static void validateDateOrder(String checkin, String checkout) {
        if (!isValidDate(checkin) || !isValidDate(checkout)) {
            throw new IllegalArgumentException("Invalid date format");
        }
        if (LocalDate.parse(checkout).isBefore(LocalDate.parse(checkin))) {
            throw new IllegalArgumentException("checkout before checkin");
        }
    }

    private static boolean isSupportedRequestType(String contentType) {
        if (contentType == null) {
            return false;
        }
        String lower = contentType.toLowerCase(Locale.ROOT);
        return lower.contains("application/json") || lower.contains("text/xml") || lower.contains("application/xml");
    }

    private static boolean isXmlType(String contentType) {
        if (contentType == null) {
            return false;
        }
        String lower = contentType.toLowerCase(Locale.ROOT);
        return lower.contains("text/xml") || lower.contains("application/xml");
    }

    private static boolean isAcceptable(String accept) {
        if (accept == null || accept.isBlank() || accept.contains("*/*")) {
            return true;
        }
        String lower = accept.toLowerCase(Locale.ROOT);
        return lower.contains("application/json") || lower.contains("text/xml") || lower.contains("application/xml");
    }

    private static boolean wantsXml(String accept) {
        if (accept == null) {
            return false;
        }
        String lower = accept.toLowerCase(Locale.ROOT);
        return (lower.contains("text/xml") || lower.contains("application/xml")) && !lower.contains("application/json");
    }

    private static String toXml(Booking b) {
        StringBuilder sb = new StringBuilder();
        sb.append("<booking>");
        sb.append("<firstname>").append(escapeXml(b.getFirstname())).append("</firstname>");
        sb.append("<lastname>").append(escapeXml(b.getLastname())).append("</lastname>");
        sb.append("<totalprice>").append(b.getTotalprice()).append("</totalprice>");
        sb.append("<depositpaid>").append(b.getDepositpaid()).append("</depositpaid>");
        sb.append("<bookingdates>");
        sb.append("<checkin>").append(escapeXml(b.getBookingdates().getCheckin())).append("</checkin>");
        sb.append("<checkout>").append(escapeXml(b.getBookingdates().getCheckout())).append("</checkout>");
        sb.append("</bookingdates>");
        if (b.getAdditionalneeds() != null) {
            sb.append("<additionalneeds>").append(escapeXml(b.getAdditionalneeds())).append("</additionalneeds>");
        }
        sb.append("</booking>");
        return sb.toString();
    }

    private static String escapeXml(String s) {
        if (s == null) {
            return "";
        }
        return s.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;");
    }

    private static String headerValue(Headers headers, String name) {
        List<String> values = headers.get(name);
        return (values == null || values.isEmpty()) ? null : values.get(0);
    }

    private static Map<String, String> parseQuery(String rawQuery) {
        Map<String, String> result = new HashMap<>();
        if (rawQuery == null || rawQuery.isBlank()) {
            return result;
        }
        for (String pair : rawQuery.split("&")) {
            int idx = pair.indexOf('=');
            if (idx > 0) {
                String k = URLDecoder.decode(pair.substring(0, idx), StandardCharsets.UTF_8);
                String v = URLDecoder.decode(pair.substring(idx + 1), StandardCharsets.UTF_8);
                result.put(k, v);
            }
        }
        return result;
    }

    private static String readBody(InputStream is) throws IOException {
        return new String(is.readAllBytes(), StandardCharsets.UTF_8);
    }

    private static void sendJson(HttpExchange exchange, int status, Object body) throws IOException {
        byte[] bytes = MAPPER.writeValueAsBytes(body);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    private static void sendXml(HttpExchange exchange, int status, String xml) throws IOException {
        byte[] bytes = xml.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/xml; charset=utf-8");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    private static void sendText(HttpExchange exchange, int status, String text) throws IOException {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "text/plain; charset=utf-8");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    private int generateNonSequentialId() {
        int candidate;
        do {
            candidate = ThreadLocalRandom.current().nextInt(10_000, 999_999_999);
        } while (bookings.containsKey(candidate));
        return candidate;
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    private static String orDefault(String val, String fallback) {
        return val != null ? val : fallback;
    }
}
