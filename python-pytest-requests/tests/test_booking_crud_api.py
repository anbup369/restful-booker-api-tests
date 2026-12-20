"""Restful-Booker /booking CRUD, E2E, XML negotiation, and data-driven tests."""

from __future__ import annotations

import allure
import pytest

from src.auth.token_manager import TokenManager
from src.models.booking import Booking, CreateBookingResponse
from src.services.booking_service import BookingService
from src.utils.data_loader import load_json_file
from src.utils.schema_validator import validate_against_schema, validate_model
from src.utils.test_data_factory import booking_to_xml, unique_booking, unique_suffix


@allure.feature("Booking CRUD")
class TestBookingCrudApi:
    @pytest.mark.smoke
    @pytest.mark.regression
    @allure.title("RB-BOOK-001 & RB-CONTRACT-001: Create booking (JSON) and validate schema")
    def test_create_booking_json(
        self,
        booking_service: BookingService,
        created_booking_ids: list[int],
    ) -> None:
        payload = unique_booking()
        resp = booking_service.create_booking(payload)
        assert resp.status_code == 200
        body = resp.json()
        validate_against_schema(body, load_json_file("schemas/create_booking_schema.json"))
        model = validate_model(body, CreateBookingResponse)
        created_booking_ids.append(model.bookingid)
        assert model.booking.firstname == payload["firstname"]
        assert model.booking.lastname == payload["lastname"]
        assert model.booking.totalprice == payload["totalprice"]

    @pytest.mark.smoke
    @pytest.mark.regression
    @allure.title("RB-BOOK-002 & RB-CONTRACT-001: Get booking by ID (JSON) and validate schema")
    def test_get_booking_by_id_json(
        self,
        booking_service: BookingService,
        create_temp_booking,
    ) -> None:
        payload = unique_booking()
        booking_id = create_temp_booking(payload)
        resp = booking_service.get_booking(booking_id)
        assert resp.status_code == 200
        body = resp.json()
        validate_against_schema(body, load_json_file("schemas/booking_schema.json"))
        model = validate_model(body, Booking)
        assert model.firstname == payload["firstname"]
        assert model.bookingdates.checkin == payload["bookingdates"]["checkin"]

    @pytest.mark.regression
    @allure.title("RB-BOOK-003: Full update via PUT using Cookie auth and Basic auth")
    def test_full_update_via_put_with_cookie_and_basic_auth(
        self,
        booking_service: BookingService,
        token_manager: TokenManager,
        create_temp_booking,
    ) -> None:
        booking_id = create_temp_booking(unique_booking())
        cookie_update = unique_booking(firstname="UpdatedCookie", totalprice=222, depositpaid=False)
        put_cookie = booking_service.update_booking(booking_id, cookie_update)
        assert put_cookie.status_code == 200
        assert put_cookie.json()["firstname"] == "UpdatedCookie"
        assert put_cookie.json()["totalprice"] == 222

        basic_update = unique_booking(firstname="UpdatedBasic", totalprice=333, depositpaid=True)
        put_basic = booking_service.update_booking(
            booking_id,
            basic_update,
            headers={"Authorization": token_manager.basic_auth_header()},
        )
        assert put_basic.status_code == 200
        assert put_basic.json()["firstname"] == "UpdatedBasic"
        assert put_basic.json()["totalprice"] == 333

    @pytest.mark.regression
    @allure.title("RB-BOOK-004: Partial update via PATCH (top-level, nested dates, single sub-field)")
    def test_partial_update_via_patch(
        self,
        booking_service: BookingService,
        create_temp_booking,
    ) -> None:
        original = unique_booking(checkin="2026-06-01", checkout="2026-06-05")
        booking_id = create_temp_booking(original)

        r1 = booking_service.partial_update_booking(booking_id, {"firstname": "PatchedName", "totalprice": 777})
        assert r1.status_code == 200
        assert r1.json()["firstname"] == "PatchedName"
        assert r1.json()["totalprice"] == 777
        assert r1.json()["lastname"] == original["lastname"]

        r2 = booking_service.partial_update_booking(
            booking_id,
            {"bookingdates": {"checkin": "2026-07-01", "checkout": "2026-07-10"}},
        )
        assert r2.status_code == 200
        assert r2.json()["bookingdates"]["checkin"] == "2026-07-01"
        assert r2.json()["bookingdates"]["checkout"] == "2026-07-10"

        r3 = booking_service.partial_update_booking(booking_id, {"bookingdates": {"checkout": "2026-07-15"}})
        assert r3.status_code == 200
        assert r3.json()["bookingdates"]["checkin"] == "2026-07-01"
        assert r3.json()["bookingdates"]["checkout"] == "2026-07-15"

    @pytest.mark.smoke
    @pytest.mark.regression
    @allure.title("RB-BOOK-005: Delete booking returns 201, subsequent GET returns 404, absent from list")
    def test_delete_booking_and_verify_removal(
        self,
        booking_service: BookingService,
        create_temp_booking,
    ) -> None:
        booking_id = create_temp_booking(unique_booking())
        del_resp = booking_service.delete_booking(booking_id)
        assert del_resp.status_code == 201

        get_resp = booking_service.get_booking(booking_id)
        assert get_resp.status_code == 404

        list_resp = booking_service.list_booking_ids()
        assert list_resp.status_code == 200
        assert booking_id not in [item["bookingid"] for item in list_resp.json()]

    @pytest.mark.smoke
    @pytest.mark.regression
    @allure.title("RB-BOOK-006: Chained E2E booking lifecycle across all endpoints")
    def test_end_to_end_booking_lifecycle(
        self,
        booking_service: BookingService,
        created_booking_ids: list[int],
    ) -> None:
        initial = unique_booking()
        create_resp = booking_service.create_booking(initial)
        assert create_resp.status_code == 200
        booking_id = create_resp.json()["bookingid"]
        created_booking_ids.append(booking_id)

        assert booking_service.get_booking(booking_id).status_code == 200

        updated = unique_booking(firstname="LifecyclePut", totalprice=555)
        assert booking_service.update_booking(booking_id, updated).status_code == 200

        patched = booking_service.partial_update_booking(booking_id, {"additionalneeds": "Airport Shuttle"})
        assert patched.status_code == 200
        assert patched.json()["additionalneeds"] == "Airport Shuttle"

        assert booking_service.delete_booking(booking_id).status_code == 201
        assert booking_service.get_booking(booking_id).status_code == 404

    @pytest.mark.regression
    @allure.title("RB-BOOK-007: XML content negotiation across POST, GET, PUT, PATCH")
    def test_xml_content_negotiation(
        self,
        booking_service: BookingService,
        created_booking_ids: list[int],
    ) -> None:
        xml_headers = {"Content-Type": "text/xml", "Accept": "application/xml"}
        payload = unique_booking(firstname="XmlUser")
        create_resp = booking_service.create_booking(booking_to_xml(payload), headers=xml_headers)
        assert create_resp.status_code == 200
        assert "xml" in create_resp.headers.get("Content-Type", "").lower()
        assert "<firstname>XmlUser</firstname>" in create_resp.text

        # Extract bookingid from <bookingid>...</bookingid>
        start = create_resp.text.index("<bookingid>") + len("<bookingid>")
        end = create_resp.text.index("</bookingid>")
        booking_id = int(create_resp.text[start:end])
        created_booking_ids.append(booking_id)

        get_resp = booking_service.get_booking(booking_id, headers={"Accept": "application/xml"})
        assert get_resp.status_code == 200
        assert "<firstname>XmlUser</firstname>" in get_resp.text

        put_payload = unique_booking(firstname="XmlUpdated")
        put_resp = booking_service.update_booking(booking_id, booking_to_xml(put_payload), headers=xml_headers)
        assert put_resp.status_code == 200
        assert "<firstname>XmlUpdated</firstname>" in put_resp.text

        patch_resp = booking_service.partial_update_booking(
            booking_id,
            "<booking><firstname>XmlPatched</firstname></booking>",
            headers=xml_headers,
        )
        assert patch_resp.status_code == 200
        assert "<firstname>XmlPatched</firstname>" in patch_resp.text

    @pytest.mark.regression
    @pytest.mark.parametrize("profile", load_json_file("testdata/bookings_data.json"), ids=lambda p: p["profile"])
    @allure.title("RB-DDT-001: Data-driven booking create & verify")
    def test_data_driven_bookings(
        self,
        booking_service: BookingService,
        create_temp_booking,
        profile: dict,
    ) -> None:
        unique_first = f"{profile['firstname']}-{unique_suffix()}"
        payload = unique_booking(
            firstname=unique_first,
            lastname=profile["lastname"],
            totalprice=profile["totalprice"],
            depositpaid=profile["depositpaid"],
            checkin=profile["checkin"],
            checkout=profile["checkout"],
            additionalneeds=profile["additionalneeds"],
        )
        booking_id = create_temp_booking(payload)
        get_resp = booking_service.get_booking(booking_id)
        assert get_resp.status_code == 200
        assert get_resp.json()["firstname"] == unique_first
        assert get_resp.json()["totalprice"] == profile["totalprice"]
        assert get_resp.json()["depositpaid"] is profile["depositpaid"]
