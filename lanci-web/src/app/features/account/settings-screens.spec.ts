import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { NotificationsView, Role, UserView } from '../../core/api/models';
import { AuthStore } from '../../core/auth/auth-store';
import { I18n } from '../../core/i18n/i18n';
import { AccountSettings } from './account-settings';
import { NotificationSettings } from './notification-settings';
import { PrivacySettings } from './privacy-settings';
import { VerificationSettings } from './verification-settings';

const AUTH = '/api/v1/auth/me';
const user = (role: Role, permissions: string[]): UserView => ({
  id: '1', email: 'a@b.tn', roles: [role], permissions, status: 'ACTIVE', mfa: false,
  profile: { firstName: 'Yosri', lastName: 'Ben Salah', displayName: 'Yosri B.', locale: 'en' },
});
const ALL_ON: NotificationsView = {
  categories: (['VERIFICATION', 'APPLICATIONS', 'MESSAGES', 'JOBS', 'MODERATION'] as const)
    .map((category) => ({ category, enabled: true })),
};

/** The Verification, Notifications and Privacy screens of the account settings. */
describe('account settings screens', () => {
  let ctrl: HttpTestingController;
  const root = (f: ComponentFixture<unknown>) => f.nativeElement as HTMLElement;
  const settle = async (f: ComponentFixture<unknown>) => {
    await f.whenStable();
    await new Promise((resolve) => setTimeout(resolve));
    f.detectChanges();
  };
  const signIn = (u: UserView) => TestBed.inject(AuthStore).set('tok', u);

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

  describe('notifications', () => {
    it('shows the four kinds a student can receive, all on, and saves a switch', async () => {
      signIn(user('STUDENT', ['profile:own:read']));
      const f = TestBed.createComponent(NotificationSettings);
      f.detectChanges();
      ctrl.expectOne(`${AUTH}/notifications`).flush(ALL_ON);
      await settle(f);

      const boxes = root(f).querySelectorAll<HTMLInputElement>('input[role="switch"]');
      expect(boxes.length).toBe(4);
      expect(Array.from(boxes).every((b) => b.checked)).toBeTrue();
      expect(root(f).querySelector('#nt-MODERATION')).toBeNull(); // business only

      boxes[2].click(); // MESSAGES
      const put = ctrl.expectOne(`${AUTH}/notifications`);
      expect(put.request.method).toBe('PUT');
      expect(put.request.body).toEqual({ category: 'MESSAGES', enabled: false });
      put.flush({ categories: ALL_ON.categories.map((c) => (c.category === 'MESSAGES' ? { ...c, enabled: false } : c)) });
      await settle(f);

      expect((root(f).querySelector('#nt-MESSAGES') as HTMLInputElement).checked).toBeFalse();
      expect(root(f).querySelector('.alert.ok')).not.toBeNull();
    });

    it('shows a business the moderation emails instead of the verification ones', async () => {
      signIn(user('BUSINESS', ['profile:own:read']));
      const f = TestBed.createComponent(NotificationSettings);
      f.detectChanges();
      ctrl.expectOne(`${AUTH}/notifications`).flush(ALL_ON);
      await settle(f);

      expect(root(f).querySelector('#nt-MODERATION')).not.toBeNull();
      expect(root(f).querySelector('#nt-VERIFICATION')).toBeNull();
    });

    it('goes back to what the server has when a save fails', async () => {
      signIn(user('STUDENT', ['profile:own:read']));
      const f = TestBed.createComponent(NotificationSettings);
      f.detectChanges();
      ctrl.expectOne(`${AUTH}/notifications`).flush(ALL_ON);
      await settle(f);

      root(f).querySelector<HTMLInputElement>('#nt-JOBS')!.click();
      ctrl.expectOne(`${AUTH}/notifications`).flush({}, { status: 500, statusText: 'Server Error' });
      await settle(f);
      ctrl.expectOne(`${AUTH}/notifications`).flush(ALL_ON);
      await settle(f);

      expect(root(f).querySelector('.alert.error')).not.toBeNull();
      expect(root(f).querySelector<HTMLInputElement>('#nt-JOBS')!.checked).toBeTrue();
    });
  });

  describe('privacy', () => {
    it('shows the accepted terms and downloads the account data as a file', async () => {
      const f = TestBed.createComponent(PrivacySettings);
      f.detectChanges();
      ctrl.expectOne(`${AUTH}/privacy`).flush({
        termsVersion: '2026-12', termsAcceptedAt: '2026-12-01T10:00:00Z', memberSince: '2026-12-01T10:00:00Z',
        emailVerifiedAt: '2026-12-01T10:05:00Z', secondFactorEnabled: true,
      });
      await settle(f);

      const facts = root(f).querySelector('#pv-facts')!.textContent!;
      expect(facts).toContain('version 2026-12');
      expect(facts).toContain('Two-step verification is on.');

      const created: Blob[] = [];
      spyOn(URL, 'createObjectURL').and.callFake((b) => { created.push(b as Blob); return 'blob:x'; });
      spyOn(URL, 'revokeObjectURL');
      spyOn(HTMLAnchorElement.prototype, 'click');
      (root(f).querySelector('#pv-download') as HTMLElement).click();
      ctrl.expectOne(`${AUTH}/export`).flush({ account: { email: 'a@b.tn' } });
      await settle(f);

      expect(created.length).toBe(1);
      expect(JSON.parse(await created[0].text())).toEqual({ account: { email: 'a@b.tn' } });
      expect(root(f).querySelector('.alert.ok')).not.toBeNull();
    });
  });

  describe('verification', () => {
    it('shows a student where the verification stands, with a link to the full pages', async () => {
      signIn(user('STUDENT', ['verification:own:submit']));
      const f = TestBed.createComponent(VerificationSettings);
      f.detectChanges();
      ctrl.expectOne('/api/v1/verification/me').flush({
        status: 'PENDING', attempt: 1, attemptsBeforeSeniorReview: 3, currentPrivacyVersion: '1', documents: [],
      });
      await settle(f);

      expect(root(f).querySelector('#sv-card')!.getAttribute('data-status')).toBe('PENDING');
      expect(root(f).querySelector('#sv-open')!.getAttribute('href')).toBe('/app/verification');
    });

    it('tells a business that nothing is to be verified and does not call the API', async () => {
      signIn(user('BUSINESS', ['profile:own:read']));
      const f = TestBed.createComponent(VerificationSettings);
      f.detectChanges();
      await settle(f);

      expect(root(f).querySelector('#sv-students-only')).not.toBeNull();
    });
  });

  describe('the settings page', () => {
    it('has a verification tab and links a student to the portfolio', async () => {
      signIn(user('STUDENT', ['profile:own:read', 'portfolio:own:manage']));
      const f = TestBed.createComponent(AccountSettings);
      f.detectChanges();
      ctrl.expectOne('/api/v1/auth/second-factor').flush({ enabled: false, method: null, totpConfigured: false, methods: ['EMAIL'] });
      await settle(f);

      expect(root(f).querySelector('#tab-verification')).not.toBeNull();
      expect(root(f).querySelector('#tab-portfolio')!.getAttribute('href')).toBe('/app/portfolio');
      expect(root(f).querySelector('app-profile-links')).toBeNull(); // the links card is gone
    });

    it('shows no portfolio link to an account without a portfolio', async () => {
      signIn(user('BUSINESS', ['profile:own:read']));
      const f = TestBed.createComponent(AccountSettings);
      f.detectChanges();
      ctrl.expectOne('/api/v1/auth/second-factor').flush({ enabled: false, method: null, totpConfigured: false, methods: ['EMAIL'] });
      await settle(f);

      expect(root(f).querySelector('#tab-portfolio')).toBeNull();
    });

    it('switches between the sections from the side menu', async () => {
      signIn(user('STUDENT', ['profile:own:read']));
      const f = TestBed.createComponent(AccountSettings);
      f.detectChanges();
      ctrl.expectOne('/api/v1/auth/second-factor').flush({ enabled: false, method: null, totpConfigured: false, methods: ['EMAIL'] });
      await settle(f);
      expect(root(f).querySelector('#displayName')).not.toBeNull();

      (root(f).querySelector('#tab-notifications') as HTMLElement).click();
      f.detectChanges();
      ctrl.expectOne(`${AUTH}/notifications`).flush(ALL_ON);
      await settle(f);
      expect(root(f).querySelector('#nt-title')).not.toBeNull();
      expect(root(f).querySelector('#displayName')).toBeNull();

      (root(f).querySelector('#tab-privacy') as HTMLElement).click();
      f.detectChanges();
      ctrl.expectOne(`${AUTH}/privacy`).flush({
        termsVersion: null, termsAcceptedAt: null, memberSince: '2026-12-01T10:00:00Z', emailVerifiedAt: null, secondFactorEnabled: false,
      });
      await settle(f);
      expect(root(f).querySelector('#pv-title')).not.toBeNull();
      expect(root(f).querySelector('#tab-privacy')!.getAttribute('aria-current')).toBe('page');
    });
  });
});
