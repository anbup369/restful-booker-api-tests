# Restful-Booker API — Manual Test Cases

**Base URL (QA)**: `https://restful-booker.herokuapp.com`  
**Base URL (Mock)**: `http://127.0.0.1:<port>` (`LocalMockServer`)  
**API Reference**: https://restful-booker.herokuapp.com/apidoc/index.html  
**Out of Scope**: `application/x-www-form-urlencoded` request/response payloads.

---

## Pre-Execution Checklist
- **Credentials**: Default `username=admin`, `password=password123` (or CI-configured secrets).
- **Auth Options for `PUT` / `PATCH` / `DELETE`**:
  - `Cookie: token=<token>` (obtained from `POST /auth`), **or**
  - `Authorization: Basic YWRtaW46cGFzc3dvcmQxMjM=`
- **Sandbox Reset Awareness**: `https://restful-booker.herokuapp.com` resets its database periodically (~10–15 mins). Always create fresh bookings per test (`POST /booking`) rather than hardcoding `/booking/1`, and clean up created IDs via `DELETE /booking/{id}` after manual runs.

## Recommended Manual Testing Tools
- **Primary Client (Postman / Bruno / IntelliJ `.http`)**:
  - **Postman**: Use separate `qa` and `mock` Environments plus Post-response scripts to auto-capture `token` (`POST /auth`) and `bookingid` (`POST /booking`) for chained flows (`RB-BOOK-006`).
  - **Bruno** *(alternative)*: Offline-first, Git-friendly `.bru` files stored directly in the repo with no cloud/account limits.
  - **IntelliJ IDEA HTTP Client (`.http` + `http-client.env.json`)** *(alternative)*: Run and version-control manual requests directly inside the existing `java-restassured-testng` IntelliJ project.
- **Raw HTTP & Header Edge Cases (`cURL`)**:
  - Use `curl -i` for `RB-PROTO-001`–`003`, `RB-NEG-004`, and `RB-SEC-005` so GUI clients don't auto-normalize trailing slashes or inject default headers (`Accept`, `User-Agent`).

---

## Summary by API Testing Type

| # | API Testing Type | Test Case IDs |
| :--- | :--- | :--- |
| 1 | Smoke Testing | `RB-PING-001`, `RB-AUTH-001`, `RB-BOOK-001`, `RB-BOOK-002`, `RB-BOOK-005` |
| 2 | Functional & Regression Testing | `RB-AUTH-003`, `RB-BOOK-003`, `RB-BOOK-004`, `RB-BOOK-009`, `RB-SRCH-001`, `RB-SRCH-002`, `RB-SRCH-004` |
| 3 | End-to-End (E2E) / Workflow Testing | `RB-BOOK-006` |
| 4 | Contract & Schema Validation | `RB-CONTRACT-001`, `RB-CONTRACT-002` |
| 5 | Negative, Validation & Boundary Testing | `RB-PING-002`, `RB-AUTH-002`, `RB-AUTH-004`, `RB-SRCH-003`, `RB-NEG-001` to `RB-NEG-006`, `RB-BOUND-001` to `RB-BOUND-004` |
| 6 | Content Negotiation Testing | `RB-BOOK-007`, `RB-BOOK-008` |
| 7 | Data-Driven Testing | `RB-DDT-001` |
| 8 | API Security & Input Sanitization | `RB-SEC-001` to `RB-SEC-005` |
| 9 | Internationalization (i18n) & Encoding | `RB-I18N-001`, `RB-I18N-002` |
| 10 | Concurrency & Idempotency | `RB-CONC-001`, `RB-CONC-002`, `RB-NEG-005` |
| 11 | Resilience & Fault-Tolerance (`mock`) | `RB-RES-001` |
| 12 | Lightweight SLA / Latency Checks | `RB-PERF-001` |
| 13 | HTTP Protocol & Exploratory Edge Cases | `RB-PROTO-001` to `RB-PROTO-003` |

---

## 1. Ping (`GET /ping`)

### `RB-PING-001` — Health Check Returns `201 Created`
- **Testing Type**: Smoke, Functional
- **Priority / Groups**: `P0` | `smoke`, `regression`
- **Endpoint**: `GET /ping`
- **Preconditions**: Target server is reachable.
- **Request**: No headers or body required.
- **Steps**:
  1. Send `GET /ping`.
- **Expected Result**:
  - Status code is `201 Created`.
  - Response body is `Created` (plain text).

### `RB-PING-002` — Unsupported HTTP Method on `/ping`
- **Testing Type**: Negative, Security (HTTP Method Tampering)
- **Priority / Groups**: `P2` | `negative`, `security`, `regression`
- **Endpoint**: `POST /ping`
- **Preconditions**: Target server is reachable.
- **Request**: Empty body.
- **Steps**:
  1. Send `POST /ping`.
- **Expected Result**:
  - Status code is `405 Method Not Allowed` (per HTTP/REST standard; if the server returns `404`, log it as a defect in Section 12).

---

## 2. Auth (`POST /auth`)

### `RB-AUTH-001` — Create Token with Valid Credentials
- **Testing Type**: Smoke, Functional
- **Priority / Groups**: `P0` | `smoke`, `regression`
- **Endpoint**: `POST /auth`
- **Preconditions**: Valid credentials (`admin` / `password123` or configured CI credentials).
- **Request**:
  - Headers: `Content-Type: application/json`
  - Body: `{ "username": "admin", "password": "password123" }`
- **Steps**:
  1. Send `POST /auth` with valid credentials.
- **Expected Result**:
  - Status code is `200 OK`.
  - `Content-Type` header contains `application/json`.
  - Response JSON contains non-empty string field `token`.

### `RB-AUTH-002` — Create Token with Invalid, Missing, or Malformed Payloads
- **Testing Type**: Negative
- **Priority / Groups**: `P1` | `negative`, `regression`
- **Endpoint**: `POST /auth`
- **Preconditions**: None.
- **Request Variations**:
  1. Wrong password: `{ "username": "admin", "password": "wrong" }`
  2. Wrong username: `{ "username": "invalid", "password": "password123" }`
  3. Missing `password`: `{ "username": "admin" }`
  4. Missing `username`: `{ "password": "password123" }`
  5. Empty JSON body: `{}`
  6. Malformed JSON body: `{ "username": "admin", `
  7. Wrong/missing `Content-Type`: `Content-Type: text/plain`
- **Steps**:
  1. Send `POST /auth` for each variation.
- **Expected Result**:
  - Variations 1–2 (wrong username/password): `401 Unauthorized` with **no** `token` field.
  - Variations 3–6 (missing fields, empty `{}`, malformed JSON): `400 Bad Request` with **no** `token` field.
  - Variation 7 (wrong/missing `Content-Type`): `415 Unsupported Media Type` with **no** `token` field.
  - *(If the server returns `200 OK` with `{ "reason": "Bad credentials" }`, log it as a defect in Section 12.)*

### `RB-AUTH-003` — Token Reuse & Multi-Token Generation
- **Testing Type**: Functional & Regression
- **Priority / Groups**: `P1` | `regression`
- **Endpoints**: `POST /auth`, `PUT /booking/{id}`, `PATCH /booking/{id}`, `DELETE /booking/{id}`
- **Preconditions**: A booking exists (`bookingid`).
- **Steps**:
  1. Call `POST /auth` to obtain `token1`, and reuse `token1` across sequential `PUT` and `PATCH` calls.
  2. Call `POST /auth` again to obtain `token2`, and use `token2` to `DELETE /booking/{id}`.
- **Expected Result**:
  - Both `token1` and `token2` are valid, non-empty strings.
  - Sequential updates with `token1` return `200 OK`; `DELETE` with `token2` returns `201 Created`.

---

## 3. Booking CRUD & E2E (`POST`, `GET`, `PUT`, `PATCH`, `DELETE`)

### `RB-BOOK-001` — Create Booking (JSON)
- **Testing Type**: Smoke, Functional
- **Priority / Groups**: `P0` | `smoke`, `regression`
- **Endpoint**: `POST /booking`
- **Preconditions**: None.
- **Request**:
  - Headers: `Content-Type: application/json`, `Accept: application/json`
  - Body:
    ```json
    {
      "firstname": "Jim",
      "lastname": "Brown",
      "totalprice": 111,
      "depositpaid": true,
      "bookingdates": { "checkin": "2026-01-01", "checkout": "2026-01-05" },
      "additionalneeds": "Breakfast"
    }
    ```
- **Steps**:
  1. Send `POST /booking`.
  2. Record `bookingid` for cleanup.
- **Expected Result**:
  - Status code is `200 OK`.
  - Response JSON contains numeric `bookingid` (`> 0`) and `booking` object matching all sent fields.

### `RB-BOOK-002` — Get Booking by ID (JSON)
- **Testing Type**: Smoke, Functional
- **Priority / Groups**: `P0` | `smoke`, `regression`
- **Endpoint**: `GET /booking/{id}`
- **Preconditions**: A booking is created via `POST /booking` and its `bookingid` is captured.
- **Request**:
  - Headers: `Accept: application/json`
- **Steps**:
  1. Send `GET /booking/{bookingid}`.
- **Expected Result**:
  - Status code is `200 OK`.
  - Response JSON matches `firstname`, `lastname`, `totalprice`, `depositpaid`, `bookingdates.{checkin, checkout}`, and `additionalneeds` of the created booking.

### `RB-BOOK-003` — Full Update Booking via `PUT` (Cookie & Basic Auth)
- **Testing Type**: Functional & Regression
- **Priority / Groups**: `P0` | `regression`
- **Endpoint**: `PUT /booking/{id}`
- **Preconditions**: A booking exists (`bookingid`), and a valid auth token is obtained via `POST /auth`.
- **Request**:
  - Headers (Run A): `Content-Type: application/json`, `Accept: application/json`, `Cookie: token=<token>`
  - Headers (Run B): `Content-Type: application/json`, `Accept: application/json`, `Authorization: Basic YWRtaW46cGFzc3dvcmQxMjM=`
  - Body: Full updated booking JSON with new `firstname`, `lastname`, `totalprice`, `depositpaid`, `bookingdates`, and `additionalneeds`.
- **Steps**:
  1. Send `PUT /booking/{bookingid}` using `Cookie` auth.
  2. Send `GET /booking/{bookingid}` to verify persistence.
  3. Repeat `PUT /booking/{bookingid}` using `Authorization: Basic ...`.
- **Expected Result**:
  - Status code is `200 OK`.
  - Response and subsequent `GET` reflect all updated fields.

### `RB-BOOK-004` — Partial Update Booking via `PATCH` (Top-Level & Nested Dates)
- **Testing Type**: Functional & Regression
- **Priority / Groups**: `P0` | `regression`
- **Endpoint**: `PATCH /booking/{id}`
- **Preconditions**: A booking exists (`bookingid`), and a valid auth token is obtained.
- **Request**:
  - Headers: `Content-Type: application/json`, `Accept: application/json`, `Cookie: token=<token>` (also verify with `Authorization: Basic ...`)
  - Body (Run A - top-level): `{ "firstname": "James", "lastname": "Updated" }`
  - Body (Run B - nested dates): `{ "bookingdates": { "checkin": "2026-02-01", "checkout": "2026-02-10" } }`
  - Body (Run C - single nested sub-field): `{ "bookingdates": { "checkin": "2026-02-05" } }`
- **Steps**:
  1. Send `PATCH /booking/{bookingid}` with Run A payload using `Cookie` auth, and verify `Authorization: Basic ...` on a subsequent `PATCH`.
  2. Verify `firstname` and `lastname` changed while `totalprice`, `depositpaid`, `bookingdates`, and `additionalneeds` remained unchanged.
  3. Send `PATCH /booking/{bookingid}` with Run B payload.
  4. Verify `bookingdates` updated while other fields remained intact.
  5. Send `PATCH /booking/{bookingid}` with Run C payload and document whether `checkout` is preserved or overwritten.
- **Expected Result**:
  - Status code is `200 OK` on all calls.
  - Run A & B modify only targeted fields while preserving untouched fields; Run C preserves `bookingdates.checkout` (if `checkout` is wiped to `null` or the request fails, log as a defect in Section 12).

### `RB-BOOK-005` — Delete Booking and Verify Removal
- **Testing Type**: Smoke, Functional
- **Priority / Groups**: `P0` | `smoke`, `regression`
- **Endpoint**: `DELETE /booking/{id}`
- **Preconditions**: A booking exists (`bookingid`), and valid auth (`Cookie: token=<token>` or `Authorization: Basic ...`) is available.
- **Steps**:
  1. Send `DELETE /booking/{bookingid}` with `Cookie: token=<token>` (and test a second booking with `Authorization: Basic ...`).
  2. Send `GET /booking/{bookingid}`.
  3. Send `GET /booking` and check the returned ID list.
- **Expected Result**:
  - `DELETE` returns `201 Created` for both auth mechanisms.
  - Subsequent `GET /booking/{bookingid}` returns `404 Not Found`.
  - Deleted `bookingid` is absent from `GET /booking`.

### `RB-BOOK-006` — End-to-End (E2E) Booking Lifecycle
- **Testing Type**: End-to-End (E2E) / Workflow
- **Priority / Groups**: `P0` | `regression`
- **Endpoints**: `GET /ping` → `POST /auth` → `POST /booking` → `GET /booking/{id}` → `GET /booking` → `PUT /booking/{id}` → `PATCH /booking/{id}` → `DELETE /booking/{id}` → `GET /booking/{id}`
- **Steps**:
  1. Verify `GET /ping` returns `201`.
  2. Generate auth token via `POST /auth`.
  3. Create booking via `POST /booking` and capture `bookingid`.
  4. Retrieve booking via `GET /booking/{bookingid}` and verify fields.
  5. Query `GET /booking` and verify `bookingid` is present in the list.
  6. Update full booking via `PUT /booking/{bookingid}`.
  7. Partially update booking via `PATCH /booking/{bookingid}`.
  8. Delete booking via `DELETE /booking/{bookingid}`.
  9. Call `GET /booking/{bookingid}` and confirm `404`.
- **Expected Result**:
  - Every step succeeds with expected status codes and state transitions end-to-end.

### `RB-BOOK-007` — XML Content Negotiation (`text/xml` / `application/xml`)
- **Testing Type**: Content Negotiation, Functional
- **Priority / Groups**: `P1` | `regression`
- **Endpoints**: `POST /booking`, `GET /booking/{id}`, `PUT /booking/{id}`, `PATCH /booking/{id}`
- **Preconditions**: Valid auth token for `PUT` and `PATCH`.
- **Request**:
  - Headers: `Content-Type: text/xml`, `Accept: application/xml`
  - Body:
    ```xml
    <booking>
      <firstname>Jim</firstname>
      <lastname>Brown</lastname>
      <totalprice>111</totalprice>
      <depositpaid>true</depositpaid>
      <bookingdates>
        <checkin>2026-01-01</checkin>
        <checkout>2026-01-05</checkout>
      </bookingdates>
      <additionalneeds>Breakfast</additionalneeds>
    </booking>
    ```
- **Steps**:
  1. Create a booking with XML request and `Accept: application/xml`.
  2. Retrieve via `GET /booking/{id}` with `Accept: application/xml`.
  3. Update via `PUT` and `PATCH` using XML payload and `Accept: application/xml`.
- **Expected Result**:
  - Status code is `200 OK` on each call.
  - Response `Content-Type` is `application/xml` (or `text/xml`) and XML elements match the sent values.

### `RB-BOOK-008` — Mixed Content Negotiation (JSON ↔ XML)
- **Testing Type**: Content Negotiation, Functional
- **Priority / Groups**: `P2` | `regression`
- **Endpoints**: `POST /booking`, `PUT /booking/{id}`, `PATCH /booking/{id}`
- **Steps**:
  1. Send JSON body (`Content-Type: application/json`) with `Accept: application/xml`.
  2. Send XML body (`Content-Type: text/xml`) with `Accept: application/json`.
- **Expected Result**:
  - Status code is `200 OK` on both calls.
  - Step 1 returns valid XML (`Content-Type: application/xml`); Step 2 returns valid JSON (`Content-Type: application/json`).

---

## 4. Booking Search & Filtering (`GET /booking`)

### `RB-SRCH-001` — Get All Booking IDs
- **Testing Type**: Functional & Regression
- **Priority / Groups**: `P1` | `regression`
- **Endpoint**: `GET /booking`
- **Preconditions**: At least one booking exists (create one if needed).
- **Steps**:
  1. Send `GET /booking` with no query parameters.
- **Expected Result**:
  - Status code is `200 OK`.
  - Response is a non-empty JSON array where each element contains numeric `bookingid`.

### `RB-SRCH-002` — Filter Bookings by Name and Dates (Individual & Combined)
- **Testing Type**: Functional & Regression
- **Priority / Groups**: `P1` | `regression`
- **Endpoint**: `GET /booking`
- **Preconditions**: Create a booking with unique `firstname`, `lastname`, `checkin` (e.g., `2026-05-10`), and `checkout` (e.g., `2026-05-15`).
- **Steps**:
  1. `GET /booking?firstname=<uniqueFirst>`
  2. `GET /booking?lastname=<uniqueLast>`
  3. `GET /booking?checkin=2026-05-10` (exact `>=` boundary) and `checkin=2026-05-09`
  4. `GET /booking?checkout=2026-05-15` **in isolation** (without `firstname`/`lastname`/`checkin`) to verify the `checkout` filter directly
  5. `GET /booking?firstname=<uniqueFirst>&lastname=<uniqueLast>&checkin=2026-05-10&checkout=2026-05-15`
- **Expected Result**:
  - Status code is `200 OK` for all queries.
  - Created `bookingid` is returned in matching queries.

### `RB-SRCH-003` — No-Match Filter & Invalid Date Query Params
- **Testing Type**: Negative & Boundary
- **Priority / Groups**: `P2` | `negative`, `regression`
- **Endpoint**: `GET /booking`
- **Steps**:
  1. `GET /booking?firstname=NonExistentUser99999`
  2. `GET /booking?checkin=invalid-date`
- **Expected Result**:
  - Non-matching filter returns `200 OK` with `[]`.
  - Invalid date format returns `400 Bad Request` (if the server returns `500` or `200`, log it as a defect in Section 12).

### `RB-SRCH-004` — Search Case-Sensitivity, Multiple Matches & Date Exclusion Boundary
- **Testing Type**: Functional & Boundary
- **Priority / Groups**: `P2` | `regression`
- **Endpoint**: `GET /booking`
- **Preconditions**: Create 2 bookings with the same unique `firstname` (e.g., `"AliceUnique"`) and `checkin: "2026-06-10"`.
- **Steps**:
  1. Query `GET /booking?firstname=AliceUnique` and verify both `bookingid`s are returned without duplicates.
  2. Query `GET /booking?firstname=aliceunique` (lowercase) and observe case-sensitivity behavior.
  3. Query `GET /booking?firstname=AliceUnique&checkin=2026-06-11` (one day after `checkin`).
- **Expected Result**:
  - Step 1 returns both created IDs with no duplicates.
  - Step 2 documents actual case-sensitivity behavior.
  - Step 3 excludes the `2026-06-10` bookings (confirming `>=` boundary).

---

## 5. Contract & Schema Validation

### `RB-CONTRACT-001` — JSON Schema Validation Across All JSON Endpoints
- **Testing Type**: Contract & Schema Validation
- **Priority / Groups**: `P0` | `regression`
- **Endpoints**: `POST /auth`, `GET /booking`, `GET /booking/{id}`, `POST /booking`, `PUT /booking/{id}`, `PATCH /booking/{id}`
- **Steps**:
  1. Execute each endpoint and validate the JSON response body against its schema (`auth-schema.json`, `booking-ids-schema.json`, `booking-schema.json`, `create-booking-schema.json`).
- **Expected Result**:
  - Zero schema violations (types, required properties, nested `bookingdates` structure).

### `RB-CONTRACT-002` — Response Headers & Error Payload Hygiene
- **Testing Type**: Contract & Schema Validation
- **Priority / Groups**: `P1` | `regression`
- **Endpoints**: All endpoints
- **Steps**:
  1. Inspect response `Content-Type` headers for JSON (`application/json`), XML (`application/xml`), and plain text (`/ping`, `DELETE`).
  2. Trigger `403` / `404` / `500` responses and inspect headers/body.
- **Expected Result**:
  - `Content-Type` matches requested/expected format.
  - Error responses do not expose internal stack traces or file paths.

---

## 6. Data-Driven Testing

### `RB-DDT-001` — Create & Retrieve Multiple Booking Profiles
- **Testing Type**: Data-Driven Testing
- **Priority / Groups**: `P1` | `regression`
- **Endpoint**: `POST /booking` → `GET /booking/{id}`
- **Test Data**: `bookings-data.json` containing varied profiles (`depositpaid=true/false`, `totalprice=0` vs. high value, with/without `additionalneeds`, different date ranges).
- **Steps**:
  1. For each row in `bookings-data.json`, send `POST /booking`.
  2. Verify via `GET /booking/{id}`.
  3. Clean up each created `bookingid`.
- **Expected Result**:
  - All valid dataset rows return `200 OK` and persist accurately.

---

## 7. Negative, Validation & Boundary Testing

### `RB-NEG-001` — Unauthenticated, Wrong Scheme, or Empty Auth on Protected Endpoints
- **Testing Type**: Negative, Security (AuthZ)
- **Priority / Groups**: `P0` | `negative`, `security`, `regression`
- **Endpoints**: `PUT /booking/{id}`, `PATCH /booking/{id}`, `DELETE /booking/{id}`
- **Preconditions**: A valid `bookingid` exists.
- **Variations**:
  1. No `Cookie` and no `Authorization` header.
  2. Invalid `Cookie: token=invalid123` or empty `Cookie: token=`.
  3. Invalid `Authorization: Basic aW52YWxpZDppbnZhbGlk` or empty `Authorization: Basic `.
  4. Wrong auth scheme: `Authorization: Bearer <valid_token>`.
- **Steps**:
  1. Send `PUT`, `PATCH`, and `DELETE` for each variation.
- **Expected Result**:
  - Status code is `403 Forbidden` for all variations.
  - Original booking remains unchanged when checked via `GET /booking/{id}`.

### `RB-NEG-002` — Missing Required Fields, Nulls, Extra Fields & Invalid Types
- **Testing Type**: Negative, Boundary
- **Priority / Groups**: `P1` | `negative`, `regression`
- **Endpoints**: `POST /booking`, `PUT /booking/{id}`
- **Variations**:
  1. Missing `firstname`, `lastname`, `totalprice`, `depositpaid`, or `bookingdates`.
  2. `null` values for required fields.
  3. Non-numeric `totalprice` (`"abc"`), negative `totalprice` (`-50`), `depositpaid` as string `"true"` or `1`, `checkout` earlier than `checkin`, invalid date format (`"01-01-2026"`).
  4. Extra unknown JSON field (e.g., `"vip": true`) alongside valid fields.
- **Steps**:
  1. Send `POST` / `PUT` with each payload variation.
- **Expected Result**:
  - Variations 1–3 (missing required fields, `null` values, invalid types/negative price/inverted dates/invalid date format): `400 Bad Request` (if the server returns `500` or `200`, log it as a defect in Section 12).
  - Variation 4 (extra unknown field `"vip": true`): safely ignored (`200 OK`) or rejected with `400 Bad Request` (never `500`).

### `RB-NEG-003` — Optional Field (`additionalneeds`) Omitted or Empty
- **Testing Type**: Boundary / Validation
- **Priority / Groups**: `P2` | `regression`
- **Endpoint**: `POST /booking`
- **Steps**:
  1. Send `POST /booking` without `additionalneeds` key.
  2. Send `POST /booking` with `"additionalneeds": ""`.
- **Expected Result**:
  - Status code is `200 OK` (or documented validation response) and booking is retrievable via `GET /booking/{id}`.

### `RB-NEG-004` — Malformed JSON/XML, Empty PATCH `{}` & Unsupported Headers
- **Testing Type**: Negative
- **Priority / Groups**: `P2` | `negative`, `regression`
- **Endpoints**: `POST /booking`, `PATCH /booking/{id}`, `GET /booking/{id}`
- **Steps**:
  1. Send malformed JSON `{ "firstname": "Jim", ` and malformed XML `<booking><firstname>Jim</booking>` (`Content-Type: text/xml`) to `POST /booking`.
  2. Send empty JSON `{}` to `PATCH /booking/{id}` with valid auth.
  3. Send `Accept: text/plain` or `Content-Type: text/plain` to `GET`/`POST /booking`.
- **Expected Result**:
  - Malformed JSON/XML returns `400 Bad Request` (never `500`).
  - Unsupported `Accept` (`text/plain`) returns `406 Not Acceptable`; unsupported `Content-Type` (`text/plain`) returns `415 Unsupported Media Type` (if the server returns `418`, log it as a defect in Section 12).
  - Empty `{}` PATCH returns `400 Bad Request` (or `200 OK` no-op without altering existing fields; never `500`).

### `RB-NEG-005` — Double-Delete (Idempotency) & Non-Existent / Zero / Negative / Invalid IDs
- **Testing Type**: Negative, Idempotency
- **Priority / Groups**: `P1` | `negative`, `regression`
- **Endpoints**: `GET /booking/{id}`, `PUT /booking/{id}`, `PATCH /booking/{id}`, `DELETE /booking/{id}`
- **Steps**:
  1. Call `GET`, `PUT`, `PATCH`, `DELETE` on `/booking/999999999`.
  2. Call `GET /booking/0`, `GET /booking/-1`, and `GET /booking/abc` (non-numeric ID).
  3. Create and delete a booking, then call `DELETE /booking/{id}` a second time.
- **Expected Result**:
  - Non-existent, zero, and negative IDs (`/booking/999999999`, `/booking/0`, `/booking/-1`) return `404 Not Found`.
  - Non-numeric ID (`/booking/abc`) returns `400 Bad Request` (or `404 Not Found`, never `500`).
  - Second `DELETE` on an already-deleted booking returns `404 Not Found` (if the server returns `405`, log it as a defect in Section 12).

### `RB-NEG-006` — Partial Payload Rejected on `PUT /booking/{id}` (vs. `PATCH`)
- **Testing Type**: Negative, REST Semantics
- **Priority / Groups**: `P1` | `negative`, `regression`
- **Endpoint**: `PUT /booking/{id}`
- **Preconditions**: A valid `bookingid` exists and valid auth is available.
- **Request**:
  - Headers: `Content-Type: application/json`, `Cookie: token=<token>`
  - Body: `{ "firstname": "OnlyFirst", "lastname": "OnlyLast" }`
- **Steps**:
  1. Send partial payload to `PUT /booking/{bookingid}`.
- **Expected Result**:
  - `PUT` rejects the incomplete payload with `400 Bad Request` (unlike `PATCH` which accepts partial payloads; if `500` is returned, log as a defect in Section 12).
  - Original booking remains intact when checked via `GET /booking/{bookingid}`.

---

## 8. API Security & Input Sanitization

### `RB-SEC-001` — SQL / NoSQL Injection Payloads
- **Testing Type**: Security
- **Priority / Groups**: `P1` | `security`, `regression`
- **Endpoints**: `POST /auth`, `POST /booking`, `GET /booking`
- **Steps**:
  1. Send `' OR 1=1 --` and `{"$ne": null}` in `POST /auth` `username`/`password`.
  2. Send `' OR '1'='1` in `POST /booking` `firstname` and `GET /booking?firstname=' OR '1'='1`.
- **Expected Result**:
  - `POST /auth` returns `401 Unauthorized` (or `400 Bad Request` for non-string JSON object) and **never** issues a token.
  - `GET /booking` returns `200 OK` with `[]` (or `400 Bad Request`), does **not** dump unauthorized records, and never returns `500`.

### `RB-SEC-002` — XSS Payload Handling
- **Testing Type**: Security
- **Priority / Groups**: `P1` | `security`, `regression`
- **Endpoint**: `POST /booking` → `GET /booking/{id}`
- **Steps**:
  1. Create a booking with `"firstname": "<script>alert(1)</script>"`.
  2. Retrieve via `GET /booking/{id}`.
- **Expected Result**:
  - Server handles input safely without `500` error and returns JSON with `Content-Type: application/json` (not `text/html`).

### `RB-SEC-003` — Oversized Payload Handling
- **Testing Type**: Security, Boundary
- **Priority / Groups**: `P2` | `security`, `regression`
- **Endpoint**: `POST /booking`
- **Steps**:
  1. Send a 10KB+ string in `additionalneeds`.
- **Expected Result**:
  - Server either accepts cleanly (`200`) or rejects with `413` / `400` without crashing or timing out.

### `RB-SEC-004` — Sensitive Data Redaction in Logs
- **Testing Type**: Security, Observability
- **Priority / Groups**: `P1` | `security`, `regression`
- **Endpoints**: `POST /auth`, `PUT /booking/{id}`, `DELETE /booking/{id}`
- **Steps**:
  1. Execute requests with `log.all=true`.
  2. Inspect console/file logs generated by REST Assured + Log4j2.
- **Expected Result**:
  - `Authorization` and `Cookie` headers are masked/blacklisted; `X-Correlation-ID` is present.

### `RB-SEC-006` — Predictable / Enumerable Booking IDs
- **Testing Type**: Security (ID Enumeration / BOLA Risk)
- **Priority / Groups**: `P2` | `security`, `regression`
- **Endpoint**: `POST /booking`
- **Steps**:
  1. Create two bookings sequentially via `POST /booking` and capture `id1` and `id2`.
  2. Compare `id1` and `id2` to check whether the API issues predictable sequential integers (`id2 == id1 + 1`).
- **Expected Result**:
  - Booking IDs should be non-predictable/opaque (not simple sequential auto-incrementing integers like `id1 + 1` that allow trivial enumeration; if sequential integers are returned, log as a security/enumeration defect in Section 12).

---

## 9. Internationalization (i18n) & Encoding

### `RB-I18N-001` — Unicode, Accented Characters & Emojis Round-Trip
- **Testing Type**: Internationalization (i18n)
- **Priority / Groups**: `P2` | `regression`
- **Endpoints**: `POST /booking` → `GET /booking/{id}` → `GET /booking?firstname=...`
- **Steps**:
  1. Create bookings with `José`, `Müller`, `日本語`, and `Hotel 🏨`.
  2. Retrieve by ID and query by `firstname`.
- **Expected Result**:
  - UTF-8 characters are preserved without mojibake (`?` or garbled bytes) across create, read, and filter.

### `RB-I18N-002` — URL-Reserved Characters & Extreme Date/Price Boundaries
- **Testing Type**: Encoding, Boundary
- **Priority / Groups**: `P2` | `regression`
- **Endpoints**: `POST /booking` → `GET /booking/{id}`
- **Steps**:
  1. Create a booking with `firstname: "Ann & Bob + Co/1"`, `totalprice: 2147483647`, `checkin: "2024-02-29"` (leap day), `checkout: "2099-12-31"`.
  2. Retrieve via `GET /booking/{id}`.
- **Expected Result**:
  - Status code is `200 OK` and all values round-trip accurately.

---

## 10. Concurrency, Resilience & Lightweight SLA

### `RB-CONC-001` — Parallel Booking Creation
- **Testing Type**: Concurrency
- **Priority / Groups**: `P2` | `regression`
- **Endpoint**: `POST /booking`
- **Steps**:
  1. Submit 5–10 concurrent `POST /booking` requests with unique guest names.
  2. Verify each response and clean up all created IDs.
- **Expected Result**:
  - All requests return `200 OK` with distinct `bookingid` values and no cross-request data corruption.

### `RB-CONC-002` — Concurrent Update & Delete on Same Booking
- **Testing Type**: Concurrency
- **Priority / Groups**: `P2` | `regression`
- **Endpoints**: `PUT /booking/{id}`, `DELETE /booking/{id}`
- **Steps**:
  1. Create a booking.
  2. Concurrently send `PUT /booking/{id}` and `DELETE /booking/{id}`.
- **Expected Result**:
  - No `500` server errors; responses are deterministic (`200`/`201` or `404`/`405`).

### `RB-RES-001` — Retry Resilience on Transient `503` / Timeout (`mock`)
- **Testing Type**: Resilience & Fault-Tolerance
- **Priority / Groups**: `P2` | `mock`, `regression`
- **Endpoint**: `GET /ping` or `GET /booking` on `LocalMockServer`
- **Preconditions**: Run with `-Denv=mock`; configure mock fault trigger to return `503` on attempt 1 and `200`/`201` on attempt 2.
- **Steps**:
  1. Execute service call wrapped in `RetryUtils`.
- **Expected Result**:
  - Client retries and succeeds on the subsequent attempt within configured retry count.

### `RB-PERF-001` — Response Time SLA Check
- **Testing Type**: Lightweight SLA / Performance
- **Priority / Groups**: `P2` | `performance`, `mock`
- **Endpoints**: `GET /ping`, `POST /auth`, `POST /booking`, `GET /booking/{id}`
- **Steps**:
  1. Execute each endpoint and measure response time (`response.time()`).
- **Expected Result**:
  - All endpoints respond within SLA threshold (e.g., `< 2000 ms` on `qa`, `< 500 ms` on `mock`).

---

## 11. HTTP Protocol, Boundary & Exploratory Edge Cases

### `RB-PROTO-001` — Trailing Slash & URL Normalization
- **Testing Type**: HTTP Protocol / Exploratory
- **Priority / Groups**: `P2` | `exploratory`
- **Endpoints**: `GET /booking/`, `POST /booking/`
- **Steps**:
  1. Send `GET /booking/` and `POST /booking/` with a trailing slash.
- **Expected Result**:
  - Routing behaves consistently with `/booking` (returns `200 OK` or clean redirect without `500`).

### `RB-PROTO-002` — `HEAD` / `OPTIONS` & CORS Header Inspection
- **Testing Type**: HTTP Protocol / Exploratory
- **Priority / Groups**: `P2` | `exploratory`
- **Endpoints**: `HEAD /ping`, `OPTIONS /booking`
- **Steps**:
  1. Send `HEAD /ping` and `OPTIONS /booking`.
- **Expected Result**:
  - Inspect `Allow` / `Access-Control-Allow-*` headers; no `500` server error.

### `RB-PROTO-003` — Unknown, Empty & Duplicate Query Parameters
- **Testing Type**: HTTP Protocol / Exploratory
- **Priority / Groups**: `P2` | `exploratory`, `negative`
- **Endpoint**: `GET /booking`
- **Steps**:
  1. `GET /booking?unknownParam=test`
  2. `GET /booking?firstname=`
  3. `GET /booking?firstname=Jim&firstname=Sally`
- **Expected Result**:
  - Server handles gracefully (`200 OK` or `400`, never `500`).

### `RB-BOUND-001` — Empty & Whitespace-Only Strings
- **Testing Type**: Boundary / Validation
- **Priority / Groups**: `P2` | `negative`, `regression`
- **Endpoints**: `POST /booking`, `PUT /booking/{id}`
- **Steps**:
  1. Send `"firstname": ""` and `"firstname": "   "`.
- **Expected Result**:
  - Required string fields (`firstname`, `lastname`) that are empty `""` or whitespace-only `"   "` are rejected with `400 Bad Request` (if `200` or `500` is returned, log as a defect in Section 12).

### `RB-BOUND-002` — Zero & Decimal `totalprice` Handling
- **Testing Type**: Boundary / Validation
- **Priority / Groups**: `P2` | `regression`
- **Endpoint**: `POST /booking` → `GET /booking/{id}`
- **Steps**:
  1. Create booking with `totalprice: 0`.
  2. Create booking with `totalprice: 99.95`.
- **Expected Result**:
  - `totalprice: 0` returns `200 OK` and persists `0`.
  - `totalprice: 99.95` preserves `99.95` (or rejects decimals with `400 Bad Request` if integer-only; silently truncating `99.95` to `99` is a defect to log in Section 12).

### `RB-BOUND-003` — Same-Day & Historical Date Bookings
- **Testing Type**: Boundary / Validation
- **Priority / Groups**: `P2` | `regression`
- **Endpoint**: `POST /booking` → `GET /booking/{id}`
- **Steps**:
  1. Create booking with `checkin: "2026-07-01"`, `checkout: "2026-07-01"`.
  2. Create booking with `checkin: "2015-01-01"`, `checkout: "2015-01-05"`.
- **Expected Result**:
  - Both return `200 OK` and persist exact dates.

### `RB-BOUND-004` — XML Special Character & Entity Escaping
- **Testing Type**: Boundary / Content Negotiation
- **Priority / Groups**: `P2` | `regression`
- **Endpoint**: `POST /booking` → `GET /booking/{id}`
- **Request**: `Content-Type: text/xml`, `Accept: application/xml`, `<firstname>Ann &amp; Bob &lt;VIP&gt;</firstname>`
- **Steps**:
  1. Create and retrieve booking in XML format.
- **Expected Result**:
  - XML entities are parsed and returned cleanly without XML parser errors.

### `RB-AUTH-004` — Conflicting Auth Headers Precedence
- **Testing Type**: Negative / Security
- **Priority / Groups**: `P2` | `negative`, `security`
- **Endpoints**: `PUT /booking/{id}`, `DELETE /booking/{id}`
- **Steps**:
  1. Send valid `Cookie: token=<valid>` + invalid `Authorization: Basic aW52YWxpZDppbnZhbGlk` together.
  2. Send invalid `Cookie: token=bad` + valid `Authorization: Basic YWRtaW46cGFzc3dvcmQxMjM=` together.
- **Expected Result**:
  - Document which auth header takes precedence (`200`/`201` vs `403`).

### `RB-BOOK-009` — Non-Idempotent `POST /booking` Duplicate Payloads
- **Testing Type**: Functional / REST Semantics
- **Priority / Groups**: `P2` | `regression`
- **Endpoint**: `POST /booking`
- **Steps**:
  1. Send the exact same `POST /booking` JSON payload twice sequentially.
- **Expected Result**:
  - Both requests return `200 OK` with two **distinct** `bookingid`s.

### `RB-SEC-005` — Cache-Control & Security Headers on Auth Responses
- **Testing Type**: Security / Headers
- **Priority / Groups**: `P2` | `security`
- **Endpoint**: `POST /auth`
- **Steps**:
  1. Inspect response headers (`Cache-Control`, `Pragma`, `Expires`) on `POST /auth`.
- **Expected Result**:
  - Token response is not marked as publicly cacheable (`no-store` / `no-cache` or absence of public caching).

---

## 12. Execution Sign-Off & Observed Behavior Log

Use this table during manual test execution to record pass/fail status and any Restful-Booker sandbox quirks (e.g., `500` vs `400` on invalid payloads, `418` on unsupported `Accept` headers):

| Test ID | QA Status (`Pass`/`Fail`/`Blocked`) | Mock Status (`Pass`/`Fail`/`N/A`) | Observed Notes / Quirks |
| :--- | :--- | :--- | :--- |
| `RB-PING-001` – `RB-PING-002` | | | |
| `RB-AUTH-001` – `RB-AUTH-004` | | | |
| `RB-BOOK-001` – `RB-BOOK-009` | | | |
| `RB-SRCH-001` – `RB-SRCH-004` | | | |
| `RB-CONTRACT-001` – `RB-CONTRACT-002` | | | |
| `RB-DDT-001` | | | |
| `RB-NEG-001` – `RB-NEG-006` | | | |
| `RB-BOUND-001` – `RB-BOUND-004` | | | |
| `RB-SEC-001` – `RB-SEC-006` | | | |
| `RB-I18N-001` – `RB-I18N-002` | | | |
| `RB-CONC-001` – `RB-CONC-002` | | | |
| `RB-RES-001` | | | |
| `RB-PERF-001` | | | |
| `RB-PROTO-001` – `RB-PROTO-003` | | N/A (Manual) | |
