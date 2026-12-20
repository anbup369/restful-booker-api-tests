"""Restful-Booker negative, validation, boundary, and error-handling tests."""

from __future__ import annotations

import allure
import pytest

from config.settings import EnvConfig
from src.auth.token_manager import TokenManager
from src.services.booking_service import BookingService
from src.utils.test_data_factory import unique_booking


def _payload_without(key: str) -> dict:
    b = unique_booking()
    b.pop(key, None)
    return b


def _payload_with(key: str, value: object) -> dict:
    b = unique_booking()
    b[key] = value
    return b


@allure.feature("Booking Negative & Boundary")
class TestBookingNegativeApi:
    @pytest.mark.negative
    @pytest.mark.regression
    @allure.title("RB-AUTH-004: Conflicting auth headers precedence on PUT/DELETE")
    def test_conflicting_auth_headers_precedence(
        self,
        booking_service: BookingService,
        token_manager: TokenManager,
        env_config: EnvConfig,
        base_url: str,
        create_temp_booking,
    ) -> None:
        booking_id = create_temp_booking(unique_booking())
        valid_token = token_manager.get_token(base_url, env_config.timeout_seconds)

        # Invalid Cookie + valid Basic -> Cookie takes precedence -> 403
        bad_cookie_good_basic = {
            "Cookie": "token=invalid-token-999",
            "Authorization": token_manager.basic_auth_header(),
        }
        assert (
            booking_service.update_booking(
                booking_id, unique_booking(), headers=bad_cookie_good_basic, include_auth=False
            ).status_code
            == 403
        )
        assert (
            booking_service.delete_booking(booking_id, headers=bad_cookie_good_basic, include_auth=False).status_code
            == 403
        )

        # Valid Cookie + invalid Basic -> Cookie takes precedence -> 200
        good_cookie_bad_basic = {
            "Cookie": f"token={valid_token}",
            "Authorization": "Basic aW52YWxpZDppbnZhbGlk",
        }
        assert (
            booking_service.update_booking(
                booking_id, unique_booking(firstname="ConflictOk"), headers=good_cookie_bad_basic, include_auth=False
            ).status_code
            == 200
        )

    @pytest.mark.negative
    @pytest.mark.regression
    @pytest.mark.parametrize(
        "scenario,headers",
        [
            ("no-auth", {}),
            ("invalid-cookie", {"Cookie": "token=invalid123"}),
            ("empty-cookie", {"Cookie": "token="}),
            ("bearer-token", {"Authorization": "Bearer some-jwt-token"}),
        ],
    )
    @allure.title("RB-NEG-001: Unauthorized write ({scenario}) rejected with 403")
    def test_unauthorized_write_operations_return_403(
        self,
        booking_service: BookingService,
        create_temp_booking,
        scenario: str,
        headers: dict,
    ) -> None:
        booking_id = create_temp_booking(unique_booking())
        assert (
            booking_service.update_booking(
                booking_id, unique_booking(), headers=headers, include_auth=False
            ).status_code
            == 403
        ), f"[{scenario}] PUT expected 403"
        assert (
            booking_service.partial_update_booking(
                booking_id, {"firstname": "Unauth"}, headers=headers, include_auth=False
            ).status_code
            == 403
        ), f"[{scenario}] PATCH expected 403"
        assert (
            booking_service.delete_booking(booking_id, headers=headers, include_auth=False).status_code == 403
        ), f"[{scenario}] DELETE expected 403"

    @pytest.mark.negative
    @pytest.mark.regression
    @pytest.mark.parametrize(
        "scenario,payload",
        [
            ("missing-firstname", _payload_without("firstname")),
            ("missing-lastname", _payload_without("lastname")),
            ("missing-totalprice", _payload_without("totalprice")),
            ("missing-depositpaid", _payload_without("depositpaid")),
            ("missing-bookingdates", _payload_without("bookingdates")),
            ("null-firstname", _payload_with("firstname", None)),
            ("invalid-totalprice-string", _payload_with("totalprice", "abc")),
            ("negative-totalprice", _payload_with("totalprice", -50)),
            ("invalid-depositpaid-string", _payload_with("depositpaid", "yes")),
            ("invalid-date-format", _payload_with("bookingdates", {"checkin": "01-01-2026", "checkout": "2026-06-05"})),
            ("checkout-before-checkin", _payload_with("bookingdates", {"checkin": "2026-06-10", "checkout": "2026-06-01"})),
        ],
    )
    @allure.title("RB-NEG-002: Invalid POST /booking ({scenario}) returns 400")
    def test_create_booking_invalid_payloads_return_400(
        self,
        booking_service: BookingService,
        scenario: str,
        payload: dict,
    ) -> None:
        resp = booking_service.create_booking(payload)
        assert resp.status_code == 400, f"[{scenario}] Expected 400, got {resp.status_code}: {resp.text}"

    @pytest.mark.negative
    @pytest.mark.regression
    @allure.title("RB-NEG-002: Extra unknown field handled safely (200 or 400, never 500)")
    def test_create_booking_extra_unknown_field(
        self,
        booking_service: BookingService,
        created_booking_ids: list[int],
    ) -> None:
        payload = _payload_with("unexpected_extra_field", "extra-value")
        resp = booking_service.create_booking(payload)
        assert resp.status_code in (200, 400)
        if resp.status_code == 200:
            created_booking_ids.append(resp.json()["bookingid"])

    @pytest.mark.negative
    @pytest.mark.regression
    @pytest.mark.parametrize(
        "scenario,payload",
        [
            ("put-null-firstname", _payload_with("firstname", None)),
            ("put-invalid-date", _payload_with("bookingdates", {"checkin": "not-a-date", "checkout": "2026-06-05"})),
        ],
    )
    @allure.title("RB-NEG-002: Invalid PUT /booking ({{id}}) ({scenario}) returns 400")
    def test_update_booking_invalid_payloads_return_400(
        self,
        booking_service: BookingService,
        create_temp_booking,
        scenario: str,
        payload: dict,
    ) -> None:
        booking_id = create_temp_booking(unique_booking())
        resp = booking_service.update_booking(booking_id, payload)
        assert resp.status_code == 400, f"[{scenario}] Expected 400, got {resp.status_code}: {resp.text}"

    @pytest.mark.regression
    @allure.title("RB-NEG-003: Optional additionalneeds omitted or empty succeeds with 200")
    def test_optional_additionalneeds_omitted_or_empty(
        self,
        booking_service: BookingService,
        created_booking_ids: list[int],
    ) -> None:
        omitted = unique_booking(additionalneeds=None)
        r1 = booking_service.create_booking(omitted)
        assert r1.status_code == 200
        created_booking_ids.append(r1.json()["bookingid"])

        empty = unique_booking(additionalneeds="")
        r2 = booking_service.create_booking(empty)
        assert r2.status_code == 200
        created_booking_ids.append(r2.json()["bookingid"])

    @pytest.mark.negative
    @pytest.mark.regression
    @allure.title("RB-NEG-004: Malformed JSON returns 400 Bad Request")
    def test_malformed_json_returns_400(self, booking_service: BookingService) -> None:
        resp = booking_service.create_booking("{invalid-json", headers={"Content-Type": "application/json"})
        assert resp.status_code == 400

    @pytest.mark.negative
    @pytest.mark.regression
    @allure.title("RB-NEG-004: Malformed XML returns 400 Bad Request")
    def test_malformed_xml_returns_400(self, booking_service: BookingService) -> None:
        resp = booking_service.create_booking("<booking><firstname>Broken", headers={"Content-Type": "application/xml"})
        assert resp.status_code == 400

    @pytest.mark.negative
    @pytest.mark.regression
    @allure.title("RB-NEG-004: Empty {} PATCH returns 400 Bad Request")
    def test_empty_patch_returns_400(self, booking_service: BookingService, create_temp_booking) -> None:
        booking_id = create_temp_booking(unique_booking())
        resp = booking_service.partial_update_booking(booking_id, {})
        assert resp.status_code == 400

    @pytest.mark.negative
    @pytest.mark.regression
    @allure.title("RB-NEG-004: Unsupported Accept: text/plain returns 406 Not Acceptable")
    def test_unsupported_accept_returns_406(self, booking_service: BookingService, create_temp_booking) -> None:
        booking_id = create_temp_booking(unique_booking())
        resp = booking_service.get_booking(booking_id, headers={"Accept": "text/plain"})
        assert resp.status_code == 406

    @pytest.mark.negative
    @pytest.mark.regression
    @allure.title("RB-NEG-004: Unsupported Content-Type: text/plain returns 415 Unsupported Media Type")
    def test_unsupported_content_type_returns_415(self, booking_service: BookingService) -> None:
        resp = booking_service.create_booking("firstname=Jim", headers={"Content-Type": "text/plain"})
        assert resp.status_code == 415

    @pytest.mark.negative
    @pytest.mark.regression
    @allure.title("RB-NEG-005: Non-existent, zero, negative, invalid IDs and double-delete return 404")
    def test_non_existent_and_invalid_ids_and_double_delete(
        self,
        booking_service: BookingService,
        create_temp_booking,
    ) -> None:
        for bad_id in (999999999, 0, -1, "abc"):
            assert booking_service.get_booking(bad_id).status_code == 404

        booking_id = create_temp_booking(unique_booking())
        assert booking_service.delete_booking(booking_id).status_code == 201
        assert booking_service.delete_booking(booking_id).status_code == 404

    @pytest.mark.negative
    @pytest.mark.regression
    @pytest.mark.parametrize("method", ["PUT", "PATCH", "DELETE"])
    @allure.title("RB-NEG-005: {method} on non-existent booking ID returns 404")
    def test_non_existent_booking_write_returns_404(
        self,
        booking_service: BookingService,
        method: str,
    ) -> None:
        if method == "PUT":
            resp = booking_service.update_booking(999999999, unique_booking())
        elif method == "PATCH":
            resp = booking_service.partial_update_booking(999999999, {"firstname": "Ghost"})
        else:
            resp = booking_service.delete_booking(999999999)
        assert resp.status_code == 404

    @pytest.mark.negative
    @pytest.mark.regression
    @allure.title("RB-NEG-006: Partial payload rejected on PUT /booking/{id} with 400")
    def test_partial_payload_rejected_on_put(
        self,
        booking_service: BookingService,
        create_temp_booking,
    ) -> None:
        booking_id = create_temp_booking(unique_booking())
        resp = booking_service.update_booking(booking_id, {"firstname": "OnlyFirst"})
        assert resp.status_code == 400

    @pytest.mark.negative
    @pytest.mark.regression
    @allure.title("RB-BOUND-001: Empty and whitespace-only strings rejected on POST with 400")
    def test_empty_and_whitespace_strings_rejected_on_post(self, booking_service: BookingService) -> None:
        assert booking_service.create_booking(unique_booking(firstname="")).status_code == 400
        assert booking_service.create_booking(unique_booking(firstname="   ")).status_code == 400
        assert booking_service.create_booking(unique_booking(lastname="")).status_code == 400

    @pytest.mark.negative
    @pytest.mark.regression
    @allure.title("RB-BOUND-001: Empty strings rejected on PUT with 400")
    def test_empty_strings_rejected_on_put(self, booking_service: BookingService, create_temp_booking) -> None:
        booking_id = create_temp_booking(unique_booking())
        assert booking_service.update_booking(booking_id, unique_booking(firstname="")).status_code == 400

    @pytest.mark.regression
    @allure.title("RB-BOUND-002: Zero totalprice accepted; decimal totalprice rejected or preserved")
    def test_totalprice_zero_and_decimal_boundaries(
        self,
        booking_service: BookingService,
        created_booking_ids: list[int],
    ) -> None:
        zero_resp = booking_service.create_booking(unique_booking(totalprice=0))
        assert zero_resp.status_code == 200
        created_booking_ids.append(zero_resp.json()["bookingid"])
        assert zero_resp.json()["booking"]["totalprice"] == 0

        decimal_payload = unique_booking()
        decimal_payload["totalprice"] = 123.45
        dec_resp = booking_service.create_booking(decimal_payload)
        assert dec_resp.status_code in (200, 400)
        if dec_resp.status_code == 200:
            created_booking_ids.append(dec_resp.json()["bookingid"])
            assert dec_resp.json()["booking"]["totalprice"] == 123.45
