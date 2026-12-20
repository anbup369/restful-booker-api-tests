import { APIRequestContext, APIResponse, test } from '@playwright/test';
import { randomUUID } from 'node:crypto';
import { TokenManager } from '../auth/tokenManager';

const REDACTED_HEADERS = new Set(['authorization', 'cookie']);

function redactHeaders(headers: Record<string, string>): Record<string, string> {
  const out: Record<string, string> = {};
  for (const [k, v] of Object.entries(headers)) {
    out[k] = REDACTED_HEADERS.has(k.toLowerCase()) ? '[REDACTED]' : v;
  }
  return out;
}

function redactBody(body: unknown): string {
  if (body === undefined || body === null) return '<none>';
  if (typeof body === 'string') return body;
  const clone = JSON.parse(JSON.stringify(body)) as Record<string, unknown>;
  if (clone && typeof clone === 'object') {
    for (const secretKey of ['password', 'token']) {
      if (secretKey in clone) clone[secretKey] = '[REDACTED]';
    }
  }
  return JSON.stringify(clone, null, 2);
}

export interface RequestOptions {
  params?: Record<string, string | number | boolean>;
  headers?: Record<string, string>;
  data?: unknown;
  includeAuth?: boolean;
}

export interface TimedApiResponse {
  response: APIResponse;
  elapsedMs: number;
}

export class ApiClient {
  private readonly defaultHeaders: Record<string, string> = {
    'Content-Type': 'application/json',
    Accept: 'application/json',
  };

  constructor(
    private readonly requestContext: APIRequestContext,
    private readonly baseUrl: string,
    private readonly timeoutMs: number,
    private readonly logRequests: boolean,
    private readonly authEnabled: boolean,
    private readonly tokenManager: TokenManager,
  ) {}

  async send(method: string, endpoint: string, options: RequestOptions = {}): Promise<TimedApiResponse> {
    const url = `${this.baseUrl.replace(/\/+$/, '')}/${endpoint.replace(/^\/+/, '')}`;
    const headers: Record<string, string> = {
      ...this.defaultHeaders,
      ...(options.headers || {}),
    };
    if (!headers['X-Correlation-ID']) {
      headers['X-Correlation-ID'] = randomUUID();
    }

    const hasExplicitAuth = Object.keys(headers).some((k) => REDACTED_HEADERS.has(k.toLowerCase()));
    const includeAuth = options.includeAuth ?? false;
    if (this.authEnabled && includeAuth && !hasExplicitAuth) {
      const token = await this.tokenManager.getToken(this.requestContext, this.baseUrl);
      headers.Cookie = `token=${token}`;
    }

    if (this.logRequests) {
      console.log(`-> ${method.toUpperCase()} ${url} | correlation=${headers['X-Correlation-ID']}`);
    }

    const start = performance.now();
    const response = await this.requestContext.fetch(url, {
      method: method.toUpperCase(),
      headers,
      params: options.params,
      data: options.data,
      timeout: this.timeoutMs,
    });
    const elapsedMs = Math.round(performance.now() - start);

    if (this.logRequests) {
      console.log(`<- ${method.toUpperCase()} ${url} | status=${response.status()} | elapsed=${elapsedMs}ms`);
    }

    await this.attachToReport(method.toUpperCase(), url, headers, options.data, response);
    return { response, elapsedMs };
  }

  private async attachToReport(
    method: string,
    url: string,
    reqHeaders: Record<string, string>,
    reqBody: unknown,
    response: APIResponse,
  ): Promise<void> {
    try {
      const info = test.info();
      const reqText = `${method} ${url}\nHeaders: ${JSON.stringify(redactHeaders(reqHeaders), null, 2)}\nBody:\n${redactBody(reqBody)}`;
      await info.attach(`Request: ${method} ${url}`, {
        body: reqText,
        contentType: 'text/plain',
      });
      const respBody = await response.text().catch(() => '<unreadable>');
      const respText = `Status: ${response.status()}\nHeaders: ${JSON.stringify(response.headers(), null, 2)}\nBody:\n${respBody}`;
      await info.attach(`Response: ${response.status()}`, {
        body: respText,
        contentType: 'text/plain',
      });
    } catch {
      // Ignore outside active test context (e.g., beforeAll health check)
    }
  }

  get(endpoint: string, options: RequestOptions = {}): Promise<TimedApiResponse> {
    return this.send('GET', endpoint, { includeAuth: false, ...options });
  }

  post(endpoint: string, options: RequestOptions = {}): Promise<TimedApiResponse> {
    return this.send('POST', endpoint, { includeAuth: false, ...options });
  }

  put(endpoint: string, options: RequestOptions = {}): Promise<TimedApiResponse> {
    return this.send('PUT', endpoint, { includeAuth: true, ...options });
  }

  patch(endpoint: string, options: RequestOptions = {}): Promise<TimedApiResponse> {
    return this.send('PATCH', endpoint, { includeAuth: true, ...options });
  }

  delete(endpoint: string, options: RequestOptions = {}): Promise<TimedApiResponse> {
    return this.send('DELETE', endpoint, { includeAuth: true, ...options });
  }
}
