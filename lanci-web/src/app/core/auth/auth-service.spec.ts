import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { Router, UrlTree, provideRouter } from '@angular/router';
import { UserView } from '../api/models';
import { AuthService, REFRESH_RETRY_DELAYS } from './auth-service';
import { AuthStore } from './auth-store';
import { authGuard, guestGuard } from './guards';

const USER: UserView = {
  id: '1', email: 'a@b.tn', roles: ['STUDENT'], permissions: ['profile:own:read'], status: 'ACTIVE',
  mfa: false, profile: { firstName: 'Yosri', lastName: 'Ben Salah', displayName: 'Yosri B.', locale: 'fr' },
};

describe('AuthService, AuthStore and guards', () => {
  let ctrl: HttpTestingController;
  let store: AuthStore;
  let auth: AuthService;

  beforeEach(() => {
    localStorage.removeItem('lanci.session');
    TestBed.configureTestingModule({
      providers: [provideZonelessChangeDetection(), provideRouter([]), provideHttpClient(), provideHttpClientTesting(),
        { provide: REFRESH_RETRY_DELAYS, useValue: [0, 0] }],
    });
    ctrl = TestBed.inject(HttpTestingController);
    store = TestBed.inject(AuthStore);
    auth = TestBed.inject(AuthService);
  });

  afterEach(() => {
    ctrl.verify();
    localStorage.removeItem('lanci.session');
  });

  it('does not call the server on start-up when this browser never had a session', async () => {
    await auth.restoreSession();
    expect(store.signedIn()).toBeFalse();
  });

  it('restores the session on start-up when it had one', async () => {
    localStorage.setItem('lanci.session', '1');
    const restored = auth.restoreSession();
    await new Promise((resolve) => setTimeout(resolve, 20));
    ctrl.expectOne('/api/v1/auth/refresh').flush({ accessToken: 't', tokenType: 'Bearer', expiresIn: 900, user: USER });
    await restored;
    expect(store.user()?.profile.displayName).toBe('Yosri B.');
    expect(store.accessToken()).toBe('t');
  });

  it('forgets the hint when the stored session is no longer valid', async () => {
    localStorage.setItem('lanci.session', '1');
    const restored = auth.restoreSession();
    await new Promise((resolve) => setTimeout(resolve, 20));
    ctrl.expectOne('/api/v1/auth/refresh').flush({}, { status: 401, statusText: 'Unauthorized' });
    await restored;
    expect(store.signedIn()).toBeFalse();
    expect(localStorage.getItem('lanci.session')).toBeNull();
  });

  const later = () => new Promise((resolve) => setTimeout(resolve, 20));

  it('a rate limit or a server hiccup does not end the session: it retries, and the session survives', async () => {
    localStorage.setItem('lanci.session', '1');
    const restored = auth.restoreSession();
    await later();
    ctrl.expectOne('/api/v1/auth/refresh').flush({}, { status: 429, statusText: 'Too Many Requests' });
    await later();
    ctrl.expectOne('/api/v1/auth/refresh').flush({}, { status: 503, statusText: 'Unavailable' });
    await later();
    ctrl.expectOne('/api/v1/auth/refresh').flush({ accessToken: 't2', tokenType: 'Bearer', expiresIn: 900, user: USER });
    await restored;
    expect(store.signedIn()).toBeTrue();
    expect(store.accessToken()).toBe('t2');
    expect(localStorage.getItem('lanci.session')).toBe('1');
  });

  it('when the server stays unreachable the hint is kept, so the next try can still restore the session', async () => {
    localStorage.setItem('lanci.session', '1');
    const restored = auth.restoreSession();
    for (let i = 0; i < 3; i++) {
      await later();
      ctrl.expectOne('/api/v1/auth/refresh').error(new ProgressEvent('error'));
    }
    await restored;
    expect(store.signedIn()).toBeFalse();
    expect(localStorage.getItem('lanci.session')).toBe('1');
  });

  it('signing out clears the session even if the server cannot be reached', async () => {
    store.set('t', USER);
    const out = auth.signOut().catch(() => undefined);
    ctrl.expectOne('/api/v1/auth/logout').error(new ProgressEvent('error'));
    await out;
    expect(store.signedIn()).toBeFalse();
    expect(store.accessToken()).toBeNull();
  });

  it('shows or hides UI by permission and builds initials', () => {
    store.set('t', USER);
    expect(store.can('profile:own:read')).toBeTrue();
    expect(store.can('user:suspend')).toBeFalse();
    expect(store.initials()).toBe('YB');
  });

  it('sends visitors to sign-in and brings them back, and signed-in users away from sign-in', () => {
    const router = TestBed.inject(Router);
    const run = (guard: typeof authGuard, url: string) =>
      TestBed.runInInjectionContext(() => guard({} as never, { url } as never)) as UrlTree | boolean;

    const toSignIn = run(authGuard, '/app/account') as UrlTree;
    expect(router.serializeUrl(toSignIn)).toBe('/sign-in?returnUrl=%2Fapp%2Faccount');
    expect(run(guestGuard, '/sign-in')).toBeTrue();

    store.set('t', USER);
    expect(run(authGuard, '/app/account')).toBeTrue();
    expect(router.serializeUrl(run(guestGuard, '/sign-in') as UrlTree)).toBe('/app/account');
  });
});
