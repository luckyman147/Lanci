import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { I18n } from '../../core/i18n/i18n';
import { Opportunities } from '../home/opportunities';

const inDays = (n: number) => new Date(Date.now() + n * 86_400_000).toISOString();
const item = (id: string, days: number, extra: object = {}) => ({
  id, title: `Job ${id}`, description: 'd', type: 'LOGO', mode: 'REMOTE', city: 'Tunis', budgetMin: 300, budgetMax: 500,
  deadline: inDays(days), status: 'ACTIVE', companyName: 'Cafe Nour', companySector: 'Food', createdAt: '2026-12-01T10:00:00Z', ...extra,
});

/** The board of opportunities: type tabs, plain cards (type, title, company, budget, time left) and a loading state. */
describe('opportunities board design', () => {
  let ctrl: HttpTestingController;
  const root = (f: ComponentFixture<unknown>) => f.nativeElement as HTMLElement;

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

  async function open(items: object[]): Promise<ComponentFixture<Opportunities>> {
    const f = TestBed.createComponent(Opportunities);
    f.detectChanges();
    expect(root(f).querySelectorAll('.sk').length).toBe(6); // placeholders while the first answer is awaited
    expect(root(f).querySelector('li.card')).toBeNull();
    ctrl.expectOne((r) => r.url === '/api/v1/opportunities').flush({ items, total: items.length, page: 0, size: 12 });
    await f.whenStable();
    f.detectChanges();
    return f;
  }

  it('shows a card per opportunity with its type, company, city, budget and the time left, and no placeholders', async () => {
    const f = await open([item('o1', 2), item('o2', 20, { type: 'VIDEO', mode: 'ONSITE', budgetMin: 800, budgetMax: 800 })]);

    expect(root(f).querySelectorAll('.sk').length).toBe(0);
    const cards = root(f).querySelectorAll('li.card');
    expect(cards.length).toBe(2);
    expect(cards[0].querySelector('.kind')!.textContent).toContain('Logo');
    expect(cards[1].querySelector('.kind')!.textContent).toContain('Video');
    expect(cards[0].querySelector('.company')!.textContent).toContain('Cafe Nour · Tunis');
    expect(cards[0].querySelector('.price')!.textContent).toContain('300');
    expect(cards[0].querySelector('h3 a')!.getAttribute('href')).toBe('/opportunities/o1');
  });

  it('says how long is left: urgent when close, the date when far, closing today on the last day', async () => {
    const f = await open([item('a', 0), item('b', 2), item('c', 6), item('d', 30)]);
    const when = Array.from(root(f).querySelectorAll('.when')).map((e) => e.textContent!.trim());

    expect(when[0]).toBe('Closing today');
    expect(when[1]).toBe('2 days left');
    expect(when[2]).toBe('6 days left');
    expect(when[3]).toMatch(/^By /);
    const urgent = Array.from(root(f).querySelectorAll('.when')).map((e) => e.classList.contains('urgent'));
    expect(urgent).toEqual([true, true, false, false]);
  });

  it('filters by type with the tabs, and the chosen one is marked', async () => {
    const f = await open([item('o1', 5)]);
    expect(root(f).querySelector('#kind-all')!.getAttribute('aria-checked')).toBe('true');

    (root(f).querySelector('#kind-WEB') as HTMLElement).click();
    f.detectChanges();
    const request = ctrl.expectOne((r) => r.url === '/api/v1/opportunities');
    expect(request.request.params.get('type')).toBe('WEB');
    request.flush({ items: [], total: 0, page: 0, size: 12 });
    await f.whenStable();
    f.detectChanges();

    expect(root(f).querySelector('#kind-WEB')!.getAttribute('aria-checked')).toBe('true');
    expect(root(f).querySelector('#kind-all')!.getAttribute('aria-checked')).toBe('false');
    expect(root(f).querySelector('#opp-count')!.textContent).toContain('0');
  });
});
