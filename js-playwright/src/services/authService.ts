import { ApiClient, TimedApiResponse } from '../client/apiClient';

export class AuthService {
  constructor(private readonly client: ApiClient) {}

  createToken(payload: unknown, headers?: Record<string, string>): Promise<TimedApiResponse> {
    return this.client.post('/auth', { data: payload, headers, includeAuth: false });
  }
}
