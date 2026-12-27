import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { Opportunity, Page, UserView } from '../../core/api/models';
import { AuthStore } from '../../core/auth/auth-store';
import { I18n } from '../../core/i18n/i18n';
import { Opportunities } from '../home/opportunities';
import { VerificationStore } from '../verification/verification-store';
import { ApplicantsPage } from './applicants-page';
import { OpportunityDetail } from './opportunity-detail';

const OPP: Opportunity = {
  id: 'o1', title: 'Logo for a café', description: 'A logo please.', type: 'LOGO', mode: 'REMOTE', city: 'Tunis',
  budgetMin: 300, budgetMax: 500, deadline: '2027-01-20', status: 'ACTIVE', companyName: 'Café El Medina',
  companySector: 'Food', createdAt: '2026-12-01T10:00:00Z',
};
const page = (items: Opportunity[], total = items.length): Page<Opportunity> => ({ items, total, page: 0, size: 12 });
const user = (role: 'STUDENT' | 'BUSINESS'): UserView => ({ id: 'u', email: 'a@b.tn', roles: [role], permissions: [], status: 'ACTIVE',
  mfa: false, profile: { firstName: 'A', lastName: 'B', displayName: 'A B', locale: 'en' } });

async function settle<T>(f: ComponentFixture<T>): Promise<void> {
  await f.whenStable();
  await new Promise((resolve) => setTimeout(resolve, 0));
  f.detectChanges();
}

describe('marketplace screens', () => {
  let ctrl: HttpTestingController;
  const text = (f: ComponentFixture<unknown>) => (f.nativeElement as HTMLElement).textContent ?? '';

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

  it('shows the real opportunities, each linking to its page, and no example note', async () => {
    const f = TestBed.createComponent(Opportunities);
    f.detectChanges();
    ctrl.expectOne((r) => r.url === '/api/v1/opportunities').flush(page([OPP]));
    await settle(f);

    expect(text(f)).toContain('Logo for a café');
    expect(text(f)).toContain('300 – 500 TND');
    expect(text(f)).not.toContain('Examples of projects');
    expect((f.nativeElement as HTMLElement).querySelector('li.card h3 a')?.getAttribute('href')).toBe('/opportunities/o1');
  });

  it('falls back to labelled examples when the marketplace has nothing and nobody searched', async () => {
    const f = TestBed.createComponent(Opportunities);
    f.detectChanges();
    ctrl.expectOne((r) => r.url === '/api/v1/opportunities').flush(page([], 0));
    await settle(f);
    expect(text(f)).toContain('Examples of projects');
    expect((f.nativeElement as HTMLElement).querySelectorAll('li.card').length).toBe(12);
  });

  it('sends the filters to the server and asks for the next page on "show more"', async () => {
    const f = TestBed.createComponent(Opportunities);
    f.detectChanges();
    ctrl.expectOne((r) => r.url === '/api/v1/opportunities').flush(page([OPP], 2));
    await settle(f);

    const more = [...(f.nativeElement as HTMLElement).querySelectorAll('button')].find((b) => b.textContent?.includes('Show more'))!;
    more.click();
    const request = ctrl.expectOne((r) => r.url === '/api/v1/opportunities');
    expect(request.request.params.get('page')).toBe('1');
    request.flush(page([{ ...OPP, id: 'o2', title: 'Second' }], 2));
    await settle(f);
    expect(text(f)).toContain('Second');
  });

  it('shows the rating and the reviews of the company on the opportunity, and still shows it without them', async () => {
    const f = TestBed.createComponent(OpportunityDetail);
    f.componentRef.setInput('id', 'o1');
    f.detectChanges();
    ctrl.expectOne('/api/v1/opportunities/o1').flush({ ...OPP, companyId: 'c1' });
    await new Promise((resolve) => setTimeout(resolve, 0));
    ctrl.expectOne('/api/v1/reviews/companies/c1').flush({ average: 4.5, count: 2, items: [
      { stars: 5, comment: 'Paid on time', authorName: 'Sara B.', authorRole: 'STUDENT', opportunityTitle: 'Logo',
        createdAt: '2026-12-01T10:00:00Z' },
      { stars: 4, comment: '', authorName: 'Ali K.', authorRole: 'STUDENT', opportunityTitle: 'Flyer',
        createdAt: '2026-11-01T10:00:00Z' }] });
    await settle(f);
    expect(text(f)).toContain('4.5');
    expect(text(f)).toContain('2 reviews');
    expect(text(f)).toContain('Paid on time');

    const g = TestBed.createComponent(OpportunityDetail);
    g.componentRef.setInput('id', 'o1');
    g.detectChanges();
    ctrl.expectOne('/api/v1/opportunities/o1').flush({ ...OPP, companyId: 'c2' });
    await new Promise((resolve) => setTimeout(resolve, 0));
    ctrl.expectOne('/api/v1/reviews/companies/c2').flush({}, { status: 500, statusText: 'Server Error' });
    await settle(g);
    expect(text(g)).toContain('Logo for a café');
    expect(text(g)).not.toContain('No reviews');
  });

  it('says so when a company has no reviews yet', async () => {
    const f = TestBed.createComponent(OpportunityDetail);
    f.componentRef.setInput('id', 'o1');
    f.detectChanges();
    ctrl.expectOne('/api/v1/opportunities/o1').flush({ ...OPP, companyId: 'c1' });
    await new Promise((resolve) => setTimeout(resolve, 0));
    ctrl.expectOne('/api/v1/reviews/companies/c1').flush({ average: 0, count: 0, items: [] });
    await settle(f);
    expect(text(f)).toContain('No reviews of this company yet.');
  });

  it('lets a verified student apply and a student who is not verified go to verification', async () => {
    TestBed.inject(AuthStore).user.set(user('STUDENT'));
    const verification = TestBed.inject(VerificationStore);
    const f = TestBed.createComponent(OpportunityDetail);
    f.componentRef.setInput('id', 'o1');
    f.detectChanges();
    ctrl.expectOne('/api/v1/opportunities/o1').flush(OPP);
    await new Promise((resolve) => setTimeout(resolve, 0));
    ctrl.expectOne('/api/v1/verification/me').flush({ status: 'NOT_STARTED', documents: [], attempt: 0,
      attemptsBeforeSeniorReview: 3, currentPrivacyVersion: '1.0' });
    await settle(f);

    expect(text(f)).toContain('Only verified students can apply.');
    expect(verification.status()).toBe('NOT_STARTED');
  });

  it('sends the application through the API when a verified student submits the form', async () => {
    TestBed.inject(AuthStore).user.set(user('STUDENT'));
    const f = TestBed.createComponent(OpportunityDetail);
    f.componentRef.setInput('id', 'o1');
    f.detectChanges();
    ctrl.expectOne('/api/v1/opportunities/o1').flush(OPP);
    await new Promise((resolve) => setTimeout(resolve, 0));
    ctrl.expectOne('/api/v1/verification/me').flush({ status: 'APPROVED', documents: [], attempt: 1,
      attemptsBeforeSeniorReview: 3, currentPrivacyVersion: '1.0' });
    await new Promise((resolve) => setTimeout(resolve, 0));
    ctrl.expectOne('/api/v1/portfolio/cv').flush({ present: true, fileName: 'my-cv.pdf', sizeBytes: 1200,
      uploadedAt: '2026-12-10T10:00:00Z' });
    await settle(f);
    expect(text(f)).toContain('Attach my CV (my-cv.pdf)');

    const price = (f.nativeElement as HTMLElement).querySelector('#offer') as HTMLInputElement;
    price.value = '450';
    price.dispatchEvent(new Event('input'));
    const box = (f.nativeElement as HTMLElement).querySelector('#message') as HTMLTextAreaElement;
    box.value = 'I designed three logos for local shops.';
    box.dispatchEvent(new Event('input'));
    const form = (f.nativeElement as HTMLElement).querySelector('form') as HTMLFormElement;
    const submit = new Event('submit', { cancelable: true });
    form.dispatchEvent(submit);
    await new Promise((resolve) => setTimeout(resolve, 0));

    expect(submit.defaultPrevented).toBeTrue();
    const call = ctrl.expectOne('/api/v1/opportunities/o1/applications');
    expect(call.request.body).toEqual({ message: 'I designed three logos for local shops.', attachCv: true, offerPrice: 450 });
    call.flush({ id: 'a1' }, { status: 201, statusText: 'Created' });
  });

  it('shows a student who already applied the status instead of the form', async () => {
    TestBed.inject(AuthStore).user.set(user('STUDENT'));
    const f = TestBed.createComponent(OpportunityDetail);
    f.componentRef.setInput('id', 'o1');
    f.detectChanges();
    ctrl.expectOne('/api/v1/opportunities/o1').flush({ ...OPP, myApplication: 'SHORTLISTED' });
    await new Promise((resolve) => setTimeout(resolve, 0));
    ctrl.expectOne('/api/v1/verification/me').flush({ status: 'APPROVED', documents: [], attempt: 1,
      attemptsBeforeSeniorReview: 3, currentPrivacyVersion: '1.0' });
    await settle(f);
    expect(text(f)).toContain('Application sent');
    expect(text(f)).toContain('Status: Shortlisted');
  });

  it('shows a business the applicants with their school and lets it shortlist one', async () => {
    const f = TestBed.createComponent(ApplicantsPage);
    f.componentRef.setInput('id', 'o1');
    f.detectChanges();
    ctrl.expectOne('/api/v1/business/opportunities/o1/applications').flush([
      { id: 'a1', studentId: 's1', studentName: 'Yosri Ben Salah', school: 'ISTICOM Sousse', fieldOfStudy: 'CS', message: 'Hello there!',
        status: 'SEEN', createdAt: '2026-12-14T10:00:00Z', hasCv: false }]);
    await new Promise((resolve) => setTimeout(resolve, 0));
    ctrl.expectOne('/api/v1/business/opportunities/o1').flush(OPP);
    await settle(f);
    expect(text(f)).toContain('Yosri Ben Salah');
    expect(text(f)).toContain('ISTICOM Sousse');
    expect(text(f)).toContain('No price offered');
    expect(text(f)).toContain('No CV attached');

    ([...(f.nativeElement as HTMLElement).querySelectorAll('button')].find((b) => b.textContent?.includes('Shortlist')) as HTMLButtonElement).click();
    const call = ctrl.expectOne('/api/v1/business/applications/a1/answer');
    expect(call.request.body).toEqual({ status: 'SHORTLISTED' });
    call.flush(null, { status: 204, statusText: 'No Content' });
    await settle(f);
    expect(text(f)).toContain('Shortlisted');
  });

  it('shows each candidate price next to the budget, sorts by the lowest price and downloads a CV', async () => {
    const f = TestBed.createComponent(ApplicantsPage);
    f.componentRef.setInput('id', 'o1');
    f.detectChanges();
    const base = { studentId: 's', school: 'ISTIC', fieldOfStudy: 'CS', message: 'Hello there!', status: 'SEEN',
      createdAt: '2026-12-14T10:00:00Z' };
    ctrl.expectOne('/api/v1/business/opportunities/o1/applications').flush([
      { ...base, id: 'a1', studentName: 'First Applicant', offerPrice: 900, hasCv: true, cvFileName: 'first.pdf' },
      { ...base, id: 'a2', studentName: 'Second Applicant', offerPrice: 300, hasCv: false },
      { ...base, id: 'a3', studentName: 'Third Applicant', hasCv: false }]);
    await new Promise((resolve) => setTimeout(resolve, 0));
    ctrl.expectOne('/api/v1/business/opportunities/o1').flush({ ...OPP, budgetMin: 200, budgetMax: 500 });
    await settle(f);

    const el = f.nativeElement as HTMLElement;
    expect(text(f)).toContain('Offered price: 900 TND');
    expect(text(f)).toContain('Budget of the offer: 200 – 500 TND');
    const names = () => [...el.querySelectorAll('h3')].map((h) => h.textContent?.trim().split(' ')[0]);
    expect(names()).toEqual(['First', 'Second', 'Third']);

    const sort = el.querySelector('#sort') as HTMLSelectElement;
    sort.value = 'offer';
    sort.dispatchEvent(new Event('change'));
    await settle(f);
    expect(names()).toEqual(['Second', 'First', 'Third']);

    spyOn(URL, 'createObjectURL').and.returnValue('blob:cv');
    spyOn(URL, 'revokeObjectURL');
    const click = spyOn(HTMLAnchorElement.prototype, 'click');
    ([...el.querySelectorAll('button')].find((b) => b.textContent?.includes('Download CV')) as HTMLButtonElement).click();
    const request = ctrl.expectOne('/api/v1/business/applications/a1/cv');
    expect(request.request.responseType).toBe('blob');
    request.flush(new Blob(['%PDF-1.4']));
    await settle(f);
    expect(click).toHaveBeenCalled();
  });
});
