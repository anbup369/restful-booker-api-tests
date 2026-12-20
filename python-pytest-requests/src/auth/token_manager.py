"""Thread-safe Restful-Booker POST /auth token cache and Basic auth helper."""

from __future__ import annotations

import base64
import threading

import requests


class TokenManager:
    """Manages Restful-Booker auth tokens and Basic authorization headers."""

    def __init__(self, username: str = "admin", password: str = "password123") -> None:
        self._lock = threading.Lock()
        self._username = username
        self._password = password
        self._token: str | None = None

    def get_token(self, base_url: str, timeout: float = 15.0) -> str:
        """Return a cached token, fetching one from POST /auth if needed."""
        with self._lock:
            if self._token is None:
                self._token = self._fetch_token(base_url, timeout)
            return self._token

    def create_fresh_token(self, base_url: str, timeout: float = 15.0) -> str:
        """Always request a brand-new token from POST /auth without mutating the cache."""
        return self._fetch_token(base_url, timeout)

    def basic_auth_header(self) -> str:
        """Build an HTTP Basic Authorization header value for the configured credentials."""
        raw = f"{self._username}:{self._password}".encode("utf-8")
        return f"Basic {base64.b64encode(raw).decode('ascii')}"

    def invalidate(self) -> None:
        """Clear the cached token."""
        with self._lock:
            self._token = None

    def _fetch_token(self, base_url: str, timeout: float) -> str:
        resp = requests.post(
            f"{base_url.rstrip('/')}/auth",
            json={"username": self._username, "password": self._password},
            headers={"Content-Type": "application/json", "Accept": "application/json"},
            timeout=timeout,
        )
        resp.raise_for_status()
        token = resp.json().get("token")
        if not token:
            raise RuntimeError(f"POST /auth did not return a token: {resp.text}")
        return token
