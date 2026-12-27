import { HttpErrorResponse, HttpHandlerFn, HttpInterceptorFn, HttpRequest } from '@angular/common/http';
import { inject } from '@angular/core';
import { catchError, from, switchMap, throwError } from 'rxjs';
import { I18n } from '../i18n/i18n';
import { AuthService } from './auth-service';
import { AuthStore } from './auth-store';

/** Endpoints that are called without a session; a 401 from them is an answer, not an expired token. */
const NO_REFRESH = /\/auth\/(login|refresh|logout|register|confirm-email|resend-confirmation|forgot-password|reset-password|totp\/setup|totp\/activate|second-factor\/login\/(email-code|verify))$/;

/** A 401 that is an answer to what the person typed (wrong code or password), not an expired token. */
const ANSWERS = new Set(['INVALID_OTP', 'INVALID_CREDENTIALS']);

/** Tells the API which app is calling (session lifetimes) and in which language to answer. */
export const headersInterceptor: HttpInterceptorFn = (req, next) =>
  next(req.url.startsWith('/api/')
    ? req.clone({ setHeaders: { 'X-LANCI-App': 'web', 'Accept-Language': inject(I18n).lang() } })
    : req);

/** Adds the access token; on a 401 refreshes once (shared by parallel calls) and retries once. */
export const authInterceptor: HttpInterceptorFn = (req, next) => {
  if (!req.url.startsWith('/api/') || NO_REFRESH.test(req.url)) {
    return next(req);
  }
  const auth = inject(AuthService);
  const store = inject(AuthStore);
  return next(withToken(req, store.accessToken())).pipe(
    catchError((error: unknown) => {
      if (!(error instanceof HttpErrorResponse) || error.status !== 401 || ANSWERS.has((error.error as { code?: string } | null)?.code ?? '')) {
        return throwError(() => error);
      }
      return from(auth.refresh()).pipe(
        switchMap((ok) => (ok ? retry(req, next, store.accessToken()) : throwError(() => error))));
    }));
};

function retry(req: HttpRequest<unknown>, next: HttpHandlerFn, token: string | null) {
  return next(withToken(req, token));
}

function withToken(req: HttpRequest<unknown>, token: string | null): HttpRequest<unknown> {
  return token ? req.clone({ setHeaders: { Authorization: `Bearer ${token}` } }) : req;
}
