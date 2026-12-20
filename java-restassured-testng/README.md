# Restful-Booker Java + REST Assured + TestNG API Automation Framework

Modular, thread-safe API test automation framework for **Restful-Booker** built with **Java 21**, **REST Assured**, **TestNG**, **Jackson**, **AssertJ**, **Log4j2**, and **Allure Report**.

## Project Structure

```text
java-restassured-testng/
├── pom.xml
└── src/
    ├── main/
    │   ├── java/com/herokuapp/restfulbooker/
    │   │   ├── auth/TokenManager.java          # Thread-safe POST /auth token cache & Basic auth helper
    │   │   ├── client/RestClient.java          # HTTP method wrappers (GET/POST/PUT/PATCH/DELETE)
    │   │   ├── config/ConfigManager.java       # Property, env var, & system override loader
    │   │   ├── filters/
    │   │   │   ├── AuthFilter.java             # Injects Cookie: token=<token> when auth.enabled=true
    │   │   │   └── CorrelationIdFilter.java    # Attaches X-Correlation-ID UUID per request
    │   │   ├── models/                         # AuthRequest, AuthResponse, Booking, BookingDates, BookingId, CreateBookingResponse
    │   │   ├── services/                       # PingService, AuthService, BookingService
    │   │   ├── specs/SpecFactory.java          # JSON/XML/raw Request & Response specs + header redaction
    │   │   └── utils/
    │   │       ├── JsonUtils.java              # JSON serialization & test data loader
    │   │       └── RetryUtils.java             # Retry-with-backoff helper for transient 5xx
    │   └── resources/
    │       ├── config/                         # qa.properties, dev.properties, mock.properties
    │       └── log4j2.xml                      # Console + file logging config
    └── test/
        ├── java/com/herokuapp/restfulbooker/
        │   ├── base/BaseTest.java              # Pre-suite health check, mock lifecycle & booking cleanup
        │   ├── listeners/TestListener.java     # TestNG suite/test lifecycle logging
        │   ├── mock/LocalMockServer.java       # Stateful in-memory mock server (-Denv=mock)
        │   ├── utils/TestDataFactory.java      # Unique JSON & XML payload builders
        │   ├── ping/PingApiTest.java           # Health check & unsupported HTTP method tests
        │   ├── auth/AuthApiTest.java           # Auth token creation, negative cases & reuse
        │   └── booking/
        │       ├── BookingCrudApiTest.java             # CRUD, E2E, DDT, XML negotiation & contract tests
        │       ├── BookingSearchApiTest.java           # ID listing & query filter tests
        │       ├── BookingNegativeApiTest.java         # AuthZ, validation, boundary & error tests
        │       └── BookingSecurityAndPerfApiTest.java  # Security, i18n, concurrency, retry & SLA tests
        └── resources/
            ├── schemas/                        # auth, booking, booking-ids, create-booking JSON Schemas
            ├── testdata/bookings-data.json     # Data-driven booking profiles
            ├── allure.properties               # Allure results directory config
            └── testng.xml                      # Parallel TestNG suite configuration
```

## Configuration & Auth

Environment files live in `src/main/resources/config/` (`qa.properties`, `dev.properties`, `mock.properties`). Any property can be overridden via `-Dkey=value` or environment variables (`AUTH_USERNAME`, `AUTH_PASSWORD`):

- `env`: `qa` (default), `dev`, or `mock`
- `base.url`: target API base URL (`https://restful-booker.herokuapp.com` or `http://127.0.0.1:8080`)
- `auth.enabled`: `true` enables `AuthFilter` (`Cookie: token=<token>`) + `TokenManager`
- `auth.username` / `auth.password`: Restful-Booker credentials (never logged in plaintext; `Cookie` & `Authorization` headers are redacted)

## Running Tests

```bash
cd java-restassured-testng

# Stateful local mock server (80/80 standard REST/HTTP checks)
mvn test -Denv=mock

# Local development Restful-Booker server
mvn test -Denv=dev

# Live Restful-Booker QA environment
mvn test -Denv=qa

# Live QA on Windows if JVM cacerts lacks the OS root CA
mvn test -Denv=qa -DargLine="-Djavax.net.ssl.trustStoreType=Windows-ROOT"

# Run specific TestNG groups (smoke, regression, negative, security, performance, mock)
mvn test -Denv=qa -Dgroups=smoke
```

> **Note**: `-Denv=qa` asserts strict industry-standard HTTP/REST expectations (e.g., `405` on `POST /ping`, `401`/`400` on invalid auth, `400` on invalid payloads, `406`/`415` on unsupported headers, `404` on double-delete), so failures against `restful-booker.herokuapp.com` highlight intentional sandbox defects.

## Related Documentation

- [Automation Plan](./Automation_Plan.md)
- [Manual Test Cases](../Manual_Test_Cases.md)

## Reports & Logs

- **Allure Report** *(No separate Allure CLI installation required)*:
  - **Setup**: Configured via `allure-testng` + `allure-rest-assured` (`2.29.1`), `allure-maven` (`2.15.2`) in `pom.xml`, and `src/test/resources/allure.properties`.
  - **Automatic HTTP Attachments**: `SpecFactory` registers `AllureRestAssured`, attaching request/response headers, URLs, and payloads to each test case automatically.
  - **Generate & View**:
    - Run tests to emit raw results into `target/allure-results/`:
      ```bash
      mvn test -Denv=mock
      ```
    - Generate static HTML report (`target/site/allure-maven-plugin/index.html`) — `allure-maven` automatically downloads the Allure commandline into `.allure/` (gitignored) on first run:
      ```bash
      mvn allure:report
      ```
    - Open interactive report directly in your browser:
      ```bash
      mvn allure:serve
      ```
    - *Windows TLS note*: If Maven Central downloads fail with a PKIX certificate error, set `$env:MAVEN_OPTS = "-Djavax.net.ssl.trustStoreType=Windows-ROOT"` (PowerShell) before running Maven.
- **Surefire XML/HTML Reports**: `target/surefire-reports/`
- **Execution Logs**: `logs/api-tests.log`
