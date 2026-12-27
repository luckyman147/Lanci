import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { SecondFactorView } from '../../core/api/models';
import { I18n } from '../../core/i18n/i18n';
import { SecondFactorSettings } from './second-factor-settings';

const BASE = '/api/v1/auth/second-factor';
const OFF: SecondFactorView = { enabled: false, method: null, totpConfigured: false, methods: ['EMAIL'] };
const ON_APP: SecondFactorView = { enabled: true, method: 'TOTP', totpConfigured: true, methods: ['TOTP', 'EMAIL'] };
const URI = 'otpauth://totp/LANCI:yosri@example.tn?secret=JBSWY3DPEHPK3PXPJBSWY3DPEHPK3PXP&issuer=LANCI';

/** Account settings: set up the authenticator app by QR code, use email codes, change the method, turn it off. */
describe('second-factor settings', () => {
  let ctrl: HttpTestingController;
  const root = (f: ComponentFixture<unknown>) => f.nativeElement as HTMLElement;
  const type = (f: ComponentFixture<unknown>, selector: string, value: string) => {
    const e = root(f).querySelector(selector) as HTMLInputElement;
    e.value = value;
    e.dispatchEvent(new Event('input'));
  };
  const submit = (f: ComponentFixture<unknown>, selector: string) =>
    root(f).querySelector(selector)!.dispatchEvent(new Event('submit', { cancelable: true }));
  const click = (f: ComponentFixture<unknown>, selector: string) =>
    (root(f).querySelector(selector) as HTMLElement).click();
  /** Lets the pending promises of the component finish (a macrotask), then draws what changed. */
  const settle = async (f: ComponentFixture<unknown>) => {
    await f.whenStable();
    await new Promise((resolve) => setTimeout(resolve));
    f.detectChanges();
  };

  async function open(view: SecondFactorView): Promise<ComponentFixture<SecondFactorSettings>> {
    const f = TestBed.createComponent(SecondFactorSettings);
    f.detectChanges();
    ctrl.expectOne(BASE).flush(view);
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

  it('shows that it is off and offers both ways to turn it on', async () => {
    const f = await open(OFF);

    expect(root(f).querySelector('#sf-status')!.textContent).toContain('Off');
    expect(root(f).querySelector('#sf-setup-app')).not.toBeNull();
    expect(root(f).querySelector('#sf-setup-email')).not.toBeNull();
  });

  it('draws the QR code and the secret, then turns it on with the first code', async () => {
    const f = await open(OFF);

    click(f, '#sf-setup-app');
    ctrl.expectOne(`${BASE}/totp/setup`).flush({ otpauthUri: URI, secret: 'JBSWY3DPEHPK3PXPJBSWY3DPEHPK3PXP' });
    await settle(f);

    const path = root(f).querySelector('app-qr-code svg path')!.getAttribute('d')!;
    expect(path.length).toBeGreaterThan(200);
    expect(root(f).querySelector('app-qr-code svg')!.getAttribute('aria-label')).toBe('QR code to set up the authenticator app');
    expect(root(f).querySelector('#sf-secret')!.textContent).toBe('JBSW Y3DP EHPK 3PXP JBSW Y3DP EHPK 3PXP');

    type(f, '#sf-code', '123456');
    submit(f, '#sf-totp-form');
    const confirm = ctrl.expectOne(`${BASE}/totp/confirm`);
    expect(confirm.request.body).toEqual({ code: '123456' });
    confirm.flush(ON_APP);
    await settle(f);

    expect(root(f).querySelector('#sf-status')!.textContent).toContain('On');
    expect(root(f).querySelector('app-qr-code')).toBeNull(); // the secret is gone from the page
    expect(root(f).querySelector('.alert.ok')!.textContent).toContain('Two-step verification is on.');
  });

  it('does not send a code that is not six digits', async () => {
    const f = await open(OFF);
    click(f, '#sf-setup-app');
    ctrl.expectOne(`${BASE}/totp/setup`).flush({ otpauthUri: URI, secret: 'JBSWY3DPEHPK3PXP' });
    await settle(f);

    type(f, '#sf-code', '12');
    submit(f, '#sf-totp-form');

    ctrl.expectNone(`${BASE}/totp/confirm`);
  });

  it('keeps the setup open and says so when the first code is wrong', async () => {
    const f = await open(OFF);
    click(f, '#sf-setup-app');
    ctrl.expectOne(`${BASE}/totp/setup`).flush({ otpauthUri: URI, secret: 'JBSWY3DPEHPK3PXP' });
    await settle(f);

    type(f, '#sf-code', '000000');
    submit(f, '#sf-totp-form');
    ctrl.expectOne(`${BASE}/totp/confirm`).flush({ code: 'INVALID_OTP' }, { status: 401, statusText: 'Unauthorized' });
    await settle(f);

    expect(root(f).querySelector('.alert.error')!.textContent).toContain('That code is not correct.');
    expect(root(f).querySelector('#sf-totp-form')).not.toBeNull();
  });

  it('turns it on with codes sent by email', async () => {
    const f = await open(OFF);

    click(f, '#sf-setup-email');
    ctrl.expectOne(`${BASE}/email/send`).flush({ resendAfterSeconds: 30, expiresInSeconds: 600 });
    await settle(f);
    type(f, '#sf-email-code', '246810');
    submit(f, '#sf-email-form');
    const enable = ctrl.expectOne(`${BASE}/email/enable`);
    expect(enable.request.body).toEqual({ code: '246810' });
    enable.flush({ enabled: true, method: 'EMAIL', totpConfigured: false, methods: ['EMAIL'] });
    await settle(f);

    expect(root(f).querySelector('#sf-status')!.textContent).toContain('On');
    expect(root(f).querySelector('#sf-add-app')).not.toBeNull(); // the app can be added later
  });

  it('asks the server for the email code with the right purpose', async () => {
    const f = await open(OFF);

    click(f, '#sf-setup-email');
    const send = ctrl.expectOne(`${BASE}/email/send`);
    expect(send.request.body).toEqual({ purpose: 'ENABLE' });
    send.flush({ resendAfterSeconds: 30, expiresInSeconds: 600 });
  });

  it('changes the method offered first at sign-in', async () => {
    const f = await open(ON_APP);

    (root(f).querySelectorAll('[role="radio"]')[1] as HTMLElement).click();
    const put = ctrl.expectOne(`${BASE}/method`);
    expect(put.request.method).toBe('PUT');
    expect(put.request.body).toEqual({ method: 'EMAIL' });
    put.flush({ ...ON_APP, method: 'EMAIL' });
    await settle(f);

    expect(root(f).querySelector('[role="radio"][aria-checked="true"]')!.textContent).toContain('Code by email');
  });

  it('turns it off with the password and an authenticator code', async () => {
    const f = await open(ON_APP);

    click(f, '#sf-disable');
    f.detectChanges();
    type(f, '#sf-password', 'correct-horse-battery-1');
    type(f, '#sf-disable-code', '123456');
    f.detectChanges();
    submit(f, '#sf-disable-form');
    const off = ctrl.expectOne(`${BASE}/disable`);
    expect(off.request.body).toEqual({ password: 'correct-horse-battery-1', method: 'TOTP', code: '123456' });
    off.flush(null, { status: 204, statusText: 'No Content' });
    await settle(f);
    ctrl.expectOne(BASE).flush(OFF);
    await settle(f);

    expect(root(f).querySelector('#sf-status')!.textContent).toContain('Off');
  });

  it('turns it off with an email code when the phone is not at hand', async () => {
    const f = await open(ON_APP);

    click(f, '#sf-disable');
    f.detectChanges();
    (root(f).querySelectorAll('#sf-disable-form [role="radio"]')[1] as HTMLElement).click();
    f.detectChanges();
    click(f, '#sf-send-disable');
    const send = ctrl.expectOne(`${BASE}/email/send`);
    expect(send.request.body).toEqual({ purpose: 'DISABLE' });
    send.flush({ resendAfterSeconds: 30, expiresInSeconds: 600 });
    await settle(f);
    type(f, '#sf-password', 'correct-horse-battery-1');
    type(f, '#sf-disable-code', '111111');
    f.detectChanges();
    submit(f, '#sf-disable-form');

    const off = ctrl.expectOne(`${BASE}/disable`);
    expect(off.request.body.method).toBe('EMAIL');
    off.flush(null, { status: 204, statusText: 'No Content' });
    await settle(f);
    ctrl.expectOne(BASE).flush(OFF);
    await settle(f);
  });
});
