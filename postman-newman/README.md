# Restful-Booker Postman + Newman API Automation Framework

Modular **Postman Collection v2.1** and **Newman CLI** API test automation framework for **Restful-Booker**.

## Project Structure

```text
postman-newman/
├── package.json                                        # NPM scripts for Mock, Dev, QA & clean
├── collections/
│   └── restful-booker.postman_collection.json          # 61 requests / 94 assertions across RB-* cases
├── environments/
│   ├── qa.postman_environment.json                     # Live QA sandbox (https://restful-booker.herokuapp.com)
│   ├── dev.postman_environment.json                    # Local dev Restful-Booker (http://localhost:3001)
│   └── mock.postman_environment.json                   # Local in-process mock server
├── data/
│   └── bookings-data.json                              # Data-driven booking profiles
└── scripts/
    ├── mock-server.js                                  # HTTP/REST-compliant Restful-Booker mock server
    └── run-mock.js                                     # Starts mock server and runs Newman CLI
```

## Setup

```powershell
cd postman-newman
npm install
```

## Running Tests

```powershell
# Local HTTP/REST-compliant mock server (61 requests / 94 assertions pass)
npm run test:mock

# Local development Restful-Booker server
npm run test:dev

# Live Restful-Booker QA sandbox
npm test

# Live QA on Windows if Node hits a local/corporate root CA error
$env:NODE_OPTIONS = "--use-system-ca"; npm test

# Clean generated reports
npm run clean
```

> **Note**: `npm test` (`qa`) asserts strict industry-standard HTTP/REST semantics (`405` on `POST /ping`, `401`/`400` on invalid `/auth`, `400` on invalid payloads, `406`/`415` on unsupported headers, `404` on double-delete), so failures against `restful-booker.herokuapp.com` highlight intentional sandbox defects.

## Reports

- **HTML Dashboard (`htmlextra`)**: `reports/newman-report.html` (self-contained interactive report with request/response details).
- **JUnit XML Report**: `reports/newman-report.xml`

## Related Documentation

- [Automation Plan](./Automation_Plan.md)
- [Manual Test Cases](../Manual_Test_Cases.md)
