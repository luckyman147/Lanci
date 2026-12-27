import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { VerificationState } from '../../core/api/models';
import { I18n } from '../../core/i18n/i18n';
import { VerificationDetailsPage } from './details-page';
import { VerificationDocumentsPage } from './documents-page';
import { VerificationStatusPage } from './status-page';
import { VerificationStore } from './verification-store';

const BASE = '/api/v1/verification/me';

const draft = (extra: Partial<VerificationState> = {}): VerificationState => ({
  status: 'DRAFT', attempt: 1, attemptsBeforeSeniorReview: 3, currentPrivacyVersion: '1.0', documents: [],
  details: { fullName: 'Yosri Ben Salah', cin: '01234567', birthDate: '2005-03-14', phone: '+216 20 123 456',
    school: 'ISTICOM Sousse', fieldOfStudy: 'Computer science', studentNumber: 'X1', academicYear: '2026/2027',
    cardExpiry: '2027-09-30' },
  ...extra,
});

async function settle<T>(fixture: ComponentFixture<T>): Promise<void> {
  await fixture.whenStable();
  await new Promise((resolve) => setTimeout(resolve, 0));
  fixture.detectChanges();
}

describe('student verification', () => {
  let ctrl: HttpTestingController;
  let router: Router;

  beforeEach(() => {
    localStorage.removeItem('lanci.lang');
    TestBed.configureTestingModule({
      providers: [provideZonelessChangeDetection(), provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    });
    ctrl = TestBed.inject(HttpTestingController);
    router = TestBed.inject(Router);
    spyOn(router, 'navigateByUrl').and.resolveTo(true);
    TestBed.inject(I18n).set('en');
  });

  afterEach(() => {
    ctrl.verify();
    localStorage.removeItem('lanci.lang');
  });

  async function open<T>(component: new () => T, state: VerificationState): Promise<ComponentFixture<T>> {
    const fixture = TestBed.createComponent(component);
    fixture.detectChanges();
    // the school and field lists are asked for by the details page; here staff offer nothing, so the built-in ones stay
    ctrl.match((r) => r.url.startsWith('/api/v1/lists/')).forEach((r) => r.flush([]));
    ctrl.expectOne(BASE).flush(state);
    await settle(fixture);
    return fixture;
  }

  const text = (f: ComponentFixture<unknown>) => (f.nativeElement as HTMLElement).textContent ?? '';

  it('refuses a form with problems before calling the server and shows them next to the fields', async () => {
    const f = await open(VerificationDetailsPage, { ...draft(), status: 'NOT_STARTED', details: undefined });
    const el = f.nativeElement as HTMLElement;
    (el.querySelector('#cin') as HTMLInputElement).value = '123';
    (el.querySelector('#cin') as HTMLInputElement).dispatchEvent(new Event('input'));
    (el.querySelector('form') as HTMLFormElement).dispatchEvent(new Event('submit'));
    await settle(f);

    expect(text(f)).toContain('The CIN number must be exactly 8 digits.');
    expect(text(f)).toContain('This field is required.');
    ctrl.expectNone(`${BASE}/details`);
  });

  it('shows what the server found wrong under each field (an expired card)', async () => {
    const f = await open(VerificationDetailsPage, draft());
    (f.nativeElement.querySelector('form') as HTMLFormElement).dispatchEvent(new Event('submit'));
    await settle(f);
    ctrl.expectOne(`${BASE}/details`).flush(
      { code: 'VALIDATION_FAILED', errors: [{ field: 'cardExpiry', code: 'CARD_EXPIRED', message: 'x' }] },
      { status: 422, statusText: 'Unprocessable' });
    await settle(f);

    expect(text(f)).toContain('This card has expired.');
    expect(router.navigateByUrl).not.toHaveBeenCalledWith('/app/verification/documents');
  });

  it('moves on to the documents once the details are saved', async () => {
    const f = await open(VerificationDetailsPage, draft());
    (f.nativeElement.querySelector('form') as HTMLFormElement).dispatchEvent(new Event('submit'));
    await settle(f);
    ctrl.expectOne(`${BASE}/details`).flush(draft());
    await settle(f);
    expect(router.navigateByUrl).toHaveBeenCalledWith('/app/verification/documents');
  });

  it('turns a refused upload into a clear message and keeps the other files', async () => {
    const consent = { version: '1.0', acceptedAt: '2026-12-14T09:00:00Z' };
    const f = await open(VerificationDocumentsPage, draft({ consent }));
    const store = TestBed.inject(VerificationStore);
    const pick = (f.componentInstance as unknown as { pick(k: string, file: File): Promise<void> }).pick.bind(f.componentInstance);

    const upload = pick('CIN_BACK', new File([new Uint8Array(10)], 'back.jpg', { type: 'image/jpeg' }));
    await new Promise((resolve) => setTimeout(resolve, 0));
    const request = ctrl.expectOne(`${BASE}/documents`);
    expect((request.request.body as FormData).get('kind')).toBe('CIN_BACK');
    request.flush({ code: 'FILE_REJECTED', errors: [{ field: 'file', code: 'TOO_BLURRY', message: 'x' }] },
      { status: 422, statusText: 'Unprocessable' });
    await upload;
    await settle(f);

    expect(text(f)).toContain('The photo is not sharp.');
    expect(store.state()?.documents).toEqual([]);
  });

  it('says a refused picture is not the right card, with advice to retake it', async () => {
    const consent = { version: '1.0', acceptedAt: '2026-12-14T09:00:00Z' };
    const f = await open(VerificationDocumentsPage, draft({ consent }));
    const pick = (f.componentInstance as unknown as { pick(k: string, file: File): Promise<void> }).pick.bind(f.componentInstance);

    const upload = pick('CIN_FRONT', new File([new Uint8Array(10)], 'front.jpg', { type: 'image/jpeg' }));
    await new Promise((resolve) => setTimeout(resolve, 0));
    ctrl.expectOne(`${BASE}/documents`).flush({ code: 'FILE_REJECTED', errors: [{ field: 'file', code: 'NOT_A_CARD', message: 'x' }] },
      { status: 422, statusText: 'Unprocessable' });
    await upload;
    await settle(f);

    expect(text(f)).toContain('does not look like the right card');
  });

  it('warns, without blocking, when the name or the CIN was not found on an accepted photo', async () => {
    const consent = { version: '1.0', acceptedAt: '2026-12-14T09:00:00Z' };
    const doc = (kind: 'CIN_FRONT' | 'STUDENT_CARD', ocr: object) => ({ kind, fileName: kind + '.jpg', contentType: 'image/jpeg',
      sizeBytes: 1000, uploadedAt: '2026-12-14T09:00:00Z', ocr });
    const f = await open(VerificationDocumentsPage, draft({ consent, documents: [
      doc('CIN_FRONT', { status: 'READ', nameFound: false, cinFound: false }),
      doc('STUDENT_CARD', { status: 'READ', nameFound: true }),
    ] as never }));

    const warnings = Array.from((f.nativeElement as HTMLElement).querySelectorAll('.small.warn')).map((e) => e.textContent);
    expect(warnings.length).toBe(2);
    expect(warnings[0]).toContain('could not find your name');
    expect(warnings[1]).toContain('could not find the CIN number');
    expect((f.nativeElement as HTMLElement).querySelectorAll('.tag.ok').length).toBe(2); // still accepted
  });

  it('shows no warning when the photo was not read at all', async () => {
    const consent = { version: '1.0', acceptedAt: '2026-12-14T09:00:00Z' };
    const f = await open(VerificationDocumentsPage, draft({ consent, documents: [{ kind: 'CIN_FRONT', fileName: 'a.jpg',
      contentType: 'image/jpeg', sizeBytes: 1000, uploadedAt: '2026-12-14T09:00:00Z', ocr: { status: 'NOT_READ' } }] as never }));
    expect((f.nativeElement as HTMLElement).querySelectorAll('.small.warn').length).toBe(0);
  });

  it('checks size and type in the browser before sending anything', async () => {
    const consent = { version: '1.0', acceptedAt: '2026-12-14T09:00:00Z' };
    const f = await open(VerificationDocumentsPage, draft({ consent }));
    const pick = (f.componentInstance as unknown as { pick(k: string, file: File): Promise<void> }).pick.bind(f.componentInstance);

    await pick('CIN_FRONT', new File(['hello'], 'notes.txt', { type: 'text/plain' }));
    await pick('CIN_BACK', new File([new Uint8Array(5 * 1024 * 1024 + 1)], 'big.jpg', { type: 'image/jpeg' }));
    await settle(f);

    expect(text(f)).toContain('Use a JPG, PNG or PDF file.');
    expect(text(f)).toContain('The file is larger than 5 MB.');
    ctrl.expectNone(`${BASE}/documents`);
  });

  it('keeps the upload zones closed and Submit disabled until the privacy notice is accepted', async () => {
    const f = await open(VerificationDocumentsPage, draft());
    const submit = [...(f.nativeElement as HTMLElement).querySelectorAll('button')]
      .find((b) => b.textContent?.includes('Submit for review')) as HTMLButtonElement;
    expect(submit.disabled).toBeTrue();
    expect(text(f)).toContain('Accept the privacy notice to submit your documents.');
    expect((f.nativeElement.querySelector('input[type=file]') as HTMLInputElement).disabled).toBeTrue();
  });

  it('tells a student whose documents are with a reviewer what happens next', async () => {
    const f = await open(VerificationStatusPage, { ...draft(), status: 'PENDING', submittedAt: '2026-12-14T09:30:00Z' });
    expect(text(f)).toContain('We have your documents');
    expect(text(f)).toContain('Target:');
  });

  it('shows a verified student their school and the date the card runs out', async () => {
    const f = await open(VerificationStatusPage, { ...draft(), status: 'APPROVED', validUntil: '2027-09-30' });
    expect(text(f)).toContain('You are a verified student');
    expect(text(f)).toContain('ISTICOM Sousse');
    expect(text(f)).toContain('2027');
  });

  it('shows a refused student the reviewer reason and lets them start again', async () => {
    const f = await open(VerificationStatusPage, { ...draft(), status: 'REJECTED', attempt: 1,
      decision: { reasonCode: 'EXPIRED_CARD', note: 'The card shows 2025/2026', decidedAt: '2026-12-15T09:00:00Z' } });
    expect(text(f)).toContain('Reason: Card expired');
    expect(text(f)).toContain('The card shows 2025/2026');
    expect(text(f)).toContain('Attempt 1 of 3');

    ([...(f.nativeElement as HTMLElement).querySelectorAll('button')].find((b) => b.textContent?.includes('Fix and submit again')) as HTMLButtonElement).click();
    await new Promise((resolve) => setTimeout(resolve, 0));
    ctrl.expectOne(`${BASE}/restart`).flush(draft({ attempt: 2 }));
    await settle(f);
    expect(router.navigateByUrl).toHaveBeenCalledWith('/app/verification/details');
  });
});
