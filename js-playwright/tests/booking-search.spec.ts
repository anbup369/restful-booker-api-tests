import { BookingId } from '../src/models/booking';
import { validateAgainstSchema } from '../src/utils/schemaValidator';
import { uniqueBooking, uniqueSuffix } from '../src/utils/testDataFactory';
import { expect, test } from './fixtures';

test.describe('Booking Search API', () => {
  test('RB-SRCH-001 & RB-CONTRACT-001: List all booking IDs and validate schema @smoke @regression', async ({
    bookingService,
  }) => {
    const { response } = await bookingService.listBookingIds();
    expect(response.status()).toBe(200);
    const body = (await response.json()) as BookingId[];
    validateAgainstSchema(body, 'schemas/booking_ids_schema.json');
    expect(body.length).toBeGreaterThan(0);
  });

  test('RB-SRCH-002: Filter by firstname, lastname, checkin, checkout, and combined @regression', async ({
    bookingService,
    createTempBooking,
  }) => {
    const payload = uniqueBooking({ checkin: '2026-06-01', checkout: '2026-06-05' });
    const bookingId = await createTempBooking(payload);

    const filters: Array<Record<string, string>> = [
      { firstname: payload.firstname },
      { lastname: payload.lastname },
      { firstname: payload.firstname, lastname: payload.lastname },
      { checkin: '2026-06-01', checkout: '2026-06-05' },
    ];
    for (const params of filters) {
      const { response } = await bookingService.listBookingIds(params);
      expect(response.status()).toBe(200);
      const ids = ((await response.json()) as BookingId[]).map((i) => i.bookingid);
      expect(ids).toContain(bookingId);
    }
  });

  test('RB-SRCH-003: Non-matching filter returns [] and invalid date filter returns 400 @negative @regression', async ({
    bookingService,
  }) => {
    const { response: noMatch } = await bookingService.listBookingIds({
      firstname: `NoSuchName-${uniqueSuffix()}`,
    });
    expect(noMatch.status()).toBe(200);
    expect(await noMatch.json()).toEqual([]);

    const { response: badDate } = await bookingService.listBookingIds({ checkin: 'not-a-date' });
    expect(badDate.status()).toBe(400);
  });

  test('RB-SRCH-004: Multiple matches, case sensitivity, and date exclusion boundary @regression', async ({
    bookingService,
    createTempBooking,
  }) => {
    const sharedFirst = `CaseTest-${uniqueSuffix()}`;
    const id1 = await createTempBooking(uniqueBooking({ firstname: sharedFirst, checkin: '2026-06-01', checkout: '2026-06-05' }));
    const id2 = await createTempBooking(uniqueBooking({ firstname: sharedFirst, checkin: '2026-06-01', checkout: '2026-06-05' }));

    const { response: exact } = await bookingService.listBookingIds({ firstname: sharedFirst });
    expect(exact.status()).toBe(200);
    const exactIds = ((await exact.json()) as BookingId[]).map((i) => i.bookingid);
    expect(exactIds).toContain(id1);
    expect(exactIds).toContain(id2);

    const { response: wrongCase } = await bookingService.listBookingIds({ firstname: sharedFirst.toLowerCase() });
    expect(wrongCase.status()).toBe(200);
    expect(await wrongCase.json()).toEqual([]);

    const { response: futureCheckin } = await bookingService.listBookingIds({
      firstname: sharedFirst,
      checkin: '2099-01-01',
    });
    expect(futureCheckin.status()).toBe(200);
    expect(await futureCheckin.json()).toEqual([]);
  });

  test('RB-SRCH-002 & RB-SRCH-004: Isolated ?checkout= filter returns matching booking @regression', async ({
    bookingService,
    createTempBooking,
  }) => {
    const bookingId = await createTempBooking(uniqueBooking({ checkin: '2026-06-01', checkout: '2026-06-05' }));
    const { response } = await bookingService.listBookingIds({ checkout: '2026-06-05' });
    expect(response.status()).toBe(200);
    const ids = ((await response.json()) as BookingId[]).map((i) => i.bookingid);
    expect(ids).toContain(bookingId);
  });

  test('RB-SRCH-002 & RB-SRCH-004: Isolated ?checkin= filter and future exclusion @regression', async ({
    bookingService,
    createTempBooking,
  }) => {
    const bookingId = await createTempBooking(uniqueBooking({ checkin: '2026-06-01', checkout: '2026-06-05' }));
    const { response } = await bookingService.listBookingIds({ checkin: '2026-06-01' });
    expect(response.status()).toBe(200);
    const ids = ((await response.json()) as BookingId[]).map((i) => i.bookingid);
    expect(ids).toContain(bookingId);

    const { response: future } = await bookingService.listBookingIds({ checkin: '2099-01-01' });
    expect(future.status()).toBe(200);
    const futureIds = ((await future.json()) as BookingId[]).map((i) => i.bookingid);
    expect(futureIds).not.toContain(bookingId);
  });
});
