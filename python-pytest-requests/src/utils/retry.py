"""Retry helper with backoff for transient 5xx responses."""

from __future__ import annotations

import time
from typing import Callable

import requests


def execute_with_retry(
    action: Callable[[], requests.Response],
    max_attempts: int = 3,
    initial_delay_seconds: float = 0.2,
) -> requests.Response:
    last_response: requests.Response | None = None
    for attempt in range(1, max_attempts + 1):
        last_response = action()
        if last_response.status_code < 500 or attempt == max_attempts:
            return last_response
        time.sleep(initial_delay_seconds * attempt)
    assert last_response is not None
    return last_response
