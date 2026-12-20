import { APIRequestContext } from '@playwright/test';

export class TokenManager {
  private cachedToken: string | null = null;
  private pendingFetch: Promise<string> | null = null;

  constructor(
    private readonly username: string = 'admin',
    private readonly password: string = 'password123',
  ) {}

  async getToken(request: APIRequestContext, baseUrl: string): Promise<string> {
    if (this.cachedToken) {
      return this.cachedToken;
    }
    if (!this.pendingFetch) {
      this.pendingFetch = this.createFreshToken(request, baseUrl).finally(() => {
        this.pendingFetch = null;
      });
    }
    this.cachedToken = await this.pendingFetch;
    return this.cachedToken;
  }

  async createFreshToken(request: APIRequestContext, baseUrl: string): Promise<string> {
    const resp = await request.post(`${baseUrl.replace(/\/+$/, '')}/auth`, {
      headers: {
        'Content-Type': 'application/json',
        Accept: 'application/json',
      },
      data: {
        username: this.username,
        password: this.password,
      },
    });
    if (!resp.ok()) {
      throw new Error(`POST /auth failed with ${resp.status()}: ${await resp.text()}`);
    }
    const body = (await resp.json()) as { token?: string };
    if (!body.token) {
      throw new Error(`POST /auth did not return a token: ${JSON.stringify(body)}`);
    }
    return body.token;
  }

  basicAuthHeader(): string {
    const encoded = Buffer.from(`${this.username}:${this.password}`, 'utf-8').toString('base64');
    return `Basic ${encoded}`;
  }

  invalidate(): void {
    this.cachedToken = null;
  }
}
