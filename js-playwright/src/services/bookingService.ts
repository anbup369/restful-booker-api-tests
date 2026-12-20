import { ApiClient, TimedApiResponse } from '../client/apiClient';

export class BookingService {
  constructor(private readonly client: ApiClient) {}

  listBookingIds(
    params?: Record<string, string | number | boolean>,
    headers?: Record<string, string>,
  ): Promise<TimedApiResponse> {
    return this.client.get('/booking', { params, headers, includeAuth: false });
  }

  getBooking(bookingId: string | number, headers?: Record<string, string>): Promise<TimedApiResponse> {
    return this.client.get(`/booking/${bookingId}`, { headers, includeAuth: false });
  }

  createBooking(payload: unknown, headers?: Record<string, string>): Promise<TimedApiResponse> {
    return this.client.post('/booking', { data: payload, headers, includeAuth: false });
  }

  updateBooking(
    bookingId: string | number,
    payload: unknown,
    headers?: Record<string, string>,
    includeAuth = true,
  ): Promise<TimedApiResponse> {
    return this.client.put(`/booking/${bookingId}`, { data: payload, headers, includeAuth });
  }

  partialUpdateBooking(
    bookingId: string | number,
    payload: unknown,
    headers?: Record<string, string>,
    includeAuth = true,
  ): Promise<TimedApiResponse> {
    return this.client.patch(`/booking/${bookingId}`, { data: payload, headers, includeAuth });
  }

  deleteBooking(
    bookingId: string | number,
    headers?: Record<string, string>,
    includeAuth = true,
  ): Promise<TimedApiResponse> {
    return this.client.delete(`/booking/${bookingId}`, { headers, includeAuth });
  }
}
