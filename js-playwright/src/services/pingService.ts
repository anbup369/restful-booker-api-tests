import { ApiClient, TimedApiResponse } from '../client/apiClient';

export class PingService {
  constructor(private readonly client: ApiClient) {}

  healthCheck(): Promise<TimedApiResponse> {
    return this.client.get('/ping');
  }

  unsupportedPost(): Promise<TimedApiResponse> {
    return this.client.post('/ping', { data: {} });
  }
}
