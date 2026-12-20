# Restful-Booker Python + Pytest + Requests API Automation Framework

Modular, thread-safe API test automation framework for **Restful-Booker** built with **Python 3.10+**, **Pytest**, **Requests**, **Pydantic**, and **Allure Report**.

## Project Structure

```text
python-pytest-requests/
├── pyproject.toml
├── requirements.txt
├── config/
│   └── settings.py                      # Environment config (qa, dev, mock) & env-var overrides
├── src/
│   ├── auth/token_manager.py            # Thread-safe POST /auth token cache & Basic auth helper
│   ├── client/api_client.py             # Requests wrapper with X-Correlation-ID, Allure & redaction
│   ├── models/                          # Pydantic models (auth.py, booking.py)
│   ├── services/                        # ping_service.py, auth_service.py, booking_service.py
│   └── utils/
│       ├── data_loader.py               # JSON schema & test data loader
│       ├── retry.py                     # Retry-with-backoff helper for transient 5xx
│       ├── schema_validator.py          # Recursive JSON Schema & Pydantic validation
│       └── test_data_factory.py         # Unique JSON & XML booking payload builders
└── tests/
    ├── conftest.py                      # --env CLI option, mock server lifecycle & booking cleanup
    ├── mock_server.py                   # HTTP/REST-compliant local mock server (--env=mock)
    ├── schemas/                         # auth, booking, booking_ids, create_booking JSON Schemas
    ├── testdata/bookings_data.json      # Data-driven booking profiles
    ├── test_ping_api.py                 # RB-PING-001 to 002
    ├── test_auth_api.py                 # RB-AUTH-001 to 003, RB-CONTRACT-001
    ├── test_booking_crud_api.py         # RB-BOOK-001 to 009, RB-CONTRACT-002, RB-BOUND-003 to 004, RB-DDT-001
    ├── test_booking_search_api.py       # RB-SRCH-001 to 004
    ├── test_booking_negative_api.py     # RB-AUTH-004, RB-NEG-001 to 006, RB-BOUND-001 to 002
    └── test_booking_security_perf_api.py # RB-SEC-001 to 006, RB-I18N, RB-CONC, RB-RES, RB-PERF
```

## Setup

```powershell
cd python-pytest-requests

# 1. Create and activate virtual environment
py -m venv .venv
.\.venv\Scripts\Activate.ps1

# 2. Install dependencies
python -m pip install --upgrade pip
pip install -r requirements.txt
```

## Running Tests

*(With `.venv` activated:)*

```powershell
# Local HTTP/REST-compliant mock server (81/81 checks pass)
pytest --env=mock

# Local development Restful-Booker server
pytest --env=dev

# Live Restful-Booker QA sandbox
pytest --env=qa

# Run by marker (smoke, regression, negative, security, performance, mock)
pytest --env=mock -m smoke
```

> **Note**: `--env=qa` asserts strict industry-standard HTTP/REST semantics (`405` on `POST /ping`, `401`/`400` on invalid `/auth`, `400` on invalid payloads, `406`/`415` on unsupported headers, `404` on double-delete), so failures against `restful-booker.herokuapp.com` highlight intentional sandbox defects.

## Reports

- **Allure Results**: `reports/allure-results/` (automatically populated during `pytest` runs via `pyproject.toml`, including redacted HTTP request/response attachments; pass `--clean-alluredir` to clear prior run results).
- **Generate & Launch Allure Report** *(requires Allure CLI installed, e.g., via Scoop on Windows: `scoop install allure`)*:
  ```powershell
  # Option 1: Open interactive report directly from raw results
  allure serve reports/allure-results

  # Option 2: Generate static HTML folder and open it
  allure generate reports/allure-results -o reports/allure-report --clean
  allure open reports/allure-report
  ```
- **JUnit XML Report**: `reports/junit.xml`

## Related Documentation

- [Automation Plan](./Automation_Plan.md)
- [Manual Test Cases](../Manual_Test_Cases.md)
