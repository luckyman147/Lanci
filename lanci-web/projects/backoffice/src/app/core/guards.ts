import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { Session } from './session';

export const signedInGuard: CanActivateFn = () =>
  inject(Session).signedIn() ? true : inject(Router).createUrlTree(['/sign-in']);

export const guestGuard: CanActivateFn = () =>
  inject(Session).signedIn() ? inject(Router).createUrlTree(['/admin/dashboard']) : true;

/** Hides pages the role cannot use; the server still refuses the calls. */
export const permissionGuard = (permission: string): CanActivateFn => () =>
  inject(Session).can(permission) ? true : inject(Router).createUrlTree(['/admin/dashboard']);
