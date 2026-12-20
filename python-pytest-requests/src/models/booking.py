"""Pydantic models for Restful-Booker /booking payloads."""

from __future__ import annotations

from typing import Optional

from pydantic import BaseModel


class BookingDates(BaseModel):
    checkin: str
    checkout: str


class Booking(BaseModel):
    firstname: str
    lastname: str
    totalprice: int
    depositpaid: bool
    bookingdates: BookingDates
    additionalneeds: Optional[str] = None


class BookingId(BaseModel):
    bookingid: int


class CreateBookingResponse(BaseModel):
    bookingid: int
    booking: Booking
