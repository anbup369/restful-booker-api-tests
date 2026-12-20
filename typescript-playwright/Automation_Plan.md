# Restful-Booker TypeScript + Playwright API Automation Plan

**Target API**: `https://restful-booker.herokuapp.com/`  
**API Documentation Source**: https://restful-booker.herokuapp.com/apidoc/index.html  
**Manual Test Cases**: [Manual_Test_Cases.md](../Manual_Test_Cases.md)  
**Target Framework**: `typescript-playwright` (TypeScript, Playwright Test `APIRequestContext`, Ajv, Allure Report)

---

## 1. Summary of the Documented APIs

The Restful-Booker documentation defines **7 endpoints** across 3 functional groups:

- **Ping**: `GET /ping` -> `201 Created` (plain text)
- **Auth**: `POST /auth` -> `200 OK` with `{"token": "..."}` using `admin` / `password123`
- **Booking**: `GET /booking`, `GET /booking/{id}`, `POST /booking`, `PUT /booking/{id}`, `PATCH /booking/{id}`, `DELETE /booking/{id}` (`201 Created`)

---

## 2. Architecture & Adaptations (`typescript-playwright`)

1. **Environment Configuration (`config/settings.ts`)**: Supports `qa` (`https://restful-booker.herokuapp.com`), `dev` (`http://localhost:3001`), and `mock` (`http://127.0.0.1:18080`) with env-var overrides (`TEST_ENV`, `BASE_URL`, `AUTH_USERNAME`, `AUTH_PASSWORD`, `REQUEST_TIMEOUT_MS`, `SLA_MAX_MS`, `LOG_REQUESTS`).
2. **Authentication (`src/auth/tokenManager.ts` & `src/client/apiClient.ts`)**: `TokenManager` caches `POST /auth` tokens, supports `createFreshToken(...)` (`RB-AUTH-003`), and builds `Basic` auth headers. `ApiClient` injects `Cookie: token=<token>` only when `includeAuth=true` and no explicit `Cookie`/`Authorization` header is passed.
3. **HTTP Client, Allure Attachments & Redaction (`src/client/apiClient.ts`)**: Wraps Playwright's `APIRequestContext`, attaches `X-Correlation-ID` UUIDs, measures `elapsedMs`, and records request/response attachments to Playwright HTML & Allure while redacting `Authorization`, `Cookie`, `password`, and `token`.
4. **Models, Services, Schemas & Test Data**: TypeScript interfaces (`src/models/booking.ts`), domain services (`src/services/`), Ajv JSON Schema validator (`src/utils/schemaValidator.ts` + `tests/schemas/*.json`), and unique JSON/XML payload builders (`src/utils/testDataFactory.ts`).
5. **Test Isolation & Local Mock Parity (`tests/fixtures.ts`, `tests/globalSetup.ts`, `tests/mockServer.ts`)**: Pre-suite `GET /ping` health gate, per-test `createTempBooking` cleanup, and an HTTP/REST-compliant Node `http` mock server for `TEST_ENV=mock`.

---

## 3. Test Suite Scope

- **Smoke (`@smoke`)**: `/ping`, `/auth`, `POST`/`GET`/`DELETE /booking`, `GET /booking` list, and E2E lifecycle.
- **Regression (`@regression`)**: Full JSON/XML/mixed CRUD, `Cookie` & `Basic` PUT, nested PATCH, search filters & boundaries, data-driven profiles (`bookings_data.json`), headers/error hygiene, i18n, and concurrency.
- **Negative & Boundary (`@negative`)**: Negative `/auth`, conflicting auth headers, unauth `403`, invalid/missing/null/partial/malformed payloads (`400`), `406`/`415`, `404` non-existent & double-delete, empty/whitespace strings, zero/decimal price.
- **Security, Resilience & Performance (`@security`, `@performance`, `@mock`)**: SQLi/NoSQLi, XSS, Basic auth on PATCH/DELETE, 10KB+ payload, no `Set-Cookie`/credential leakage, `Cache-Control`, non-predictable IDs, parallel `POST` & `PUT`+`DELETE`, 503 retry (`/__mock/flaky`), and SLA checks.
- **Out of Scope / Manual-Only**: `application/x-www-form-urlencoded` and `RB-PROTO-001` to `003`.

---

## 4. Test Case Traceability Matrix

| Test ID | Flow / Scenario | Endpoint(s) | Priority | Tags | Target Spec File |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `RB-PING-001` | Health check returns `201 Created` | `GET /ping` | P0 | `@smoke`, `@regression` | `tests/ping.spec.ts` |
| `RB-PING-002` | Unsupported method `POST /ping` returns `405` | `POST /ping` | P2 | `@negative`, `@regression` | `tests/ping.spec.ts` |
| `RB-AUTH-001` | Valid credentials return `200` + schema-valid token | `POST /auth` | P0 | `@smoke`, `@regression` | `tests/auth.spec.ts` |
| `RB-AUTH-002` | 7 negative auth scenarios (`401`/`400`/`415`) | `POST /auth` | P1 | `@negative`, `@regression` | `tests/auth.spec.ts` |
| `RB-AUTH-003` | Token reuse across `PUT`/`PATCH`/`DELETE` & multi-token | `POST /auth`, `/booking/{id}` | P1 | `@regression` | `tests/auth.spec.ts` |
| `RB-AUTH-004` | Conflicting auth headers precedence | `PUT`/`DELETE` `/booking/{id}` | P2 | `@negative`, `@regression` | `tests/booking-negative.spec.ts` |
| `RB-BOOK-001` | Create booking (JSON) + schema | `POST /booking` | P0 | `@smoke`, `@regression` | `tests/booking-crud.spec.ts` |
| `RB-BOOK-002` | Get booking by ID (JSON) + schema | `GET /booking/{id}` | P0 | `@smoke`, `@regression` | `tests/booking-crud.spec.ts` |
| `RB-BOOK-003` | Full update via `PUT` (Cookie & Basic auth) | `PUT /booking/{id}` | P0 | `@regression` | `tests/booking-crud.spec.ts` |
| `RB-BOOK-004` | Partial update via `PATCH` (top-level & nested dates) | `PATCH /booking/{id}` | P0 | `@regression` | `tests/booking-crud.spec.ts` |
| `RB-BOOK-005` | Delete booking (`201`), `GET` `404`, absent from list | `DELETE /booking/{id}` | P0 | `@smoke`, `@regression` | `tests/booking-crud.spec.ts` |
| `RB-BOOK-006` | Chained E2E booking lifecycle | All endpoints | P0 | `@smoke`, `@regression` | `tests/booking-crud.spec.ts` |
| `RB-BOOK-007` | XML content negotiation (`text/xml` / `application/xml`) | `POST`/`GET`/`PUT`/`PATCH` | P1 | `@regression` | `tests/booking-crud.spec.ts` |
| `RB-BOOK-008` | Mixed JSON ↔ XML content negotiation | `POST`/`PUT`/`PATCH` | P2 | `@regression` | `tests/booking-crud.spec.ts` |
| `RB-BOOK-009` | Non-idempotent `POST /booking` duplicate payloads | `POST /booking` | P2 | `@regression` | `tests/booking-crud.spec.ts` |
| `RB-SRCH-001` | List all booking IDs + schema | `GET /booking` | P1 | `@smoke`, `@regression` | `tests/booking-search.spec.ts` |
| `RB-SRCH-002` | Filter by `firstname`, `lastname`, `checkin`, `checkout` & combined | `GET /booking` | P1 | `@regression` | `tests/booking-search.spec.ts` |
| `RB-SRCH-003` | No-match filter `[]` & invalid date filter `400` | `GET /booking` | P2 | `@negative`, `@regression` | `tests/booking-search.spec.ts` |
| `RB-SRCH-004` | Multiple matches, case sensitivity & date boundaries | `GET /booking` | P2 | `@regression` | `tests/booking-search.spec.ts` |
| `RB-CONTRACT-001` | Ajv JSON Schema validation across JSON endpoints | All JSON endpoints | P0 | `@smoke`, `@regression` | `auth`, `booking-crud`, `booking-search` |
| `RB-CONTRACT-002` | Response headers & error payload hygiene | All endpoints | P1 | `@regression` | `tests/booking-crud.spec.ts` |
| `RB-DDT-001` | Data-driven booking profiles (`bookings_data.json`) | `POST`/`GET` `/booking` | P1 | `@regression` | `tests/booking-crud.spec.ts` |
| `RB-NEG-001` | Unauthenticated, invalid/empty Cookie, or Bearer → `403` | `PUT`/`PATCH`/`DELETE` | P0 | `@negative`, `@regression` | `tests/booking-negative.spec.ts` |
| `RB-NEG-002` | Missing/null fields, invalid types, extra field & `PUT` invalid payloads | `POST`/`PUT` `/booking` | P1 | `@negative`, `@regression` | `tests/booking-negative.spec.ts` |
| `RB-NEG-003` | Optional `additionalneeds` omitted or empty (`200`) | `POST /booking` | P2 | `@regression` | `tests/booking-negative.spec.ts` |
| `RB-NEG-004` | Malformed JSON/XML (`400`), `{}` PATCH (`400`), `406`/`415` | `POST`/`PATCH`/`GET` | P2 | `@negative`, `@regression` | `tests/booking-negative.spec.ts` |
| `RB-NEG-005` | Non-existent/zero/negative/invalid IDs & double-delete (`404`) | `GET`/`PUT`/`PATCH`/`DELETE` | P1 | `@negative`, `@regression` | `tests/booking-negative.spec.ts` |
| `RB-NEG-006` | Partial payload rejected on `PUT` with `400` | `PUT /booking/{id}` | P1 | `@negative`, `@regression` | `tests/booking-negative.spec.ts` |
| `RB-BOUND-001` | Empty & whitespace-only strings rejected (`400`) | `POST`/`PUT` `/booking` | P2 | `@negative`, `@regression` | `tests/booking-negative.spec.ts` |
| `RB-BOUND-002` | Zero & decimal `totalprice` boundary handling | `POST /booking` | P2 | `@regression` | `tests/booking-negative.spec.ts` |
| `RB-BOUND-003` | Same-day & historical date bookings | `POST`/`GET` `/booking` | P2 | `@regression` | `tests/booking-crud.spec.ts` |
| `RB-BOUND-004` | XML special character & entity escaping | `POST /booking` | P2 | `@regression` | `tests/booking-crud.spec.ts` |
| `RB-SEC-001` | SQL & NoSQL injection payloads (4 parametrized checks) | `POST /auth`, `/booking`, `GET /booking` | P1 | `@security`, `@regression` | `tests/booking-security-perf.spec.ts` |
| `RB-SEC-002` | XSS payload stored & returned safely as JSON | `POST`/`GET` `/booking` | P1 | `@security`, `@regression` | `tests/booking-security-perf.spec.ts` |
| `RB-SEC-003` | Unauthenticated writes rejected; Basic auth on PATCH/DELETE; 10KB+ payload | `POST`/`PATCH`/`DELETE` `/booking` | P1 | `@security`, `@regression` | `tests/booking-security-perf.spec.ts` |
| `RB-SEC-004` | No `Set-Cookie` or credential leakage on `GET /booking/{id}` | `GET /booking/{id}` | P1 | `@security`, `@regression` | `tests/booking-security-perf.spec.ts` |
| `RB-SEC-005` | Auth response is not publicly cacheable | `POST /auth` | P2 | `@security`, `@regression` | `tests/booking-security-perf.spec.ts` |
| `RB-SEC-006` | Sequential `POST /booking` IDs not predictably `+1` | `POST /booking` | P2 | `@security`, `@regression` | `tests/booking-security-perf.spec.ts` |
| `RB-I18N-001` | Unicode, accented characters & emojis round-trip | `POST`/`GET` `/booking` | P2 | `@regression` | `tests/booking-security-perf.spec.ts` |
| `RB-I18N-002` | URL-reserved chars & extreme date/price boundaries | `POST`/`GET` `/booking` | P2 | `@regression` | `tests/booking-security-perf.spec.ts` |
| `RB-CONC-001` | Parallel booking creation (5 concurrent calls) | `POST /booking` | P2 | `@performance`, `@regression` | `tests/booking-security-perf.spec.ts` |
| `RB-CONC-002` | Concurrent `PUT` & `DELETE` on same booking | `PUT`/`DELETE` `/booking/{id}` | P2 | `@performance`, `@regression` | `tests/booking-security-perf.spec.ts` |
| `RB-RES-001` | `executeWithRetry` recovers from transient `503` (`mock`) | `GET /__mock/flaky` | P2 | `@mock`, `@regression` | `tests/booking-security-perf.spec.ts` |
| `RB-PERF-001` | Response time SLA checks | `/ping`, `/auth`, `/booking` | P2 | `@performance`, `@regression` | `tests/booking-security-perf.spec.ts` |

---

## 5. File-Level Implementation Blueprint

- **`package.json` & `tsconfig.json`**: TypeScript, `@playwright/test`, `ajv`, `allure-playwright`, `@types/node`, and `npm` scripts (`test:mock`, `test:dev`, `test:qa`, `test:smoke`, `typecheck`, `clean`).
- **`playwright.config.ts`**: Configures `workers: 2`, `globalSetup`, and reporters (`list`, `junit`, `html`, `allure-playwright`).
- **`config/settings.ts`**, **`src/`**, and **`tests/`**: Modular TypeScript layers mirroring `java-restassured-testng` and `python-pytest-requests`.

---

## 6. Test Data & Guaranteed Cleanup Strategy

- `uniqueBooking(...)` generates UUID-suffixed payloads; `bookings_data.json` drives parameterized `RB-DDT-001`.
- `createdBookingIds` and `createTempBooking` fixtures delete all created bookings automatically in fixture teardown.
- `tests/mockServer.ts` maintains an in-memory `Map<number, Booking>` with XML escaping and `/__mock/flaky`.

---

## 7. Environment & Flakiness Strategy (`qa` vs. `dev` vs. `mock`)

- **`TEST_ENV=mock`**: Deterministic local Node `http` server (`81/81` pass, `2000ms` SLA).
- **`TEST_ENV=dev`**: Local development Restful-Booker (`http://localhost:3001`).
- **`TEST_ENV=qa`**: Live public sandbox (`https://restful-booker.herokuapp.com`, `5000ms` SLA).

---

## 8. Reporting & CI/CD Pipeline Plan

- **Reports**: Allure (`reports/allure-results/`), Playwright HTML (`reports/html/`), and JUnit XML (`reports/junit.xml`).
- **CI/CD (`.github/workflows/ts-api-tests.yml`)**: `push`/`pull_request` triggers are temporarily commented out (`workflow_dispatch` only); runs `npm ci`, `npm run typecheck`, `npx playwright test`, and uploads `typescript-playwright/reports/`.

---

## 9. Definition of Done (DoD)

- [x] All 44 automated `RB-*` IDs (**81** Playwright checks across 6 spec files) implemented and typechecked (`tsc --noEmit`).
- [x] `npm run test:mock` passes (`81/81` passed in `6.0s`).
- [x] Allure, Playwright HTML, and JUnit XML reporters configured and verified.
- [x] `.github/workflows/ts-api-tests.yml`, `typescript-playwright/README.md`, `.gitignore`, and root `README.md` updated.
