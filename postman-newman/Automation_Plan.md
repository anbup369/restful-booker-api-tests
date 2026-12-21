# Restful-Booker Postman + Newman API Automation Plan

**Target API**: `https://restful-booker.herokuapp.com/`  
**API Documentation Source**: https://restful-booker.herokuapp.com/apidoc/index.html  
**Manual Test Cases**: [Manual_Test_Cases.md](../Manual_Test_Cases.md)  
**Target Framework**: `postman-newman` (Postman Collection v2.1, Newman CLI, `newman-reporter-htmlextra`, JUnit XML)

---

## 1. Summary of the Documented APIs

The Restful-Booker documentation defines **7 endpoints** across 3 functional groups (`GET /ping`, `POST /auth`, and `/booking` CRUD/search).

---

## 2. Architecture (`postman-newman`)

1. **Collection (`collections/restful-booker.postman_collection.json`)**: Organized into 6 folders (`1. Ping`, `2. Auth`, `3. Booking CRUD, XML & DDT`, `4. Booking Search & Filters`, `5. Negative & Boundary`, `6. Security, i18n & Performance`) with `pm.test(...)` assertions and automatic `token` / `bookingid` environment variable chaining.
2. **Environments (`environments/`)**: `qa.postman_environment.json`, `dev.postman_environment.json` (`http://localhost:3001`), and `mock.postman_environment.json`.
3. **In-Process Mock Server (`scripts/mock-server.js` & `scripts/run-mock.js`)**: HTTP/REST-compliant Node `http` server supporting JSON/XML content negotiation, query filters, and `Cookie`/`Basic` auth.

---

## 3. Test Suite Scope

- Covers **41 sequential `RB-*` IDs** (**61 requests / 94 assertions**), including Ping, Auth, CRUD, E2E, XML, Search, Contracts, Negative/Boundary, Security, i18n, and SLA checks.
- **Excluded / Code-Only**: Parallel concurrency race tests (`RB-CONC-001`–`002`), mock-only `503` retry (`RB-RES-001`), and Out-of-Scope `application/x-www-form-urlencoded` / manual-only `RB-PROTO-001`–`003`.

---

## 4. Test Case Traceability Matrix

| Test ID | Flow / Scenario | Endpoint(s) | Priority | Collection Folder |
| :--- | :--- | :--- | :--- | :--- |
| `RB-PING-001` | Health check returns `201 Created` | `GET /ping` | P0 | `1. Ping` |
| `RB-PING-002` | Unsupported method `POST /ping` returns `405` | `POST /ping` | P2 | `1. Ping` |
| `RB-AUTH-001` | Valid credentials return `200` + schema-valid token | `POST /auth` | P0 | `2. Auth` |
| `RB-AUTH-002` | 7 negative auth scenarios (`401`/`400`/`415`) | `POST /auth` | P1 | `2. Auth` |
| `RB-AUTH-003` | Token reuse & second token generation | `POST /auth` | P1 | `2. Auth` |
| `RB-AUTH-004` | Conflicting auth headers precedence | `PUT /booking/{id}` | P2 | `5. Negative & Boundary` |
| `RB-BOOK-001` | Create booking (JSON) + schema | `POST /booking` | P0 | `3. Booking CRUD, XML & DDT` |
| `RB-BOOK-002` | Get booking by ID (JSON) + schema | `GET /booking/{id}` | P0 | `3. Booking CRUD, XML & DDT` |
| `RB-BOOK-003` | Full update via `PUT` (Cookie & Basic auth) | `PUT /booking/{id}` | P0 | `3. Booking CRUD, XML & DDT` |
| `RB-BOOK-004` | Partial update via `PATCH` (top-level & nested dates) | `PATCH /booking/{id}` | P0 | `3. Booking CRUD, XML & DDT` |
| `RB-BOOK-005` | Delete booking (`201`) & `GET` returns `404` | `DELETE /booking/{id}` | P0 | `3. Booking CRUD, XML & DDT` |
| `RB-BOOK-006` | Chained E2E booking lifecycle | All endpoints | P0 | `3. Booking CRUD, XML & DDT` |
| `RB-BOOK-007` | XML content negotiation (`text/xml` / `application/xml`) | `POST`/`GET` `/booking` | P1 | `3. Booking CRUD, XML & DDT` |
| `RB-BOOK-008` | Mixed JSON ↔ XML content negotiation & cleanup | `DELETE /booking/{id}` | P2 | `3. Booking CRUD, XML & DDT` |
| `RB-BOOK-009` | Non-idempotent `POST /booking` duplicate payloads | `POST /booking` | P2 | `3. Booking CRUD, XML & DDT` |
| `RB-SRCH-001` | List all booking IDs + non-empty array check | `GET /booking` | P1 | `4. Booking Search & Filters` |
| `RB-SRCH-002` | Filter by `firstname`, `checkin`, `checkout` | `GET /booking` | P1 | `4. Booking Search & Filters` |
| `RB-SRCH-003` | No-match filter `[]` & invalid date filter `400` | `GET /booking` | P2 | `4. Booking Search & Filters` |
| `RB-SRCH-004` | Case sensitivity & isolated date filters | `GET /booking` | P2 | `4. Booking Search & Filters` |
| `RB-CONTRACT-001` | Response schema validation across JSON endpoints | All JSON endpoints | P0 | `2. Auth`, `3. Booking CRUD`, `4. Search` |
| `RB-CONTRACT-002` | Response headers & error payload hygiene | `GET /booking/{id}` | P1 | `3. Booking CRUD, XML & DDT` |
| `RB-DDT-001` | Data-driven booking profiles (`bookings-data.json`) | `POST /booking` | P1 | `3. Booking CRUD, XML & DDT` |
| `RB-NEG-001` | Unauthenticated & Bearer write rejected (`403`) | `PUT`/`DELETE` `/booking/{id}` | P0 | `5. Negative & Boundary` |
| `RB-NEG-002` | Missing field, negative price, invalid date, `checkout < checkin` (`400`) | `POST /booking` | P1 | `5. Negative & Boundary` |
| `RB-NEG-003` | Optional `additionalneeds` omitted (`200`) | `POST /booking` | P2 | `5. Negative & Boundary` |
| `RB-NEG-004` | Malformed JSON/XML (`400`), `{}` PATCH (`400`), `406`/`415` | `POST`/`PATCH`/`GET` | P2 | `5. Negative & Boundary` |
| `RB-NEG-005` | Non-existent ID (`404`) | `DELETE /booking/999999999` | P1 | `5. Negative & Boundary` |
| `RB-NEG-006` | Partial payload rejected on `PUT` with `400` | `PUT /booking/{id}` | P1 | `5. Negative & Boundary` |
| `RB-BOUND-001` | Empty & whitespace-only strings rejected (`400`) | `POST /booking` | P2 | `5. Negative & Boundary` |
| `RB-BOUND-002` | Decimal `totalprice` boundary handling | `POST /booking` | P2 | `5. Negative & Boundary` |
| `RB-BOUND-003` | Same-day & historical date bookings | `POST /booking` | P2 | `5. Negative & Boundary` |
| `RB-BOUND-004` | XML special character & entity escaping | `POST /booking` | P2 | `5. Negative & Boundary` |
| `RB-SEC-001` | SQL & NoSQL injection payloads (`400`/`401`) | `POST /auth` | P1 | `6. Security, i18n & Performance` |
| `RB-SEC-002` | XSS payload stored & returned safely as JSON | `POST /booking` | P1 | `6. Security, i18n & Performance` |
| `RB-SEC-003` | Basic auth allowed on `PATCH /booking/{id}` | `PATCH /booking/{id}` | P1 | `6. Security, i18n & Performance` |
| `RB-SEC-004` | No `Set-Cookie` or credential leakage on `GET` | `GET /booking/{id}` | P1 | `6. Security, i18n & Performance` |
| `RB-SEC-005` | Auth response is not publicly cacheable | `POST /auth` | P2 | `2. Auth` |
| `RB-SEC-006` | Booking IDs not predictably `+1` sequential | `POST /booking` | P2 | `6. Security, i18n & Performance` |
| `RB-I18N-001` | Unicode, accented characters & emojis round-trip | `POST /booking` | P2 | `6. Security, i18n & Performance` |
| `RB-I18N-002` | URL-reserved chars & extreme date/price boundaries | `POST /booking` | P2 | `6. Security, i18n & Performance` |
| `RB-PERF-001` | Response time SLA check (`GET /ping < 2000ms`) | `GET /ping` | P2 | `6. Security, i18n & Performance` |

---

## 5. Reporting & CI/CD Pipeline Plan

- **Reporters**: `cli`, `junit` (`reports/newman-report.xml`), and `htmlextra` (`reports/newman-report.html`).
- **CI/CD (`.github/workflows/postman-api-tests.yml`)**: `push`/`pull_request` triggers are temporarily commented out (`workflow_dispatch` only); runs `npm ci`, executes `npm run test:mock` (or `npm test` for `qa`), and archives `postman-newman/reports/`.

---

## 6. Definition of Done (DoD)

- [x] `npm run test:mock` passes **61/61 requests (94/94 assertions)** with `0` failures.
- [x] `reports/newman-report.html` (`htmlextra`) and `reports/newman-report.xml` (`junit`) generated and verified.
- [x] `.github/workflows/postman-api-tests.yml`, `postman-newman/README.md`, and root `README.md` updated.
