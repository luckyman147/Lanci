import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { Component, provideZonelessChangeDetection } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { AuthStore } from '../../../core/auth/auth-store';
import { I18n } from '../../../core/i18n/i18n';
import { Home } from '../home';
import { Opportunities } from '../opportunities';
import { SCENE_LOADER } from '../stage/hero-stage';
import { Reveal, resetRevealForTests } from './reveal';

@Component({
  imports: [Reveal],
  template: `<div id="r" appReveal="120">card</div>`,
})
class Host {}

describe('landing sections', () => {
  const root = (f: ComponentFixture<unknown>) => f.nativeElement as HTMLElement;

  beforeEach(() => {
    localStorage.removeItem('lanci.lang');
    TestBed.configureTestingModule({
      providers: [
        provideZonelessChangeDetection(), provideRouter([]), provideHttpClient(), provideHttpClientTesting(),
        { provide: SCENE_LOADER, useValue: () => new Promise(() => undefined) }, // the 3D stage has its own tests
      ],
    });
    TestBed.inject(I18n).set('en');
  });

  afterEach(() => localStorage.removeItem('lanci.lang'));

  async function home(signedIn = false): Promise<ComponentFixture<Home>> {
    if (signedIn) {
      TestBed.inject(AuthStore).user.set({ id: 'u', email: 'a@b.tn', roles: ['STUDENT'], permissions: [], status: 'ACTIVE', mfa: false,
        profile: { firstName: 'A', lastName: 'B', displayName: 'A B', locale: 'en' } });
    }
    const f = TestBed.createComponent(Home);
    f.detectChanges();
    TestBed.inject(HttpTestingController).match(() => true).forEach((r) => r.flush({ items: [], total: 0, page: 0, size: 12 }));
    await f.whenStable();
    f.detectChanges();
    return f;
  }

  it('tells the story in order: stage, ticker, kinds of work, board, both sides, verification, how, questions, call to action', async () => {
    const f = await home();
    const order = ['app-hero-stage', 'app-ticker', 'app-work-index', 'app-opportunities', 'app-two-sides', 'app-verification-statement',
      '#how', 'app-faq', 'app-final-cta'];
    const positions = order.map((s) => [...root(f).querySelectorAll('main > *')].indexOf(root(f).querySelector(s)!));
    expect(positions.every((p) => p >= 0)).toBeTrue();
    expect([...positions].sort((a, b) => a - b)).toEqual(positions);
    expect(root(f).querySelectorAll('h1').length).toBe(1); // one page title
  });

  it('lists six kinds of work that open the board filtered, with the live count of open listings', async () => {
    const f = TestBed.createComponent(Home);
    f.detectChanges();
    const ctrl = TestBed.inject(HttpTestingController);
    const counts: Record<string, number> = { LOGO: 7, SOCIAL: 0, WEB: 3, PHOTO: 1, PRINT: 2, VIDEO: 4 };
    ctrl.match(() => true).forEach((r) => {
      const type = r.request.params.get('type');
      r.flush({ items: [], total: type ? (counts[type] ?? 0) : 0, page: 0, size: r.request.params.get('size') === '1' ? 1 : 12 });
    });
    await f.whenStable();
    f.detectChanges();
    const rows = [...root(f).querySelectorAll<HTMLAnchorElement>('app-work-index .index a')];
    expect(rows.map((a) => new URL(a.href).searchParams.get('type'))).toEqual(['LOGO', 'SOCIAL', 'WEB', 'PHOTO', 'PRINT', 'VIDEO']);
    expect(rows[0].querySelector('.open')?.textContent).toMatch(/7/);
  });

  it('shows no count when the marketplace cannot answer, rather than a wrong one', async () => {
    const f = TestBed.createComponent(Home);
    f.detectChanges();
    TestBed.inject(HttpTestingController).match(() => true).forEach((r) => r.flush('x', { status: 503, statusText: 'down' }));
    await f.whenStable();
    f.detectChanges();
    const open = root(f).querySelectorAll('app-work-index .open');
    expect(open.length).toBe(6);
    open.forEach((o) => expect(o.textContent).not.toMatch(/\d/));
  });

  it('has a four-fact ticker, two sign-up doors in the two-sides section and six questions', async () => {
    const f = await home();
    expect(root(f).querySelectorAll('app-ticker li').length).toBe(4);
    const roles = [...root(f).querySelectorAll<HTMLAnchorElement>('app-two-sides a.btn')].map((a) => new URL(a.href).searchParams.get('role'));
    expect(roles).toEqual(['STUDENT', 'BUSINESS']);
    expect(root(f).querySelectorAll('app-faq details').length).toBe(6);
    expect(root(f).querySelector('app-faq summary')?.textContent).toContain('Is LANCI free?');
  });

  it('closes with two sign-up buttons for a visitor and one link to the board for someone signed in', async () => {
    const visitor = await home();
    const roles = [...root(visitor).querySelectorAll<HTMLAnchorElement>('app-final-cta a.btn')].map((a) => new URL(a.href).searchParams.get('role'));
    expect(roles).toEqual(['STUDENT', 'BUSINESS']);
    visitor.destroy();

    TestBed.resetTestingModule();
    TestBed.configureTestingModule({
      providers: [provideZonelessChangeDetection(), provideRouter([]), provideHttpClient(), provideHttpClientTesting(),
        { provide: SCENE_LOADER, useValue: () => new Promise(() => undefined) }],
    });
    TestBed.inject(I18n).set('en');
    const member = await home(true);
    const links = root(member).querySelectorAll('app-final-cta a.btn');
    expect(links.length).toBe(1);
    expect(links[0].getAttribute('href')).toBe('/opportunities');
  });

  it('the board can start on one kind of work', async () => {
    const f = TestBed.createComponent(Opportunities);
    f.componentRef.setInput('initialType', 'LOGO');
    f.detectChanges();
    const ctrl = TestBed.inject(HttpTestingController);
    const request = ctrl.expectOne((r) => r.url === '/api/v1/opportunities');
    expect(request.request.params.get('type')).toBe('LOGO');
    request.flush({ items: [], total: 0, page: 0, size: 12 });
    await f.whenStable();
    f.detectChanges();
    expect(root(f).querySelector('#kind-LOGO')!.getAttribute('aria-checked')).toBe('true');
    expect(root(f).querySelector('#kind-all')!.getAttribute('aria-checked')).toBe('false');

    const g = TestBed.createComponent(Opportunities);
    g.componentRef.setInput('initialType', 'NOPE'); // an unknown value is ignored
    g.detectChanges();
    expect(ctrl.expectOne((r) => r.url === '/api/v1/opportunities').request.params.has('type')).toBeFalse();
  });
});

describe('reveal', () => {
  const originalObserver = window.IntersectionObserver;
  let callback: IntersectionObserverCallback;
  const observed: Element[] = [];

  beforeEach(() => {
    resetRevealForTests();
    observed.length = 0;
    window.IntersectionObserver = class {
      constructor(cb: IntersectionObserverCallback) { callback = cb; }
      observe(e: Element) { observed.push(e); }
      unobserve() {}
      disconnect() {}
    } as unknown as typeof IntersectionObserver;
    TestBed.configureTestingModule({ providers: [provideZonelessChangeDetection()] });
  });

  afterEach(() => {
    window.IntersectionObserver = originalObserver;
    resetRevealForTests();
  });

  it('fades an element in only when it scrolls into view', async () => {
    const f = TestBed.createComponent(Host);
    f.detectChanges();
    await f.whenStable();
    const el = f.nativeElement.querySelector('#r') as HTMLElement;
    expect(el.classList.contains('reveal')).toBeTrue();
    if (matchMedia('(prefers-reduced-motion: reduce)').matches) return pending('reduced motion shows everything at once');
    expect(el.style.getPropertyValue('--d')).toBe('120ms');
    expect(el.classList.contains('in')).toBeFalse();
    callback([{ target: el, isIntersecting: false } as unknown as IntersectionObserverEntry], {} as IntersectionObserver);
    expect(el.classList.contains('in')).toBeFalse();
    callback([{ target: el, isIntersecting: true } as unknown as IntersectionObserverEntry], {} as IntersectionObserver);
    expect(el.classList.contains('in')).toBeTrue();
    f.destroy();
  });

  it('never leaves content hidden when the browser stays silent (a background tab)', async () => {
    if (matchMedia('(prefers-reduced-motion: reduce)').matches) return pending('reduced motion shows everything at once');
    jasmine.clock().install();
    try {
      const f = TestBed.createComponent(Host);
      f.detectChanges();
      await f.whenStable();
      const el = f.nativeElement.querySelector('#r') as HTMLElement;
      expect(el.classList.contains('in')).toBeFalse();
      jasmine.clock().tick(1600);
      expect(el.classList.contains('in')).toBeTrue();
      f.destroy();
    } finally {
      jasmine.clock().uninstall();
    }
  });
});
