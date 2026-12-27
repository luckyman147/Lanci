import { HttpErrorResponse, HttpEvent, HttpInterceptorFn, HttpResponse } from '@angular/common/http';
import { catchError, map, throwError } from 'rxjs';

/** The shape every JSON answer of the API has: data on success, error on failure, meta on both. */
interface Envelope {
  success: boolean;
  status: number;
  message: string;
  data?: unknown;
  error?: unknown;
  meta: { traceId?: string; durationMs?: number };
}

export function isEnvelope(body: unknown): body is Envelope {
  return typeof body === 'object' && body !== null && !Array.isArray(body) &&
    typeof (body as Envelope).success === 'boolean' && typeof (body as Envelope).status === 'number' &&
    typeof (body as Envelope).meta === 'object';
}

/**
 * Hands the services what the endpoints returned before the envelope existed: the answer's `data` on success and
 * the problem (`error`) inside the HttpErrorResponse on failure. It sits closest to the network, so the other
 * interceptors and every service only see the unwrapped shapes.
 */
export const envelopeInterceptor: HttpInterceptorFn = (req, next) =>
  next(req).pipe(
    map((event: HttpEvent<unknown>) =>
      event instanceof HttpResponse && isEnvelope(event.body) && event.body.success
        ? event.clone({ body: event.body.data ?? null })
        : event),
    catchError((error: unknown) =>
      throwError(() =>
        error instanceof HttpErrorResponse && isEnvelope(error.error) && error.error.error
          ? new HttpErrorResponse({
              error: error.error.error, headers: error.headers, status: error.status,
              statusText: error.statusText, url: error.url ?? undefined })
          : error)));
