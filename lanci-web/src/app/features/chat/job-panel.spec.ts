import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ApplicationStatus, JobView } from '../../core/api/models';
import { I18n } from '../../core/i18n/i18n';
import { JobPanel } from './job-panel';

const JOB = (status: ApplicationStatus, iAmStudent: boolean, extra: Partial<JobView> = {}): JobView => ({
  applicationId: 'a1', status, opportunityTitle: 'Logo', studentName: 'Sara', businessName: 'Café Lune', iAmStudent, ...extra,
});

async function settle<T>(f: ComponentFixture<T>): Promise<void> {
  await f.whenStable();
  await new Promise((resolve) => setTimeout(resolve, 0));
  f.detectChanges();
}

describe('job panel', () => {
  let ctrl: HttpTestingController;
  const el = (f: ComponentFixture<unknown>) => f.nativeElement as HTMLElement;

  async function open(job: JobView): Promise<ComponentFixture<JobPanel>> {
    const f = TestBed.createComponent(JobPanel);
    f.componentRef.setInput('applicationId', 'a1');
    f.detectChanges();
    ctrl.expectOne('/api/v1/applications/a1/job').flush(job);
    await settle(f);
    return f;
  }

  beforeEach(() => {
    localStorage.removeItem('lanci.lang');
    TestBed.configureTestingModule({
      providers: [provideZonelessChangeDetection(), provideHttpClient(), provideHttpClientTesting()],
    });
    ctrl = TestBed.inject(HttpTestingController);
    TestBed.inject(I18n).set('en');
  });

  afterEach(() => {
    ctrl.verify();
    localStorage.removeItem('lanci.lang');
  });

  it('lets the student deliver a note and a link, then shows the new state', async () => {
    const f = await open(JOB('ACCEPTED', true, { delivery: { note: 'old', link: 'https://x.tn', deliveredAt: '2026-12-01T10:00:00Z',
      changesNote: 'Make it blue', changesAt: '2026-12-02T10:00:00Z' } }));
    expect(el(f).textContent).toContain('Make it blue');

    const note = el(f).querySelector('#note') as HTMLTextAreaElement;
    note.value = 'Final files';
    note.dispatchEvent(new Event('input'));
    const link = el(f).querySelector('#link') as HTMLInputElement;
    link.value = 'https://drive.example.com/x';
    link.dispatchEvent(new Event('input'));
    f.detectChanges();
    el(f).querySelector('form')!.dispatchEvent(new Event('submit'));

    const post = ctrl.expectOne((r) => r.method === 'POST' && r.url === '/api/v1/applications/a1/delivery');
    expect(post.request.body).toEqual({ note: 'Final files', link: 'https://drive.example.com/x' });
    post.flush(null);
    await settle(f);
    ctrl.expectOne('/api/v1/applications/a1/job').flush(JOB('DELIVERED', true, { delivery: {
      note: 'Final files', link: 'https://drive.example.com/x', deliveredAt: '2026-12-03T10:00:00Z' } }));
    await settle(f);
    expect(el(f).textContent).toContain('Waiting for the business to confirm');
    f.destroy();
  });

  it('shows the business the delivery with confirm and ask-for-changes', async () => {
    const f = await open(JOB('DELIVERED', false, { delivery: { note: 'Final files', link: 'https://drive.example.com/x',
      deliveredAt: '2026-12-01T10:00:00Z' } }));
    expect(el(f).textContent).toContain('Final files');
    expect((el(f).querySelector('a[target=_blank]') as HTMLAnchorElement).rel).toContain('noopener');
    expect(el(f).textContent).toContain('Confirm the work');

    (el(f).querySelector('button.btn-primary') as HTMLButtonElement).click();
    ctrl.expectOne((r) => r.method === 'POST' && r.url === '/api/v1/business/applications/a1/confirm').flush(null);
    await settle(f);
    ctrl.expectOne('/api/v1/applications/a1/job').flush(JOB('COMPLETED', false));
    await settle(f);
    expect(el(f).textContent).toContain('The job is complete');
    f.destroy();
  });

  it('asks for a review when complete, and shows the other side only once mine is written', async () => {
    const f = await open(JOB('COMPLETED', true));
    const select = el(f).querySelector('#stars') as HTMLSelectElement;
    select.value = '4';
    select.dispatchEvent(new Event('change'));
    el(f).querySelector('form')!.dispatchEvent(new Event('submit'));
    const post = ctrl.expectOne((r) => r.method === 'POST' && r.url === '/api/v1/applications/a1/review');
    expect(post.request.body).toEqual({ stars: 4, comment: '' });
    post.flush(null);
    await settle(f);
    ctrl.expectOne('/api/v1/applications/a1/job').flush(JOB('COMPLETED', true, {
      myReview: { stars: 4, comment: '', createdAt: '2026-12-03T10:00:00Z' } }));
    await settle(f);
    expect(el(f).textContent).toContain('Your review');
    expect(el(f).textContent).toContain('will show here once they have written it');
    f.destroy();
  });
});
