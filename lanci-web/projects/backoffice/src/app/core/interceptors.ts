import { HttpErrorResponse, HttpHandlerFn, HttpInterceptorFn, HttpRequest } from '@angular/common/http';
import { inject } from '@angular/core';
import { catchError, from, switchMap, throwError } from 'rxjs';
import { problemOf } from './problem';
import { Session } from './session';

const NO_REFRESH = /\/auth\/(login|refresh|logout)$/;

/** Tells the API this is the back office: its sessions are short (30 min idle, 8 h at most). */
export const appHeaderInterceptor: HttpInterceptorFn = (req, next) =>
  next(req.url.startsWith('/api/') ? req.clone({ setHeaders: { 'X-LANCI-App': 'backoffice' } }) : req);

/**
 * Adds the access token. A 401 means the token ran out; 403 REAUTH_REQUIRED means the action needs a
 * token issued in the last 5 minutes. Both are answered by one refresh and one retry.
 */
export const tokenInterceptor: HttpInterceptorFn = (req, next) => {
  // enrolment calls bring their own one-purpose token; sign-in and refresh need none
  if (!req.url.startsWith('/api/') || NO_REFRESH.test(req.url) || req.headers.has('Authorization')) {
    return next(req);
  }
  const session = inject(Session);
  return next(withToken(req, session.accessToken())).pipe(
    catchError((error: unknown) => {
      if (!needsFreshToken(error)) {
        return throwError(() => error);
      }
      return from(session.refresh()).pipe(
        switchMap((ok) => (ok ? retry(req, next, session.accessToken()) : throwError(() => error))));
    }));
};

function needsFreshToken(error: unknown): boolean {
  return error instanceof HttpErrorResponse &&
    (error.status === 401 || (error.status === 403 && problemOf(error).code === 'REAUTH_REQUIRED'));
}

function retry(req: HttpRequest<unknown>, next: HttpHandlerFn, token: string | null) {
  return next(withToken(req, token));
}

function withToken(req: HttpRequest<unknown>, token: string | null): HttpRequest<unknown> {
  return token ? req.clone({ setHeaders: { Authorization: `Bearer ${token}` } }) : req;
}
