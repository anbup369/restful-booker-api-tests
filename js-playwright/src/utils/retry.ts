import { TimedApiResponse } from '../client/apiClient';

export async function executeWithRetry(
  action: () => Promise<TimedApiResponse>,
  maxAttempts = 3,
  initialDelayMs = 100,
): Promise<TimedApiResponse> {
  let lastResult: TimedApiResponse | undefined;
  for (let attempt = 1; attempt <= maxAttempts; attempt++) {
    lastResult = await action();
    if (lastResult.response.status() < 500 || attempt === maxAttempts) {
      return lastResult;
    }
    await new Promise((resolve) => setTimeout(resolve, initialDelayMs * attempt));
  }
  return lastResult!;
}
