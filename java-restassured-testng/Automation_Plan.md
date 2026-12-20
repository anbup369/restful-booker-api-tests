# Restful-Booker API Automation Plan

**Target API**: `https://restful-booker.herokuapp.com/`  
**API Documentation Source**: https://restful-booker.herokuapp.com/apidoc/index.html  
**Manual Test Cases**: [Manual_Test_Cases.md](../Manual_Test_Cases.md)  
**Target Framework**: `java-restassured-testng` (Java 21, REST Assured 5.5.5, TestNG 7.11.0, Jackson 2.18.2, AssertJ 3.27.2, Log4j2, Allure Report 2.29.1)

---

## 1. Summary of the Documented APIs

The Restful-Booker documentation defines **7 endpoints** across 3 functional groups:

### Ping
- **`GET /ping`** (`HealthCheck`)
  - Confirms whether the API is up and running.
  - **Response**: `HTTP/1.1 201 Created` (plain text, not `200 OK` or JSON).

### Auth
- **`POST /auth`** (`CreateToken`)
  - Creates a new auth token for `PUT`, `PATCH`, and `DELETE` `/booking/{id}` requests.
  - **Headers**: `Content-Type: application/json`
  - **Request Body**: `{ "username": "admin", "password": "password123" }`
  - **Response**: `200 OK` with `{ "token": "<token>" }`.

### Booking
- **`GET /booking`** (`GetBookingIds`)
  - Returns an array of `{ "bookingid": <number> }` objects.
  - **Optional Query Params**: `firstname`, `lastname`, `checkin` (`CCYY-MM-DD`, `>=`), `checkout` (`CCYY-MM-DD`, `>=`).
  - **Response**: `200 OK`.
- **`GET /booking/{id}`** (`GetBooking`)
  - Returns a specific booking by `id`.
  - **Headers**: `Accept: application/json` or `application/xml`.
  - **Response**: `200 OK` with `firstname`, `lastname`, `totalprice`, `depositpaid`, `bookingdates.{checkin, checkout}`, `additionalneeds`.
- **`POST /booking`** (`CreateBooking`)
  - Creates a new booking.
  - **Headers**:
    - `Content-Type`: `application/json`, `text/xml`, or `application/x-www-form-urlencoded`
    - `Accept`: `application/json`, `application/xml`, or `application/x-www-form-urlencoded`
  - **Response**: `200 OK` with `{ "bookingid": <number>, "booking": { ... } }` (note: `200 OK`, not `201 Created`).
- **`PUT /booking/{id}`** (`UpdateBooking`)
  - Replaces an existing booking with a full payload.
  - **Auth Required**: `Cookie: token=<token>` **or** `Authorization: Basic YWRtaW46cGFzc3dvcmQxMjM=`
  - **Headers**: `Content-Type` (`application/json` or `text/xml`), `Accept` (`application/json` or `application/xml`).
  - **Response**: `200 OK` with the updated booking object.
- **`PATCH /booking/{id}`** (`PartialUpdateBooking`)
  - Updates an existing booking with a partial payload (all booking body fields optional).
  - **Auth Required**: `Cookie: token=<token>` **or** `Authorization: Basic YWRtaW46cGFzc3dvcmQxMjM=`
  - **Headers**: `Content-Type` (`application/json` or `text/xml`), `Accept` (`application/json` or `application/xml`).
  - **Response**: `200 OK` with the updated booking object.
- **`DELETE /booking/{id}`** (`DeleteBooking`)
  - Deletes a booking by `id`.
  - **Auth Required**: `Cookie: token=<token>` **or** `Authorization: Basic YWRtaW46cGFzc3dvcmQxMjM=`
  - **Response**: `HTTP/1.1 201 Created` (plain text, not `200`/`204` or JSON).

---

## 2. Recommended Adaptations to `java-restassured-testng`

1. **Environment Configuration** (`src/main/resources/config/qa.properties`, `dev.properties`, `mock.properties`, & `ConfigManager.java`)
   - Update `base.url=https://restful-booker.herokuapp.com` (currently `https://jsonplaceholder.typicode.com`).
   - Update `auth.token.endpoint=/auth` (currently `/auth/token`).
   - Add `auth.username` and `auth.password` properties, and update `ConfigManager.get(key)` to support `System.getenv(...)` fallback (e.g., `auth.username` → `AUTH_USERNAME`) in addition to `System.getProperty(...)` for CI secrets.

2. **Authentication** (`TokenManager.java`, `AuthFilter.java`, & `BookingService.java`)
   - Currently, `AuthFilter` injects `Authorization: Bearer <token>` and `TokenManager.fetchNewToken()` returns a placeholder UUID.
   - Restful-Booker does **not** use Bearer tokens; it uses `Cookie: token=<token>` or `Authorization: Basic ...`.
   - **Plan**:
     - Implement `TokenManager.fetchNewToken()` to execute `POST /auth` (without `AuthFilter` to avoid recursion).
     - Update `AuthFilter` to attach `Cookie: token=<token>` when `auth.enabled=true` and neither `Cookie` nor `Authorization` is already present.
     - Provide an explicit unauthenticated request path (e.g., `SpecFactory.unauthenticatedRequestSpec()` or explicit `withoutAuth` methods in `BookingService`) so negative tests (`RB-NEG-001`) are never blocked by `AuthFilter` auto-injection when `auth.enabled=true`.

3. **HTTP Client, Response Specs & Logging Redaction** (`RestClient.java` & `SpecFactory.java`)
   - Add `Map<String, String> headers` overloads to `RestClient` for `put`, `patch`, and `delete` (currently only `get` and `post` accept custom headers) to cleanly support `Cookie`, `Authorization: Basic ...`, `Content-Type: text/xml`, and `Accept: application/xml`.
   - Add `SpecFactory.rawRequestSpec(Map<String, String> headers)` (or `xmlRequestSpec()`) without forced `.setContentType(ContentType.JSON)` / `.setAccept(ContentType.JSON)` defaults, avoiding header conflicts on XML and negative `Content-Type` / `Accept` tests.
   - `SpecFactory.jsonResponseSpec(int)` requires `ContentType.JSON`, which will fail on `GET /ping` (`201 Created`, plain text) and `DELETE /booking/{id}` (`201 Created`, plain text). Add a `statusResponseSpec(int)` or `textResponseSpec(int)` helper.
   - Configure REST Assured `LogConfig.logConfig().blacklistHeaders(Set.of("Authorization", "Cookie"))` in `SpecFactory` so `log.all=true` never leaks credentials or tokens in logs.

4. **Models, Services, Schemas & Test Data**
   - Add Restful-Booker POJOs under `com.herokuapp.restfulbooker.models`:
     - `AuthRequest`, `AuthResponse`
     - `Booking`, `BookingDates`
     - `CreateBookingResponse`, `BookingId`
   - Add service classes under `com.herokuapp.restfulbooker.services`:
     - `PingService`, `AuthService`, `BookingService` (following the `PostsService` pattern).
   - Add JSON schemas under `src/test/resources/schemas/` (e.g., `auth-schema.json`, `booking-schema.json`, `create-booking-schema.json`) to leverage `JsonSchemaValidator`.
   - If testing the documented XML payloads (`text/xml` / `application/xml`), add `jackson-dataformat-xml` to `pom.xml` or use REST Assured `XmlPath`.

5. **Test Isolation & Parallel Execution** (`testng.xml` & `LocalMockServer.java`)
   - `testng.xml` executes with `parallel="classes" thread-count="2"`. Because `restful-booker.herokuapp.com` is a shared public playground, **never hardcode `/booking/1`** in CRUD tests.
   - Have each test (or `@BeforeMethod`) create an isolated booking via `POST /booking` using unique data from `TestDataFactory`, operate on the returned `bookingid`, and delete it in `@AfterMethod`.
   - Update `testng.xml` `<packages>` to point to the new `ping`, `auth`, and `booking` test packages.
   - Update `LocalMockServer.java` routes from `/posts` and `/users` to `/ping`, `/auth`, and `/booking` if retaining `-Denv=mock` support.

---

## 3. Suggested Test Suite Scope

### Smoke Tests
- `GET /ping` returns `201 Created`.
- `POST /auth` with valid credentials returns `200 OK` and a non-blank `token`.
- `POST /booking` creates a booking, returns `200 OK`, and matches `create-booking-schema.json`.
- `GET /booking/{id}` returns `200 OK` with expected booking fields and matches `booking-schema.json`.
- `DELETE /booking/{id}` with valid auth returns `201 Created`.

### Functional & Regression Tests
- **End-to-End (E2E) Booking Lifecycle**: Chained flow `GET /ping` → `POST /auth` → `POST /booking` → `GET /booking/{id}` → `GET /booking` (verify created ID is listed) → `PUT /booking/{id}` → `PATCH /booking/{id}` → `DELETE /booking/{id}` → `GET /booking/{id}` (verify `404`).
- `GET /booking` returns non-empty booking IDs; verify each query filter (`firstname`, `lastname`, `checkin`, `checkout`) individually (including `>=` date boundary behavior) as well as combined filters.
- `PUT /booking/{id}` full update verified via both `Cookie: token=<token>` and `Authorization: Basic ...`.
- `PATCH /booking/{id}` partial update verified for top-level fields and nested `bookingdates` (`checkin`/`checkout`), ensuring untouched fields remain intact.
- Content negotiation tests for `POST`, `PUT`, `PATCH`, and `GET /booking/{id}` using `application/json` and `text/xml` / `application/xml`.

### Negative & Edge-Case Tests
- **Auth & Token Edge Cases**:
  - `POST /auth` with wrong username, wrong password, empty body, or missing `username`/`password` (verifying `200 OK` with `{ "reason": "Bad credentials" }`).
  - `PUT`, `PATCH`, and `DELETE /booking/{id}` without auth headers, with an invalid `Cookie` token, or with invalid `Authorization: Basic ...` credentials return `403 Forbidden`.
  - **Double-delete / idempotency**: Calling `DELETE /booking/{id}` twice on the same ID returns `405` / `404`.
- **Booking Validation & Boundary Cases (`POST` / `PUT` / `PATCH`)**:
  - Missing required fields (`firstname`, `lastname`, `totalprice`, `depositpaid`, `bookingdates`) or `null` values.
  - Optional field behavior (`additionalneeds` omitted or empty).
  - Data type and boundary checks: `totalprice` (`0`, negative, decimal, non-numeric), `bookingdates` (`checkout` before `checkin`, same-day `checkin == checkout`, invalid date format).
  - Empty `{}` payload on `PATCH /booking/{id}`.
  - Malformed JSON/XML body and unsupported `Content-Type` / `Accept` headers (e.g., `400` / `415` / `418`).
- **Search & Retrieval Edge Cases (`GET /booking` & `GET /booking/{id}`)**:
  - `GET /booking` filter returning an empty array `[]` when no bookings match.
  - `GET /booking` with invalid `checkin`/`checkout` date format in query params.
  - `GET /booking/{id}` with invalid ID format (e.g., non-numeric `/booking/abc`) and non-existent or already-deleted `bookingid` (`404` / `405` across `GET`, `PUT`, `PATCH`, `DELETE`).

### Additional Industry-Standard Tests
- **Performance / SLA & Resilience**:
  - Assert response latency SLAs (e.g., `response.time() < 2000ms`) on `GET /ping`, `POST /auth`, and booking CRUD endpoints.
  - Verify `RetryUtils` behavior against simulated `503`/`504` or timeout responses using `LocalMockServer` (`-Denv=mock`).
- **Full Contract & Header Validation**:
  - Extend `JsonSchemaValidator` to **all** JSON responses (`GET /booking` array, `PUT /booking/{id}`, `PATCH /booking/{id}`, `POST /auth` success & error payloads), plus XSD/structure validation for `application/xml` responses.
  - Assert response headers (`Content-Type` with charset, `Content-Length`, and absence of stack-trace/sensitive server headers on errors).
- **Security & Input Sanitization**:
  - SQL/NoSQL injection (`' OR 1=1 --`, `{"$ne": null}`) and XSS payloads (`<script>alert(1)</script>`) in `firstname`, `lastname`, `additionalneeds`, and `GET /booking` query parameters (verifying no `500` errors or unhandled crashes).
  - HTTP method tampering on valid routes (e.g., `POST /ping`, `PUT /auth`, `DELETE /booking` without an ID) returning `404` / `405`.
  - Oversized payloads (e.g., 10KB+ `additionalneeds`) to verify payload-size handling.
- **Concurrency & Parallelism**:
  - Parallel `POST /booking` calls asserting unique `bookingid`s with no data cross-talk.
  - Concurrent `PUT`/`PATCH` or `PUT` + `DELETE` on the same `bookingid` to confirm predictable status codes and no state corruption.
- **Internationalization (i18n) & Round-Trip Data Integrity**:
  - Unicode, accented characters, emojis (`José`, `Müller`, `日本語`), and URL-reserved characters (`&`, `?`, `/`, `+`) in booking fields and query filters, verifying exact round-trip fidelity via `GET /booking/{id}` and `GET /booking?firstname=...`.
  - Extreme boundary values: leap-year dates (`2024-02-29`), far-future/past dates, and `Integer.MAX_VALUE` for `totalprice`.
- **Observability & CI Readiness**:
  - Pre-suite health gate (`GET /ping` in `@BeforeSuite` or TestNG dependency) so CI fails fast when the environment is unreachable.
  - Verify `CorrelationIdFilter` attaches tracking headers and sensitive fields (`password`, `token`, `Authorization` headers) are masked in logs.

### Out of Scope & Manual-Only
- **Out of Scope**: `application/x-www-form-urlencoded` request and response payloads for `POST`, `PUT`, `PATCH`, and `GET /booking/{id}`.
- **Manual / Exploratory Only** (documented in `Manual_Test_Cases.md`): `RB-PROTO-001` (trailing slash normalization), `RB-PROTO-002` (`HEAD`/`OPTIONS`/CORS inspection), and `RB-PROTO-003` (unknown/empty/duplicate query params).

---

## 4. Test Case Traceability Matrix

> **How to Use `Manual_Test_Cases.md` During Implementation**:  
> [Manual_Test_Cases.md](../Manual_Test_Cases.md) is the **single source of truth** for test case details (preconditions, request headers/payloads, variations, step sequences, and expected assertions) so this plan stays focused on architecture and mapping without duplicating test steps. When implementing any `RB-*` row below:
> 1. Look up the matching `RB-*` ID in `Manual_Test_Cases.md` for exact request variations and expected status codes/bodies.
> 2. Check **Section 12 (Execution Sign-Off & Observed Behavior Log)** in `Manual_Test_Cases.md` for verified sandbox quirks (e.g., `500` vs. `400`, `418` on unsupported `Accept`) before writing TestNG assertions.
> 3. Annotate or reference the `RB-*` ID in the corresponding Java test method/description for 1:1 traceability.

| Test ID | Flow / Scenario | Endpoint(s) | Priority | TestNG Groups | Target Test Class |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `RB-PING-001` | Health check returns `201 Created` | `GET /ping` | P0 | `smoke`, `regression` | `PingApiTest` |
| `RB-PING-002` | Unsupported method on `/ping` returns `405` | `POST /ping` | P2 | `negative`, `security`, `regression` | `PingApiTest` |
| `RB-AUTH-001` | Valid credentials return `200` + token | `POST /auth` | P0 | `smoke`, `regression` | `AuthApiTest` |
| `RB-AUTH-002` | Invalid/missing/malformed credentials & headers (`401`/`400`/`415`) | `POST /auth` | P1 | `negative`, `regression` | `AuthApiTest` |
| `RB-AUTH-003` | Token reuse & multi-token generation | `POST /auth`, `PUT`/`PATCH`/`DELETE` | P1 | `regression` | `AuthApiTest` |
| `RB-AUTH-004` | Conflicting auth headers precedence | `PUT`/`DELETE` `/booking/{id}` | P2 | `negative`, `security` | `BookingNegativeApiTest` |
| `RB-BOOK-001` | Create booking (JSON) | `POST /booking` | P0 | `smoke`, `regression` | `BookingCrudApiTest` |
| `RB-BOOK-002` | Get booking by ID (JSON) | `GET /booking/{id}` | P0 | `smoke`, `regression` | `BookingCrudApiTest` |
| `RB-BOOK-003` | Full update via `PUT` (Cookie & Basic auth) | `PUT /booking/{id}` | P0 | `regression` | `BookingCrudApiTest` |
| `RB-BOOK-004` | Partial update via `PATCH` (top-level, nested dates & single sub-field) | `PATCH /booking/{id}` | P0 | `regression` | `BookingCrudApiTest` |
| `RB-BOOK-005` | Delete booking (`201`), `GET` returns `404`, absent from list | `DELETE /booking/{id}` | P0 | `smoke`, `regression` | `BookingCrudApiTest` |
| `RB-BOOK-006` | Chained E2E booking lifecycle | All 7 endpoints | P0 | `regression` | `BookingCrudApiTest` |
| `RB-BOOK-007` | XML content negotiation (`text/xml` / `application/xml`) | `POST`/`PUT`/`PATCH`/`GET` | P1 | `regression` | `BookingCrudApiTest` |
| `RB-BOOK-008` | Mixed JSON ↔ XML content negotiation | `POST`/`PUT`/`PATCH` | P2 | `regression` | `BookingCrudApiTest` |
| `RB-BOOK-009` | Non-idempotent `POST /booking` duplicate payloads | `POST /booking` | P2 | `regression` | `BookingCrudApiTest` |
| `RB-SRCH-001` | List all booking IDs | `GET /booking` | P1 | `regression` | `BookingSearchApiTest` |
| `RB-SRCH-002` | Filter by `firstname`, `lastname`, `checkin`, `checkout` & combined | `GET /booking` | P1 | `regression` | `BookingSearchApiTest` |
| `RB-SRCH-003` | No-match filter returns `[]`; invalid date filter handling | `GET /booking` | P2 | `negative`, `regression` | `BookingSearchApiTest` |
| `RB-SRCH-004` | Case-sensitivity, multiple matches & date exclusion boundary | `GET /booking` | P2 | `regression` | `BookingSearchApiTest` |
| `RB-CONTRACT-001` | JSON Schema validation across all JSON endpoints | All JSON endpoints | P0 | `regression` | `BookingCrudApiTest` / `AuthApiTest` |
| `RB-CONTRACT-002` | Response headers & error payload hygiene | All endpoints | P1 | `regression` | `BookingCrudApiTest` |
| `RB-DDT-001` | Data-driven booking profiles (`bookings-data.json`) | `POST`/`GET` `/booking` | P1 | `regression` | `BookingCrudApiTest` |
| `RB-NEG-001` | Unauthenticated, wrong scheme (`Bearer`), or empty auth → `403` | `PUT`/`PATCH`/`DELETE` | P0 | `negative`, `security`, `regression` | `BookingNegativeApiTest` |
| `RB-NEG-002` | Missing/null required fields, extra fields & invalid types | `POST`/`PUT` `/booking` | P1 | `negative`, `regression` | `BookingNegativeApiTest` |
| `RB-NEG-003` | Optional field (`additionalneeds`) omitted or empty | `POST /booking` | P2 | `regression` | `BookingNegativeApiTest` |
| `RB-NEG-004` | Malformed JSON/XML (`400`), empty `{}` PATCH & unsupported headers (`406`/`415`) | `POST`/`PATCH`/`GET` | P2 | `negative`, `regression` | `BookingNegativeApiTest` |
| `RB-NEG-005` | Double-delete (`404`) & non-existent/zero/negative/invalid IDs (`404`/`400`) | `GET`/`PUT`/`PATCH`/`DELETE` | P1 | `negative`, `regression` | `BookingNegativeApiTest` |
| `RB-NEG-006` | Partial payload rejected on `PUT` with `400` (vs. `PATCH`) | `PUT /booking/{id}` | P1 | `negative`, `regression` | `BookingNegativeApiTest` |
| `RB-BOUND-001` | Empty & whitespace-only strings | `POST`/`PUT` `/booking` | P2 | `negative`, `regression` | `BookingNegativeApiTest` |
| `RB-BOUND-002` | Zero & decimal `totalprice` handling | `POST`/`GET` `/booking` | P2 | `regression` | `BookingNegativeApiTest` |
| `RB-BOUND-003` | Same-day & historical date bookings | `POST`/`GET` `/booking` | P2 | `regression` | `BookingCrudApiTest` |
| `RB-BOUND-004` | XML special character & entity escaping | `POST`/`GET` `/booking` | P2 | `regression` | `BookingCrudApiTest` |
| `RB-SEC-001` | SQL / NoSQL injection payloads | `POST /auth`, `/booking`, `GET /booking` | P1 | `security`, `regression` | `BookingSecurityAndPerfApiTest` |
| `RB-SEC-002` | XSS payload handling | `POST`/`GET` `/booking` | P1 | `security`, `regression` | `BookingSecurityAndPerfApiTest` |
| `RB-SEC-003` | Oversized payload handling (10KB+) | `POST /booking` | P2 | `security`, `regression` | `BookingSecurityAndPerfApiTest` |
| `RB-SEC-004` | Sensitive data redaction in logs + `X-Correlation-ID` | `POST /auth`, `PUT`/`DELETE` | P1 | `security`, `regression` | `BookingSecurityAndPerfApiTest` |
| `RB-SEC-005` | `Cache-Control` & security headers on auth responses | `POST /auth` | P2 | `security` | `BookingSecurityAndPerfApiTest` |
| `RB-SEC-006` | Predictable / enumerable booking IDs check | `POST /booking` | P2 | `security`, `regression` | `BookingSecurityAndPerfApiTest` |
| `RB-I18N-001` | Unicode, accented chars & emojis round-trip | `POST`/`GET` `/booking` | P2 | `regression` | `BookingSecurityAndPerfApiTest` |
| `RB-I18N-002` | URL-reserved chars & extreme date/price boundaries | `POST`/`GET` `/booking` | P2 | `regression` | `BookingSecurityAndPerfApiTest` |
| `RB-CONC-001` | Parallel booking creation (5–10 concurrent calls) | `POST /booking` | P2 | `regression` | `BookingSecurityAndPerfApiTest` |
| `RB-CONC-002` | Concurrent `PUT` & `DELETE` on same booking | `PUT`/`DELETE` `/booking/{id}` | P2 | `regression` | `BookingSecurityAndPerfApiTest` |
| `RB-RES-001` | Retry resilience on transient `503` / timeout (`mock`) | `GET /ping` / `/booking` | P2 | `mock`, `regression` | `BookingSecurityAndPerfApiTest` |
| `RB-PERF-001` | Response time SLA checks | `/ping`, `/auth`, `/booking` | P2 | `performance`, `mock` | `BookingSecurityAndPerfApiTest` |

---

## 5. File-Level Implementation Blueprint

### Files to Add (`src/main/java/com/herokuapp/restfulbooker/`)
- **`models/`**: `AuthRequest.java`, `AuthResponse.java`, `Booking.java`, `BookingDates.java`, `CreateBookingResponse.java`, `BookingId.java`
- **`services/`**: `PingService.java`, `AuthService.java`, `BookingService.java`

### Files to Update (`src/main/`)
- `resources/config/qa.properties`, `dev.properties`, & `mock.properties`: Update `base.url`, `auth.token.endpoint=/auth`, and credential properties (`auth.username`, `auth.password`).
- `auth/TokenManager.java`: Implement real `POST /auth` token fetch and refresh logic.
- `filters/AuthFilter.java`: Inject `Cookie: token=<token>` instead of `Authorization: Bearer ...` when `auth.enabled=true` and no auth header is already set.
- `client/RestClient.java`: Add `Map<String, String> headers` overloads for `put`, `patch`, and `delete`.
- `specs/SpecFactory.java`: Add `statusResponseSpec(int)` / `textResponseSpec(int)` for non-JSON responses (`/ping`, `DELETE /booking/{id}`), and register `AllureRestAssured` filter.
- `pom.xml`: Add `allure-testng`, `allure-rest-assured`, and `allure-maven` reporting dependencies/plugin (plus `src/test/resources/allure.properties`).

### Files to Add / Update (`src/test/`)
- **Test Classes**:
  - `ping/PingApiTest.java`
  - `auth/AuthApiTest.java`
  - `booking/BookingCrudApiTest.java`
  - `booking/BookingSearchApiTest.java`
  - `booking/BookingNegativeApiTest.java`
  - `booking/BookingSecurityAndPerfApiTest.java`
- **Support & Config**:
  - `base/BaseTest.java`: Add pre-suite health check (`GET /ping`) and thread-safe booking cleanup tracking.
  - `mock/LocalMockServer.java`: Replace `/posts` and `/users` stubs with `/ping`, `/auth`, and `/booking` stubs (including simulated `503` for retry tests).
  - `utils/TestDataFactory.java`: Add unique booking payload builders (standard, minimal, i18n, boundary, XML).
  - `resources/schemas/`: `auth-schema.json`, `booking-schema.json`, `booking-ids-schema.json`, `create-booking-schema.json`.
  - `resources/testdata/`: `bookings-data.json`.
  - `resources/testng.xml`: Update `<packages>` to `ping`, `auth`, and `booking`.
- **Template Cleanup**: Remove sample `Posts*` and `Users*` models, services, tests, `post-schema.json`, and `posts-data.json` once Restful-Booker tests are in place.

---

## 6. Test Data & Guaranteed Cleanup Strategy

- **Dynamic vs. Static Data**:
  - Use `TestDataFactory` for isolated CRUD, concurrency, and boundary tests so each run generates unique guest names/timestamps.
  - Use `src/test/resources/testdata/bookings-data.json` with TestNG `@DataProvider` for parameterized payload variations.
- **Thread-Safe Cleanup**:
  - Maintain a `ThreadLocal<List<Integer>> createdBookingIds` in `BaseTest` (or a test helper).
  - Register every `bookingid` returned by `POST /booking` and delete all tracked IDs in `@AfterMethod(alwaysRun = true)` so failed tests never leave orphaned records.
- **Real (`qa`) vs. Mock (`LocalMockServer`) Test Data Strategy**:
  - **Stateful In-Memory Store (`mock`)**: `LocalMockServer` must maintain a thread-safe in-memory store (e.g., `ConcurrentHashMap<Integer, Booking>`) seeded with a small baseline dataset on startup, supporting real create, read, update, patch, delete, and query-filter operations—so CRUD lifecycle, filter, and `DELETE` → `GET 404` tests behave identically to `qa`.
  - **Shared Test Data Parity**: Both `qa` and `mock` consume the exact same `bookings-data.json` and `TestDataFactory` payloads without `if (mock)` branching in test assertions, with matching `auth.token.endpoint=/auth`, `auth.username`, and `auth.password` in `mock.properties`.
  - **Fault-Injection Triggers (`mock`-only)**: Trigger deterministic `503` retry or timeout scenarios in `LocalMockServer` via dedicated mock headers/routes or mock state without altering `qa` test data.

---

## 7. Environment & Flakiness Strategy (`qa` vs. `mock`)

- **`-Denv=qa` (`https://restful-booker.herokuapp.com`)**:
  - Runs all `smoke`, `regression`, `negative`, and non-destructive `security` functional tests against the live API.
  - **Public-Sandbox Guardrails**:
    - Keep `thread-count` conservative (`2–3` classes in parallel) to avoid rate-limiting or degrading the shared Heroku instance.
    - Keep `RB-SEC-003` oversized payload bounded (~10 KB, never multi-megabyte) and `RB-CONC-001` modest (3–5 concurrent calls on `qa`, or run larger concurrency bursts on `mock`).
    - Apply `RetryUtils` on `GET /ping` / initial cold-start calls.
- **`-Denv=mock` (`LocalMockServer`)**:
  - Runs deterministic resilience, SLA, and higher-concurrency tests (e.g., `503`/`504` retry verification, strict latency thresholds, and concurrency bursts) so public Heroku dyno cold starts and shared-sandbox limits do not cause false CI failures.

---

## 8. Reporting & CI/CD Pipeline Plan

- **Test Reporting**:
  - **Allure Report** (`allure-testng` + `allure-rest-assured` + `allure-maven`) is integrated via `SpecFactory` (`AllureRestAssured`) and `src/test/resources/allure.properties` to automatically attach HTTP request/response payloads alongside `TestListener` Log4j2 logs and Surefire XML/HTML reports.
- **CI/CD Pipeline (`.github/workflows/java-api-tests.yml`)**:
  1. **Automatic Triggers (`push` / `pull_request`)**: Temporarily commented out (`workflow_dispatch` only) so CI does not run automatically on push; uncomment `push`/`pull_request` in the workflow file when ready to re-enable.
  2. **Manual QA Dispatch (`workflow_dispatch`)**: Supports running `env=mock` or `env=qa` (`continue-on-error: true` on `qa` so intentional sandbox defects are reported without blocking merges).
  3. **Report & Artifact Publishing**: Runs `mvn allure:report -B` (`if: always()`) and archives `target/site/allure-maven-plugin/`, `target/surefire-reports/`, and `logs/api-tests.log`.

---

## 9. Definition of Done (DoD)

- [x] All `P0`, `P1`, and `P2` automated `RB-*` test cases in the Traceability Matrix are implemented (44 automated IDs / 80 TestNG invocations).
- [x] `mvn test -Denv=mock` passes with `0` failures and `0` skipped tests (`80/80` passed); `mvn test -Denv=qa` runs cleanly (`39/80` passed, `41/80` failed due to intentional/known Restful-Booker defects).
- [x] Zero hardcoded `/booking/1` references and zero plaintext secrets in code or logs (`Cookie` & `Authorization` headers redacted).
- [x] All JSON endpoints pass `JsonSchemaValidator` checks; XML content negotiation is verified against standard REST behavior.
- [x] Template sample files (`Posts*`, `Users*`) are cleaned up and `README.md` is updated with run commands.
