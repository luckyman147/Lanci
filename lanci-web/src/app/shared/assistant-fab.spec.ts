import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { Role, UserView } from '../core/api/models';
import { AuthStore } from '../core/auth/auth-store';
import { I18n } from '../core/i18n/i18n';
import { AssistantFab } from './assistant-fab';
import { Header } from './header';

const user = (role: Role, permissions: string[]): UserView => ({
  id: '1', email: 'a@b.tn', roles: [role], permissions, status: 'ACTIVE', mfa: false,
  profile: { firstName: 'Yosri', lastName: 'Ben Salah', displayName: 'Yosri B.', locale: 'en' },
});

/** The AI assistant as a floating chat button on every screen. */
describe('assistant floating button', () => {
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

  it('is not shown to a visitor who is signed out', () => {
    const f = TestBed.createComponent(AssistantFab);
    f.detectChanges();
    expect(root(f).querySelector('#ai-fab')).toBeNull();
  });

  it('is not shown to an account that may not use the assistant', () => {
    TestBed.inject(AuthStore).set('tok', user('BUSINESS', ['profile:own:read']));
    const f = TestBed.createComponent(AssistantFab);
    f.detectChanges();
    expect(root(f).querySelector('#ai-fab')).toBeNull();
  });

  it('opens a small chat window on click, loads the conversations once, and closes again', async () => {
    TestBed.inject(AuthStore).set('tok', user('STUDENT', ['ai:chat:use']));
    const f = TestBed.createComponent(AssistantFab);
    f.detectChanges();
    expect(root(f).querySelector('#ai-popup')).toBeNull();

    (root(f).querySelector('#ai-fab') as HTMLElement).click();
    ctrl.match((r) => r.url.startsWith('/api/v1/ai/')).forEach((r) => r.flush(r.request.url.endsWith('usage') ? { remaining: 30, limit: 30 } : []));
    await settle(f);
    expect(root(f).querySelector('#ai-popup app-chat-panel')).not.toBeNull();
    expect(root(f).querySelector('#ai-fab')!.getAttribute('aria-expanded')).toBe('true');
    expect(root(f).querySelector('#ai-popup a.full')!.getAttribute('href')).toBe('/app/assistant');

    (root(f).querySelector('#ai-close') as HTMLElement).click();
    f.detectChanges();
    expect(root(f).querySelector('#ai-popup')).toBeNull();

    (root(f).querySelector('#ai-fab') as HTMLElement).click(); // reopening loads nothing again
    f.detectChanges();
    expect(root(f).querySelector('#ai-popup')).not.toBeNull();
  });

  it('is gone from the header menu', () => {
    TestBed.inject(AuthStore).set('tok', user('STUDENT', ['ai:chat:use']));
    const f = TestBed.createComponent(Header);
    f.detectChanges();
    const links = Array.from(root(f).querySelectorAll('a')).map((a) => a.getAttribute('href'));
    expect(links).not.toContain('/app/assistant');
    TestBed.tick();
    ctrl.match('/api/v1/auth/me/inbox/unread-count').forEach((r) => r.flush({ unread: 0 })); // the bell asks once
  });
});
