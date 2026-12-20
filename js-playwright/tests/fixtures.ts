import { test as base, expect } from '@playwright/test';
import { EnvConfig, loadConfig } from '../config/settings';
import { TokenManager } from '../src/auth/tokenManager';
import { ApiClient } from '../src/client/apiClient';
import { Booking } from '../src/models/booking';
import { AuthService } from '../src/services/authService';
import { BookingService } from '../src/services/bookingService';
import { PingService } from '../src/services/pingService';

type ApiFixtures = {
  envConfig: EnvConfig;
  tokenManager: TokenManager;
  apiClient: ApiClient;
  pingService: PingService;
  authService: AuthService;
  bookingService: BookingService;
  createdBookingIds: number[];
  createTempBooking: (payload: Booking) => Promise<number>;
};

export const test = base.extend<ApiFixtures>({
  envConfig: async ({}, use) => {
    await use(loadConfig());
  },

  tokenManager: async ({ envConfig }, use) => {
    await use(new TokenManager(envConfig.authUsername, envConfig.authPassword));
  },

  apiClient: async ({ request, envConfig, tokenManager }, use) => {
    const client = new ApiClient(
      request,
      envConfig.baseUrl,
      envConfig.timeoutMs,
      envConfig.logRequests,
      envConfig.authEnabled,
      tokenManager,
    );
    await use(client);
  },

  pingService: async ({ apiClient }, use) => {
    await use(new PingService(apiClient));
  },

  authService: async ({ apiClient }, use) => {
    await use(new AuthService(apiClient));
  },

  bookingService: async ({ apiClient }, use) => {
    await use(new BookingService(apiClient));
  },

  createdBookingIds: async ({ bookingService }, use) => {
    const ids: number[] = [];
    await use(ids);
    for (const id of ids) {
      try {
        await bookingService.deleteBooking(id);
      } catch {
        // Ignore cleanup errors for already-deleted IDs
      }
    }
  },

  createTempBooking: async ({ bookingService, createdBookingIds }, use) => {
    const fn = async (payload: Booking): Promise<number> => {
      const { response } = await bookingService.createBooking(payload);
      expect(response.status(), `Setup POST /booking failed: ${await response.text()}`).toBe(200);
      const body = (await response.json()) as { bookingid: number };
      createdBookingIds.push(body.bookingid);
      return body.bookingid;
    };
    await use(fn);
  },
});

export { expect };
