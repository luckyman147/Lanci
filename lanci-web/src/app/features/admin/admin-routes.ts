import { inject } from '@angular/core';
import { Route, UrlSegment } from '@angular/router';
import { Session } from '../../../../projects/backoffice/src/app/core/session';
import { AuthService } from '../../core/auth/auth-service';
import { AuthStore } from '../../core/auth/auth-store';
import { staffGuard } from '../../core/auth/guards';

/**
 * The back office pages, inside the public web app under /admin. A team member signs in on the ordinary sign-in
 * page (with the authenticator code) and the same session is used here: no second login.
 *
 * The back office screens read their session from {@link Session}. In this app that session is the web app's own
 * (token, user, permissions, sign-out), handed over by this factory, so the screens work unchanged.
 */
export function adminSession(): Session {
  const store = inject(AuthStore);
  const auth = inject(AuthService);
  const bridge = {
    user: store.user,
    accessToken: store.accessToken,
    signedIn: store.signedIn,
    initials: store.initials,
    can: (permission: string) => store.can(permission),
    signOut: () => auth.signOut(),
    refresh: () => auth.refresh(),
    restore: () => Promise.resolve(),
  };
  return bridge as unknown as Session;
}

/** Matches only addresses that start with /admin, so no other page loads the back office code. */
function adminMatcher(segments: UrlSegment[]) {
  return segments[0]?.path === 'admin' ? { consumed: [] as UrlSegment[] } : null;
}

export const ADMIN_ROUTE: Route = {
  matcher: adminMatcher,
  canActivate: [staffGuard],
  providers: [{ provide: Session, useFactory: adminSession }],
  loadChildren: () => import('../../../../projects/backoffice/src/app/app.routes').then((m) => m.adminRoutes),
};
