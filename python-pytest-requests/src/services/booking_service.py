"""Service wrapper for Restful-Booker /booking endpoints."""

from __future__ import annotations

from typing import Any, Dict

import requests

from src.client.api_client import ApiClient


class BookingService:
    def __init__(self, client: ApiClient) -> None:
        self.client = client

    def list_booking_ids(
        self,
        params: Dict[str, Any] | None = None,
        headers: Dict[str, str] | None = None,
    ) -> requests.Response:
        return self.client.get("/booking", params=params, headers=headers, include_auth=False)

    def get_booking(
        self,
        booking_id: Any,
        headers: Dict[str, str] | None = None,
    ) -> requests.Response:
        return self.client.get(f"/booking/{booking_id}", headers=headers, include_auth=False)

    def create_booking(
        self,
        payload: Any,
        headers: Dict[str, str] | None = None,
    ) -> requests.Response:
        if isinstance(payload, str):
            return self.client.post("/booking", data=payload, headers=headers, include_auth=False)
        return self.client.post("/booking", json=payload, headers=headers, include_auth=False)

    def update_booking(
        self,
        booking_id: Any,
        payload: Any,
        headers: Dict[str, str] | None = None,
        include_auth: bool = True,
    ) -> requests.Response:
        if isinstance(payload, str):
            return self.client.put(f"/booking/{booking_id}", data=payload, headers=headers, include_auth=include_auth)
        return self.client.put(f"/booking/{booking_id}", json=payload, headers=headers, include_auth=include_auth)

    def partial_update_booking(
        self,
        booking_id: Any,
        payload: Any,
        headers: Dict[str, str] | None = None,
        include_auth: bool = True,
    ) -> requests.Response:
        if isinstance(payload, str):
            return self.client.patch(f"/booking/{booking_id}", data=payload, headers=headers, include_auth=include_auth)
        return self.client.patch(f"/booking/{booking_id}", json=payload, headers=headers, include_auth=include_auth)

    def delete_booking(
        self,
        booking_id: Any,
        headers: Dict[str, str] | None = None,
        include_auth: bool = True,
    ) -> requests.Response:
        return self.client.delete(f"/booking/{booking_id}", headers=headers, include_auth=include_auth)
