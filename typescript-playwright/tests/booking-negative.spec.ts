import { Booking, CreateBookingResponse } from '../src/models/booking';
import { uniqueBooking } from '../src/utils/testDataFactory';
import { expect, test } from './fixtures';

function payloadWithout(key: string): Record<string, unknown> {
  const b = uniqueBooking() as unknown as Record<string, unknown>;
  delete b[key];
  return b;
}

function payloadWith(key: string, value: unknown): Record<string, unknown> {
  const b = uniqueBooking() as unknown as Record<string, unknown>;
  b[key] = value;
  return b;
}

test.describe('Booking Negative & Boundary API', () => {
  test('RB-AUTH-004: Conflicting auth headers precedence on PUT/DELETE @negative @regression', async ({
    request,
    envConfig,
    tokenManager,
    bookingService,
    createTempBooking,
  }) => {
    const bookingId = await createTempBooking(uniqueBooking());
    const validToken = await tokenManager.getToken(request, envConfig.baseUrl);

    const badCookieGoodBasic = {
      Cookie: 'token=invalid-token-999',
      Authorization: tokenManager.basicAuthHeader(),
    };
    expect(
      (await bookingService.updateBooking(bookingId, uniqueBooking(), badCookieGoodBasic, false)).response.status(),
    ).toBe(403);
    expect((await bookingService.deleteBooking(bookingId, badCookieGoodBasic, false)).response.status()).toBe(403);

    const goodCookieBadBasic = {
      Cookie: `token=${validToken}`,
      Authorization: 'Basic aW52YWxpZDppbnZhbGlk',
    };
    expect(
      (
        await bookingService.updateBooking(
          bookingId,
          uniqueBooking({ firstname: 'ConflictOk' }),
          goodCookieBadBasic,
          false,
        )
      ).response.status(),
    ).toBe(200);
  });

  const unauthScenarios: Array<{ scenario: string; headers: Record<string, string> }> = [
    { scenario: 'no-auth', headers: {} },
    { scenario: 'invalid-cookie', headers: { Cookie: 'token=invalid123' } },
    { scenario: 'empty-cookie', headers: { Cookie: 'token=' } },
    { scenario: 'bearer-token', headers: { Authorization: 'Bearer some-jwt-token' } },
  ];

  for (const tc of unauthScenarios) {
    test(`RB-NEG-001: Unauthorized write (${tc.scenario}) rejected with 403 @negative @regression`, async ({
      bookingService,
      createTempBooking,
    }) => {
      const bookingId = await createTempBooking(uniqueBooking());
      expect(
        (await bookingService.updateBooking(bookingId, uniqueBooking(), tc.headers, false)).response.status(),
      ).toBe(403);
      expect(
        (await bookingService.partialUpdateBooking(bookingId, { firstname: 'Unauth' }, tc.headers, false)).response.status(),
      ).toBe(403);
      expect((await bookingService.deleteBooking(bookingId, tc.headers, false)).response.status()).toBe(403);
    });
  }

  const invalidPostCases: Array<{ scenario: string; payload: Record<string, unknown> }> = [
    { scenario: 'missing-firstname', payload: payloadWithout('firstname') },
    { scenario: 'missing-lastname', payload: payloadWithout('lastname') },
    { scenario: 'missing-totalprice', payload: payloadWithout('totalprice') },
    { scenario: 'missing-depositpaid', payload: payloadWithout('depositpaid') },
    { scenario: 'missing-bookingdates', payload: payloadWithout('bookingdates') },
    { scenario: 'null-firstname', payload: payloadWith('firstname', null) },
    { scenario: 'invalid-totalprice-string', payload: payloadWith('totalprice', 'abc') },
    { scenario: 'negative-totalprice', payload: payloadWith('totalprice', -50) },
    { scenario: 'invalid-depositpaid-string', payload: payloadWith('depositpaid', 'yes') },
    {
      scenario: 'invalid-date-format',
      payload: payloadWith('bookingdates', { checkin: '01-01-2026', checkout: '2026-06-05' }),
    },
    {
      scenario: 'checkout-before-checkin',
      payload: payloadWith('bookingdates', { checkin: '2026-06-10', checkout: '2026-06-01' }),
    },
  ];

  for (const tc of invalidPostCases) {
    test(`RB-NEG-002: Invalid POST /booking (${tc.scenario}) returns 400 @negative @regression`, async ({
      bookingService,
    }) => {
      const { response } = await bookingService.createBooking(tc.payload);
      expect(response.status(), `[${tc.scenario}]`).toBe(400);
    });
  }

  test('RB-NEG-002: Extra unknown field handled safely (200 or 400, never 500) @negative @regression', async ({
    bookingService,
    createdBookingIds,
  }) => {
    const { response } = await bookingService.createBooking(payloadWith('unexpected_extra_field', 'extra-value'));
    expect([200, 400]).toContain(response.status());
    if (response.status() === 200) {
      createdBookingIds.push(((await response.json()) as CreateBookingResponse).bookingid);
    }
  });

  const invalidPutCases: Array<{ scenario: string; payload: Record<string, unknown> }> = [
    { scenario: 'put-null-firstname', payload: payloadWith('firstname', null) },
    {
      scenario: 'put-invalid-date',
      payload: payloadWith('bookingdates', { checkin: 'not-a-date', checkout: '2026-06-05' }),
    },
  ];

  for (const tc of invalidPutCases) {
    test(`RB-NEG-002: Invalid PUT /booking/{id} (${tc.scenario}) returns 400 @negative @regression`, async ({
      bookingService,
      createTempBooking,
    }) => {
      const bookingId = await createTempBooking(uniqueBooking());
      const { response } = await bookingService.updateBooking(bookingId, tc.payload);
      expect(response.status(), `[${tc.scenario}]`).toBe(400);
    });
  }

  test('RB-NEG-003: Optional additionalneeds omitted or empty succeeds with 200 @regression', async ({
    bookingService,
    createdBookingIds,
  }) => {
    const omitted = uniqueBooking();
    delete omitted.additionalneeds;
    const { response: r1 } = await bookingService.createBooking(omitted);
    expect(r1.status()).toBe(200);
    createdBookingIds.push(((await r1.json()) as CreateBookingResponse).bookingid);

    const { response: r2 } = await bookingService.createBooking(uniqueBooking({ additionalneeds: '' }));
    expect(r2.status()).toBe(200);
    createdBookingIds.push(((await r2.json()) as CreateBookingResponse).bookingid);
  });

  test('RB-NEG-004: Malformed JSON returns 400 Bad Request @negative @regression', async ({ bookingService }) => {
    const { response } = await bookingService.createBooking('{invalid-json', { 'Content-Type': 'application/json' });
    expect(response.status()).toBe(400);
  });

  test('RB-NEG-004: Malformed XML returns 400 Bad Request @negative @regression', async ({ bookingService }) => {
    const { response } = await bookingService.createBooking('<booking><firstname>Broken', {
      'Content-Type': 'application/xml',
    });
    expect(response.status()).toBe(400);
  });

  test('RB-NEG-004: Empty {} PATCH returns 400 Bad Request @negative @regression', async ({
    bookingService,
    createTempBooking,
  }) => {
    const bookingId = await createTempBooking(uniqueBooking());
    const { response } = await bookingService.partialUpdateBooking(bookingId, {});
    expect(response.status()).toBe(400);
  });

  test('RB-NEG-004: Unsupported Accept: text/plain returns 406 Not Acceptable @negative @regression', async ({
    bookingService,
    createTempBooking,
  }) => {
    const bookingId = await createTempBooking(uniqueBooking());
    const { response } = await bookingService.getBooking(bookingId, { Accept: 'text/plain' });
    expect(response.status()).toBe(406);
  });

  test('RB-NEG-004: Unsupported Content-Type: text/plain returns 415 Unsupported Media Type @negative @regression', async ({
    bookingService,
  }) => {
    const { response } = await bookingService.createBooking('firstname=Jim', { 'Content-Type': 'text/plain' });
    expect(response.status()).toBe(415);
  });

  test('RB-NEG-005: Non-existent, zero, negative, invalid IDs and double-delete return 404 @negative @regression', async ({
    bookingService,
    createTempBooking,
  }) => {
    for (const badId of [999999999, 0, -1, 'abc']) {
      expect((await bookingService.getBooking(badId)).response.status()).toBe(404);
    }
    const bookingId = await createTempBooking(uniqueBooking());
    expect((await bookingService.deleteBooking(bookingId)).response.status()).toBe(201);
    expect((await bookingService.deleteBooking(bookingId)).response.status()).toBe(404);
  });

  for (const method of ['PUT', 'PATCH', 'DELETE'] as const) {
    test(`RB-NEG-005: ${method} on non-existent booking ID returns 404 @negative @regression`, async ({
      bookingService,
    }) => {
      const { response } =
        method === 'PUT'
          ? await bookingService.updateBooking(999999999, uniqueBooking())
          : method === 'PATCH'
            ? await bookingService.partialUpdateBooking(999999999, { firstname: 'Ghost' })
            : await bookingService.deleteBooking(999999999);
      expect(response.status()).toBe(404);
    });
  }

  test('RB-NEG-006: Partial payload rejected on PUT /booking/{id} with 400 @negative @regression', async ({
    bookingService,
    createTempBooking,
  }) => {
    const bookingId = await createTempBooking(uniqueBooking());
    const { response } = await bookingService.updateBooking(bookingId, { firstname: 'OnlyFirst' });
    expect(response.status()).toBe(400);
  });

  test('RB-BOUND-001: Empty and whitespace-only strings rejected on POST with 400 @negative @regression', async ({
    bookingService,
  }) => {
    expect((await bookingService.createBooking(uniqueBooking({ firstname: '' }))).response.status()).toBe(400);
    expect((await bookingService.createBooking(uniqueBooking({ firstname: '   ' }))).response.status()).toBe(400);
    expect((await bookingService.createBooking(uniqueBooking({ lastname: '' }))).response.status()).toBe(400);
  });

  test('RB-BOUND-001: Empty strings rejected on PUT with 400 @negative @regression', async ({
    bookingService,
    createTempBooking,
  }) => {
    const bookingId = await createTempBooking(uniqueBooking());
    expect((await bookingService.updateBooking(bookingId, uniqueBooking({ firstname: '' }))).response.status()).toBe(400);
  });

  test('RB-BOUND-002: Zero totalprice accepted; decimal totalprice rejected or preserved @regression', async ({
    bookingService,
    createdBookingIds,
  }) => {
    const { response: zeroResp } = await bookingService.createBooking(uniqueBooking({ totalprice: 0 }));
    expect(zeroResp.status()).toBe(200);
    const zeroBody = (await zeroResp.json()) as CreateBookingResponse;
    createdBookingIds.push(zeroBody.bookingid);
    expect(zeroBody.booking.totalprice).toBe(0);

    const decPayload = uniqueBooking({ totalprice: 123.45 });
    const { response: decResp } = await bookingService.createBooking(decPayload);
    expect([200, 400]).toContain(decResp.status());
    if (decResp.status() === 200) {
      const decBody = (await decResp.json()) as CreateBookingResponse;
      createdBookingIds.push(decBody.bookingid);
      expect((decBody.booking as Booking).totalprice).toBe(123.45);
    }
  });
});
