"""Restful-Booker /booking search & filter tests."""

from __future__ import annotations

import allure
import pytest

from src.services.booking_service import BookingService
from src.utils.data_loader import load_json_file
from src.utils.schema_validator import validate_against_schema
from src.utils.test_data_factory import unique_booking, unique_suffix


@allure.feature("Booking Search")
class TestBookingSearchApi:
    @pytest.mark.smoke
    @pytest.mark.regression
    @allure.title("RB-SRCH-001 & RB-CONTRACT-001: List all booking IDs and validate schema")
    def test_list_all_booking_ids(self, booking_service: BookingService) -> None:
        resp = booking_service.list_booking_ids()
        assert resp.status_code == 200
        body = resp.json()
        validate_against_schema(body, load_json_file("schemas/booking_ids_schema.json"))
        assert len(body) > 0

    @pytest.mark.regression
    @allure.title("RB-SRCH-002: Filter by firstname, lastname, checkin, checkout, and combined")
    def test_filter_bookings(self, booking_service: BookingService, create_temp_booking) -> None:
        payload = unique_booking(checkin="2026-06-01", checkout="2026-06-05")
        booking_id = create_temp_booking(payload)

        for params in (
            {"firstname": payload["firstname"]},
            {"lastname": payload["lastname"]},
            {"firstname": payload["firstname"], "lastname": payload["lastname"]},
            {"checkin": "2026-06-01", "checkout": "2026-06-05"},
        ):
            resp = booking_service.list_booking_ids(params=params)
            assert resp.status_code == 200
            ids = [item["bookingid"] for item in resp.json()]
            assert booking_id in ids, f"Expected {booking_id} for filter {params}, got {ids}"

    @pytest.mark.negative
    @pytest.mark.regression
    @allure.title("RB-SRCH-003: Non-matching filter returns [] and invalid date filter returns 400")
    def test_non_matching_and_invalid_date_filters(self, booking_service: BookingService) -> None:
        no_match = booking_service.list_booking_ids(params={"firstname": f"NoSuchName-{unique_suffix()}"})
        assert no_match.status_code == 200
        assert no_match.json() == []

        bad_date = booking_service.list_booking_ids(params={"checkin": "not-a-date"})
        assert bad_date.status_code == 400

    @pytest.mark.regression
    @allure.title("RB-SRCH-004: Multiple matches, case sensitivity, and date exclusion boundary")
    def test_multiple_matches_case_and_date_boundary(
        self,
        booking_service: BookingService,
        create_temp_booking,
    ) -> None:
        shared_first = f"CaseTest-{unique_suffix()}"
        id1 = create_temp_booking(unique_booking(firstname=shared_first, checkin="2026-06-01", checkout="2026-06-05"))
        id2 = create_temp_booking(unique_booking(firstname=shared_first, checkin="2026-06-01", checkout="2026-06-05"))

        exact = booking_service.list_booking_ids(params={"firstname": shared_first})
        assert exact.status_code == 200
        exact_ids = [item["bookingid"] for item in exact.json()]
        assert id1 in exact_ids and id2 in exact_ids

        wrong_case = booking_service.list_booking_ids(params={"firstname": shared_first.lower()})
        assert wrong_case.status_code == 200
        assert wrong_case.json() == []

        future_checkin = booking_service.list_booking_ids(params={"firstname": shared_first, "checkin": "2099-01-01"})
        assert future_checkin.status_code == 200
        assert future_checkin.json() == []

    @pytest.mark.regression
    @allure.title("RB-SRCH-002 & RB-SRCH-004: Isolated ?checkout= filter returns matching booking")
    def test_isolated_checkout_filter(
        self,
        booking_service: BookingService,
        create_temp_booking,
    ) -> None:
        payload = unique_booking(checkin="2026-06-01", checkout="2026-06-05")
        booking_id = create_temp_booking(payload)

        resp = booking_service.list_booking_ids(params={"checkout": "2026-06-05"})
        assert resp.status_code == 200
        assert booking_id in [item["bookingid"] for item in resp.json()]

    @pytest.mark.regression
    @allure.title("RB-SRCH-002 & RB-SRCH-004: Isolated ?checkin= filter and future exclusion")
    def test_isolated_checkin_filter(
        self,
        booking_service: BookingService,
        create_temp_booking,
    ) -> None:
        payload = unique_booking(checkin="2026-06-01", checkout="2026-06-05")
        booking_id = create_temp_booking(payload)

        resp = booking_service.list_booking_ids(params={"checkin": "2026-06-01"})
        assert resp.status_code == 200
        assert booking_id in [item["bookingid"] for item in resp.json()]

        future = booking_service.list_booking_ids(params={"checkin": "2099-01-01"})
        assert future.status_code == 200
        assert booking_id not in [item["bookingid"] for item in future.json()]
