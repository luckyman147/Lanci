import { HttpErrorResponse, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { Component, provideZonelessChangeDetection, signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { AdminApi } from './core/admin-api';
import { appHeaderInterceptor, tokenInterceptor } from './core/interceptors';
import { messageOf } from './core/problem';
import { ACTIONS, detailText } from './features/activity-log';
import { Pager, ReasonForm, barHeights, stateClass, words } from './features/parts';
import { settingValid } from './features/settings';

describe('back office helpers', () => {
  it('scales a bar series to its largest value and keeps zero as a thin line', () => {
    expect(barHeights([0, 5, 10])).toEqual([0, 50, 100]);
    expect(barHeights([0, 0, 0])).toEqual([0, 0, 0]);
    expect(barHeights([])).toEqual([]);
  });

  it('writes codes the way people read them, and colours a state', () => {
    expect(words('SUPER_ADMIN')).toBe('Super admin');
    expect(words('PENDING_EMAIL')).toBe('Pending email');
    expect(stateClass('ACTIVE')).toBe('ok');
    expect(stateClass('SUSPENDED')).toBe('late');
    expect(stateClass('HIDDEN')).toBe('wait');
  });

  it('shows what an activity entry carries besides its reason, in one line', () => {
    expect(detailText({ reason: 'Spam', detail: { reason: 'Spam', from: 30, to: 12, nested: { a: 1 }, none: null } }))
      .toBe('from: 30 · to: 12');
    expect(detailText({ detail: {} })).toBe('');
    expect(ACTIONS).toContain('USER_SUSPENDED');
    expect(new Set(ACTIONS).size).toBe(ACTIONS.length);
  });

  it('accepts a setting only as a whole number inside its range', () => {
    const range = { min: 1, max: 500 };
    expect(settingValid(range, '30')).toBeTrue();
    expect(settingValid(range, '1')).toBeTrue();
    for (const bad of ['', '0', '501', '2.5', 'abc', ' ']) expect(settingValid(range, bad)).withContext(bad).toBeFalse();
  });

  it('explains the new refusals in one sentence', () => {
    const refused = (code: string, status = 409, errors?: { field: string }[]) =>
      messageOf(new HttpErrorResponse({ status, error: { code, errors } }));
    expect(refused('LAST_SUPER_ADMIN')).toContain('last super-admin');
    expect(refused('ESCALATION_DENIED', 403)).toContain('your own access');
    expect(refused('VALIDATION_FAILED', 422, [{ field: 'reason' }])).toContain('reason');
    expect(refused('VALIDATION_FAILED', 422, [{ field: 'value' }])).toContain('Check the form');
    expect(refused('OUT_OF_RANGE', 422)).toContain('range');
  });
});

describe('admin api', () => {
  let ctrl: HttpTestingController;
  let api: AdminApi;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideZonelessChangeDetection(), provideRouter([]),
        provideHttpClient(withInterceptors([appHeaderInterceptor, tokenInterceptor])), provideHttpClientTesting()],
    });
    ctrl = TestBed.inject(HttpTestingController);
    api = TestBed.inject(AdminApi);
  });

  afterEach(() => ctrl.verify());

  it('asks for users with only the filters that are filled', () => {
    api.users(' sana ', '', 'SUSPENDED', 2).subscribe();
    const r = ctrl.expectOne((x) => x.url === '/api/v1/admin/users');
    expect(r.request.params.get('q')).toBe('sana');
    expect(r.request.params.get('status')).toBe('SUSPENDED');
    expect(r.request.params.has('role')).toBeFalse();
    expect(r.request.params.get('page')).toBe('2');
    r.flush({ items: [], total: 0, page: 2, size: 20 });
  });

  it('sends the reason with a suspension, a reactivation and a moderation decision', () => {
    api.suspend('u1', 'Fake documents').subscribe();
    const suspend = ctrl.expectOne('/api/v1/admin/users/u1/suspend');
    expect(suspend.request.body).toEqual({ reason: 'Fake documents' });
    suspend.flush(null);
    api.reactivate('u1', 'Confirmed').subscribe();
    ctrl.expectOne('/api/v1/admin/users/u1/reactivate').flush(null);
    api.decide('o1', 'hide', 'Asks for a fee').subscribe();
    const hide = ctrl.expectOne('/api/v1/admin/reports/o1/hide');
    expect(hide.request.body).toEqual({ reason: 'Asks for a fee' });
    hide.flush(null);
  });

  it('filters the activity log by action, day and target, and skips what is empty', () => {
    api.audit({ action: 'USER_SUSPENDED', from: '2026-12-01', to: '', target: ' ', page: 1 }).subscribe();
    const r = ctrl.expectOne((x) => x.url === '/api/v1/admin/audit');
    expect(r.request.params.get('action')).toBe('USER_SUSPENDED');
    expect(r.request.params.get('from')).toBe('2026-12-01');
    expect(r.request.params.has('to')).toBeFalse();
    expect(r.request.params.has('target')).toBeFalse();
    expect(r.request.params.get('page')).toBe('1');
    r.flush({ items: [], total: 0, page: 1, size: 25 });
  });

  it('changes a setting and a list value', () => {
    api.changeSetting('ai.dailyLimit', 12).subscribe();
    const put = ctrl.expectOne('/api/v1/admin/settings/ai.dailyLimit');
    expect(put.request.method).toBe('PUT');
    expect(put.request.body).toEqual({ value: 12 });
    put.flush({});
    api.changeListItem('schools', 'i1', { active: false }).subscribe();
    const patch = ctrl.expectOne('/api/v1/admin/lists/schools/i1');
    expect(patch.request.method).toBe('PATCH');
    patch.flush({});
  });

  it('reads the assistant counters from the assistant service', () => {
    api.aiStats().subscribe();
    ctrl.expectOne('/api/v1/ai/admin/stats').flush({});
  });
});

@Component({
  imports: [ReasonForm, Pager],
  template: `
    <bo-reason-form action="Suspend account" [danger]="true" (confirmed)="reasons.push($event)" (cancelled)="cancelled.set(true)" />
    <bo-pager [page]="page()" [size]="20" [total]="45" (go)="page.set($event)" />
  `,
})
class Host {
  reasons: string[] = [];
  cancelled = signal(false);
  page = signal(0);
}

describe('reason form and pager', () => {
  beforeEach(() => TestBed.configureTestingModule({ providers: [provideZonelessChangeDetection()] }));

  it('sends nothing until a reason of a few words is written, then sends it trimmed', async () => {
    const f = TestBed.createComponent(Host);
    f.detectChanges();
    const el = f.nativeElement as HTMLElement;
    const send = el.querySelector('button[type=submit]') as HTMLButtonElement;
    expect(send.disabled).toBeTrue();

    const area = el.querySelector('textarea') as HTMLTextAreaElement;
    area.value = '  Fake papers  ';
    area.dispatchEvent(new Event('input'));
    f.detectChanges();
    expect(send.disabled).toBeFalse();
    el.querySelector('form')!.dispatchEvent(new Event('submit'));
    expect(f.componentInstance.reasons).toEqual(['Fake papers']);

    (el.querySelectorAll('button[type=button]')[0] as HTMLButtonElement).click();
    expect(f.componentInstance.cancelled()).toBeTrue();
  });

  it('pages through a list: previous is off on the first page, next is off on the last', async () => {
    const f = TestBed.createComponent(Host);
    f.detectChanges();
    const pager = (f.nativeElement as HTMLElement).querySelector('bo-pager')!;
    const buttons = () => Array.from(pager.querySelectorAll('button')) as HTMLButtonElement[];
    expect(pager.textContent).toContain('1–20 of 45');
    expect(buttons()[0].disabled).toBeTrue();
    buttons()[1].click();
    f.detectChanges();
    expect(f.componentInstance.page()).toBe(1);
    f.componentInstance.page.set(2);
    f.detectChanges();
    expect(pager.textContent).toContain('41–45 of 45');
    expect(buttons()[1].disabled).toBeTrue();
  });
});
