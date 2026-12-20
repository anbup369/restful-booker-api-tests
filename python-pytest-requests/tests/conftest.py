"""Pytest fixtures, CLI options, and automatic booking cleanup for Restful-Booker."""

from __future__ import annotations

import logging
from typing import Callable, Generator, List

import pytest

from config.settings import EnvConfig, load_config
from src.auth.token_manager import TokenManager
from src.client.api_client import ApiClient
from src.services.auth_service import AuthService
from src.services.booking_service import BookingService
from src.services.ping_service import PingService
from tests.mock_server import start_mock_server

logger = logging.getLogger(__name__)


def pytest_addoption(parser: pytest.Parser) -> None:
    parser.addoption(
        "--env",
        action="store",
        default=None,
        help="Target environment: qa, dev, or mock (overrides TEST_ENV).",
    )


@pytest.fixture(scope="session")
def env_config(request: pytest.FixtureRequest) -> EnvConfig:
    cli_env = request.config.getoption("--env")
    return load_config(cli_env)


@pytest.fixture(scope="session")
def base_url(env_config: EnvConfig) -> Generator[str, None, None]:
    if env_config.env == "mock":
        server, mock_url = start_mock_server()
        logger.info("Started local mock server at %s", mock_url)
        yield mock_url
        server.shutdown()
        server.server_close()
    else:
        yield env_config.base_url


@pytest.fixture(scope="session")
def token_manager(env_config: EnvConfig) -> TokenManager:
    return TokenManager(
        username=env_config.auth_username,
        password=env_config.auth_password,
    )


@pytest.fixture(scope="session")
def api_client(
    base_url: str,
    env_config: EnvConfig,
    token_manager: TokenManager,
) -> Generator[ApiClient, None, None]:
    client = ApiClient(
        base_url=base_url,
        timeout=env_config.timeout_seconds,
        log_requests=env_config.log_requests,
        auth_enabled=env_config.auth_enabled,
        token_manager=token_manager,
    )
    yield client
    client.close()


@pytest.fixture(scope="session")
def ping_service(api_client: ApiClient) -> PingService:
    return PingService(api_client)


@pytest.fixture(scope="session")
def auth_service(api_client: ApiClient) -> AuthService:
    return AuthService(api_client)


@pytest.fixture(scope="session")
def booking_service(api_client: ApiClient) -> BookingService:
    return BookingService(api_client)


@pytest.fixture(scope="session", autouse=True)
def verify_health_before_suite(ping_service: PingService) -> None:
    resp = ping_service.health_check()
    assert resp.status_code == 201, f"Target /ping health check failed with {resp.status_code}: {resp.text}"


@pytest.fixture
def created_booking_ids(booking_service: BookingService) -> Generator[List[int], None, None]:
    """Track booking IDs created during a test and clean them up automatically."""
    ids: List[int] = []
    yield ids
    for bid in ids:
        try:
            booking_service.delete_booking(bid)
        except Exception as exc:
            logger.debug("Cleanup ignored for booking %s: %s", bid, exc)


@pytest.fixture
def create_temp_booking(
    booking_service: BookingService,
    created_booking_ids: List[int],
) -> Callable[[dict], int]:
    """Helper fixture to create a booking and register it for automatic cleanup."""

    def _create(payload: dict) -> int:
        resp = booking_service.create_booking(payload)
        assert resp.status_code == 200, f"Setup POST /booking failed: {resp.status_code} {resp.text}"
        bid = resp.json()["bookingid"]
        created_booking_ids.append(bid)
        return bid

    return _create
