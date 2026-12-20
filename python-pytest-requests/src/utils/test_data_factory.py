"""Unique Restful-Booker JSON and XML payload builders for isolated test runs."""

from __future__ import annotations

import uuid
from typing import Any, Dict


def unique_suffix() -> str:
    return uuid.uuid4().hex[:8]


def unique_booking(
    firstname: str | None = None,
    lastname: str | None = None,
    totalprice: int = 150,
    depositpaid: bool = True,
    checkin: str = "2026-06-01",
    checkout: str = "2026-06-05",
    additionalneeds: str | None = "Breakfast",
) -> Dict[str, Any]:
    suffix = unique_suffix()
    payload: Dict[str, Any] = {
        "firstname": firstname if firstname is not None else f"Jim-{suffix}",
        "lastname": lastname if lastname is not None else f"Brown-{suffix}",
        "totalprice": totalprice,
        "depositpaid": depositpaid,
        "bookingdates": {
            "checkin": checkin,
            "checkout": checkout,
        },
    }
    if additionalneeds is not None:
        payload["additionalneeds"] = additionalneeds
    return payload


def booking_to_xml(booking: Dict[str, Any]) -> str:
    needs = booking.get("additionalneeds")
    needs_xml = f"<additionalneeds>{needs}</additionalneeds>" if needs is not None else ""
    deposit = str(booking["depositpaid"]).lower()
    return (
        "<booking>"
        f"<firstname>{booking['firstname']}</firstname>"
        f"<lastname>{booking['lastname']}</lastname>"
        f"<totalprice>{booking['totalprice']}</totalprice>"
        f"<depositpaid>{deposit}</depositpaid>"
        "<bookingdates>"
        f"<checkin>{booking['bookingdates']['checkin']}</checkin>"
        f"<checkout>{booking['bookingdates']['checkout']}</checkout>"
        "</bookingdates>"
        f"{needs_xml}"
        "</booking>"
    )
