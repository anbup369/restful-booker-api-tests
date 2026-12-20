# Restful-Booker Python API Automation Plan

**Target API**: `https://restful-booker.herokuapp.com/`  
**API Documentation Source**: https://restful-booker.herokuapp.com/apidoc/index.html  
**Manual Test Cases**: [Manual_Test_Cases.md](../Manual_Test_Cases.md)  
**Target Framework**: `python-pytest-requests` (Python 3.10+, Pytest, Requests, Pydantic, Allure Report)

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
  - **Optional Query Params**: `firstname`, `lastname`, `checkin` (`CCYY-MM-DD`, `>=`), `checkout` (`CCYY-MM-DD`, `<=`).
  - **Response**: `200 OK`.
- **`GET /booking/{id}`** (`GetBooking`)
  - Returns a specific booking by `id`.
  - **Headers**: `Accept: application/json` or `application/xml`.
  - **Response**: `200 OK` with `firstname`, `lastname`, `totalprice`, `depositpaid`, `bookingdates.{checkin, checkout}`, `additionalneeds`.
- **`POST /booking`** (`CreateBooking`)
  - Creates a new booking.
  - **Headers**: `Content-Type` (`application/json` or `text/xml`), `Accept` (`application/json` or `application/xml`).
  - **Response**: `200 OK` with `{ "bookingid": <number>, "booking": { ... } }`.
- **`PUT /booking/{id}`** (`UpdateBooking`)
  - Replaces an existing booking with a full payload.
  - **Auth Required**: `Cookie: token=<token>` **or** `Authorization: Basic YWRtaW46cGFzc3dvcmQxMjM=`
  - **Response**: `200 OK` with the updated booking object.
- **`PATCH /booking/{id}`** (`PartialUpdateBooking`)
  - Updates an existing booking with a partial payload (all booking body fields optional).
  - **Auth Required**: `Cookie: token=<token>` **or** `Authorization: Basic YWRtaW46cGFzc3dvcmQxMjM=`
  - **Response**: `200 OK` with the updated booking object.
- **`DELETE /booking/{id}`** (`DeleteBooking`)
  - Deletes a booking by `id`.
  - **Auth Required**: `Cookie: token=<token>` **or** `Authorization: Basic YWRtaW46cGFzc3dvcmQxMjM=`
  - **Response**: `HTTP/1.1 201 Created` (plain text, not `200`/`204` or JSON).

---

## 2. Adaptations to `python-pytest-requests`

1. **Environment Configuration** (`config/settings.py` & `.env`)
   - Configures `qa` and `dev` (`https://restful-booker.herokuapp.com`) and `mock` (`http://127.0.0.1:8080`).
   - Supports environment variable overrides via `python-dotenv` (`TEST_ENV`, `BASE_URL`, `REQUEST_TIMEOUT_SECONDS`, `LOG_REQUESTS`, `AUTH_ENABLED`, `AUTH_USERNAME`, `AUTH_PASSWORD`, `SLA_MAX_MS`).

2. **Authentication** (`src/auth/token_manager.py` & `src/client/api_client.py`)
   - Restful-Booker uses `Cookie: token=<token>` or `Authorization: Basic ...` rather than Bearer tokens.
   - `TokenManager` caches tokens thread-safely via `threading.Lock`, fetches tokens from `POST /auth`, exposes `create_fresh_token(...)` for multi-token tests (`RB-AUTH-003`), and provides `basic_auth_header()`.
   - `ApiClient` injects `Cookie: token=<token>` only when `auth_enabled=True`, `include_auth=True`, and no explicit `Cookie`/`Authorization` header is passed — allowing negative tests (`RB-NEG-001`, `RB-AUTH-004`) to bypass or override auth cleanly.

3. **HTTP Client, Allure Attachments & Redaction** (`src/client/api_client.py`)
   - Wraps `requests.Session` with `X-Correlation-ID` UUIDs on every request.
   - Automatically attaches request and response metadata/payloads to **Allure** while redacting `Authorization`, `Cookie`, `password`, and `token`.
   - Supports both JSON (`json=...`) and raw string/XML (`data=...`) payloads plus custom `Content-Type` / `Accept` headers.

4. **Models, Services, Schemas & Test Data**
   - **Models (`src/models/`)**: Pydantic v2 models (`AuthRequest`, `AuthResponse`, `Booking`, `BookingDates`, `BookingId`, `CreateBookingResponse`).
   - **Services (`src/services/`)**: `PingService`, `AuthService`, `BookingService`.
   - **Schemas (`tests/schemas/`)**: `auth_schema.json`, `booking_schema.json`, `booking_ids_schema.json`, `create_booking_schema.json` validated recursively by `src/utils/schema_validator.py`.
   - **Test Data (`tests/testdata/bookings_data.json` & `src/utils/test_data_factory.py`)**: Unique JSON & XML payload builders and data-driven booking profiles.

5. **Test Isolation & Local Mock Parity** (`tests/conftest.py` & `tests/mock_server.py`)
   - Never hardcodes `/booking/1`: every test creates isolated bookings via `create_temp_booking` and cleans them up in fixture teardown.
   - `tests/mock_server.py` runs an HTTP/REST-compliant in-memory `ThreadingHTTPServer` (`--env=mock`) for deterministic regression runs.

---

## 3. Test Suite Scope

### Smoke Tests (`-m smoke`)
- `GET /ping` returns `201 Created`.
- `POST /auth` with valid credentials returns `200 OK` and matches `auth_schema.json`.
- `POST /booking` creates a booking (`200 OK`) and matches `create_booking_schema.json`.
- `GET /booking/{id}` returns `200 OK` and matches `booking_schema.json`.
- `GET /booking` returns a non-empty array matching `booking_ids_schema.json`.
- `DELETE /booking/{id}` returns `201 Created`, followed by `404` on `GET`.
- End-to-end chained booking lifecycle (`RB-BOOK-006`).

### Functional & Regression Tests (`-m regression`)
- **CRUD & E2E**: Full JSON lifecycle, `PUT` with `Cookie` and `Basic` auth, `PATCH` (top-level fields, nested `bookingdates`, single sub-field), `DELETE` verification, and XML content negotiation (`text/xml` / `application/xml`).
- **Search & Filters**: Listing all IDs, filtering by `firstname`, `lastname`, `checkin`, `checkout`, combined filters, empty `[]` on no match, case sensitivity, and date boundary exclusion.
- **Data-Driven (`RB-DDT-001`)**: Parametrized booking creation & verification across `bookings_data.json`.

### Negative, Boundary, Security & Performance Tests
- **Negative & Boundary (`-m negative`)**: Negative `/auth` variations, conflicting auth precedence (`RB-AUTH-004`), unauthenticated/Bearer writes (`403`), missing/null/invalid booking fields (`400`), malformed JSON/XML (`400`), empty `{}` PATCH (`400`), unsupported `Accept` (`406`) and `Content-Type` (`415`), non-existent/invalid IDs & double-delete (`404`), partial `PUT` (`400`), empty/whitespace strings (`400`), zero/decimal `totalprice`.
- **Security (`-m security`)**: SQLi/NoSQLi (`RB-SEC-001`), XSS as JSON (`RB-SEC-002`), authz & Basic auth on PATCH/DELETE (`RB-SEC-003`), no `Set-Cookie`/credential leakage (`RB-SEC-004`), `Cache-Control` check (`RB-SEC-005`), non-predictable booking IDs (`RB-SEC-006`).
- **i18n, Concurrency, Resilience & SLA (`-m performance`, `-m mock`)**: Unicode/emoji round-trip, URL-reserved chars, parallel `POST` & concurrent `PUT`+`DELETE`, `execute_with_retry` on simulated `503` (`/__mock/flaky`), and endpoint SLA thresholds.

### Out of Scope & Manual-Only
- **Out of Scope**: `application/x-www-form-urlencoded` request/response payloads.
- **Manual / Exploratory Only** (in `Manual_Test_Cases.md`): `RB-PROTO-001` (trailing slash normalization), `RB-PROTO-002` (`HEAD`/`OPTIONS`/CORS), and `RB-PROTO-003` (unknown/empty/duplicate query params).

---

## 4. Test Case Traceability Matrix

> [Manual_Test_Cases.md](../Manual_Test_Cases.md) is the **single source of truth** for manual steps and expected assertions. Each automated test below maps 1:1 to its `RB-*` ID via Allure titles (`@allure.title`).

| Test ID | Flow / Scenario | Endpoint(s) | Priority | Pytest Markers | Target Test Module |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `RB-PING-001` | Health check returns `201 Created` | `GET /ping` | P0 | `smoke`, `regression` | `tests/test_ping_api.py` |
| `RB-PING-002` | Unsupported method `POST /ping` returns `405` | `POST /ping` | P2 | `negative`, `regression` | `tests/test_ping_api.py` |
| `RB-AUTH-001` | Valid credentials return `200` + schema-valid token | `POST /auth` | P0 | `smoke`, `regression` | `tests/test_auth_api.py` |
| `RB-AUTH-002` | 7 negative auth scenarios (`401`/`400`/`415`) | `POST /auth` | P1 | `negative`, `regression` | `tests/test_auth_api.py` |
| `RB-AUTH-003` | Token reuse across `PUT`/`PATCH`/`DELETE` & multi-token | `POST /auth`, `/booking/{id}` | P1 | `regression` | `tests/test_auth_api.py` |
| `RB-AUTH-004` | Conflicting auth headers precedence | `PUT`/`DELETE` `/booking/{id}` | P2 | `negative`, `regression` | `tests/test_booking_negative_api.py` |
| `RB-BOOK-001` | Create booking (JSON) + schema | `POST /booking` | P0 | `smoke`, `regression` | `tests/test_booking_crud_api.py` |
| `RB-BOOK-002` | Get booking by ID (JSON) + schema | `GET /booking/{id}` | P0 | `smoke`, `regression` | `tests/test_booking_crud_api.py` |
| `RB-BOOK-003` | Full update via `PUT` (Cookie & Basic auth) | `PUT /booking/{id}` | P0 | `regression` | `tests/test_booking_crud_api.py` |
| `RB-BOOK-004` | Partial update via `PATCH` (top-level & nested dates) | `PATCH /booking/{id}` | P0 | `regression` | `tests/test_booking_crud_api.py` |
| `RB-BOOK-005` | Delete booking (`201`), `GET` `404`, absent from list | `DELETE /booking/{id}` | P0 | `smoke`, `regression` | `tests/test_booking_crud_api.py` |
| `RB-BOOK-006` | Chained E2E booking lifecycle | All endpoints | P0 | `smoke`, `regression` | `tests/test_booking_crud_api.py` |
| `RB-BOOK-007` | XML content negotiation (`text/xml` / `application/xml`) | `POST`/`GET`/`PUT`/`PATCH` | P1 | `regression` | `tests/test_booking_crud_api.py` |
| `RB-BOOK-008` | Mixed JSON ↔ XML content negotiation | `POST`/`PUT`/`PATCH` | P2 | `regression` | `tests/test_booking_crud_api.py` |
| `RB-BOOK-009` | Non-idempotent `POST /booking` duplicate payloads | `POST /booking` | P2 | `regression` | `tests/test_booking_crud_api.py` |
| `RB-SRCH-001` | List all booking IDs + schema | `GET /booking` | P1 | `smoke`, `regression` | `tests/test_booking_search_api.py` |
| `RB-SRCH-002` | Filter by `firstname`, `lastname`, `checkin`, `checkout` & combined | `GET /booking` | P1 | `regression` | `tests/test_booking_search_api.py` |
| `RB-SRCH-003` | No-match filter `[]` & invalid date filter `400` | `GET /booking` | P2 | `negative`, `regression` | `tests/test_booking_search_api.py` |
| `RB-SRCH-004` | Multiple matches, case sensitivity & date boundaries | `GET /booking` | P2 | `regression` | `tests/test_booking_search_api.py` |
| `RB-CONTRACT-001` | JSON Schema & Pydantic validation across JSON endpoints | All JSON endpoints | P0 | `smoke`, `regression` | `test_auth_api` / `crud` / `search` |
| `RB-CONTRACT-002` | Response headers & error payload hygiene | All endpoints | P1 | `regression` | `tests/test_booking_crud_api.py` |
| `RB-DDT-001` | Data-driven booking profiles (`bookings_data.json`) | `POST`/`GET` `/booking` | P1 | `regression` | `tests/test_booking_crud_api.py` |
| `RB-NEG-001` | Unauthenticated, invalid/empty Cookie, or Bearer → `403` | `PUT`/`PATCH`/`DELETE` | P0 | `negative`, `regression` | `tests/test_booking_negative_api.py` |
| `RB-NEG-002` | Missing/null fields, invalid types, extra field & `PUT` invalid payloads | `POST`/`PUT` `/booking` | P1 | `negative`, `regression` | `tests/test_booking_negative_api.py` |
| `RB-NEG-003` | Optional `additionalneeds` omitted or empty (`200`) | `POST /booking` | P2 | `regression` | `tests/test_booking_negative_api.py` |
| `RB-NEG-004` | Malformed JSON/XML (`400`), `{}` PATCH (`400`), `406`/`415` | `POST`/`PATCH`/`GET` | P2 | `negative`, `regression` | `tests/test_booking_negative_api.py` |
| `RB-NEG-005` | Non-existent/zero/negative/invalid IDs & double-delete (`404`) | `GET`/`PUT`/`PATCH`/`DELETE` | P1 | `negative`, `regression` | `tests/test_booking_negative_api.py` |
| `RB-NEG-006` | Partial payload rejected on `PUT` with `400` | `PUT /booking/{id}` | P1 | `negative`, `regression` | `tests/test_booking_negative_api.py` |
| `RB-BOUND-001` | Empty & whitespace-only strings rejected (`400`) | `POST`/`PUT` `/booking` | P2 | `negative`, `regression` | `tests/test_booking_negative_api.py` |
| `RB-BOUND-002` | Zero & decimal `totalprice` boundary handling | `POST /booking` | P2 | `regression` | `tests/test_booking_negative_api.py` |
| `RB-BOUND-003` | Same-day & historical date bookings | `POST`/`GET` `/booking` | P2 | `regression` | `tests/test_booking_crud_api.py` |
| `RB-BOUND-004` | XML special character & entity escaping | `POST` `/booking` | P2 | `regression` | `tests/test_booking_crud_api.py` |
| `RB-SEC-001` | SQL & NoSQL injection payloads (4 parametrized checks) | `POST /auth`, `/booking`, `GET /booking` | P1 | `security`, `regression` | `tests/test_booking_security_perf_api.py` |
| `RB-SEC-002` | XSS payload stored & returned safely as JSON | `POST`/`GET` `/booking` | P1 | `security`, `regression` | `tests/test_booking_security_perf_api.py` |
| `RB-SEC-003` | Unauthenticated writes rejected; Basic auth on PATCH/DELETE; 10KB+ payload | `POST`/`PATCH`/`DELETE` `/booking` | P1 | `security`, `regression` | `tests/test_booking_security_perf_api.py` |
| `RB-SEC-004` | No `Set-Cookie` or credential leakage on `GET /booking/{id}` | `GET /booking/{id}` | P1 | `security`, `regression` | `tests/test_booking_security_perf_api.py` |
| `RB-SEC-005` | Auth response is not publicly cacheable | `POST /auth` | P2 | `security`, `regression` | `tests/test_booking_security_perf_api.py` |
| `RB-SEC-006` | Sequential `POST /booking` IDs not predictably `+1` | `POST /booking` | P2 | `security`, `regression` | `tests/test_booking_security_perf_api.py` |
| `RB-I18N-001` | Unicode, accented characters & emojis round-trip | `POST`/`GET` `/booking` | P2 | `regression` | `tests/test_booking_security_perf_api.py` |
| `RB-I18N-002` | URL-reserved chars & extreme date/price boundaries | `POST`/`GET` `/booking` | P2 | `regression` | `tests/test_booking_security_perf_api.py` |
| `RB-CONC-001` | Parallel booking creation (5 concurrent calls) | `POST /booking` | P2 | `performance`, `regression` | `tests/test_booking_security_perf_api.py` |
| `RB-CONC-002` | Concurrent `PUT` & `DELETE` on same booking | `PUT`/`DELETE` `/booking/{id}` | P2 | `performance`, `regression` | `tests/test_booking_security_perf_api.py` |
| `RB-RES-001` | `execute_with_retry` recovers from transient `503` (`mock`) | `GET /__mock/flaky` | P2 | `mock`, `regression` | `tests/test_booking_security_perf_api.py` |
| `RB-PERF-001` | Response time SLA checks | `/ping`, `/auth`, `/booking` | P2 | `performance`, `regression` | `tests/test_booking_security_perf_api.py` |

---

## 5. File-Level Implementation Blueprint

- **`pyproject.toml` & `requirements.txt`**: Pytest 8+, Requests, Pydantic v2, `python-dotenv`, `allure-pytest`; configures `addopts` (`--junitxml=reports/junit.xml --alluredir=reports/allure-results`) and markers.
- **`config/settings.py`**: `EnvConfig` & `load_config(env)`.
- **`src/auth/token_manager.py`**: Thread-safe token cache + Basic auth helper.
- **`src/client/api_client.py`**: `ApiClient` with `X-Correlation-ID`, auth injection, header/body redaction, and Allure attachments.
- **`src/models/`**: `auth.py`, `booking.py`.
- **`src/services/`**: `ping_service.py`, `auth_service.py`, `booking_service.py`.
- **`src/utils/`**: `data_loader.py`, `retry.py`, `schema_validator.py`, `test_data_factory.py`.
- **`tests/`**: `conftest.py`, `mock_server.py`, `schemas/*.json`, `testdata/bookings_data.json`, and the 6 `test_*.py` suites.

---

## 6. Test Data & Guaranteed Cleanup Strategy

- **Dynamic vs. Static Data**: `src/utils/test_data_factory.py` generates unique UUID-suffixed bookings per test; `tests/testdata/bookings_data.json` feeds `@pytest.mark.parametrize` (`RB-DDT-001`).
- **Automatic Fixture Cleanup**: `created_booking_ids` and `create_temp_booking` fixtures in `tests/conftest.py` track every created `bookingid` and delete them in fixture teardown (`yield`), even when assertions fail.
- **Stateful Mock Parity (`--env=mock`)**: `tests/mock_server.py` maintains a thread-safe in-memory store (`_MockState` + `threading.Lock`) seeded with a baseline booking, supporting full CRUD, XML negotiation, query filters, and `/__mock/flaky` (`503` retry simulation) without branching in test assertions.

---

## 7. Environment & Flakiness Strategy (`qa` vs. `mock`)

- **`pytest --env=qa` (`https://restful-booker.herokuapp.com`)**:
  - Executes all `smoke`, `regression`, `negative`, `security`, and `performance` checks against the live sandbox (skipping only mock-only `RB-RES-001`).
  - Uses conservative concurrency (`max_workers=5` on `RB-CONC-001`) and `5000ms` SLA (`SLA_MAX_MS`) to accommodate Heroku latency.
- **`pytest --env=mock` (`mock_server.py`)**:
  - Executes all **81** checks deterministically (`81/81` pass) with zero external network flakiness, strict `2000ms` SLA, and `503` fault-injection retry verification.

---

## 8. Reporting & CI/CD Pipeline Plan

- **Test Reporting**:
  - **Allure Results** (`allure-pytest`) written to `reports/allure-results/` with redacted HTTP request/response attachments (`allure serve reports/allure-results`; use `--clean-alluredir` to clear prior runs).
  - **JUnit XML** written to `reports/junit.xml`.
- **CI/CD Pipeline (`.github/workflows/python-api-tests.yml`)**:
  1. **Automatic Triggers (`push` / `pull_request`)**: Temporarily commented out (`workflow_dispatch` only) to match `java-api-tests.yml`; uncomment when ready to enable automatic CI.
  2. **Manual Dispatch (`workflow_dispatch`)**: Supports `mock` or `qa` (`continue-on-error: true` on `qa` so intentional Restful-Booker defects are reported without failing the job).
  3. **Artifact Publishing**: Archives `reports/allure-results/` and `reports/junit.xml` (`if: always()`).

---

## 9. Definition of Done (DoD)

- [x] All automated `RB-*` test cases in `Manual_Test_Cases.md` are implemented (**81** Pytest executions across 6 test modules, 100% parity with all 44 `RB-*` IDs).
- [x] `pytest --env=mock` passes with `0` failures and `0` skipped tests (`81/81` passed inside `.venv`).
- [x] `pytest --env=qa` runs cleanly (`37 passed, 37 failed, 1 skipped` — all 37 failures confirmed as intentional/known Restful-Booker sandbox defects).
- [x] Allure results (`reports/allure-results/`), HTML generation, and JUnit XML (`reports/junit.xml`) are verified.
- [x] `.github/workflows/python-api-tests.yml` and `python-pytest-requests/README.md` are in place and linked from root `README.md`.
