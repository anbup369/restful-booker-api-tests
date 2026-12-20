"""Restful-Booker /auth endpoint tests."""

from __future__ import annotations

import allure
import pytest

from config.settings import EnvConfig
from src.auth.token_manager import TokenManager
from src.models.auth import AuthResponse
from src.services.auth_service import AuthService
from src.services.booking_service import BookingService
from src.utils.data_loader import load_json_file
from src.utils.schema_validator import validate_against_schema, validate_model
from src.utils.test_data_factory import unique_booking


@allure.feature("Auth")
class TestAuthApi:
    @pytest.mark.smoke
    @pytest.mark.regression
    @allure.title("RB-AUTH-001 & RB-CONTRACT-001: Valid credentials return 200 and match auth_schema.json")
    def test_create_token_with_valid_credentials(
        self,
        auth_service: AuthService,
        env_config: EnvConfig,
    ) -> None:
        resp = auth_service.create_token(
            {"username": env_config.auth_username, "password": env_config.auth_password}
        )
        assert resp.status_code == 200
        body = resp.json()
        schema = load_json_file("schemas/auth_schema.json")
        validate_against_schema(body, schema)
        model = validate_model(body, AuthResponse)
        assert len(model.token.strip()) > 0

    @pytest.mark.negative
    @pytest.mark.regression
    @pytest.mark.parametrize(
        "scenario,headers,payload,expected_statuses",
        [
            ("wrong-password", None, {"username": "admin", "password": "wrong"}, (401, 400)),
            ("wrong-username", None, {"username": "invalid", "password": "password123"}, (401, 400)),
            ("missing-username", None, {"password": "password123"}, (400, 401)),
            ("missing-password", None, {"username": "admin"}, (400, 401)),
            ("empty-body", None, {}, (400, 401)),
            ("malformed-json", {"Content-Type": "application/json"}, "{bad-json", (400,)),
            ("unsupported-content-type", {"Content-Type": "text/plain"}, "username=admin&password=password123", (415,)),
        ],
    )
    @allure.title("RB-AUTH-002: Negative auth scenario ({scenario}) rejected without token")
    def test_create_token_negative_variations(
        self,
        auth_service: AuthService,
        scenario: str,
        headers: dict | None,
        payload: object,
        expected_statuses: tuple[int, ...],
    ) -> None:
        resp = auth_service.create_token(payload, headers=headers)
        assert resp.status_code in expected_statuses, (
            f"[{scenario}] Expected {expected_statuses}, got {resp.status_code}: {resp.text}"
        )
        if "application/json" in resp.headers.get("Content-Type", ""):
            assert "token" not in resp.json()

    @pytest.mark.regression
    @allure.title("RB-AUTH-003: Token reuse across PUT/PATCH/DELETE and multi-token generation")
    def test_token_reuse_and_multiple_tokens(
        self,
        booking_service: BookingService,
        token_manager: TokenManager,
        env_config: EnvConfig,
        base_url: str,
        create_temp_booking,
    ) -> None:
        token1 = token_manager.create_fresh_token(base_url, env_config.timeout_seconds)
        token2 = token_manager.create_fresh_token(base_url, env_config.timeout_seconds)
        assert token1 and token2

        booking_id = create_temp_booking(unique_booking())
        headers = {"Cookie": f"token={token1}"}

        put_resp = booking_service.update_booking(booking_id, unique_booking(firstname="PutReuse"), headers=headers)
        assert put_resp.status_code == 200

        patch_resp = booking_service.partial_update_booking(booking_id, {"firstname": "PatchReuse"}, headers=headers)
        assert patch_resp.status_code == 200

        del_resp = booking_service.delete_booking(booking_id, headers=headers)
        assert del_resp.status_code == 201
