import { request } from '@playwright/test';
import { loadConfig } from '../config/settings';
import { startMockServer } from './mockServer';

export default async function globalSetup(): Promise<() => Promise<void>> {
  const cfg = loadConfig();
  let closeMock: (() => Promise<void>) | undefined;

  if (cfg.env === 'mock') {
    const port = Number(new URL(cfg.baseUrl).port || 18080);
    const { server, baseUrl } = await startMockServer(port);
    process.env.BASE_URL = baseUrl;
    closeMock = () =>
      new Promise<void>((resolve) => {
        server.close(() => resolve());
      });
  }

  // Pre-suite health gate (GET /ping -> 201)
  const ctx = await request.newContext({ baseURL: process.env.BASE_URL || cfg.baseUrl });
  const pingResp = await ctx.get('/ping');
  if (pingResp.status() !== 201) {
    await ctx.dispose();
    if (closeMock) await closeMock();
    throw new Error(`Pre-suite GET /ping failed with ${pingResp.status()}: ${await pingResp.text()}`);
  }
  await ctx.dispose();

  return async () => {
    if (closeMock) {
      await closeMock();
    }
  };
}
