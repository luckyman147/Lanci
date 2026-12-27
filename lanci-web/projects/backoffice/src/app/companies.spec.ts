import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { UserView } from './core/models';
import { Session } from './core/session';
import { Companies } from './features/companies';

const BASE = '/api/v1/admin/verification/companies';
const REVIEWER: UserView = {
  id: 'r1', email: 'sana@lanci.tn', roles: ['REVIEWER'],
  permissions: ['verification:case:read', 'verification:decide', 'identity:document:open'], status: 'ACTIVE', mfa: true,
  profile: { firstName: 'Sana', lastName: 'Ayari', displayName: 'Sana A.', locale: 'en' },
};
const QUEUE = { rows: [{ id: 'c1', legalName: 'Cafe Nour SARL', taxId: '1234567A', submittedAt: '2026-12-20T10:00:00Z' }], pending: 1, decidedToday: 0 };
const CASE = {
  id: 'c1', status: 'PENDING', attempt: 1, submittedAt: '2026-12-20T10:00:00Z', ownerEmail: 'owner@cafe.tn',
  details: { legalName: 'Cafe Nour SARL', taxId: '1234567A', registryNumber: 'B01234562020', representativeName: 'Karim Ben Ali' },
  documents: [{ kind: 'REGISTRY_EXTRACT', fileName: 'extract.pdf', sizeBytes: 100 }, { kind: 'REPRESENTATIVE_ID', fileName: 'cin.jpg', sizeBytes: 100 }],
};

describe('back office: company verification', () => {
  let ctrl: HttpTestingController;
  const root = (f: ComponentFixture<unknown>) => f.nativeElement as HTMLElement;
  const settle = async (f: ComponentFixture<unknown>) => {
    await f.whenStable();
    await new Promise((resolve) => setTimeout(resolve));
    f.detectChanges();
  };

  async function open(): Promise<ComponentFixture<Companies>> {
    TestBed.inject(Session).user.set(REVIEWER);
    const f = TestBed.createComponent(Companies);
    f.detectChanges();
    ctrl.expectOne((r) => r.url === BASE).flush(QUEUE);
    await settle(f);
    return f;
  }

  beforeEach(() => {
    localStorage.removeItem('lanci.bo.session');
    TestBed.configureTestingModule({
      providers: [provideZonelessChangeDetection(), provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    });
    ctrl = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    ctrl.verify();
    localStorage.removeItem('lanci.bo.session');
  });

  it('lists the waiting companies and opens a case with its details and documents', async () => {
    const f = await open();
    expect(root(f).textContent).toContain('Cafe Nour SARL');
    expect(root(f).querySelector('#tab-pending')!.textContent).toContain('Pending (1)');

    (root(f).querySelector('#open-c1') as HTMLElement).click();
    ctrl.expectOne(`${BASE}/c1`).flush(CASE);
    await settle(f);

    const text = root(f).querySelector('#co-case')!.textContent!;
    expect(text).toContain('B01234562020');
    expect(text).toContain('Karim Ben Ali');
    expect(text).toContain('owner@cafe.tn');
    expect(root(f).querySelector('#doc-REGISTRY_EXTRACT')).not.toBeNull();
  });

  it('opens a document in a new tab through the API, so the opening is logged', async () => {
    const f = await open();
    (root(f).querySelector('#open-c1') as HTMLElement).click();
    ctrl.expectOne(`${BASE}/c1`).flush(CASE);
    await settle(f);

    const opener = spyOn(window, 'open');
    (root(f).querySelector('#doc-REGISTRY_EXTRACT') as HTMLElement).click();
    const request = ctrl.expectOne(`${BASE}/c1/documents/REGISTRY_EXTRACT`);
    expect(request.request.responseType).toBe('blob');
    request.flush(new Blob(['%PDF'], { type: 'application/pdf' }));
    await settle(f);

    expect(opener).toHaveBeenCalledWith(jasmine.stringMatching(/^blob:/), '_blank', 'noopener');
  });

  it('approves a case and refreshes the list', async () => {
    const f = await open();
    (root(f).querySelector('#open-c1') as HTMLElement).click();
    ctrl.expectOne(`${BASE}/c1`).flush(CASE);
    await settle(f);

    (root(f).querySelector('#co-approve') as HTMLElement).click();
    const approve = ctrl.expectOne(`${BASE}/c1/approve`);
    expect(approve.request.method).toBe('POST');
    approve.flush(null, { status: 204, statusText: 'No Content' });
    await settle(f);
    ctrl.expectOne((r) => r.url === BASE).flush({ rows: [], pending: 0, decidedToday: 1 });
    await settle(f);

    expect(root(f).querySelector('#co-done')!.textContent).toContain('Approved');
    expect(root(f).querySelector('#co-case')).toBeNull();
    expect(root(f).querySelector('#tab-decided')!.textContent).toContain('Decided today (1)');
  });

  it('rejects with the chosen reason and a note', async () => {
    const f = await open();
    (root(f).querySelector('#open-c1') as HTMLElement).click();
    ctrl.expectOne(`${BASE}/c1`).flush(CASE);
    await settle(f);

    const reason = root(f).querySelector('#co-reason') as HTMLSelectElement;
    reason.value = 'NOT_REGISTERED';
    reason.dispatchEvent(new Event('change'));
    const note = root(f).querySelector('#co-note') as HTMLTextAreaElement;
    note.value = 'We cannot find this tax number.';
    note.dispatchEvent(new Event('input'));
    f.detectChanges();
    (root(f).querySelector('#co-reject') as HTMLElement).click();
    const reject = ctrl.expectOne(`${BASE}/c1/reject`);
    expect(reject.request.body).toEqual({ reason: 'NOT_REGISTERED', note: 'We cannot find this tax number.' });
    reject.flush(null, { status: 204, statusText: 'No Content' });
    await settle(f);
    ctrl.expectOne((r) => r.url === BASE).flush({ rows: [], pending: 0, decidedToday: 1 });
    await settle(f);

    expect(root(f).querySelector('#co-done')!.textContent).toContain('Rejected');
  });

  it('shows a decided case without the decision buttons', async () => {
    const f = await open();
    (root(f).querySelector('#open-c1') as HTMLElement).click();
    ctrl.expectOne(`${BASE}/c1`).flush({ ...CASE, status: 'APPROVED' });
    await settle(f);

    expect(root(f).querySelector('#co-approve')).toBeNull();
    expect(root(f).querySelector('#co-decided')!.textContent).toContain('approved');
  });
});
