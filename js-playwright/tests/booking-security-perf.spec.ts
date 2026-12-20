import { Booking, BookingId, CreateBookingResponse } from '../src/models/booking';
import { executeWithRetry } from '../src/utils/retry';
import { uniqueBooking } from '../src/utils/testDataFactory';
import { expect, test } from './fixtures';

test.describe('Booking Security, Concurrency & SLA API', () => {
  const injectionCases: Array<{ target: string; payloadOrParams: Record<string, unknown> }> = [
    { target: 'auth-sqli', payloadOrParams: { username: "admin' OR '1'='1", password: 'x' } },
    { target: 'auth-nosqli', payloadOrParams: { username: { $ne: null }, password: { $ne: null } } },
    { target: 'search-sqli', payloadOrParams: { firstname: "Jim' OR '1'='1" } },
    {
      target: 'create-sqli',
      payloadOrParams: uniqueBooking({ firstname: "Jim'; DROP TABLE bookings;--" }) as unknown as Record<string, unknown>,
    },
  ];

  for (const tc of injectionCases) {
    test(`RB-SEC-001: SQL/NoSQL injection (${tc.target}) handled safely without 5xx @security @regression`, async ({
      authService,
      bookingService,
      createdBookingIds,
    }) => {
      if (tc.target.startsWith('auth-')) {
        const { response } = await authService.createToken(tc.payloadOrParams);
        expect([400, 401]).toContain(response.status());
        if ((response.headers()['content-type'] || '').includes('application/json')) {
          expect(await response.json()).not.toHaveProperty('token');
        }
      } else if (tc.target === 'search-sqli') {
        const { response } = await bookingService.listBookingIds(tc.payloadOrParams as Record<string, string>);
        expect([200, 400]).toContain(response.status());
      } else {
        const { response } = await bookingService.createBooking(tc.payloadOrParams);
        expect([200, 400]).toContain(response.status());
        if (response.status() === 200) {
          createdBookingIds.push(((await response.json()) as CreateBookingResponse).bookingid);
        }
      }
    });
  }

  test('RB-SEC-002: XSS payload handled safely as JSON without HTML execution @security @regression', async ({
    bookingService,
    createTempBooking,
  }) => {
    const xss = '<script>alert(1)</script>';
    const bookingId = await createTempBooking(uniqueBooking({ firstname: xss }));
    const { response } = await bookingService.getBooking(bookingId);
    expect(response.status()).toBe(200);
    expect((response.headers()['content-type'] || '').toLowerCase()).toContain('application/json');
    expect(((await response.json()) as Booking).firstname).toBe(xss);
  });

  test('RB-SEC-003: Unauthenticated writes rejected; Basic auth allowed on PATCH/DELETE @security @regression', async ({
    bookingService,
    tokenManager,
    createTempBooking,
  }) => {
    const bookingId = await createTempBooking(uniqueBooking());
    expect(
      (await bookingService.partialUpdateBooking(bookingId, { firstname: 'NoAuth' }, undefined, false)).response.status(),
    ).toBe(403);
    expect((await bookingService.deleteBooking(bookingId, undefined, false)).response.status()).toBe(403);

    const basicHeaders = { Authorization: tokenManager.basicAuthHeader() };
    expect(
      (
        await bookingService.partialUpdateBooking(bookingId, { firstname: 'BasicPatch' }, basicHeaders, false)
      ).response.status(),
    ).toBe(200);
    expect((await bookingService.deleteBooking(bookingId, basicHeaders, false)).response.status()).toBe(201);
  });

  test('RB-SEC-003: Oversized payload (10KB+) handled safely without 5xx @security @regression', async ({
    bookingService,
    createdBookingIds,
  }) => {
    const largeNeeds = 'A'.repeat(10240);
    const { response } = await bookingService.createBooking(uniqueBooking({ additionalneeds: largeNeeds }));
    expect(response.status()).toBeLessThan(500);
    expect([200, 400, 413]).toContain(response.status());
    if (response.status() === 200) {
      createdBookingIds.push(((await response.json()) as CreateBookingResponse).bookingid);
    }
  });

  test('RB-SEC-004: No Set-Cookie or credential leakage on GET /booking/{id} @security @regression', async ({
    bookingService,
    createTempBooking,
  }) => {
    const bookingId = await createTempBooking(uniqueBooking());
    const { response } = await bookingService.getBooking(bookingId);
    expect(response.status()).toBe(200);
    expect(response.headers()['set-cookie']).toBeUndefined();
    const bodyLower = (await response.text()).toLowerCase();
    expect(bodyLower).not.toContain('password');
    expect(bodyLower).not.toContain('"token"');
  });

  test('RB-SEC-005: Auth response is not marked publicly cacheable @security @regression', async ({
    authService,
    envConfig,
  }) => {
    const { response } = await authService.createToken({
      username: envConfig.authUsername,
      password: envConfig.authPassword,
    });
    expect(response.status()).toBe(200);
    expect((response.headers()['cache-control'] || '').toLowerCase()).not.toContain('public');
  });

  test('RB-SEC-006: Sequential POST /booking calls do not issue predictable +1 IDs @security @regression', async ({
    createTempBooking,
  }) => {
    const id1 = await createTempBooking(uniqueBooking());
    const id2 = await createTempBooking(uniqueBooking());
    const id3 = await createTempBooking(uniqueBooking());
    expect(id2 === id1 + 1 && id3 === id2 + 1).toBe(false);
  });

  test('RB-I18N-001: Unicode, accented characters, and emojis round-trip accurately @regression', async ({
    bookingService,
    createTempBooking,
  }) => {
    const bookingId = await createTempBooking(
      uniqueBooking({ firstname: 'José-日本語', lastname: 'Müller-🎉', additionalneeds: 'Café ☕' }),
    );
    const { response } = await bookingService.getBooking(bookingId);
    expect(response.status()).toBe(200);
    const body = (await response.json()) as Booking;
    expect(body.firstname).toBe('José-日本語');
    expect(body.lastname).toBe('Müller-🎉');
    expect(body.additionalneeds).toBe('Café ☕');
  });

  test('RB-I18N-002: URL-reserved characters and extreme date/price boundaries @regression', async ({
    bookingService,
    createTempBooking,
  }) => {
    const bookingId = await createTempBooking(
      uniqueBooking({
        firstname: 'A&B=C?D#E',
        lastname: 'Smith/Jr',
        totalprice: 999999,
        checkin: '2026-01-01',
        checkout: '2099-12-31',
        additionalneeds: 'Special?Chars&More',
      }),
    );
    const { response } = await bookingService.listBookingIds({ firstname: 'A&B=C?D#E' });
    expect(response.status()).toBe(200);
    const ids = ((await response.json()) as BookingId[]).map((i) => i.bookingid);
    expect(ids).toContain(bookingId);
  });

  test('RB-CONC-001: Parallel booking creation yields unique IDs without 5xx @performance @regression', async ({
    bookingService,
    createdBookingIds,
  }) => {
    const results = await Promise.all(
      Array.from({ length: 5 }, () => bookingService.createBooking(uniqueBooking())),
    );
    const ids: number[] = [];
    for (const { response } of results) {
      expect(response.status()).toBe(200);
      ids.push(((await response.json()) as CreateBookingResponse).bookingid);
    }
    createdBookingIds.push(...ids);
    expect(new Set(ids).size).toBe(5);
  });

  test('RB-CONC-002: Concurrent PUT and DELETE on same booking never returns 5xx @performance @regression', async ({
    bookingService,
    createTempBooking,
  }) => {
    const bookingId = await createTempBooking(uniqueBooking());
    const [putRes, delRes] = await Promise.all([
      bookingService.updateBooking(bookingId, uniqueBooking({ firstname: 'RacePut' })),
      bookingService.deleteBooking(bookingId),
    ]);
    const putStatus = putRes.response.status();
    const delStatus = delRes.response.status();
    expect(putStatus).toBeLessThan(500);
    expect(delStatus).toBeLessThan(500);
    expect([200, 404]).toContain(putStatus);
    expect([201, 404]).toContain(delStatus);
  });

  test('RB-RES-001: executeWithRetry recovers from transient 503 responses @mock @regression', async ({
    apiClient,
    envConfig,
  }) => {
    test.skip(envConfig.env !== 'mock', 'Fault-injection endpoint /__mock/flaky is only available in mock env');
    const { response } = await executeWithRetry(
      () => apiClient.get('/__mock/flaky', { params: { key: 'rb-res-001', failures: 2 } }),
      3,
      50,
    );
    expect(response.status()).toBe(200);
    expect(await response.json()).toEqual({ status: 'ok' });
  });

  test('RB-PERF-001: Response time SLA checks across /ping, /auth, /booking @performance @regression', async ({
    pingService,
    authService,
    bookingService,
    envConfig,
  }) => {
    const pingRes = await pingService.healthCheck();
    expect(pingRes.response.status()).toBe(201);
    expect(pingRes.elapsedMs).toBeLessThanOrEqual(envConfig.slaMaxMs);

    const authRes = await authService.createToken({
      username: envConfig.authUsername,
      password: envConfig.authPassword,
    });
    expect(authRes.response.status()).toBe(200);
    expect(authRes.elapsedMs).toBeLessThanOrEqual(envConfig.slaMaxMs);

    const listRes = await bookingService.listBookingIds();
    expect(listRes.response.status()).toBe(200);
    expect(listRes.elapsedMs).toBeLessThanOrEqual(envConfig.slaMaxMs);
  });
});
