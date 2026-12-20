# Restful-Booker TypeScript + Playwright API Automation Framework

Modular, parallel API test automation framework for **Restful-Booker** built with **TypeScript**, **Playwright Test (`APIRequestContext`)**, **Ajv**, and **Allure Report**.

## Project Structure

```text
typescript-playwright/
├── package.json
├── tsconfig.json
├── playwright.config.ts                 # Reporters (List, JUnit, HTML, Allure) & globalSetup
├── config/
│   └── settings.ts                      # Environment config (qa, dev, mock) & env-var overrides
├── src/
│   ├── auth/tokenManager.ts             # POST /auth token cache & Basic auth helper
│   ├── client/apiClient.ts              # APIRequestContext wrapper with X-Correlation-ID & redaction
│   ├── models/booking.ts                # TypeScript interfaces for Auth & Booking payloads
│   ├── services/                        # pingService.ts, authService.ts, bookingService.ts
│   └── utils/
│       ├── retry.ts                     # Retry-with-backoff helper for transient 5xx
│       ├── schemaValidator.ts           # Ajv JSON Schema & test data loader
│       └── testDataFactory.ts           # Unique JSON & XML booking payload builders
└── tests/
    ├── fixtures.ts                      # Per-test service fixtures & automatic booking cleanup
    ├── globalSetup.ts                   # Mock server lifecycle & pre-suite GET /ping gate
    ├── mockServer.ts                    # HTTP/REST-compliant local mock server (TEST_ENV=mock)
    ├── schemas/                         # auth, booking, booking_ids, create_booking JSON Schemas
    ├── testdata/bookings_data.json      # Data-driven booking profiles
    ├── ping.spec.ts                     # RB-PING-001 to 002
    ├── auth.spec.ts                     # RB-AUTH-001 to 003, RB-CONTRACT-001
    ├── booking-crud.spec.ts             # RB-BOOK-001 to 009, RB-CONTRACT-002, RB-BOUND-003 to 004, RB-DDT-001
    ├── booking-search.spec.ts           # RB-SRCH-001 to 004
    ├── booking-negative.spec.ts         # RB-AUTH-004, RB-NEG-001 to 006, RB-BOUND-001 to 002
    └── booking-security-perf.spec.ts    # RB-SEC-001 to 006, RB-I18N, RB-CONC, RB-RES, RB-PERF
```

## Setup

```powershell
cd typescript-playwright
npm install
```

*(No browser downloads are required — Playwright uses `APIRequestContext` directly for HTTP/REST testing.)*

## Running Tests

```powershell
# Local HTTP/REST-compliant mock server (81/81 checks pass)
npm run test:mock

# Local development Restful-Booker server
npm run test:dev

# Live Restful-Booker QA sandbox
npm run test:qa

# Run by tag (@smoke, @regression, @negative, @security, @performance, @mock)
npx playwright test --grep @smoke

# TypeScript typecheck & clean reports
npm run typecheck
npm run clean
```

> **Note**: `npm run test:qa` asserts strict industry-standard HTTP/REST semantics (`405` on `POST /ping`, `401`/`400` on invalid `/auth`, `400` on invalid payloads, `406`/`415` on unsupported headers, `404` on double-delete), so failures against `restful-booker.herokuapp.com` highlight intentional sandbox defects.

## Reports

- **Allure Results**: `reports/allure-results/` (automatically populated during `npm test`, including redacted HTTP request/response attachments).
- **Generate & Launch Allure Report** *(requires Allure CLI installed, e.g., via Scoop on Windows: `scoop install allure`)*:
  ```powershell
  allure serve reports/allure-results
  ```
- **Playwright HTML Report**: `reports/html/index.html` (`npx playwright show-report reports/html`)
- **JUnit XML Report**: `reports/junit.xml`

## Related Documentation

- [Automation Plan](./Automation_Plan.md)
- [Manual Test Cases](../Manual_Test_Cases.md)
