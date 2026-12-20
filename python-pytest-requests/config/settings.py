"""Environment-aware configuration loader for the Restful-Booker Pytest API framework."""

from __future__ import annotations

import os
from dataclasses import dataclass
from typing import Dict

from dotenv import load_dotenv

load_dotenv()


@dataclass(frozen=True)
class EnvConfig:
    env: str
    base_url: str
    timeout_seconds: float
    log_requests: bool
    auth_enabled: bool
    auth_username: str
    auth_password: str
    sla_max_ms: int


_ENV_DEFAULTS: Dict[str, EnvConfig] = {
    "qa": EnvConfig(
        env="qa",
        base_url="https://restful-booker.herokuapp.com",
        timeout_seconds=15.0,
        log_requests=False,
        auth_enabled=True,
        auth_username="admin",
        auth_password="password123",
        sla_max_ms=5000,
    ),
    "dev": EnvConfig(
        env="dev",
        base_url="https://restful-booker.herokuapp.com",
        timeout_seconds=15.0,
        log_requests=True,
        auth_enabled=True,
        auth_username="admin",
        auth_password="password123",
        sla_max_ms=5000,
    ),
    "mock": EnvConfig(
        env="mock",
        base_url="http://127.0.0.1:8080",
        timeout_seconds=5.0,
        log_requests=False,
        auth_enabled=True,
        auth_username="admin",
        auth_password="password123",
        sla_max_ms=2000,
    ),
}


def load_config(env: str | None = None) -> EnvConfig:
    """Return configuration for the requested environment, with env-var overrides."""
    selected = (env or os.getenv("TEST_ENV", "qa")).strip().lower()
    if selected not in _ENV_DEFAULTS:
        raise ValueError(f"Unsupported environment '{selected}'. Choose from: {list(_ENV_DEFAULTS)}")

    base = _ENV_DEFAULTS[selected]
    return EnvConfig(
        env=selected,
        base_url=os.getenv("BASE_URL", base.base_url).rstrip("/"),
        timeout_seconds=float(os.getenv("REQUEST_TIMEOUT_SECONDS", base.timeout_seconds)),
        log_requests=os.getenv("LOG_REQUESTS", str(base.log_requests)).lower() == "true",
        auth_enabled=os.getenv("AUTH_ENABLED", str(base.auth_enabled)).lower() == "true",
        auth_username=os.getenv("AUTH_USERNAME", base.auth_username),
        auth_password=os.getenv("AUTH_PASSWORD", base.auth_password),
        sla_max_ms=int(os.getenv("SLA_MAX_MS", base.sla_max_ms)),
    )
