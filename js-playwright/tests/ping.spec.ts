import { expect, test } from './fixtures';

test.describe('Ping API', () => {
  test('RB-PING-001: GET /ping returns 201 Created @smoke @regression', async ({ pingService }) => {
    const { response } = await pingService.healthCheck();
    expect(response.status()).toBe(201);
    expect(await response.text()).toContain('Created');
  });

  test('RB-PING-002: Unsupported HTTP method POST /ping returns 405 @negative @regression', async ({ pingService }) => {
    const { response } = await pingService.unsupportedPost();
    expect(response.status()).toBe(405);
  });
});
