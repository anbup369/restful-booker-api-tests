package com.herokuapp.restfulbooker.utils;

import com.herokuapp.restfulbooker.models.Booking;
import com.herokuapp.restfulbooker.models.BookingDates;

import java.util.UUID;

/**
 * Generates isolated, deterministic, and edge-case test payloads for Restful-Booker.
 */
public final class TestDataFactory {

    private TestDataFactory() {
    }

    public static String uniqueSuffix() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    public static Booking uniqueBooking() {
        String suffix = uniqueSuffix();
        return new Booking(
                "Jim-" + suffix,
                "Brown-" + suffix,
                150,
                true,
                new BookingDates("2026-06-01", "2026-06-05"),
                "Breakfast"
        );
    }

    public static Booking bookingWithDates(String firstname, String lastname, String checkin, String checkout) {
        return new Booking(
                firstname,
                lastname,
                220,
                true,
                new BookingDates(checkin, checkout),
                "Late Checkout"
        );
    }

    public static Booking minimalBookingWithoutAdditionalNeeds() {
        String suffix = uniqueSuffix();
        return new Booking(
                "Min-" + suffix,
                "Guest-" + suffix,
                100,
                false,
                new BookingDates("2026-07-01", "2026-07-03"),
                null
        );
    }

    public static Booking i18nBooking() {
        return new Booking(
                "José-María",
                "Müller-佐藤",
                320,
                true,
                new BookingDates("2026-08-10", "2026-08-12"),
                "Café & Croissant 🥐"
        );
    }

    public static String xmlBookingPayload(Booking booking) {
        StringBuilder sb = new StringBuilder();
        sb.append("<booking>");
        sb.append("<firstname>").append(escapeXml(booking.getFirstname())).append("</firstname>");
        sb.append("<lastname>").append(escapeXml(booking.getLastname())).append("</lastname>");
        sb.append("<totalprice>").append(booking.getTotalprice()).append("</totalprice>");
        sb.append("<depositpaid>").append(booking.getDepositpaid()).append("</depositpaid>");
        sb.append("<bookingdates>");
        sb.append("<checkin>").append(escapeXml(booking.getBookingdates().getCheckin())).append("</checkin>");
        sb.append("<checkout>").append(escapeXml(booking.getBookingdates().getCheckout())).append("</checkout>");
        sb.append("</bookingdates>");
        if (booking.getAdditionalneeds() != null) {
            sb.append("<additionalneeds>").append(escapeXml(booking.getAdditionalneeds())).append("</additionalneeds>");
        }
        sb.append("</booking>");
        return sb.toString();
    }

    public static String rawXmlBookingPayload(String firstnameXml, String lastnameXml, int totalprice,
                                              boolean depositpaid, String checkin, String checkout,
                                              String additionalneedsXml) {
        return "<booking>"
                + "<firstname>" + firstnameXml + "</firstname>"
                + "<lastname>" + lastnameXml + "</lastname>"
                + "<totalprice>" + totalprice + "</totalprice>"
                + "<depositpaid>" + depositpaid + "</depositpaid>"
                + "<bookingdates>"
                + "<checkin>" + checkin + "</checkin>"
                + "<checkout>" + checkout + "</checkout>"
                + "</bookingdates>"
                + "<additionalneeds>" + additionalneedsXml + "</additionalneeds>"
                + "</booking>";
    }

    public static String xmlPartialUpdatePayload(String firstname, String lastname) {
        return "<booking>"
                + "<firstname>" + escapeXml(firstname) + "</firstname>"
                + "<lastname>" + escapeXml(lastname) + "</lastname>"
                + "</booking>";
    }

    private static String escapeXml(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&apos;");
    }
}
