import { AuthResponse } from '../src/models/booking';
import { validateAgainstSchema } from '../src/utils/schemaValidator';
import { uniqueBooking } from '../src/utils/testDataFactory';
import { expect, test } from './fixtures';

test.describe('Auth API', () => {
  test('RB-AUTH-001 & RB-CONTRACT-001: Valid credentials return 200 and match auth_schema.json @smoke @regression', async ({
    authService,
    envConfig,
  }) => {
    const { response } = await authService.createToken({
      username: envConfig.authUsername,
      password: envConfig.authPassword,
    });
    expect(response.status()).toBe(200);
    const body = (await response.json()) as AuthResponse;
    validateAgainstSchema(body, 'schemas/auth_schema.json');
    expect(body.token.trim().length).toBeGreaterThan(0);
  });

  const negativeCases: Array<{
    scenario: string;
    headers?: Record<string, string>;
    payload: unknown;
    expectedStatuses: number[];
  }> = [
    { scenario: 'wrong-password', payload: { username: 'admin', password: 'wrong' }, expectedStatuses: [401, 400] },
    { scenario: 'wrong-username', payload: { username: 'invalid', password: 'password123' }, expectedStatuses: [401, 400] },
    { scenario: 'missing-username', payload: { password: 'password123' }, expectedStatuses: [400, 401] },
    { scenario: 'missing-password', payload: { username: 'admin' }, expectedStatuses: [400, 401] },
    { scenario: 'empty-body', payload: {}, expectedStatuses: [400, 401] },
    {
      scenario: 'malformed-json',
      headers: { 'Content-Type': 'application/json' },
      payload: '{bad-json',
      expectedStatuses: [400],
    },
    {
      scenario: 'unsupported-content-type',
      headers: { 'Content-Type': 'text/plain' },
      payload: 'username=admin&password=password123',
      expectedStatuses: [415],
    },
  ];

  for (const tc of negativeCases) {
    test(`RB-AUTH-002: Negative auth (${tc.scenario}) rejected without token @negative @regression`, async ({
      authService,
    }) => {
      const { response } = await authService.createToken(tc.payload, tc.headers);
      expect(tc.expectedStatuses, `[${tc.scenario}] got ${response.status()}`).toContain(response.status());
      const ctype = response.headers()['content-type'] || '';
      if (ctype.includes('application/json')) {
        const body = (await response.json()) as Record<string, unknown>;
        expect(body).not.toHaveProperty('token');
      }
    });
  }

  test('RB-AUTH-003: Token reuse across PUT/PATCH/DELETE and multi-token generation @regression', async ({
    request,
    envConfig,
    tokenManager,
    bookingService,
    createTempBooking,
  }) => {
    const token1 = await tokenManager.createFreshToken(request, envConfig.baseUrl);
    const token2 = await tokenManager.createFreshToken(request, envConfig.baseUrl);
    expect(token1.length).toBeGreaterThan(0);
    expect(token2.length).toBeGreaterThan(0);

    const bookingId = await createTempBooking(uniqueBooking());
    const headers = { Cookie: `token=${token1}` };

    const { response: putResp } = await bookingService.updateBooking(
      bookingId,
      uniqueBooking({ firstname: 'PutReuse' }),
      headers,
    );
    expect(putResp.status()).toBe(200);

    const { response: patchResp } = await bookingService.partialUpdateBooking(
      bookingId,
      { firstname: 'PatchReuse' },
      headers,
    );
    expect(patchResp.status()).toBe(200);

    const { response: delResp } = await bookingService.deleteBooking(bookingId, headers);
    expect(delResp.status()).toBe(201);
  });
});
