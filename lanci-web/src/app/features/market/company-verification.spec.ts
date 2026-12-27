import { HttpEventType, provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { CompanyVerificationState, Role, UserView } from '../../core/api/models';
import { AuthStore } from '../../core/auth/auth-store';
import { I18n } from '../../core/i18n/i18n';
import { VerificationSettings } from '../account/verification-settings';
import { Opportunities } from '../home/opportunities';
import { CompanyVerification } from './company-verification';
import { MyOpportunities } from './my-opportunities';
import { OpportunityFormPage } from './opportunity-form';

const BASE = '/api/v1/verification/company/me';
const DETAILS = { legalName: 'Cafe Nour SARL', taxId: '1234567A', registryNumber: 'B01234562020', representativeName: 'Karim Ben Ali' };
const state = (extra: Partial<CompanyVerificationState> = {}): CompanyVerificationState => ({
  status: 'NOT_STARTED', attempt: 0, currentPrivacyVersion: '1.0', documents: [], ...extra,
});
const business = (): UserView => ({
  id: 'b1', email: 'b@x.tn', roles: ['BUSINESS' as Role], permissions: ['business:own:manage', 'profile:own:read'], status: 'ACTIVE', mfa: false,
  profile: { firstName: 'Karim', lastName: 'Ben Ali', displayName: 'Karim B.', locale: 'en' },
});

/** A business verifies its company: details, notice, two documents, then a reviewer decides. */
describe('company verification', () => {
  let ctrl: HttpTestingController;
  const root = (f: ComponentFixture<unknown>) => f.nativeElement as HTMLElement;
  const settle = async (f: ComponentFixture<unknown>) => {
    await f.whenStable();
    await new Promise((resolve) => setTimeout(resolve));
    f.detectChanges();
  };
  const type = (f: ComponentFixture<unknown>, selector: string, value: string) => {
    const e = root(f).querySelector(selector) as HTMLInputElement;
    e.value = value;
    e.dispatchEvent(new Event('input'));
  };
  const choose = (f: ComponentFixture<unknown>, selector: string, file: File) => {
    const input = root(f).querySelector(selector) as HTMLInputElement;
    const data = new DataTransfer();
    data.items.add(file);
    input.files = data.files;
    input.dispatchEvent(new Event('change'));
  };

  async function open(initial: CompanyVerificationState): Promise<ComponentFixture<CompanyVerification>> {
    const f = TestBed.createComponent(CompanyVerification);
    f.detectChanges();
    ctrl.expectOne(BASE).flush(initial);
    await settle(f);
    return f;
  }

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

  it('walks a business through details, the notice, both documents and the submission', async () => {
    const f = await open(state());
    expect(root(f).querySelector('#cv2-details')).not.toBeNull();
    expect(root(f).querySelector('#cv2-docs')).toBeNull(); // documents come after the details

    type(f, '#cv2-legalName', DETAILS.legalName);
    type(f, '#cv2-taxId', DETAILS.taxId);
    type(f, '#cv2-registryNumber', DETAILS.registryNumber);
    type(f, '#cv2-representativeName', DETAILS.representativeName);
    root(f).querySelector('#cv2-details')!.dispatchEvent(new Event('submit', { cancelable: true }));
    const put = ctrl.expectOne(`${BASE}/details`);
    expect(put.request.method).toBe('PUT');
    expect(put.request.body).toEqual(DETAILS);
    put.flush(state({ status: 'DRAFT', attempt: 1, details: DETAILS }));
    await settle(f);

    expect((root(f).querySelector('#cv2-file-REGISTRY_EXTRACT') as HTMLInputElement).disabled).toBeTrue(); // notice first
    (root(f).querySelector('#cv2-consent') as HTMLElement).click();
    const consent = ctrl.expectOne(`${BASE}/consent`);
    expect(consent.request.body).toEqual({ version: '1.0' });
    const withConsent = state({ status: 'DRAFT', attempt: 1, details: DETAILS, consent: { version: '1.0', acceptedAt: '2026-12-20T10:00:00Z' } });
    consent.flush(withConsent);
    await settle(f);
    expect((root(f).querySelector('#cv2-submit') as HTMLButtonElement).disabled).toBeTrue();

    choose(f, '#cv2-file-REGISTRY_EXTRACT', new File([new Uint8Array(20)], 'extract.pdf', { type: 'application/pdf' }));
    await settle(f);
    const first = ctrl.expectOne(`${BASE}/documents`);
    expect((first.request.body as FormData).get('kind')).toBe('REGISTRY_EXTRACT');
    first.event({ type: HttpEventType.UploadProgress, loaded: 10, total: 20 });
    await settle(f);
    expect(root(f).querySelector('.up')!.textContent).toContain('extract.pdf');
    expect(root(f).querySelector('.up')!.textContent).toContain('50%');
    first.flush({ ...withConsent, documents: [{ kind: 'REGISTRY_EXTRACT', fileName: 'extract.pdf', sizeBytes: 20 }] });
    await settle(f);

    choose(f, '#cv2-file-REPRESENTATIVE_ID', new File([new Uint8Array(20)], 'cin.jpg', { type: 'image/jpeg' }));
    await settle(f);
    ctrl.expectOne(`${BASE}/documents`).flush({ ...withConsent, documents: [
      { kind: 'REGISTRY_EXTRACT', fileName: 'extract.pdf', sizeBytes: 20 }, { kind: 'REPRESENTATIVE_ID', fileName: 'cin.jpg', sizeBytes: 20 }] });
    await settle(f);
    expect(root(f).querySelector('progress')).toBeNull();
    expect((root(f).querySelector('#cv2-submit') as HTMLButtonElement).disabled).toBeFalse();

    (root(f).querySelector('#cv2-submit') as HTMLElement).click();
    ctrl.expectOne(`${BASE}/submit`).flush(state({ status: 'PENDING', attempt: 1, details: DETAILS, submittedAt: '2026-12-20T10:05:00Z' }));
    await settle(f);
    expect(root(f).querySelector('#cv2-pending')).not.toBeNull();
    expect(root(f).querySelector('#cv2-details')).toBeNull();
  });

  it('shows the server problems of the form next to their fields', async () => {
    const f = await open(state());
    type(f, '#cv2-taxId', '123');
    root(f).querySelector('#cv2-details')!.dispatchEvent(new Event('submit', { cancelable: true }));
    ctrl.expectOne(`${BASE}/details`).flush({ code: 'VALIDATION_FAILED', errors: [
      { field: 'taxId', code: 'TAX_ID_FORMAT', message: 'x' }, { field: 'legalName', code: 'REQUIRED', message: 'x' }] },
      { status: 422, statusText: 'Unprocessable Entity' });
    await settle(f);

    const messages = Array.from(root(f).querySelectorAll('.error-text')).map((e) => e.textContent!.trim());
    expect(messages).toContain('The tax number must have 7 digits and a letter, for example 1234567A.');
    expect(messages).toContain('This field is required.');
    expect(root(f).querySelector('.alert.error')).toBeNull(); // the page-level message stays for other problems
  });

  it('refuses a file of the wrong type or size before sending anything', async () => {
    const consent = { version: '1.0', acceptedAt: '2026-12-20T10:00:00Z' };
    const f = await open(state({ status: 'DRAFT', attempt: 1, details: DETAILS, consent }));

    choose(f, '#cv2-file-REGISTRY_EXTRACT', new File(['x'], 'notes.txt', { type: 'text/plain' }));
    await settle(f);
    expect(root(f).querySelector('.alert.error')!.textContent).toContain('Use a JPG, PNG or PDF file.');
    ctrl.expectNone(`${BASE}/documents`);
  });

  it('shows why a case was rejected and lets the business start again', async () => {
    const f = await open(state({ status: 'REJECTED', attempt: 1, details: DETAILS,
      decision: { reasonCode: 'UNREADABLE', note: 'The stamp is cut off.', decidedAt: '2026-12-20T11:00:00Z' } }));

    expect(root(f).querySelector('#cv2-rejected')!.textContent).toContain('document not readable');
    expect(root(f).querySelector('#cv2-rejected')!.textContent).toContain('The stamp is cut off.');
    (root(f).querySelector('#cv2-restart') as HTMLElement).click();
    ctrl.expectOne(`${BASE}/restart`).flush(state({ status: 'DRAFT', attempt: 2, details: DETAILS }));
    await settle(f);

    expect(root(f).querySelector('#cv2-rejected')).toBeNull();
    expect((root(f).querySelector('#cv2-legalName') as HTMLInputElement).value).toBe('Cafe Nour SARL'); // details are kept
  });

  it('shows an approved company until when it holds, with a way to publish', async () => {
    const f = await open(state({ status: 'APPROVED', attempt: 1, details: DETAILS, validUntil: '2027-12-20T00:00:00Z' }));

    expect(root(f).querySelector('#cv2-approved')!.textContent).toContain('Your company is verified');
    expect(root(f).querySelector('#cv2-approved')!.textContent).toContain('2027');
    expect(root(f).querySelector('#cv2-approved a')!.getAttribute('href')).toBe('/app/opportunities/new');
  });

  describe('around the page', () => {
    it('tells a business with an unverified company, in its opportunities list, to verify it', async () => {
      TestBed.inject(AuthStore).set('tok', business());
      const f = TestBed.createComponent(MyOpportunities);
      f.detectChanges();
      ctrl.expectOne('/api/v1/business/opportunities').flush([]);
      await settle(f);
      ctrl.expectOne('/api/v1/company/me').flush({ name: 'Cafe', sector: 's', city: 'c', description: 'd', verified: false });
      await settle(f);

      expect(root(f).querySelector('#mo-unverified')!.querySelector('a')!.getAttribute('href')).toBe('/app/company/verification');
    });

    it('shows no banner once the company is verified', async () => {
      TestBed.inject(AuthStore).set('tok', business());
      const f = TestBed.createComponent(MyOpportunities);
      f.detectChanges();
      ctrl.expectOne('/api/v1/business/opportunities').flush([]);
      await settle(f);
      ctrl.expectOne('/api/v1/company/me').flush({ name: 'Cafe', sector: 's', city: 'c', description: 'd', verified: true });
      await settle(f);

      expect(root(f).querySelector('#mo-unverified')).toBeNull();
    });

    it('explains a refused publication and links to the verification', async () => {
      const f = TestBed.createComponent(OpportunityFormPage);
      f.detectChanges();
      root(f).querySelector('form')!.dispatchEvent(new Event('submit', { cancelable: true }));
      ctrl.expectOne('/api/v1/business/opportunities').flush({ code: 'COMPANY_NOT_VERIFIED' }, { status: 403, statusText: 'Forbidden' });
      await settle(f);

      expect(root(f).querySelector('.alert.error')!.textContent).toContain('Verify your company before publishing');
      expect(root(f).querySelector('#verify-link')!.getAttribute('href')).toBe('/app/company/verification');
    });

    it('marks the opportunities of a verified company on the board', async () => {
      const f = TestBed.createComponent(Opportunities);
      f.detectChanges();
      const item = (id: string, verified: boolean) => ({
        id, title: `Job ${id}`, description: 'd', type: 'LOGO', mode: 'REMOTE', city: 'Tunis', deadline: '2099-01-01',
        status: 'ACTIVE', companyName: 'Cafe', companySector: 's', companyVerified: verified, createdAt: '2026-12-01T10:00:00Z',
      });
      ctrl.expectOne((r) => r.url === '/api/v1/opportunities').flush({ items: [item('a', true), item('b', false)], total: 2, page: 0, size: 12 });
      await settle(f);

      const cards = root(f).querySelectorAll('li.card');
      expect(cards[0].querySelector('.verified')!.textContent).toContain('Verified company');
      expect(cards[1].querySelector('.verified')).toBeNull();
    });

    it('shows a business its company verification in the settings', async () => {
      TestBed.inject(AuthStore).set('tok', business());
      const f = TestBed.createComponent(VerificationSettings);
      f.detectChanges();
      ctrl.expectOne(BASE).flush(state({ status: 'PENDING', attempt: 1, details: DETAILS }));
      await settle(f);

      expect(root(f).querySelector('#sv-company-card')!.getAttribute('data-status')).toBe('PENDING');
      expect(root(f).querySelector('#sv-company-open')!.getAttribute('href')).toBe('/app/company/verification');
      expect(root(f).querySelector('#sv-students-only')).toBeNull();
    });
  });
});
