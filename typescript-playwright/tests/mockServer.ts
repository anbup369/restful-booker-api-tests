import http from 'node:http';
import { randomInt, randomUUID } from 'node:crypto';
import { URL } from 'node:url';
import { Booking } from '../src/models/booking';
import { escapeXml } from '../src/utils/testDataFactory';

const DATE_RE = /^\d{4}-\d{2}-\d{2}$/;
const EXPECTED_BASIC = Buffer.from('admin:password123', 'utf-8').toString('base64');

function isValidIsoDate(val: unknown): val is string {
  if (typeof val !== 'string' || !DATE_RE.test(val)) return false;
  const [y, m, d] = val.split('-').map(Number);
  const dt = new Date(Date.UTC(y, m - 1, d));
  return dt.getUTCFullYear() === y && dt.getUTCMonth() === m - 1 && dt.getUTCDate() === d;
}

function unescapeXml(val: string): string {
  return val
    .replace(/&lt;/g, '<')
    .replace(/&gt;/g, '>')
    .replace(/&quot;/g, '"')
    .replace(/&apos;/g, "'")
    .replace(/&amp;/g, '&');
}

function bookingToXml(booking: Booking, rootTag = 'booking'): string {
  const needsXml =
    booking.additionalneeds !== undefined ? `<additionalneeds>${escapeXml(booking.additionalneeds)}</additionalneeds>` : '';
  return (
    `<${rootTag}>` +
    `<firstname>${escapeXml(booking.firstname)}</firstname>` +
    `<lastname>${escapeXml(booking.lastname)}</lastname>` +
    `<totalprice>${booking.totalprice}</totalprice>` +
    `<depositpaid>${String(booking.depositpaid)}</depositpaid>` +
    '<bookingdates>' +
    `<checkin>${escapeXml(booking.bookingdates.checkin)}</checkin>` +
    `<checkout>${escapeXml(booking.bookingdates.checkout)}</checkout>` +
    '</bookingdates>' +
    needsXml +
    `</${rootTag}>`
  );
}

function xmlToBooking(xmlText: string, partial = false): Record<string, unknown> {
  const trimmed = xmlText.trim();
  if (!trimmed.startsWith('<booking>') || !trimmed.endsWith('</booking>')) {
    throw new Error('Malformed XML: missing <booking> root tags');
  }
  const extractTag = (src: string, tag: string): string | undefined => {
    const match = src.match(new RegExp(`<${tag}>([\\s\\S]*?)</${tag}>`));
    return match ? unescapeXml(match[1]) : undefined;
  };
  const data: Record<string, unknown> = {};
  const firstname = extractTag(trimmed, 'firstname');
  const lastname = extractTag(trimmed, 'lastname');
  const totalpriceStr = extractTag(trimmed, 'totalprice');
  const depositStr = extractTag(trimmed, 'depositpaid');
  const additionalneeds = extractTag(trimmed, 'additionalneeds');
  const datesBlock = extractTag(trimmed, 'bookingdates');

  if (firstname !== undefined) data.firstname = firstname;
  if (lastname !== undefined) data.lastname = lastname;
  if (totalpriceStr !== undefined) {
    const num = Number(totalpriceStr);
    if (!Number.isInteger(num)) throw new Error('Invalid totalprice');
    data.totalprice = num;
  }
  if (depositStr !== undefined) {
    if (depositStr !== 'true' && depositStr !== 'false') throw new Error('Invalid depositpaid');
    data.depositpaid = depositStr === 'true';
  }
  if (additionalneeds !== undefined) data.additionalneeds = additionalneeds;
  if (datesBlock !== undefined) {
    const dates: Record<string, string> = {};
    const checkin = extractTag(datesBlock, 'checkin');
    const checkout = extractTag(datesBlock, 'checkout');
    if (checkin !== undefined) dates.checkin = checkin;
    if (checkout !== undefined) dates.checkout = checkout;
    data.bookingdates = dates;
  }

  if (!partial) {
    for (const req of ['firstname', 'lastname', 'totalprice', 'depositpaid', 'bookingdates']) {
      if (!(req in data)) throw new Error(`Missing XML field: ${req}`);
    }
  }
  return data;
}

function validateBookingPayload(data: unknown, partial = false): { ok: boolean; err?: string } {
  if (!data || typeof data !== 'object' || Array.isArray(data)) {
    return { ok: false, err: 'Payload must be a JSON object' };
  }
  const obj = data as Record<string, unknown>;
  if (partial && Object.keys(obj).length === 0) {
    return { ok: false, err: 'Partial update payload cannot be empty' };
  }

  if (!partial) {
    for (const key of ['firstname', 'lastname', 'totalprice', 'depositpaid', 'bookingdates']) {
      if (obj[key] === undefined || obj[key] === null) {
        return { ok: false, err: `Missing or null field: ${key}` };
      }
    }
  }

  for (const strField of ['firstname', 'lastname']) {
    if (strField in obj) {
      const v = obj[strField];
      if (typeof v !== 'string' || !v.trim()) {
        return { ok: false, err: `${strField} must be a non-empty string` };
      }
    }
  }

  if ('additionalneeds' in obj && obj.additionalneeds !== undefined && obj.additionalneeds !== null) {
    if (typeof obj.additionalneeds !== 'string') {
      return { ok: false, err: 'additionalneeds must be a string' };
    }
  }

  if ('totalprice' in obj) {
    const tp = obj.totalprice;
    if (typeof tp !== 'number' || !Number.isInteger(tp) || tp < 0) {
      return { ok: false, err: 'totalprice must be a non-negative integer' };
    }
  }

  if ('depositpaid' in obj && typeof obj.depositpaid !== 'boolean') {
    return { ok: false, err: 'depositpaid must be a boolean' };
  }

  if ('bookingdates' in obj) {
    const bd = obj.bookingdates;
    if (!bd || typeof bd !== 'object' || Array.isArray(bd)) {
      return { ok: false, err: 'bookingdates must be an object' };
    }
    const dates = bd as Record<string, unknown>;
    if (!partial && (!('checkin' in dates) || !('checkout' in dates))) {
      return { ok: false, err: 'bookingdates requires checkin and checkout' };
    }
    if ('checkin' in dates && !isValidIsoDate(dates.checkin)) {
      return { ok: false, err: 'Invalid checkin date' };
    }
    if ('checkout' in dates && !isValidIsoDate(dates.checkout)) {
      return { ok: false, err: 'Invalid checkout date' };
    }
    if (typeof dates.checkin === 'string' && typeof dates.checkout === 'string' && dates.checkout < dates.checkin) {
      return { ok: false, err: 'checkout must be on or after checkin' };
    }
  }

  return { ok: true };
}

function readBody(req: http.IncomingMessage): Promise<string> {
  return new Promise((resolve) => {
    const chunks: Buffer[] = [];
    req.on('data', (chunk) => chunks.push(Buffer.from(chunk)));
    req.on('end', () => resolve(Buffer.concat(chunks).toString('utf-8')));
  });
}

export function startMockServer(port = 18080): Promise<{ server: http.Server; baseUrl: string }> {
  const tokens = new Set<string>();
  const bookings = new Map<number, Booking>([
    [
      1,
      {
        firstname: 'Susan',
        lastname: 'Jones',
        totalprice: 300,
        depositpaid: true,
        bookingdates: { checkin: '2026-01-10', checkout: '2026-01-15' },
        additionalneeds: 'Breakfast',
      },
    ],
  ]);
  const flakyRemaining = new Map<string, number>();

  const sendJson = (res: http.ServerResponse, status: number, body: unknown, extraHeaders: Record<string, string> = {}) => {
    const raw = Buffer.from(JSON.stringify(body), 'utf-8');
    res.writeHead(status, {
      'Content-Type': 'application/json; charset=utf-8',
      'Content-Length': String(raw.length),
      ...extraHeaders,
    });
    res.end(raw);
  };

  const sendText = (res: http.ServerResponse, status: number, text: string, contentType = 'text/plain; charset=utf-8') => {
    const raw = Buffer.from(text, 'utf-8');
    res.writeHead(status, {
      'Content-Type': contentType,
      'Content-Length': String(raw.length),
    });
    res.end(raw);
  };

  const isAuthorized = (req: http.IncomingMessage): boolean => {
    const cookie = String(req.headers.cookie || '');
    const auth = String(req.headers.authorization || '');
    if (cookie) {
      for (const part of cookie.split(';')) {
        const trimmed = part.trim();
        if (trimmed.startsWith('token=')) {
          return tokens.has(trimmed.slice('token='.length));
        }
      }
      return false;
    }
    if (auth.startsWith('Basic ')) {
      return auth.slice('Basic '.length).trim() === EXPECTED_BASIC;
    }
    return false;
  };

  const checkAcceptSupported = (req: http.IncomingMessage, res: http.ServerResponse): boolean => {
    const accept = String(req.headers.accept || '*/*').toLowerCase();
    if (accept.includes('text/plain') && !accept.includes('application/json') && !accept.includes('*/*')) {
      sendText(res, 406, 'Not Acceptable');
      return false;
    }
    return true;
  };

  const acceptsXml = (req: http.IncomingMessage): boolean => {
    const accept = String(req.headers.accept || '').toLowerCase();
    return accept.includes('application/xml') || accept.includes('text/xml');
  };

  const server = http.createServer(async (req, res) => {
    const method = (req.method || 'GET').toUpperCase();
    const parsedUrl = new URL(req.url || '/', `http://127.0.0.1:${port}`);
    const pathname = parsedUrl.pathname;
    const rawBody = await readBody(req);

    if (pathname === '/ping') {
      if (method === 'GET') return sendText(res, 201, 'Created');
      return sendText(res, 405, 'Method Not Allowed');
    }

    if (pathname === '/__mock/flaky' && method === 'GET') {
      const key = parsedUrl.searchParams.get('key') || 'default';
      const failures = Number(parsedUrl.searchParams.get('failures') || '2');
      if (!flakyRemaining.has(key)) flakyRemaining.set(key, failures);
      const rem = flakyRemaining.get(key)!;
      if (rem > 0) {
        flakyRemaining.set(key, rem - 1);
        return sendText(res, 503, 'Service Unavailable');
      }
      return sendJson(res, 200, { status: 'ok' });
    }

    if (pathname === '/auth' && method === 'POST') {
      const ctype = String(req.headers['content-type'] || '').toLowerCase();
      if (!ctype.includes('application/json')) return sendText(res, 415, 'Unsupported Media Type');
      let parsed: unknown;
      try {
        parsed = rawBody ? JSON.parse(rawBody) : {};
      } catch {
        return sendJson(res, 400, { error: 'Malformed JSON' });
      }
      if (!parsed || typeof parsed !== 'object' || Array.isArray(parsed)) {
        return sendJson(res, 400, { error: 'Invalid JSON body' });
      }
      const { username, password } = parsed as { username?: unknown; password?: unknown };
      if (typeof username !== 'string' || typeof password !== 'string' || !username || !password) {
        return sendJson(res, 400, { reason: 'Missing credentials' });
      }
      if (username === 'admin' && password === 'password123') {
        const token = randomUUID().replace(/-/g, '').slice(0, 16);
        tokens.add(token);
        return sendJson(res, 200, { token }, { 'Cache-Control': 'no-store, no-cache, must-revalidate' });
      }
      return sendJson(res, 401, { reason: 'Bad credentials' });
    }

    if (pathname === '/booking') {
      if (!checkAcceptSupported(req, res)) return;
      if (method === 'GET') {
        const firstname = parsedUrl.searchParams.get('firstname');
        const lastname = parsedUrl.searchParams.get('lastname');
        const checkin = parsedUrl.searchParams.get('checkin');
        const checkout = parsedUrl.searchParams.get('checkout');
        if (checkin !== null && !isValidIsoDate(checkin)) return sendJson(res, 400, { error: 'Invalid checkin date' });
        if (checkout !== null && !isValidIsoDate(checkout)) return sendJson(res, 400, { error: 'Invalid checkout date' });

        const results: Array<{ bookingid: number }> = [];
        for (const [bid, b] of bookings.entries()) {
          if (firstname !== null && b.firstname !== firstname) continue;
          if (lastname !== null && b.lastname !== lastname) continue;
          if (checkin !== null && b.bookingdates.checkin < checkin) continue;
          if (checkout !== null && b.bookingdates.checkout > checkout) continue;
          results.push({ bookingid: bid });
        }
        return sendJson(res, 200, results);
      }

      if (method === 'POST') {
        const ctype = String(req.headers['content-type'] || '').toLowerCase();
        let payload: unknown;
        if (ctype.includes('application/xml') || ctype.includes('text/xml')) {
          try {
            payload = xmlToBooking(rawBody, false);
          } catch {
            return sendText(res, 400, 'Malformed XML');
          }
        } else if (ctype.includes('application/json')) {
          try {
            payload = JSON.parse(rawBody);
          } catch {
            return sendJson(res, 400, { error: 'Malformed JSON' });
          }
        } else {
          return sendText(res, 415, 'Unsupported Media Type');
        }

        const check = validateBookingPayload(payload, false);
        if (!check.ok) return sendJson(res, 400, { error: check.err });

        let bid = randomInt(100_000_000, 999_999_999);
        while (bookings.has(bid)) bid = randomInt(100_000_000, 999_999_999);
        const bookingObj = payload as Booking;
        bookings.set(bid, bookingObj);

        if (acceptsXml(req)) {
          return sendText(
            res,
            200,
            `<created-booking><bookingid>${bid}</bookingid>${bookingToXml(bookingObj)}</created-booking>`,
            'application/xml; charset=utf-8',
          );
        }
        return sendJson(res, 200, { bookingid: bid, booking: bookingObj });
      }
      return sendText(res, 405, 'Method Not Allowed');
    }

    if (pathname.startsWith('/booking/')) {
      const rawId = pathname.slice('/booking/'.length);
      const isPositiveInt = /^\d+$/.test(rawId) && Number(rawId) > 0;
      const bid = isPositiveInt ? Number(rawId) : -1;

      if (method === 'GET') {
        if (!checkAcceptSupported(req, res)) return;
        if (!isPositiveInt || !bookings.has(bid)) return sendText(res, 404, 'Not Found');
        const booking = bookings.get(bid)!;
        if (acceptsXml(req)) return sendText(res, 200, bookingToXml(booking), 'application/xml; charset=utf-8');
        return sendJson(res, 200, booking);
      }

      if (method === 'PUT' || method === 'PATCH') {
        if (!isAuthorized(req)) return sendText(res, 403, 'Forbidden');
        if (!isPositiveInt || !bookings.has(bid)) return sendText(res, 404, 'Not Found');

        const partial = method === 'PATCH';
        const ctype = String(req.headers['content-type'] || '').toLowerCase();
        let payload: unknown;
        if (ctype.includes('application/xml') || ctype.includes('text/xml')) {
          try {
            payload = xmlToBooking(rawBody, partial);
          } catch {
            return sendText(res, 400, 'Malformed XML');
          }
        } else if (ctype.includes('application/json')) {
          try {
            payload = JSON.parse(rawBody);
          } catch {
            return sendJson(res, 400, { error: 'Malformed JSON' });
          }
        } else {
          return sendText(res, 415, 'Unsupported Media Type');
        }

        const check = validateBookingPayload(payload, partial);
        if (!check.ok) return sendJson(res, 400, { error: check.err });

        if (!partial) {
          bookings.set(bid, payload as Booking);
        } else {
          const existing = bookings.get(bid)!;
          const patch = payload as Record<string, unknown>;
          for (const [k, v] of Object.entries(patch)) {
            if (k === 'bookingdates' && v && typeof v === 'object') {
              existing.bookingdates = { ...existing.bookingdates, ...(v as Record<string, string>) };
            } else {
              (existing as unknown as Record<string, unknown>)[k] = v;
            }
          }
        }
        const updated = bookings.get(bid)!;
        if (acceptsXml(req)) return sendText(res, 200, bookingToXml(updated), 'application/xml; charset=utf-8');
        return sendJson(res, 200, updated);
      }

      if (method === 'DELETE') {
        if (!isAuthorized(req)) return sendText(res, 403, 'Forbidden');
        if (!isPositiveInt || !bookings.has(bid)) return sendText(res, 404, 'Not Found');
        bookings.delete(bid);
        return sendText(res, 201, 'Created');
      }
    }

    return sendText(res, 404, 'Not Found');
  });

  return new Promise((resolve) => {
    server.listen(port, '127.0.0.1', () => {
      resolve({ server, baseUrl: `http://127.0.0.1:${port}` });
    });
  });
}
