"""Service wrapper for Restful-Booker /auth endpoint."""

from __future__ import annotations

from typing import Any, Dict

import requests

from src.client.api_client import ApiClient


class AuthService:
    def __init__(self, client: ApiClient) -> None:
        self.client = client

    def create_token(self, payload: Any, headers: Dict[str, str] | None = None) -> requests.Response:
        if isinstance(payload, str):
            return self.client.post("/auth", data=payload, headers=headers, include_auth=False)
        return self.client.post("/auth", json=payload, headers=headers, include_auth=False)
