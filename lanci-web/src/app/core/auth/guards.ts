import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { AuthStore } from './auth-store';

/** Pages for signed-in users; others go to sign-in and come back afterwards. */
export const authGuard: CanActivateFn = (_route, state) => {
  const router = inject(Router);
  return inject(AuthStore).signedIn()
    ? true
    : router.createUrlTree(['/sign-in'], { queryParams: { returnUrl: state.url } });
};

/** Sign-in and sign-up make no sense for someone already signed in. */
export const guestGuard: CanActivateFn = () => {
  const router = inject(Router);
  const store = inject(AuthStore);
  if (!store.signedIn()) {
    return true;
  }
  return router.createUrlTree([store.user()?.mfa ? '/admin/dashboard' : '/app/account']); // a team member lands in the back office
};

/** The back office is for team members: signed out goes to sign-in, a student or business back to its account. */
export const staffGuard: CanActivateFn = (_route, state) => {
  const router = inject(Router);
  const store = inject(AuthStore);
  if (!store.signedIn()) {
    return router.createUrlTree(['/sign-in'], { queryParams: { returnUrl: state.url } });
  }
  return store.user()?.mfa ? true : router.createUrlTree(['/app/account']);
};

/** Only shows a page to users holding one of the permissions (the server still checks on every call). */
export const permissionGuard = (...permissions: string[]): CanActivateFn => () => {
  const router = inject(Router);
  const store = inject(AuthStore);
  return permissions.some((p) => store.can(p)) ? true : router.createUrlTree(['/app/account']);
};
