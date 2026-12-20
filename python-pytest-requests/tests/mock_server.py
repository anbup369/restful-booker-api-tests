"""Thread-safe, HTTP/REST-compliant local mock server for Restful-Booker (-D/--env=mock)."""

from __future__ import annotations

import base64
import json
import random
import re
import threading
import uuid
import xml.etree.ElementTree as ET
from datetime import date
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from typing import Any, Dict, Tuple
from urllib.parse import parse_qs, urlparse
from xml.sax.saxutils import escape as xml_escape

DATE_RE = re.compile(r"^\d{4}-\d{2}-\d{2}$")
EXPECTED_BASIC = base64.b64encode(b"admin:password123").decode("ascii")


def _is_valid_iso_date(val: Any) -> bool:
    if not isinstance(val, str) or not DATE_RE.match(val):
        return False
    try:
        date.fromisoformat(val)
        return True
    except ValueError:
        return False


def _booking_to_xml(booking: Dict[str, Any], root_tag: str = "booking") -> str:
    needs = booking.get("additionalneeds")
    needs_xml = f"<additionalneeds>{xml_escape(str(needs))}</additionalneeds>" if needs is not None else ""
    deposit = str(booking["depositpaid"]).lower()
    return (
        f"<{root_tag}>"
        f"<firstname>{xml_escape(str(booking['firstname']))}</firstname>"
        f"<lastname>{xml_escape(str(booking['lastname']))}</lastname>"
        f"<totalprice>{booking['totalprice']}</totalprice>"
        f"<depositpaid>{deposit}</depositpaid>"
        "<bookingdates>"
        f"<checkin>{xml_escape(str(booking['bookingdates']['checkin']))}</checkin>"
        f"<checkout>{xml_escape(str(booking['bookingdates']['checkout']))}</checkout>"
        "</bookingdates>"
        f"{needs_xml}"
        f"</{root_tag}>"
    )


def _xml_to_booking(xml_text: str, partial: bool = False) -> Dict[str, Any]:
    root = ET.fromstring(xml_text)
    if root.tag != "booking":
        raise ValueError("Root element must be <booking>")
    data: Dict[str, Any] = {}
    for child in root:
        if child.tag == "bookingdates":
            dates = {}
            for dc in child:
                dates[dc.tag] = dc.text or ""
            data["bookingdates"] = dates
        elif child.tag == "totalprice":
            data["totalprice"] = int(child.text or "")
        elif child.tag == "depositpaid":
            txt = (child.text or "").strip().lower()
            if txt not in ("true", "false"):
                raise ValueError("depositpaid must be boolean")
            data["depositpaid"] = txt == "true"
        else:
            data[child.tag] = child.text or ""
    if not partial:
        required = {"firstname", "lastname", "totalprice", "depositpaid", "bookingdates"}
        if not required.issubset(data.keys()):
            raise ValueError("Missing required XML fields")
    return data


def _validate_booking_payload(data: Any, partial: bool = False) -> Tuple[bool, str]:
    if not isinstance(data, dict):
        return False, "Payload must be a JSON object"
    if partial and not data:
        return False, "Partial update payload cannot be empty"

    required = ["firstname", "lastname", "totalprice", "depositpaid", "bookingdates"]
    if not partial:
        for key in required:
            if key not in data or data[key] is None:
                return False, f"Missing or null field: {key}"

    for str_field in ("firstname", "lastname"):
        if str_field in data:
            val = data[str_field]
            if not isinstance(val, str) or not val.strip():
                return False, f"{str_field} must be a non-empty string"

    if "additionalneeds" in data and data["additionalneeds"] is not None:
        if not isinstance(data["additionalneeds"], str):
            return False, "additionalneeds must be a string"

    if "totalprice" in data:
        tp = data["totalprice"]
        if not isinstance(tp, int) or isinstance(tp, bool) or tp < 0:
            return False, "totalprice must be a non-negative integer"

    if "depositpaid" in data:
        if not isinstance(data["depositpaid"], bool):
            return False, "depositpaid must be a boolean"

    if "bookingdates" in data:
        bd = data["bookingdates"]
        if not isinstance(bd, dict):
            return False, "bookingdates must be an object"
        if not partial:
            if "checkin" not in bd or "checkout" not in bd:
                return False, "bookingdates requires checkin and checkout"
        checkin = bd.get("checkin")
        checkout = bd.get("checkout")
        if "checkin" in bd and not _is_valid_iso_date(checkin):
            return False, "Invalid checkin date"
        if "checkout" in bd and not _is_valid_iso_date(checkout):
            return False, "Invalid checkout date"
        if checkin and checkout and date.fromisoformat(checkout) < date.fromisoformat(checkin):
            return False, "checkout must be on or after checkin"

    return True, ""


class _MockState:
    def __init__(self) -> None:
        self.lock = threading.Lock()
        self.tokens: set[str] = set()
        self.bookings: Dict[int, Dict[str, Any]] = {
            1: {
                "firstname": "Susan",
                "lastname": "Jones",
                "totalprice": 300,
                "depositpaid": True,
                "bookingdates": {"checkin": "2026-01-10", "checkout": "2026-01-15"},
                "additionalneeds": "Breakfast",
            }
        }
        self.flaky_remaining: Dict[str, int] = {}


def _make_handler(state: _MockState):
    class RestfulBookerMockHandler(BaseHTTPRequestHandler):
        def log_message(self, format: str, *args: Any) -> None:
            return

        def _send_json(self, status: int, body: Any, extra_headers: Dict[str, str] | None = None) -> None:
            raw = json.dumps(body).encode("utf-8")
            self.send_response(status)
            self.send_header("Content-Type", "application/json; charset=utf-8")
            self.send_header("Content-Length", str(len(raw)))
            if extra_headers:
                for k, v in extra_headers.items():
                    self.send_header(k, v)
            self.end_headers()
            self.wfile.write(raw)

        def _send_text(self, status: int, text: str, content_type: str = "text/plain; charset=utf-8") -> None:
            raw = text.encode("utf-8")
            self.send_response(status)
            self.send_header("Content-Type", content_type)
            self.send_header("Content-Length", str(len(raw)))
            self.end_headers()
            self.wfile.write(raw)

        def _read_body(self) -> str:
            length = int(self.headers.get("Content-Length", "0") or 0)
            return self.rfile.read(length).decode("utf-8") if length > 0 else ""

        def _accepts_xml(self) -> bool:
            accept = (self.headers.get("Accept") or "").lower()
            return "application/xml" in accept or "text/xml" in accept

        def _check_accept_supported(self) -> bool:
            accept = (self.headers.get("Accept") or "*/*").lower()
            if "text/plain" in accept and "application/json" not in accept and "*/*" not in accept:
                self._send_text(406, "Not Acceptable")
                return False
            return True

        def _is_authorized(self) -> bool:
            cookie = self.headers.get("Cookie", "")
            auth = self.headers.get("Authorization", "")

            if cookie:
                for part in cookie.split(";"):
                    part = part.strip()
                    if part.startswith("token="):
                        token = part[len("token="):]
                        with state.lock:
                            if token in state.tokens:
                                return True
                        return False
                return False

            if auth.startswith("Basic "):
                return auth[len("Basic "):].strip() == EXPECTED_BASIC

            return False

        def do_GET(self) -> None:
            parsed = urlparse(self.path)
            path = parsed.path

            if path == "/ping":
                self._send_text(201, "Created")
                return

            if path == "/__mock/flaky":
                qs = parse_qs(parsed.query)
                key = qs.get("key", ["default"])[0]
                failures = int(qs.get("failures", ["2"])[0])
                with state.lock:
                    if key not in state.flaky_remaining:
                        state.flaky_remaining[key] = failures
                    if state.flaky_remaining[key] > 0:
                        state.flaky_remaining[key] -= 1
                        self._send_text(503, "Service Unavailable")
                        return
                self._send_json(200, {"status": "ok"})
                return

            if path == "/booking":
                if not self._check_accept_supported():
                    return
                qs = parse_qs(parsed.query)
                firstname = qs.get("firstname", [None])[0]
                lastname = qs.get("lastname", [None])[0]
                checkin = qs.get("checkin", [None])[0]
                checkout = qs.get("checkout", [None])[0]

                if checkin is not None and not _is_valid_iso_date(checkin):
                    self._send_json(400, {"error": "Invalid checkin date"})
                    return
                if checkout is not None and not _is_valid_iso_date(checkout):
                    self._send_json(400, {"error": "Invalid checkout date"})
                    return

                with state.lock:
                    results = []
                    for bid, b in state.bookings.items():
                        if firstname is not None and b["firstname"] != firstname:
                            continue
                        if lastname is not None and b["lastname"] != lastname:
                            continue
                        if checkin is not None and b["bookingdates"]["checkin"] < checkin:
                            continue
                        if checkout is not None and b["bookingdates"]["checkout"] > checkout:
                            continue
                        results.append({"bookingid": bid})
                self._send_json(200, results)
                return

            if path.startswith("/booking/"):
                if not self._check_accept_supported():
                    return
                raw_id = path[len("/booking/"):]
                if not raw_id.isdigit() or int(raw_id) <= 0:
                    self._send_text(404, "Not Found")
                    return
                bid = int(raw_id)
                with state.lock:
                    booking = state.bookings.get(bid)
                if booking is None:
                    self._send_text(404, "Not Found")
                    return
                if self._accepts_xml():
                    self._send_text(200, _booking_to_xml(booking), content_type="application/xml; charset=utf-8")
                else:
                    self._send_json(200, booking)
                return

            self._send_text(404, "Not Found")

        def do_POST(self) -> None:
            parsed = urlparse(self.path)
            path = parsed.path

            if path == "/ping":
                self._send_text(405, "Method Not Allowed")
                return

            if path == "/auth":
                ctype = (self.headers.get("Content-Type") or "").lower()
                raw = self._read_body()
                if "application/json" not in ctype:
                    self._send_text(415, "Unsupported Media Type")
                    return
                try:
                    body = json.loads(raw) if raw else {}
                except json.JSONDecodeError:
                    self._send_json(400, {"error": "Malformed JSON"})
                    return
                if not isinstance(body, dict):
                    self._send_json(400, {"error": "Invalid JSON body"})
                    return
                username = body.get("username")
                password = body.get("password")
                if not isinstance(username, str) or not isinstance(password, str) or not username or not password:
                    self._send_json(400, {"reason": "Missing credentials"})
                    return
                if username == "admin" and password == "password123":
                    token = uuid.uuid4().hex[:16]
                    with state.lock:
                        state.tokens.add(token)
                    self._send_json(
                        200,
                        {"token": token},
                        extra_headers={"Cache-Control": "no-store, no-cache, must-revalidate"},
                    )
                else:
                    self._send_json(401, {"reason": "Bad credentials"})
                return

            if path == "/booking":
                if not self._check_accept_supported():
                    return
                ctype = (self.headers.get("Content-Type") or "").lower()
                raw = self._read_body()
                if "application/xml" in ctype or "text/xml" in ctype:
                    try:
                        payload = _xml_to_booking(raw, partial=False)
                    except Exception:
                        self._send_text(400, "Malformed XML")
                        return
                elif "application/json" in ctype:
                    try:
                        payload = json.loads(raw)
                    except json.JSONDecodeError:
                        self._send_json(400, {"error": "Malformed JSON"})
                        return
                else:
                    self._send_text(415, "Unsupported Media Type")
                    return

                ok, err = _validate_booking_payload(payload, partial=False)
                if not ok:
                    self._send_json(400, {"error": err})
                    return

                with state.lock:
                    bid = random.randint(100_000_000, 999_999_999)
                    while bid in state.bookings:
                        bid = random.randint(100_000_000, 999_999_999)
                    state.bookings[bid] = payload

                if self._accepts_xml():
                    xml_resp = f"<created-booking><bookingid>{bid}</bookingid>{_booking_to_xml(payload)}</created-booking>"
                    self._send_text(200, xml_resp, content_type="application/xml; charset=utf-8")
                else:
                    self._send_json(200, {"bookingid": bid, "booking": payload})
                return

            self._send_text(405, "Method Not Allowed")

        def do_PUT(self) -> None:
            self._handle_update(partial=False)

        def do_PATCH(self) -> None:
            self._handle_update(partial=True)

        def _handle_update(self, partial: bool) -> None:
            path = urlparse(self.path).path
            if not path.startswith("/booking/"):
                self._send_text(404, "Not Found")
                return
            if not self._is_authorized():
                self._send_text(403, "Forbidden")
                return
            raw_id = path[len("/booking/"):]
            if not raw_id.isdigit() or int(raw_id) <= 0:
                self._send_text(404, "Not Found")
                return
            bid = int(raw_id)

            with state.lock:
                if bid not in state.bookings:
                    self._send_text(404, "Not Found")
                    return

            ctype = (self.headers.get("Content-Type") or "").lower()
            raw = self._read_body()
            if "application/xml" in ctype or "text/xml" in ctype:
                try:
                    payload = _xml_to_booking(raw, partial=partial)
                except Exception:
                    self._send_text(400, "Malformed XML")
                    return
            elif "application/json" in ctype:
                try:
                    payload = json.loads(raw)
                except json.JSONDecodeError:
                    self._send_json(400, {"error": "Malformed JSON"})
                    return
            else:
                self._send_text(415, "Unsupported Media Type")
                return

            ok, err = _validate_booking_payload(payload, partial=partial)
            if not ok:
                self._send_json(400, {"error": err})
                return

            with state.lock:
                if bid not in state.bookings:
                    self._send_text(404, "Not Found")
                    return
                if not partial:
                    state.bookings[bid] = payload
                else:
                    existing = state.bookings[bid]
                    for k, v in payload.items():
                        if k == "bookingdates" and isinstance(v, dict):
                            existing["bookingdates"].update(v)
                        else:
                            existing[k] = v
                updated = json.loads(json.dumps(state.bookings[bid]))

            if self._accepts_xml():
                self._send_text(200, _booking_to_xml(updated), content_type="application/xml; charset=utf-8")
            else:
                self._send_json(200, updated)

        def do_DELETE(self) -> None:
            path = urlparse(self.path).path
            if not path.startswith("/booking/"):
                self._send_text(404, "Not Found")
                return
            if not self._is_authorized():
                self._send_text(403, "Forbidden")
                return
            raw_id = path[len("/booking/"):]
            if not raw_id.isdigit() or int(raw_id) <= 0:
                self._send_text(404, "Not Found")
                return
            bid = int(raw_id)
            with state.lock:
                if bid not in state.bookings:
                    self._send_text(404, "Not Found")
                    return
                del state.bookings[bid]
            self._send_text(201, "Created")

    return RestfulBookerMockHandler


def start_mock_server() -> Tuple[ThreadingHTTPServer, str]:
    state = _MockState()
    server = ThreadingHTTPServer(("127.0.0.1", 0), _make_handler(state))
    thread = threading.Thread(target=server.serve_forever, daemon=True)
    thread.start()
    host, port = server.server_address
    return server, f"http://{host}:{port}"
