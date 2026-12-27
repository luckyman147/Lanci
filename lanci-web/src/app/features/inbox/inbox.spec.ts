import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { InboxItem, Role, UserView } from '../../core/api/models';
import { AuthStore } from '../../core/auth/auth-store';
import { I18n } from '../../core/i18n/i18n';
import { Header } from '../../shared/header';
import { InboxStore } from './inbox-store';
import { inboxLink, inboxSentence } from './inbox-text';
import { NotificationBell } from './notification-bell';

const BASE = '/api/v1/auth/me/inbox';
const user = (role: Role = 'STUDENT'): UserView => ({
  id: '1', email: 'a@b.tn', roles: [role], permissions: ['profile:own:read'], status: 'ACTIVE', mfa: false,
  profile: { firstName: 'Yosri', lastName: 'Ben Salah', displayName: 'Yosri B.', locale: 'en' },
});
const item = (id: string, type: string, params: Record<string, string | number> = {}, read = false): InboxItem => ({
  id, type, params, read, createdAt: new Date(Date.now() - 5 * 60_000).toISOString(),
});

/** The bell of the header: only when signed in, a count, a list, and opening an entry. */
describe('notifications (the bell)', () => {
  let ctrl: HttpTestingController;
  const root = (f: ComponentFixture<unknown>) => f.nativeElement as HTMLElement;
  const settle = async (f: ComponentFixture<unknown>) => {
    await f.whenStable();
    await new Promise((resolve) => setTimeout(resolve));
    f.detectChanges();
  };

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

  /** Signs in and answers the first count, as the app does at start-up. */
  async function signedIn(unread: number, role: Role = 'STUDENT'): Promise<void> {
    TestBed.inject(AuthStore).set('tok', user(role));
    TestBed.inject(InboxStore);
    TestBed.tick();
    await new Promise((resolve) => setTimeout(resolve));
    ctrl.expectOne(`${BASE}/unread-count`).flush({ unread });
    await new Promise((resolve) => setTimeout(resolve));
  }

  describe('the header', () => {
    it('shows no bell and asks nothing when signed out', () => {
      const f = TestBed.createComponent(Header);
      f.detectChanges();
      TestBed.tick();
      expect(root(f).querySelector('app-notification-bell')).toBeNull();
      ctrl.expectNone(`${BASE}/unread-count`);
    });

    it('shows the bell with the number of new entries when signed in', async () => {
      await signedIn(3);
      const f = TestBed.createComponent(Header);
      f.detectChanges();
      await settle(f);

      expect(root(f).querySelector('app-notification-bell #bell')).not.toBeNull();
      expect(root(f).querySelector('#bell-count')!.textContent).toBe('3');
      expect(root(f).querySelector('#bell')!.getAttribute('aria-label')).toBe('Notifications: 3 unread');
    });

    it('shows no number when nothing is new, and 99+ for a lot', async () => {
      await signedIn(0);
      const f = TestBed.createComponent(Header);
      f.detectChanges();
      await settle(f);
      expect(root(f).querySelector('#bell-count')).toBeNull();

      TestBed.inject(InboxStore).unread.set(250);
      await settle(f);
      expect(root(f).querySelector('#bell-count')!.textContent).toBe('99+');
    });
  });

  describe('the panel', () => {
    async function openPanel(f: ComponentFixture<NotificationBell>, items: InboxItem[], unread: number) {
      (root(f).querySelector('#bell') as HTMLElement).click();
      ctrl.expectOne((r) => r.url === BASE).flush({ unread, items });
      await settle(f);
    }

    it('lists the entries in the language of the person, new ones marked, and says when it is empty', async () => {
      await signedIn(2);
      const f = TestBed.createComponent(NotificationBell);
      f.detectChanges();
      await openPanel(f, [
        item('n1', 'APPLICATION_RECEIVED', { applicantName: 'Amine', opportunityTitle: 'Logo', opportunityId: 'o1' }),
        item('n2', 'CHAT_MESSAGE', { senderName: 'Cafe Nour', opportunityTitle: 'Web', applicationId: 'a1', count: 3 }, true),
      ], 2);

      const entries = root(f).querySelectorAll('.entry');
      expect(entries.length).toBe(2);
      expect(entries[0].textContent).toContain('Amine applied to');
      expect(entries[0].textContent).toContain('5 minutes ago');
      expect(entries[0].classList).toContain('new');
      expect(entries[1].textContent).toContain('Cafe Nour sent you 3 messages');
      expect(entries[1].classList).not.toContain('new');

      TestBed.inject(InboxStore).items.set([]);
      await settle(f);
      expect(root(f).querySelector('#bell-empty')).not.toBeNull();
    });

    it('opens the right screen, marks the entry read at once, and closes', async () => {
      await signedIn(1);
      const navigate = spyOn(TestBed.inject(Router), 'navigateByUrl').and.resolveTo(true);
      const f = TestBed.createComponent(NotificationBell);
      f.detectChanges();
      await openPanel(f, [item('n1', 'APPLICATION_RECEIVED', { applicantName: 'Amine', opportunityTitle: 'Logo', opportunityId: 'o1' })], 1);

      (root(f).querySelector('.entry') as HTMLElement).click();
      const read = ctrl.expectOne(`${BASE}/n1/read`);
      expect(read.request.method).toBe('POST');
      read.flush(null, { status: 204, statusText: 'No Content' });
      await settle(f);

      expect(navigate).toHaveBeenCalledWith('/app/opportunities/o1/applicants');
      expect(TestBed.inject(InboxStore).unread()).toBe(0);
      expect(root(f).querySelector('#bell-panel')).toBeNull();
    });

    it('marks everything read', async () => {
      await signedIn(2);
      const f = TestBed.createComponent(NotificationBell);
      f.detectChanges();
      await openPanel(f, [item('n1', 'JOB_COMPLETED', { applicationId: 'a1' }), item('n2', 'JOB_DELIVERED', { applicationId: 'a2' })], 2);

      (root(f).querySelector('#bell-all') as HTMLElement).click();
      ctrl.expectOne(`${BASE}/read-all`).flush(null, { status: 204, statusText: 'No Content' });
      await settle(f);

      expect(TestBed.inject(InboxStore).unread()).toBe(0);
      expect(root(f).querySelectorAll('.entry.new').length).toBe(0);
      expect(root(f).querySelector('#bell-all')).toBeNull();
    });

    it('closes with Escape or a click elsewhere, and says so when the list cannot be loaded', async () => {
      await signedIn(0);
      const f = TestBed.createComponent(NotificationBell);
      f.detectChanges();
      (root(f).querySelector('#bell') as HTMLElement).click();
      ctrl.expectOne((r) => r.url === BASE).flush({}, { status: 500, statusText: 'Server Error' });
      await settle(f);
      expect(root(f).querySelector('#bell-panel .note')!.textContent).toContain('could not be loaded');

      document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape' }));
      f.detectChanges();
      expect(root(f).querySelector('#bell-panel')).toBeNull();

      (root(f).querySelector('#bell') as HTMLElement).click();
      ctrl.expectOne((r) => r.url === BASE).flush({ unread: 0, items: [] });
      await settle(f);
      document.body.click();
      f.detectChanges();
      expect(root(f).querySelector('#bell-panel')).toBeNull();
    });
  });

  describe('the store', () => {
    it('asks again every minute while signed in, and stops and clears on sign-out', async () => {
      jasmine.clock().install();
      try {
        const store = TestBed.inject(AuthStore);
        store.set('tok', user());
        TestBed.inject(InboxStore);
        TestBed.tick();
        ctrl.expectOne(`${BASE}/unread-count`).flush({ unread: 1 });
        for (let i = 0; i < 5; i++) await Promise.resolve();
        expect(TestBed.inject(InboxStore).unread()).toBe(1);

        jasmine.clock().tick(60_000);
        ctrl.expectOne(`${BASE}/unread-count`).flush({ unread: 4 });
        for (let i = 0; i < 5; i++) await Promise.resolve();
        expect(TestBed.inject(InboxStore).unread()).toBe(4);

        store.clear();
        TestBed.tick();
        expect(TestBed.inject(InboxStore).unread()).toBe(0);
        jasmine.clock().tick(120_000);
        ctrl.expectNone(`${BASE}/unread-count`);
      } finally {
        jasmine.clock().uninstall();
      }
    });

    it('keeps the last number when a refresh fails', async () => {
      await signedIn(5);
      const inbox = TestBed.inject(InboxStore);
      const refresh = inbox.refreshCount();
      ctrl.expectOne(`${BASE}/unread-count`).flush({}, { status: 500, statusText: 'Server Error' });
      await refresh;
      expect(inbox.unread()).toBe(5);
    });
  });

  describe('sentences and links', () => {
    it('builds a link only from safe ids, never from stored text', () => {
      expect(inboxLink(item('1', 'CHAT_MESSAGE', { applicationId: 'abc-123' }))).toBe('/app/chat/abc-123');
      expect(inboxLink(item('1', 'CHAT_MESSAGE', { applicationId: '../../evil?x=1' }))).toBe('/app/chat');
      expect(inboxLink(item('1', 'APPLICATION_RECEIVED', {}))).toBe('/app/opportunities');
      expect(inboxLink(item('1', 'VERIFICATION_REJECTED'))).toBe('/app/verification');
      expect(inboxLink(item('1', 'COMPANY_VERIFICATION_APPROVED'))).toBe('/app/company/verification');
      expect(inboxLink(item('1', 'OPPORTUNITY_HIDDEN', { opportunityId: 'o1' }))).toBe('/app/opportunities');
    });

    it('has a sentence in every language for every kind of entry', () => {
      const i18n = TestBed.inject(I18n);
      const kinds = ['APPLICATION_RECEIVED', 'APPLICATION_ACCEPTED', 'CHAT_MESSAGE', 'JOB_DELIVERED', 'JOB_CHANGES_REQUESTED',
        'JOB_COMPLETED', 'OPPORTUNITY_HIDDEN', 'OPPORTUNITY_REMOVED', 'OPPORTUNITY_RESTORED', 'VERIFICATION_APPROVED',
        'VERIFICATION_REJECTED', 'COMPANY_VERIFICATION_APPROVED', 'COMPANY_VERIFICATION_REJECTED'];
      for (const lang of ['fr', 'en', 'ar'] as const) {
        i18n.set(lang);
        for (const type of kinds) {
          const { key, params } = inboxSentence(item('1', type, { opportunityTitle: 'T', applicantName: 'N' }));
          expect(i18n.has(key)).withContext(`${lang} ${key}`).toBeTrue();
          expect(i18n.t(key, params)).not.toMatch(/\{\w+\}/);
        }
      }
    });
  });
});
