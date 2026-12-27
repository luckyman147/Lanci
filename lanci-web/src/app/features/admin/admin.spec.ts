import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { EnvironmentInjector, provideZonelessChangeDetection, runInInjectionContext } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { Router, UrlSegment, UrlTree, provideRouter } from '@angular/router';
import { Role, UserView } from '../../core/api/models';
import { AuthStore } from '../../core/auth/auth-store';
import { guestGuard, staffGuard } from '../../core/auth/guards';
import { I18n } from '../../core/i18n/i18n';
import { Header } from '../../shared/header';
import { ADMIN_ROUTE, adminSession } from './admin-routes';

const user = (role: Role, mfa: boolean, permissions: string[] = []): UserView => ({
  id: '1', email: 'a@b.tn', roles: [role], permissions, status: 'ACTIVE', mfa,
  profile: { firstName: 'Sana', lastName: 'Ayari', displayName: 'Sana A.', locale: 'en' },
});

/** Team members use the ordinary sign-in and the back office pages under /admin of the same app. */
describe('the back office inside the web app', () => {
  let ctrl: HttpTestingController;
  const run = <T>(fn: () => T): T => runInInjectionContext(TestBed.inject(EnvironmentInjector), fn);
  const tree = (value: unknown) => (value instanceof UrlTree ? TestBed.inject(Router).serializeUrl(value) : value);

  beforeEach(() => {
    localStorage.removeItem('lanci.lang');
    TestBed.configureTestingModule({
      providers: [provideZonelessChangeDetection(), provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    });
    ctrl = TestBed.inject(HttpTestingController);
    TestBed.inject(I18n).set('en');
  });

  afterEach(() => {
    ctrl.verify();
    localStorage.removeItem('lanci.lang');
  });

  const state = { url: '/admin/queue' } as never;

  it('sends a visitor who is not signed in to the sign-in page and back afterwards', () => {
    expect(tree(run(() => staffGuard({} as never, state)))).toBe('/sign-in?returnUrl=%2Fadmin%2Fqueue');
  });

  it('keeps students and businesses out of the back office', () => {
    TestBed.inject(AuthStore).set('tok', user('STUDENT', false));
    expect(tree(run(() => staffGuard({} as never, state)))).toBe('/app/account');
  });

  it('lets a team member in', () => {
    TestBed.inject(AuthStore).set('tok', user('REVIEWER', true));
    expect(run(() => staffGuard({} as never, state))).toBeTrue();
  });

  it('sends a signed-in team member who opens the sign-in page to the back office, others to their account', () => {
    const store = TestBed.inject(AuthStore);
    store.set('tok', user('ADMIN', true));
    expect(tree(run(() => guestGuard({} as never, state)))).toBe('/admin/dashboard');
    store.set('tok', user('STUDENT', false));
    expect(tree(run(() => guestGuard({} as never, state)))).toBe('/app/account');
  });

  it('matches only addresses that start with /admin, so no other page loads the back office', () => {
    const match = ADMIN_ROUTE.matcher!;
    const at = (...parts: string[]) => parts.map((p) => new UrlSegment(p, {}));
    expect(match(at('admin', 'dashboard'), {} as never, {} as never)).not.toBeNull();
    expect(match(at('admin'), {} as never, {} as never)).not.toBeNull();
    expect(match(at('opportunities'), {} as never, {} as never)).toBeNull();
    expect(match([], {} as never, {} as never)).toBeNull();
  });

  it('hands the back office screens the web app session: user, permissions and sign-out', async () => {
    TestBed.inject(AuthStore).set('tok', user('REVIEWER', true, ['verification:case:read']));
    const session = run(adminSession);

    expect(session.signedIn()).toBeTrue();
    expect(session.user()?.profile.displayName).toBe('Sana A.');
    expect(session.initials()).toBe('SA');
    expect(session.can('verification:case:read')).toBeTrue();
    expect(session.can('catalog:manage')).toBeFalse();

    const out = session.signOut();
    ctrl.expectOne('/api/v1/auth/logout').flush(null, { status: 204, statusText: 'No Content' });
    await out;
    expect(session.signedIn()).toBeFalse();
  });

  it('shows a team member only the back office link in the header', () => {
    TestBed.inject(AuthStore).set('tok', user('ADMIN', true));
    const f = TestBed.createComponent(Header);
    f.detectChanges();
    TestBed.tick();
    ctrl.match('/api/v1/auth/me/inbox/unread-count').forEach((r) => r.flush({ unread: 0 }));

    const links = Array.from((f.nativeElement as HTMLElement).querySelectorAll('nav a')).map((a) => a.getAttribute('href'));
    expect(links).toEqual(['/admin/dashboard']);
  });
});
