import { Booking, BookingId, CreateBookingResponse } from '../src/models/booking';
import { loadJsonFile, validateAgainstSchema } from '../src/utils/schemaValidator';
import { bookingToXml, uniqueBooking, uniqueSuffix } from '../src/utils/testDataFactory';
import { expect, test } from './fixtures';

interface BookingProfile {
  profile: string;
  firstname: string;
  lastname: string;
  totalprice: number;
  depositpaid: boolean;
  checkin: string;
  checkout: string;
  additionalneeds: string;
}

const bookingProfiles = loadJsonFile<BookingProfile[]>('testdata/bookings_data.json');

test.describe('Booking CRUD API', () => {
  test('RB-BOOK-001 & RB-CONTRACT-001: Create booking (JSON) and validate schema @smoke @regression', async ({
    bookingService,
    createdBookingIds,
  }) => {
    const payload = uniqueBooking();
    const { response } = await bookingService.createBooking(payload);
    expect(response.status()).toBe(200);
    const body = (await response.json()) as CreateBookingResponse;
    validateAgainstSchema(body, 'schemas/create_booking_schema.json');
    createdBookingIds.push(body.bookingid);
    expect(body.booking.firstname).toBe(payload.firstname);
    expect(body.booking.lastname).toBe(payload.lastname);
    expect(body.booking.totalprice).toBe(payload.totalprice);
  });

  test('RB-BOOK-002 & RB-CONTRACT-001: Get booking by ID (JSON) and validate schema @smoke @regression', async ({
    bookingService,
    createTempBooking,
  }) => {
    const payload = uniqueBooking();
    const bookingId = await createTempBooking(payload);
    const { response } = await bookingService.getBooking(bookingId);
    expect(response.status()).toBe(200);
    const body = (await response.json()) as Booking;
    validateAgainstSchema(body, 'schemas/booking_schema.json');
    expect(body.firstname).toBe(payload.firstname);
    expect(body.bookingdates.checkin).toBe(payload.bookingdates.checkin);
  });

  test('RB-BOOK-003: Full update via PUT using Cookie auth and Basic auth @regression', async ({
    bookingService,
    tokenManager,
    createTempBooking,
  }) => {
    const bookingId = await createTempBooking(uniqueBooking());

    const { response: putCookie } = await bookingService.updateBooking(
      bookingId,
      uniqueBooking({ firstname: 'UpdatedCookie', totalprice: 222, depositpaid: false }),
    );
    expect(putCookie.status()).toBe(200);
    const cookieBody = (await putCookie.json()) as Booking;
    expect(cookieBody.firstname).toBe('UpdatedCookie');
    expect(cookieBody.totalprice).toBe(222);

    const { response: putBasic } = await bookingService.updateBooking(
      bookingId,
      uniqueBooking({ firstname: 'UpdatedBasic', totalprice: 333, depositpaid: true }),
      { Authorization: tokenManager.basicAuthHeader() },
    );
    expect(putBasic.status()).toBe(200);
    const basicBody = (await putBasic.json()) as Booking;
    expect(basicBody.firstname).toBe('UpdatedBasic');
    expect(basicBody.totalprice).toBe(333);
  });

  test('RB-BOOK-004: Partial update via PATCH (top-level, nested dates, single sub-field) @regression', async ({
    bookingService,
    createTempBooking,
  }) => {
    const original = uniqueBooking({ checkin: '2026-06-01', checkout: '2026-06-05' });
    const bookingId = await createTempBooking(original);

    const { response: r1 } = await bookingService.partialUpdateBooking(bookingId, {
      firstname: 'PatchedName',
      totalprice: 777,
    });
    expect(r1.status()).toBe(200);
    const b1 = (await r1.json()) as Booking;
    expect(b1.firstname).toBe('PatchedName');
    expect(b1.totalprice).toBe(777);
    expect(b1.lastname).toBe(original.lastname);

    const { response: r2 } = await bookingService.partialUpdateBooking(bookingId, {
      bookingdates: { checkin: '2026-07-01', checkout: '2026-07-10' },
    });
    expect(r2.status()).toBe(200);
    const b2 = (await r2.json()) as Booking;
    expect(b2.bookingdates.checkin).toBe('2026-07-01');
    expect(b2.bookingdates.checkout).toBe('2026-07-10');

    const { response: r3 } = await bookingService.partialUpdateBooking(bookingId, {
      bookingdates: { checkout: '2026-07-15' },
    });
    expect(r3.status()).toBe(200);
    const b3 = (await r3.json()) as Booking;
    expect(b3.bookingdates.checkin).toBe('2026-07-01');
    expect(b3.bookingdates.checkout).toBe('2026-07-15');
  });

  test('RB-BOOK-005: Delete booking returns 201, subsequent GET returns 404, absent from list @smoke @regression', async ({
    bookingService,
    createTempBooking,
  }) => {
    const bookingId = await createTempBooking(uniqueBooking());
    const { response: delResp } = await bookingService.deleteBooking(bookingId);
    expect(delResp.status()).toBe(201);

    const { response: getResp } = await bookingService.getBooking(bookingId);
    expect(getResp.status()).toBe(404);

    const { response: listResp } = await bookingService.listBookingIds();
    expect(listResp.status()).toBe(200);
    const ids = ((await listResp.json()) as BookingId[]).map((i) => i.bookingid);
    expect(ids).not.toContain(bookingId);
  });

  test('RB-BOOK-006: Chained E2E booking lifecycle across all endpoints @smoke @regression', async ({
    bookingService,
    createdBookingIds,
  }) => {
    const { response: createResp } = await bookingService.createBooking(uniqueBooking());
    expect(createResp.status()).toBe(200);
    const { bookingid: bookingId } = (await createResp.json()) as CreateBookingResponse;
    createdBookingIds.push(bookingId);

    expect((await bookingService.getBooking(bookingId)).response.status()).toBe(200);
    expect(
      (await bookingService.updateBooking(bookingId, uniqueBooking({ firstname: 'LifecyclePut', totalprice: 555 }))).response.status(),
    ).toBe(200);

    const { response: patchResp } = await bookingService.partialUpdateBooking(bookingId, {
      additionalneeds: 'Airport Shuttle',
    });
    expect(patchResp.status()).toBe(200);
    expect(((await patchResp.json()) as Booking).additionalneeds).toBe('Airport Shuttle');

    expect((await bookingService.deleteBooking(bookingId)).response.status()).toBe(201);
    expect((await bookingService.getBooking(bookingId)).response.status()).toBe(404);
  });

  test('RB-BOOK-007: XML content negotiation across POST, GET, PUT, PATCH @regression', async ({
    bookingService,
    createdBookingIds,
  }) => {
    const xmlHeaders = { 'Content-Type': 'text/xml', Accept: 'application/xml' };
    const { response: createResp } = await bookingService.createBooking(
      bookingToXml(uniqueBooking({ firstname: 'XmlUser' })),
      xmlHeaders,
    );
    expect(createResp.status()).toBe(200);
    expect((createResp.headers()['content-type'] || '').toLowerCase()).toContain('xml');
    const createText = await createResp.text();
    expect(createText).toContain('<firstname>XmlUser</firstname>');
    const match = createText.match(/<bookingid>(\d+)<\/bookingid>/);
    expect(match).not.toBeNull();
    const bookingId = Number(match![1]);
    createdBookingIds.push(bookingId);

    const { response: getResp } = await bookingService.getBooking(bookingId, { Accept: 'application/xml' });
    expect(getResp.status()).toBe(200);
    expect(await getResp.text()).toContain('<firstname>XmlUser</firstname>');

    const { response: putResp } = await bookingService.updateBooking(
      bookingId,
      bookingToXml(uniqueBooking({ firstname: 'XmlUpdated' })),
      xmlHeaders,
    );
    expect(putResp.status()).toBe(200);
    expect(await putResp.text()).toContain('<firstname>XmlUpdated</firstname>');

    const { response: patchResp } = await bookingService.partialUpdateBooking(
      bookingId,
      '<booking><firstname>XmlPatched</firstname></booking>',
      xmlHeaders,
    );
    expect(patchResp.status()).toBe(200);
    expect(await patchResp.text()).toContain('<firstname>XmlPatched</firstname>');
  });

  for (const profile of bookingProfiles) {
    test(`RB-DDT-001: Data-driven booking (${profile.profile}) @regression`, async ({
      bookingService,
      createTempBooking,
    }) => {
      const uniqueFirst = `${profile.firstname}-${uniqueSuffix()}`;
      const bookingId = await createTempBooking(
        uniqueBooking({
          firstname: uniqueFirst,
          lastname: profile.lastname,
          totalprice: profile.totalprice,
          depositpaid: profile.depositpaid,
          checkin: profile.checkin,
          checkout: profile.checkout,
          additionalneeds: profile.additionalneeds,
        }),
      );
      const { response } = await bookingService.getBooking(bookingId);
      expect(response.status()).toBe(200);
      const body = (await response.json()) as Booking;
      expect(body.firstname).toBe(uniqueFirst);
      expect(body.totalprice).toBe(profile.totalprice);
      expect(body.depositpaid).toBe(profile.depositpaid);
    });
  }

  test('RB-BOOK-008: Mixed JSON <-> XML content negotiation across POST, PUT, PATCH @regression', async ({
    bookingService,
    createdBookingIds,
  }) => {
    const { response: postResp } = await bookingService.createBooking(uniqueBooking({ firstname: 'MixedJsonToXml' }), {
      'Content-Type': 'application/json',
      Accept: 'application/xml',
    });
    expect(postResp.status()).toBe(200);
    expect((postResp.headers()['content-type'] || '').toLowerCase()).toContain('xml');
    const postText = await postResp.text();
    expect(postText).toContain('<firstname>MixedJsonToXml</firstname>');
    const bookingId = Number(postText.match(/<bookingid>(\d+)<\/bookingid>/)![1]);
    createdBookingIds.push(bookingId);

    const { response: putResp } = await bookingService.updateBooking(
      bookingId,
      bookingToXml(uniqueBooking({ firstname: 'MixedXmlToJson' })),
      { 'Content-Type': 'text/xml', Accept: 'application/json' },
    );
    expect(putResp.status()).toBe(200);
    expect((putResp.headers()['content-type'] || '').toLowerCase()).toContain('application/json');
    expect(((await putResp.json()) as Booking).firstname).toBe('MixedXmlToJson');

    const { response: patchResp } = await bookingService.partialUpdateBooking(
      bookingId,
      { firstname: 'MixedPatchXml' },
      { 'Content-Type': 'application/json', Accept: 'application/xml' },
    );
    expect(patchResp.status()).toBe(200);
    expect((patchResp.headers()['content-type'] || '').toLowerCase()).toContain('xml');
    expect(await patchResp.text()).toContain('<firstname>MixedPatchXml</firstname>');
  });

  test('RB-BOOK-009: Non-idempotent POST /booking duplicate payloads create distinct IDs @regression', async ({
    bookingService,
    createdBookingIds,
  }) => {
    const payload = uniqueBooking({ firstname: 'DuplicateCheck' });
    const { response: r1 } = await bookingService.createBooking(payload);
    const { response: r2 } = await bookingService.createBooking(payload);
    expect(r1.status()).toBe(200);
    expect(r2.status()).toBe(200);
    const id1 = ((await r1.json()) as CreateBookingResponse).bookingid;
    const id2 = ((await r2.json()) as CreateBookingResponse).bookingid;
    createdBookingIds.push(id1, id2);
    expect(id1).not.toBe(id2);
  });

  test('RB-CONTRACT-002: Response headers and error payload hygiene @regression', async ({
    bookingService,
    createTempBooking,
  }) => {
    const bookingId = await createTempBooking(uniqueBooking());
    const { response: okResp } = await bookingService.getBooking(bookingId);
    expect(okResp.status()).toBe(200);
    expect((okResp.headers()['content-type'] || '').toLowerCase()).toContain('application/json');
    expect(Number(okResp.headers()['content-length'] || '0')).toBeGreaterThan(0);

    const { response: errResp } = await bookingService.getBooking(999999999);
    expect(errResp.status()).toBe(404);
    const errText = (await errResp.text()).toLowerCase();
    expect(errText).not.toContain('traceback');
    expect(errText).not.toContain('exception');
  });

  test('RB-BOUND-003: Same-day and historical date bookings accepted @regression', async ({
    bookingService,
    createTempBooking,
  }) => {
    const sameDayId = await createTempBooking(uniqueBooking({ checkin: '2026-06-15', checkout: '2026-06-15' }));
    const { response: sameDayResp } = await bookingService.getBooking(sameDayId);
    expect(sameDayResp.status()).toBe(200);
    const sameDayBody = (await sameDayResp.json()) as Booking;
    expect(sameDayBody.bookingdates.checkin).toBe('2026-06-15');
    expect(sameDayBody.bookingdates.checkout).toBe('2026-06-15');

    const histId = await createTempBooking(uniqueBooking({ checkin: '2020-01-01', checkout: '2020-01-05' }));
    const { response: histResp } = await bookingService.getBooking(histId);
    expect(histResp.status()).toBe(200);
    expect(((await histResp.json()) as Booking).bookingdates.checkin).toBe('2020-01-01');
  });

  test('RB-BOUND-004: XML special character and entity escaping round-trip @regression', async ({
    bookingService,
    createdBookingIds,
  }) => {
    const specialFirst = "O'Connor & Sons <VIP>";
    const { response } = await bookingService.createBooking(
      bookingToXml(uniqueBooking({ firstname: specialFirst, additionalneeds: 'Salt & Pepper' })),
      { 'Content-Type': 'text/xml', Accept: 'application/json' },
    );
    expect(response.status()).toBe(200);
    const body = (await response.json()) as CreateBookingResponse;
    createdBookingIds.push(body.bookingid);
    expect(body.booking.firstname).toBe(specialFirst);
    expect(body.booking.additionalneeds).toBe('Salt & Pepper');
  });
});
