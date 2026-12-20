import { randomUUID } from 'node:crypto';
import { Booking } from '../models/booking';

export function uniqueSuffix(): string {
  return randomUUID().replace(/-/g, '').slice(0, 8);
}

export function escapeXml(value: string): string {
  return value
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;');
}

export function uniqueBooking(overrides: Partial<Booking> & { checkin?: string; checkout?: string } = {}): Booking {
  const suffix = uniqueSuffix();
  const payload: Booking = {
    firstname: overrides.firstname ?? `Jim-${suffix}`,
    lastname: overrides.lastname ?? `Brown-${suffix}`,
    totalprice: overrides.totalprice ?? 150,
    depositpaid: overrides.depositpaid ?? true,
    bookingdates: overrides.bookingdates ?? {
      checkin: overrides.checkin ?? '2026-06-01',
      checkout: overrides.checkout ?? '2026-06-05',
    },
  };
  if (overrides.additionalneeds !== undefined) {
    payload.additionalneeds = overrides.additionalneeds;
  } else {
    payload.additionalneeds = 'Breakfast';
  }
  return payload;
}

export function bookingToXml(booking: Booking): string {
  const needsXml =
    booking.additionalneeds !== undefined ? `<additionalneeds>${escapeXml(booking.additionalneeds)}</additionalneeds>` : '';
  return (
    '<booking>' +
    `<firstname>${escapeXml(booking.firstname)}</firstname>` +
    `<lastname>${escapeXml(booking.lastname)}</lastname>` +
    `<totalprice>${booking.totalprice}</totalprice>` +
    `<depositpaid>${String(booking.depositpaid)}</depositpaid>` +
    '<bookingdates>' +
    `<checkin>${escapeXml(booking.bookingdates.checkin)}</checkin>` +
    `<checkout>${escapeXml(booking.bookingdates.checkout)}</checkout>` +
    '</bookingdates>' +
    needsXml +
    '</booking>'
  );
}
