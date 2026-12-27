import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { I18n } from '../../core/i18n/i18n';
import { ForgotPassword } from './forgot-password';
import { ResetPassword } from './reset-password';

/**
 * These tests send a real "submit" event to the form, the way a browser does. Calling the component's method
 * directly missed a bug: without a form group the browser submitted the form the old way and sent nothing.
 */
describe('password recovery forms', () => {
  let ctrl: HttpTestingController;
  const root = (f: ComponentFixture<unknown>) => f.nativeElement as HTMLElement;
  const type = (f: ComponentFixture<unknown>, selector: string, value: string) => {
    const e = root(f).querySelector(selector) as HTMLInputElement;
    e.value = value;
    e.dispatchEvent(new Event('input'));
  };
  const submit = (f: ComponentFixture<unknown>) =>
    root(f).querySelector('form')!.dispatchEvent(new Event('submit', { cancelable: true }));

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

  it('forgot password sends the email when the form is submitted, and shows the neutral answer', async () => {
    const f = TestBed.createComponent(ForgotPassword);
    f.detectChanges();
    type(f, '#email', 'sami@example.tn');
    submit(f);
    const request = ctrl.expectOne('/api/v1/auth/forgot-password');
    expect(request.request.body).toEqual({ email: 'sami@example.tn' });
    request.flush(null, { status: 202, statusText: 'Accepted' });
    await f.whenStable();
    f.detectChanges();
    expect(root(f).querySelector('.alert.ok')).not.toBeNull();
  });

  it('forgot password sends nothing for an invalid address', () => {
    const f = TestBed.createComponent(ForgotPassword);
    f.detectChanges();
    type(f, '#email', 'not-an-email');
    submit(f);
    ctrl.expectNone('/api/v1/auth/forgot-password');
  });

  it('reset password sends the token and the new password when the form is submitted', async () => {
    const f = TestBed.createComponent(ResetPassword);
    f.componentRef.setInput('token', 'tok-123');
    f.detectChanges();
    type(f, '#password', 'Zx-9-long-strong-pass');
    submit(f);
    const request = ctrl.expectOne('/api/v1/auth/reset-password');
    expect(request.request.body).toEqual({ token: 'tok-123', newPassword: 'Zx-9-long-strong-pass' });
    request.flush(null, { status: 204, statusText: 'No Content' });
    await f.whenStable();
    f.detectChanges();
    expect(root(f).querySelector('.alert.ok')).not.toBeNull();
  });
});
