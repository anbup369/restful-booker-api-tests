"""Reusable HTTP API client built on requests.Session with Allure & header redaction."""

from __future__ import annotations

import json as json_lib
import logging
import uuid
from typing import Any, Dict, Mapping

import allure
import requests

from src.auth.token_manager import TokenManager

logger = logging.getLogger(__name__)
REDACTED_HEADERS = {"authorization", "cookie"}


def _redact_headers(headers: Mapping[str, str]) -> Dict[str, str]:
    return {
        k: ("[REDACTED]" if k.lower() in REDACTED_HEADERS else v)
        for k, v in headers.items()
    }


def _redact_body(body: Any) -> str:
    if body is None:
        return "<none>"
    if isinstance(body, (dict, list)):
        text = json_lib.dumps(body, indent=2)
    else:
        text = str(body)
    if '"password"' in text or '"token"' in text:
        try:
            parsed = json_lib.loads(text)
            if isinstance(parsed, dict):
                for key in ("password", "token"):
                    if key in parsed:
                        parsed[key] = "[REDACTED]"
                return json_lib.dumps(parsed, indent=2)
        except Exception:
            pass
    return text


class ApiClient:
    """Thin, thread-safe wrapper around requests.Session for Restful-Booker API testing."""

    def __init__(
        self,
        base_url: str,
        timeout: float = 15.0,
        default_headers: Mapping[str, str] | None = None,
        log_requests: bool = False,
        auth_enabled: bool = True,
        token_manager: TokenManager | None = None,
    ) -> None:
        self.base_url = base_url.rstrip("/")
        self.timeout = timeout
        self.log_requests = log_requests
        self.auth_enabled = auth_enabled
        self.token_manager = token_manager or TokenManager()
        self.default_headers: Dict[str, str] = {
            "Content-Type": "application/json",
            "Accept": "application/json",
        }
        if default_headers:
            self.default_headers.update(default_headers)
        self.session = requests.Session()

    def request(
        self,
        method: str,
        endpoint: str,
        include_auth: bool = True,
        **kwargs: Any,
    ) -> requests.Response:
        url = f"{self.base_url}/{endpoint.lstrip('/')}"
        kwargs.setdefault("timeout", self.timeout)

        headers: Dict[str, str] = dict(self.default_headers)
        if kwargs.get("headers"):
            headers.update(kwargs.pop("headers"))
        headers.setdefault("X-Correlation-ID", str(uuid.uuid4()))

        has_explicit_auth = any(k.lower() in REDACTED_HEADERS for k in headers)
        if self.auth_enabled and include_auth and not has_explicit_auth:
            headers["Cookie"] = f"token={self.token_manager.get_token(self.base_url, self.timeout)}"

        kwargs["headers"] = headers

        if self.log_requests:
            logger.info("-> %s %s | correlation=%s", method.upper(), url, headers["X-Correlation-ID"])

        response = self.session.request(method=method.upper(), url=url, **kwargs)

        if self.log_requests:
            logger.info(
                "<- %s %s | status=%s | elapsed=%sms",
                method.upper(),
                url,
                response.status_code,
                int(response.elapsed.total_seconds() * 1000),
            )

        self._attach_to_allure(method.upper(), url, headers, kwargs.get("json") or kwargs.get("data"), response)
        return response

    @staticmethod
    def _attach_to_allure(
        method: str,
        url: str,
        req_headers: Mapping[str, str],
        req_body: Any,
        response: requests.Response,
    ) -> None:
        try:
            req_text = (
                f"{method} {url}\n"
                f"Headers: {json_lib.dumps(_redact_headers(req_headers), indent=2)}\n"
                f"Body:\n{_redact_body(req_body)}"
            )
            allure.attach(req_text, name=f"Request: {method} {url}", attachment_type=allure.attachment_type.TEXT)
            resp_text = (
                f"Status: {response.status_code}\n"
                f"Headers: {json_lib.dumps(dict(response.headers), indent=2)}\n"
                f"Body:\n{response.text}"
            )
            allure.attach(resp_text, name=f"Response: {response.status_code}", attachment_type=allure.attachment_type.TEXT)
        except Exception:
            pass

    def get(
        self,
        endpoint: str,
        params: Dict[str, Any] | None = None,
        headers: Dict[str, str] | None = None,
        include_auth: bool = False,
    ) -> requests.Response:
        return self.request("GET", endpoint, include_auth=include_auth, params=params, headers=headers)

    def post(
        self,
        endpoint: str,
        json: Any = None,
        data: Any = None,
        headers: Dict[str, str] | None = None,
        include_auth: bool = False,
    ) -> requests.Response:
        return self.request("POST", endpoint, include_auth=include_auth, json=json, data=data, headers=headers)

    def put(
        self,
        endpoint: str,
        json: Any = None,
        data: Any = None,
        headers: Dict[str, str] | None = None,
        include_auth: bool = True,
    ) -> requests.Response:
        return self.request("PUT", endpoint, include_auth=include_auth, json=json, data=data, headers=headers)

    def patch(
        self,
        endpoint: str,
        json: Any = None,
        data: Any = None,
        headers: Dict[str, str] | None = None,
        include_auth: bool = True,
    ) -> requests.Response:
        return self.request("PATCH", endpoint, include_auth=include_auth, json=json, data=data, headers=headers)

    def delete(
        self,
        endpoint: str,
        headers: Dict[str, str] | None = None,
        include_auth: bool = True,
    ) -> requests.Response:
        return self.request("DELETE", endpoint, include_auth=include_auth, headers=headers)

    def close(self) -> None:
        self.session.close()
