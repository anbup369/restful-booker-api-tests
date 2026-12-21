# Restful-Booker API Testing Repository

A multi-framework API testing repository for **Restful-Booker** (`https://restful-booker.herokuapp.com`), combining a shared manual test suite with modular API automation implementations across different languages and frameworks.

---

## About Restful-Booker (`restful-booker.herokuapp.com`)

[Restful-Booker](https://restful-booker.herokuapp.com/) is a publicly hosted, open-source REST API created by Mark Winteringham for learning and practicing API testing and test automation. It simulates a hotel booking system with **7 endpoints** across three functional groups:

| Group | Endpoints | Purpose |
|---|---|---|
| **Ping** | `GET /ping` | Health check |
| **Auth** | `POST /auth` | Create auth token (`Cookie: token=<token>`) |
| **Booking** | `GET /booking`, `GET /booking/{id}`, `POST /booking`, `PUT /booking/{id}`, `PATCH /booking/{id}`, `DELETE /booking/{id}` | Create, read, filter, update, partial-update, and delete hotel bookings |

- **Official API Documentation:** https://restful-booker.herokuapp.com/apidoc/index.html
- **Default Sandbox Credentials:** `username=admin`, `password=password123` (or `Authorization: Basic YWRtaW46cGFzc3dvcmQxMjM=`)

### Sandbox Behavior & Testing Philosophy
- **Periodic Database Resets:** The live sandbox resets its data roughly every 10–15 minutes. All tests dynamically create their own bookings via `POST /booking` and clean up afterward rather than hardcoding IDs.
- **Intentional Quirks / Defects:** Restful-Booker intentionally includes non-standard REST behaviors (for example, returning `201` on `GET /ping`, `404` on unsupported methods, `500` on malformed booking payloads, or `200` with `"Bad credentials"` on invalid `POST /auth`).
- **Industry-Standard Assertions:** Both the manual test cases and automated suites in this repository assert **strict industry-standard HTTP/REST semantics** (`400`, `401`, `404`, `405`, `406`, `415`, etc.) so defects in the live sandbox are surfaced rather than masked.

---

## Repository Structure

```text
restful-booker-api-tests/
├── .github/workflows/            # GitHub Actions CI workflows (Java, Python, TypeScript & Postman)
├── Manual_Test_Cases.md          # Shared framework-agnostic manual test suite (47 test cases)
├── README.md                     # Repository overview (this file)
├── .gitignore
├── java-restassured-testng/      # Java 21 + REST Assured + TestNG automation framework
│   ├── Automation_Plan.md        # Java-specific automation architecture & traceability
│   └── README.md                 # Setup, configuration, and execution guide
├── python-pytest-requests/       # Python + Pytest + Requests + Pydantic + Allure framework
│   ├── Automation_Plan.md        # Python-specific automation architecture & traceability
│   └── README.md                 # Setup, configuration, and execution guide
├── typescript-playwright/        # TypeScript + Playwright + Ajv + Allure framework
│   ├── Automation_Plan.md        # TypeScript-specific automation architecture & traceability
│   └── README.md                 # Setup, configuration, and execution guide
└── postman-newman/               # Postman v2.1 + Newman CLI + htmlextra framework
    ├── Automation_Plan.md        # Postman/Newman architecture & traceability
    └── README.md                 # Setup, configuration, and execution guide
```

### Frameworks
- **Java:** `java-restassured-testng/` — Java 21, REST Assured, TestNG, Jackson, AssertJ, Log4j2, Allure Report *(Implemented)*
- **Python:** `python-pytest-requests/` — Python 3.10+, Pytest, Requests, Pydantic, Allure Report *(Implemented)*
- **TypeScript:** `typescript-playwright/` — TypeScript, Playwright Test (`APIRequestContext`), Ajv, Allure Report *(Implemented)*
- **Postman / Newman:** `postman-newman/` — Postman Collection v2.1, Newman CLI, `htmlextra`, JUnit XML *(Implemented)*
- **JavaScript:** *Planned* (`javascript-playwright/` with Playwright Test)

---

## Getting Started

- **Manual Testing:** Start with [Manual_Test_Cases.md](./Manual_Test_Cases.md) (designed for Postman, Bruno, Insomnia, or `curl`).
- **Java Automation:** See [java-restassured-testng/README.md](./java-restassured-testng/README.md) and [java-restassured-testng/Automation_Plan.md](./java-restassured-testng/Automation_Plan.md) to run the suite against the local compliant mock server (`mvn test -Denv=mock`) or the live QA sandbox (`mvn test -Denv=qa`).
- **Python Automation:** See [python-pytest-requests/README.md](./python-pytest-requests/README.md) and [python-pytest-requests/Automation_Plan.md](./python-pytest-requests/Automation_Plan.md) to run the suite against the local mock server (`pytest --env=mock`) or the live QA sandbox (`pytest --env=qa`).
- **TypeScript Automation:** See [typescript-playwright/README.md](./typescript-playwright/README.md) and [typescript-playwright/Automation_Plan.md](./typescript-playwright/Automation_Plan.md) to run the suite against the local mock server (`npm run test:mock`) or the live QA sandbox (`npm run test:qa`).
- **Postman / Newman:** See [postman-newman/README.md](./postman-newman/README.md) and [postman-newman/Automation_Plan.md](./postman-newman/Automation_Plan.md) to run via Newman (`npm run test:mock` or `npm test`).
