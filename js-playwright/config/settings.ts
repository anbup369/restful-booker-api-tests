export type EnvName = 'qa' | 'dev' | 'mock';

export interface EnvConfig {
  env: EnvName;
  baseUrl: string;
  timeoutMs: number;
  logRequests: boolean;
  authEnabled: boolean;
  authUsername: string;
  authPassword: string;
  slaMaxMs: number;
}

const ENV_DEFAULTS: Record<EnvName, EnvConfig> = {
  qa: {
    env: 'qa',
    baseUrl: 'https://restful-booker.herokuapp.com',
    timeoutMs: 15000,
    logRequests: false,
    authEnabled: true,
    authUsername: 'admin',
    authPassword: 'password123',
    slaMaxMs: 5000,
  },
  dev: {
    env: 'dev',
    baseUrl: 'http://localhost:3001',
    timeoutMs: 10000,
    logRequests: true,
    authEnabled: true,
    authUsername: 'admin',
    authPassword: 'password123',
    slaMaxMs: 2000,
  },
  mock: {
    env: 'mock',
    baseUrl: 'http://127.0.0.1:18080',
    timeoutMs: 5000,
    logRequests: false,
    authEnabled: true,
    authUsername: 'admin',
    authPassword: 'password123',
    slaMaxMs: 2000,
  },
};

export function loadConfig(envOverride?: string): EnvConfig {
  const selected = (envOverride || process.env.TEST_ENV || 'qa').trim().toLowerCase() as EnvName;
  const base = ENV_DEFAULTS[selected];
  if (!base) {
    throw new Error(`Unsupported TEST_ENV '${selected}'. Choose from: ${Object.keys(ENV_DEFAULTS).join(', ')}`);
  }

  return {
    env: selected,
    baseUrl: (process.env.BASE_URL || base.baseUrl).replace(/\/+$/, ''),
    timeoutMs: Number(process.env.REQUEST_TIMEOUT_MS || base.timeoutMs),
    logRequests: (process.env.LOG_REQUESTS ?? String(base.logRequests)).toLowerCase() === 'true',
    authEnabled: (process.env.AUTH_ENABLED ?? String(base.authEnabled)).toLowerCase() === 'true',
    authUsername: process.env.AUTH_USERNAME || base.authUsername,
    authPassword: process.env.AUTH_PASSWORD || base.authPassword,
    slaMaxMs: Number(process.env.SLA_MAX_MS || base.slaMaxMs),
  };
}
