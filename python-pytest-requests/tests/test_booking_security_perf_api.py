"""Restful-Booker security, i18n, concurrency, resilience, and SLA performance tests."""

from __future__ import annotations

from concurrent.futures import ThreadPoolExecutor

import allure
import pytest

from config.settings import EnvConfig
from src.auth.token_manager import TokenManager
from src.client.api_client import ApiClient
from src.services.auth_service import AuthService
from src.services.booking_service import BookingService
from src.services.ping_service import PingService
from src.utils.retry import execute_with_retry
from src.utils.test_data_factory import unique_booking


@allure.feature("Booking Security, Concurrency & SLA")
class TestBookingSecurityAndPerfApi:
    @pytest.mark.security
    @pytest.mark.regression
    @pytest.mark.parametrize(
        "target,payload_or_params",
        [
            ("auth-sqli", {"username": "admin' OR '1'='1", "password": "x"}),
            ("auth-nosqli", {"username": {"$ne": None}, "password": {"$ne": None}}),
            ("search-sqli", {"firstname": "Jim' OR '1'='1"}),
            ("create-sqli", unique_booking(firstname="Jim'; DROP TABLE bookings;--")),
        ],
    )
    @allure.title("RB-SEC-001: SQL/NoSQL injection ({target}) handled safely without 5xx")
    def test_sql_and_nosql_injection_rejected(
        self,
        auth_service: AuthService,
        booking_service: BookingService,
        created_booking_ids: list[int],
        target: str,
        payload_or_params: dict,
    ) -> None:
        if target.startswith("auth-"):
            resp = auth_service.create_token(payload_or_params)
            assert resp.status_code in (400, 401)
            if "application/json" in resp.headers.get("Content-Type", ""):
                assert "token" not in resp.json()
        elif target == "search-sqli":
            resp = booking_service.list_booking_ids(params=payload_or_params)
            assert resp.status_code in (200, 400)
        else:
            resp = booking_service.create_booking(payload_or_params)
            assert resp.status_code in (200, 400)
            if resp.status_code == 200:
                created_booking_ids.append(resp.json()["bookingid"])

    @pytest.mark.security
    @pytest.mark.regression
    @allure.title("RB-SEC-002: XSS payload handled safely as JSON without HTML execution")
    def test_xss_payload_handled_as_json(
        self,
        booking_service: BookingService,
        create_temp_booking,
    ) -> None:
        xss = "<script>alert(1)</script>"
        booking_id = create_temp_booking(unique_booking(firstname=xss))
        get_resp = booking_service.get_booking(booking_id)
        assert get_resp.status_code == 200
        assert "application/json" in get_resp.headers.get("Content-Type", "").lower()
        assert get_resp.json()["firstname"] == xss

    @pytest.mark.security
    @pytest.mark.regression
    @allure.title("RB-SEC-003: Unauthenticated writes rejected; Basic auth allowed on PATCH/DELETE")
    def test_authz_and_basic_auth_on_patch_delete(
        self,
        booking_service: BookingService,
        token_manager: TokenManager,
        create_temp_booking,
    ) -> None:
        booking_id = create_temp_booking(unique_booking())
        assert (
            booking_service.partial_update_booking(booking_id, {"firstname": "NoAuth"}, include_auth=False).status_code
            == 403
        )
        assert booking_service.delete_booking(booking_id, include_auth=False).status_code == 403

        basic_headers = {"Authorization": token_manager.basic_auth_header()}
        assert (
            booking_service.partial_update_booking(
                booking_id, {"firstname": "BasicPatch"}, headers=basic_headers, include_auth=False
            ).status_code
            == 200
        )
        assert booking_service.delete_booking(booking_id, headers=basic_headers, include_auth=False).status_code == 201

    @pytest.mark.security
    @pytest.mark.regression
    @allure.title("RB-SEC-003: Oversized payload (10KB+) handled safely without 5xx")
    def test_oversized_payload_handled_safely(
        self,
        booking_service: BookingService,
        created_booking_ids: list[int],
    ) -> None:
        large_needs = "A" * 10240
        resp = booking_service.create_booking(unique_booking(additionalneeds=large_needs))
        assert resp.status_code < 500
        assert resp.status_code in (200, 400, 413)
        if resp.status_code == 200:
            created_booking_ids.append(resp.json()["bookingid"])

    @pytest.mark.security
    @pytest.mark.regression
    @allure.title("RB-SEC-004: No Set-Cookie or credential leakage on GET /booking/{id}")
    def test_no_sensitive_data_exposure(
        self,
        booking_service: BookingService,
        create_temp_booking,
    ) -> None:
        booking_id = create_temp_booking(unique_booking())
        resp = booking_service.get_booking(booking_id)
        assert resp.status_code == 200
        assert "Set-Cookie" not in resp.headers
        body_lower = resp.text.lower()
        assert "password" not in body_lower
        assert '"token"' not in body_lower

    @pytest.mark.security
    @pytest.mark.regression
    @allure.title("RB-SEC-005: Auth response is not marked publicly cacheable")
    def test_auth_response_cache_headers(
        self,
        auth_service: AuthService,
        env_config: EnvConfig,
    ) -> None:
        resp = auth_service.create_token(
            {"username": env_config.auth_username, "password": env_config.auth_password}
        )
        assert resp.status_code == 200
        cache_control = resp.headers.get("Cache-Control", "").lower()
        assert "public" not in cache_control

    @pytest.mark.security
    @pytest.mark.regression
    @allure.title("RB-SEC-006: Sequential POST /booking calls do not issue predictable +1 IDs")
    def test_booking_ids_not_predictably_sequential(
        self,
        booking_service: BookingService,
        create_temp_booking,
    ) -> None:
        id1 = create_temp_booking(unique_booking())
        id2 = create_temp_booking(unique_booking())
        id3 = create_temp_booking(unique_booking())
        assert not (id2 == id1 + 1 and id3 == id2 + 1), f"Predictable sequential IDs detected: {id1}, {id2}, {id3}"

    @pytest.mark.regression
    @allure.title("RB-I18N-001: Unicode, accented characters, and emojis round-trip accurately")
    def test_unicode_and_emoji_round_trip(
        self,
        booking_service: BookingService,
        create_temp_booking,
    ) -> None:
        payload = unique_booking(firstname="José-日本語", lastname="Müller-🎉", additionalneeds="Café ☕")
        booking_id = create_temp_booking(payload)
        get_resp = booking_service.get_booking(booking_id)
        assert get_resp.status_code == 200
        body = get_resp.json()
        assert body["firstname"] == "José-日本語"
        assert body["lastname"] == "Müller-🎉"
        assert body["additionalneeds"] == "Café ☕"

    @pytest.mark.regression
    @allure.title("RB-I18N-002: URL-reserved characters and extreme date/price boundaries")
    def test_url_reserved_chars_and_extreme_boundaries(
        self,
        booking_service: BookingService,
        create_temp_booking,
    ) -> None:
        payload = unique_booking(
            firstname="A&B=C?D#E",
            lastname="Smith/Jr",
            totalprice=999999,
            checkin="2026-01-01",
            checkout="2099-12-31",
            additionalneeds="Special?Chars&More",
        )
        booking_id = create_temp_booking(payload)
        search_resp = booking_service.list_booking_ids(params={"firstname": "A&B=C?D#E"})
        assert search_resp.status_code == 200
        assert booking_id in [item["bookingid"] for item in search_resp.json()]

    @pytest.mark.performance
    @pytest.mark.regression
    @allure.title("RB-CONC-001: Parallel booking creation yields unique IDs without 5xx")
    def test_concurrent_booking_creation(
        self,
        booking_service: BookingService,
        created_booking_ids: list[int],
    ) -> None:
        def _create_one(_: int) -> int:
            resp = booking_service.create_booking(unique_booking())
            assert resp.status_code == 200
            return resp.json()["bookingid"]

        with ThreadPoolExecutor(max_workers=5) as pool:
            ids = list(pool.map(_create_one, range(5)))

        created_booking_ids.extend(ids)
        assert len(set(ids)) == 5

    @pytest.mark.performance
    @pytest.mark.regression
    @allure.title("RB-CONC-002: Concurrent PUT and DELETE on same booking never returns 5xx")
    def test_concurrent_put_and_delete_on_same_booking(
        self,
        booking_service: BookingService,
        create_temp_booking,
    ) -> None:
        booking_id = create_temp_booking(unique_booking())

        with ThreadPoolExecutor(max_workers=2) as pool:
            f_put = pool.submit(booking_service.update_booking, booking_id, unique_booking(firstname="RacePut"))
            f_del = pool.submit(booking_service.delete_booking, booking_id)
            put_status = f_put.result().status_code
            del_status = f_del.result().status_code

        assert put_status < 500
        assert del_status < 500
        assert put_status in (200, 404)
        assert del_status in (201, 404)

    @pytest.mark.mock
    @pytest.mark.regression
    @allure.title("RB-RES-001: execute_with_retry recovers from transient 503 responses")
    def test_retry_resilience_on_transient_503(
        self,
        api_client: ApiClient,
        env_config: EnvConfig,
    ) -> None:
        if env_config.env != "mock":
            pytest.skip("Fault-injection endpoint /__mock/flaky is only available in mock env")

        resp = execute_with_retry(
            lambda: api_client.get("/__mock/flaky", params={"key": "rb-res-001", "failures": 2}),
            max_attempts=3,
            initial_delay_seconds=0.05,
        )
        assert resp.status_code == 200
        assert resp.json()["status"] == "ok"

    @pytest.mark.performance
    @pytest.mark.regression
    @allure.title("RB-PERF-001: Response time SLA checks across /ping, /auth, /booking")
    def test_response_time_sla(
        self,
        ping_service: PingService,
        auth_service: AuthService,
        booking_service: BookingService,
        env_config: EnvConfig,
    ) -> None:
        sla_seconds = env_config.sla_max_ms / 1000.0
        ping_resp = ping_service.health_check()
        assert ping_resp.status_code == 201
        assert ping_resp.elapsed.total_seconds() <= sla_seconds

        auth_resp = auth_service.create_token(
            {"username": env_config.auth_username, "password": env_config.auth_password}
        )
        assert auth_resp.status_code == 200
        assert auth_resp.elapsed.total_seconds() <= sla_seconds

        list_resp = booking_service.list_booking_ids()
        assert list_resp.status_code == 200
        assert list_resp.elapsed.total_seconds() <= sla_seconds
