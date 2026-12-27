import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { UserView } from '../../core/api/models';
import { AuthStore } from '../../core/auth/auth-store';
import { I18n } from '../../core/i18n/i18n';
import { SignIn } from './sign-in';

const USER: UserView = {
  id: '1', email: 'a@b.tn', roles: ['STUDENT'], permissions: ['profile:own:read'], status: 'ACTIVE',
  mfa: false, profile: { firstName: 'Yosri', lastName: 'Ben Salah', displayName: 'Yosri B.', locale: 'fr' },
};
const SESSION = { accessToken: 'tok', tokenType: 'Bearer', expiresIn: 900, user: USER };
const UNAUTHORIZED = { status: 401, statusText: 'Unauthorized' };

/** The second step of the sign-in: the person picks authenticator app or email code, then enters the code. */
describe('sign-in, second step', () => {
  let ctrl: HttpTestingController;
  const root = (f: ComponentFixture<unknown>) => f.nativeElement as HTMLElement;
  const type = (f: ComponentFixture<unknown>, selector: string, value: string) => {
    const e = root(f).querySelector(selector) as HTMLInputElement;
    e.value = value;
    e.dispatchEvent(new Event('input'));
  };
  const submit = (f: ComponentFixture<unknown>, selector = 'form') =>
    root(f).querySelector(selector)!.dispatchEvent(new Event('submit', { cancelable: true }));
  const click = (f: ComponentFixture<unknown>, selector: string) =>
    (root(f).querySelector(selector) as HTMLElement).click();

  /** Password step answered with MFA_REQUIRED, like the API does for a person who turned the step on. */
  async function passwordStep(methods: string[], preferred: string): Promise<ComponentFixture<SignIn>> {
    const f = TestBed.createComponent(SignIn);
    f.detectChanges();
    type(f, '#email', 'yosri@example.tn');
    type(f, '#password', 'correct-horse-battery-1');
    submit(f);
    ctrl.expectOne('/api/v1/auth/login').flush(
      { code: 'MFA_REQUIRED', challengeToken: 'chal-1', methods, preferredMethod: preferred }, UNAUTHORIZED);
    await f.whenStable();
    f.detectChanges();
    return f;
  }

  beforeEach(() => {
    localStorage.removeItem('lanci.lang');
    TestBed.configureTestingModule({
      providers: [provideZonelessChangeDetection(), provideRouter([{ path: '**', children: [] }]),
        provideHttpClient(), provideHttpClientTesting()],
    });
    ctrl = TestBed.inject(HttpTestingController);
    TestBed.inject(I18n).set('en');
  });

  afterEach(() => {
    ctrl.verify();
    localStorage.removeItem('lanci.lang');
  });

  it('asks for the authenticator code first when that is the preferred method, and signs in with it', async () => {
    const f = await passwordStep(['TOTP', 'EMAIL'], 'TOTP');

    expect(root(f).querySelector('#second-step')).not.toBeNull();
    expect(root(f).querySelector('#password')).toBeNull();
    expect(root(f).querySelectorAll('[role="radio"]').length).toBe(2);
    expect(root(f).querySelector('[role="radio"][aria-checked="true"]')!.textContent).toContain('Authenticator app');

    type(f, '#code', '123456');
    submit(f, '#second-step');
    const verify = ctrl.expectOne('/api/v1/auth/second-factor/login/verify');
    expect(verify.request.body).toEqual({ challengeToken: 'chal-1', method: 'TOTP', code: '123456' });
    verify.flush(SESSION);
    await f.whenStable();

    expect(TestBed.inject(AuthStore).accessToken()).toBe('tok');
    expect(TestBed.inject(Router).url).toBe('/app/account');
  });

  it('lets the person choose the email code, sends it, and offers to send it again after a pause', async () => {
    const f = await passwordStep(['TOTP', 'EMAIL'], 'TOTP');

    (root(f).querySelectorAll('[role="radio"]')[1] as HTMLElement).click();
    f.detectChanges();
    expect(root(f).querySelector('#code')).toBeNull(); // no code field before a code was sent
    click(f, '#send-code');
    ctrl.expectOne('/api/v1/auth/second-factor/login/email-code').flush({ resendAfterSeconds: 30, expiresInSeconds: 600 });
    await f.whenStable();
    f.detectChanges();

    expect(root(f).querySelector('.alert.ok')).not.toBeNull();
    expect((root(f).querySelector('#send-code') as HTMLButtonElement).disabled).toBeTrue(); // waiting 30 s

    type(f, '#code', '654321');
    submit(f, '#second-step');
    const verify = ctrl.expectOne('/api/v1/auth/second-factor/login/verify');
    expect(verify.request.body).toEqual({ challengeToken: 'chal-1', method: 'EMAIL', code: '654321' });
    verify.flush(SESSION);
    await f.whenStable();
    expect(TestBed.inject(AuthStore).signedIn()).toBeTrue();
  });

  it('shows the message of a wrong code and keeps the step open', async () => {
    const f = await passwordStep(['EMAIL'], 'EMAIL');
    expect(root(f).querySelectorAll('[role="radio"]').length).toBe(0); // one method: nothing to choose

    click(f, '#send-code');
    ctrl.expectOne('/api/v1/auth/second-factor/login/email-code').flush({ resendAfterSeconds: 30, expiresInSeconds: 600 });
    await f.whenStable();
    f.detectChanges();
    type(f, '#code', '000000');
    submit(f, '#second-step');
    ctrl.expectOne('/api/v1/auth/second-factor/login/verify').flush({ code: 'INVALID_OTP' }, UNAUTHORIZED);
    await f.whenStable();
    f.detectChanges();

    expect(root(f).querySelector('.alert.error')!.textContent).toContain('That code is not correct.');
    expect(root(f).querySelector('#second-step')).not.toBeNull();
  });

  it('goes back to the password when the verification expired', async () => {
    const f = await passwordStep(['TOTP'], 'TOTP');

    type(f, '#code', '123456');
    submit(f, '#second-step');
    ctrl.expectOne('/api/v1/auth/second-factor/login/verify').flush({ code: 'TOKEN_EXPIRED' }, { status: 410, statusText: 'Gone' });
    await f.whenStable();
    f.detectChanges();

    expect(root(f).querySelector('#password')).not.toBeNull();
    expect(root(f).querySelector('.alert.error')!.textContent).toContain('Sign in again');
  });

  it('can go back to the password step', async () => {
    const f = await passwordStep(['TOTP', 'EMAIL'], 'EMAIL');

    click(f, '#second-step a');
    f.detectChanges();

    expect(root(f).querySelector('#password')).not.toBeNull();
    expect(root(f).querySelector('#second-step')).toBeNull();
  });

  describe('team members', () => {
    const STAFF = { ...USER, id: 's1', roles: ['ADMIN' as const], mfa: true };

    async function password(): Promise<ComponentFixture<SignIn>> {
      const f = TestBed.createComponent(SignIn);
      f.detectChanges();
      type(f, '#email', 'admin@lanci.tn');
      type(f, '#password', 'correct-horse-battery-1');
      submit(f);
      return f;
    }

    it('asks for the authenticator code after the password, sends it with the password again, and lands in the back office', async () => {
      const f = await password();
      ctrl.expectOne('/api/v1/auth/login').flush({ code: 'MFA_REQUIRED' }, UNAUTHORIZED);
      await f.whenStable();
      f.detectChanges();
      expect(root(f).querySelector('#staff-step')).not.toBeNull();
      expect(root(f).querySelector('#password')).toBeNull();
      expect(root(f).querySelector('app-qr-code')).toBeNull(); // not the first sign-in: no QR code

      type(f, '#staff-code', '123456');
      submit(f, '#staff-step');
      const login = ctrl.expectOne('/api/v1/auth/login');
      expect(login.request.body).toEqual({ email: 'admin@lanci.tn', password: 'correct-horse-battery-1', otp: '123456' });
      login.flush({ ...SESSION, user: STAFF });
      await f.whenStable();

      expect(TestBed.inject(AuthStore).user()!.mfa).toBeTrue();
      expect(TestBed.inject(Router).url).toBe('/admin/dashboard'); // the team's landing page, no second login
    });

    it('shows a wrong code as a message and keeps the step open', async () => {
      const f = await password();
      ctrl.expectOne('/api/v1/auth/login').flush({ code: 'MFA_REQUIRED' }, UNAUTHORIZED);
      await f.whenStable();
      f.detectChanges();

      type(f, '#staff-code', '000000');
      submit(f, '#staff-step');
      ctrl.expectOne('/api/v1/auth/login').flush({ code: 'INVALID_OTP' }, UNAUTHORIZED);
      await f.whenStable();
      f.detectChanges();

      expect(root(f).querySelector('.alert.error')!.textContent).toContain('That code is not correct.');
      expect(root(f).querySelector('#staff-step')).not.toBeNull();
    });

    it('sets up the authenticator app by QR code the first time, then opens the back office', async () => {
      const f = await password();
      ctrl.expectOne('/api/v1/auth/login').flush({ code: 'MFA_ENROLMENT_REQUIRED', enrolmentToken: 'enrol-1' },
        { status: 428, statusText: 'Precondition Required' });
      await f.whenStable();
      const setup = ctrl.expectOne('/api/v1/auth/totp/setup');
      expect(setup.request.headers.get('Authorization')).toBe('Bearer enrol-1');
      setup.flush({ otpauthUri: 'otpauth://totp/LANCI:admin@lanci.tn?secret=JBSWY3DPEHPK3PXP&issuer=LANCI', secret: 'JBSWY3DPEHPK3PXP' });
      await f.whenStable();
      f.detectChanges();

      expect(root(f).querySelector('app-qr-code svg path')!.getAttribute('d')!.length).toBeGreaterThan(200);
      expect(root(f).querySelector('#staff-secret')!.textContent).toBe('JBSW Y3DP EHPK 3PXP');

      type(f, '#staff-code', '654321');
      submit(f, '#staff-step');
      const activate = ctrl.expectOne('/api/v1/auth/totp/activate');
      expect(activate.request.headers.get('Authorization')).toBe('Bearer enrol-1');
      expect(activate.request.body).toEqual({ code: '654321' });
      activate.flush({ ...SESSION, user: STAFF });
      await f.whenStable();

      expect(TestBed.inject(Router).url).toBe('/admin/dashboard');
    });

    it('keeps the page a team member was asked to open', async () => {
      const f = TestBed.createComponent(SignIn);
      f.componentRef.setInput('returnUrl', '/admin/queue');
      f.detectChanges();
      type(f, '#email', 'admin@lanci.tn');
      type(f, '#password', 'correct-horse-battery-1');
      submit(f);
      ctrl.expectOne('/api/v1/auth/login').flush({ ...SESSION, user: STAFF });
      await f.whenStable();

      expect(TestBed.inject(Router).url).toBe('/admin/queue');
    });
  });
});
