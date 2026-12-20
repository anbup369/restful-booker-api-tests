"""Service wrapper for Restful-Booker /ping endpoint."""

from __future__ import annotations

import requests

from src.client.api_client import ApiClient


class PingService:
    def __init__(self, client: ApiClient) -> None:
        self.client = client

    def health_check(self) -> requests.Response:
        return self.client.get("/ping")

    def unsupported_post(self) -> requests.Response:
        return self.client.post("/ping", json={})
