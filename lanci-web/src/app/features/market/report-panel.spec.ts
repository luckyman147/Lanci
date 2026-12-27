import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { I18n } from '../../core/i18n/i18n';
import { ReportPanel } from './report-panel';

async function settle<T>(f: ComponentFixture<T>): Promise<void> {
  await f.whenStable();
  await new Promise((resolve) => setTimeout(resolve, 0));
  f.detectChanges();
}

describe('report an opportunity', () => {
  let ctrl: HttpTestingController;
  const text = (f: ComponentFixture<unknown>) => (f.nativeElement as HTMLElement).textContent ?? '';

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

  function open(): ComponentFixture<ReportPanel> {
    const f = TestBed.createComponent(ReportPanel);
    f.componentRef.setInput('opportunityId', 'o1');
    f.detectChanges();
    (f.nativeElement as HTMLElement).querySelector('button.link')!.dispatchEvent(new Event('click'));
    f.detectChanges();
    return f;
  }

  it('sends the reason and the words, then thanks the person', async () => {
    const f = open();
    const el = f.nativeElement as HTMLElement;
    const select = el.querySelector('#report-reason') as HTMLSelectElement;
    select.value = 'UNSAFE';
    select.dispatchEvent(new Event('change'));
    const area = el.querySelector('#report-details') as HTMLTextAreaElement;
    area.value = '  Asks me to pay first  ';
    area.dispatchEvent(new Event('input'));
    el.querySelector('form')!.dispatchEvent(new Event('submit'));

    const post = ctrl.expectOne('/api/v1/opportunities/o1/report');
    expect(post.request.body).toEqual({ reason: 'UNSAFE', details: 'Asks me to pay first' });
    post.flush(null, { status: 204, statusText: 'No Content' });
    await settle(f);

    expect(text(f)).toContain('Thank you');
    expect(el.querySelector('form')).toBeNull();
  });

  it('explains a refusal in the person\'s own words and keeps the form', async () => {
    const f = open();
    (f.nativeElement as HTMLElement).querySelector('form')!.dispatchEvent(new Event('submit'));
    ctrl.expectOne('/api/v1/opportunities/o1/report').flush({ code: 'WRONG_STATE', status: 409 },
      { status: 409, statusText: 'Conflict' });
    await settle(f);

    expect(text(f)).toContain('already reported this opportunity, or it is yours');
    expect((f.nativeElement as HTMLElement).querySelector('form')).not.toBeNull();
  });

  it('asks for a few words when the reason is "other"', async () => {
    const f = open();
    const select = (f.nativeElement as HTMLElement).querySelector('#report-reason') as HTMLSelectElement;
    select.value = 'OTHER';
    select.dispatchEvent(new Event('change'));
    (f.nativeElement as HTMLElement).querySelector('form')!.dispatchEvent(new Event('submit'));
    ctrl.expectOne('/api/v1/opportunities/o1/report').flush({ code: 'VALIDATION_FAILED', errors: [{ field: 'details', code: 'REQUIRED' }] },
      { status: 422, statusText: 'Unprocessable' });
    await settle(f);

    expect(text(f)).toContain('Write a few words');
  });
});
