"""Restful-Booker /ping endpoint tests."""

from __future__ import annotations

import allure
import pytest

from src.services.ping_service import PingService


@allure.feature("Ping")
class TestPingApi:
    @pytest.mark.smoke
    @pytest.mark.regression
    @allure.title("RB-PING-001: GET /ping returns 201 Created")
    def test_health_check_ping(self, ping_service: PingService) -> None:
        resp = ping_service.health_check()
        assert resp.status_code == 201
        assert "Created" in resp.text

    @pytest.mark.negative
    @pytest.mark.regression
    @allure.title("RB-PING-002: Unsupported HTTP method POST /ping returns 405")
    def test_unsupported_method_on_ping_returns_405(self, ping_service: PingService) -> None:
        resp = ping_service.unsupported_post()
        assert resp.status_code == 405
