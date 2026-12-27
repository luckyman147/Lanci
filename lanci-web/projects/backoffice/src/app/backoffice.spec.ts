import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { appHeaderInterceptor, tokenInterceptor } from './core/interceptors';
import { UserView } from './core/models';
import { messageOf } from './core/problem';
import { Session } from './core/session';
import { waitingText } from './features/queue';

const USER: UserView = {
  id: 'u1', email: 'sana@lanci.tn', roles: ['REVIEWER'], permissions: ['verification:case:read'], status: 'ACTIVE',
  mfa: true, profile: { firstName: 'Sana', lastName: 'Ayari', displayName: 'Sana A.', locale: 'en' },
};
const SESSION = { accessToken: 'tok-1', expiresIn: 900, user: USER };

describe('back office session and interceptors', () => {
  let ctrl: HttpTestingController;
  let session: Session;
  let http: HttpClient;

  beforeEach(() => {
    localStorage.removeItem('lanci.bo.session');
    TestBed.configureTestingModule({
      providers: [provideZonelessChangeDetection(), provideRouter([]),
        provideHttpClient(withInterceptors([appHeaderInterceptor, tokenInterceptor])), provideHttpClientTesting()],
    });
    ctrl = TestBed.inject(HttpTestingController);
    session = TestBed.inject(Session);
    http = TestBed.inject(HttpClient);
  });

  afterEach(() => {
    ctrl.verify();
    localStorage.removeItem('lanci.bo.session');
  });

  it('asks for the second step when the server says the code is required', async () => {
    const result = session.signIn('sana@lanci.tn', 'pw');
    const request = ctrl.expectOne('/api/v1/auth/login');
    expect(request.request.headers.get('X-LANCI-App')).toBe('backoffice');
    request.flush({ code: 'MFA_REQUIRED' }, { status: 401, statusText: 'Unauthorized' });
    expect(await result).toEqual({ kind: 'code' });
    expect(session.signedIn()).toBeFalse();
  });

  it('signs in with the code and keeps the token in memory only', async () => {
    const result = session.signIn('sana@lanci.tn', 'pw', '123456');
    const request = ctrl.expectOne('/api/v1/auth/login');
    expect(request.request.body).toEqual({ email: 'sana@lanci.tn', password: 'pw', otp: '123456' });
    request.flush(SESSION);
    expect(await result).toEqual({ kind: 'signed-in' });
    expect(session.accessToken()).toBe('tok-1');
    expect(session.can('verification:case:read')).toBeTrue();
    expect(session.can('identity:document:open')).toBeFalse();
    expect(JSON.stringify(localStorage)).not.toContain('tok-1');
  });

  it('starts the authenticator set-up for a first sign-in', async () => {
    const result = session.signIn('sana@lanci.tn', 'pw');
    ctrl.expectOne('/api/v1/auth/login').flush(
      { code: 'MFA_ENROLMENT_REQUIRED', enrolmentToken: 'enrol-1' }, { status: 428, statusText: 'Precondition Required' });
    expect(await result).toEqual({ kind: 'enrol', enrolmentToken: 'enrol-1' });

    const setup = session.setupAuthenticator('enrol-1');
    const call = ctrl.expectOne('/api/v1/auth/totp/setup');
    expect(call.request.headers.get('Authorization')).toBe('Bearer enrol-1');
    call.flush({ otpauthUri: 'otpauth://totp/x', secret: 'ABC' });
    expect((await setup).secret).toBe('ABC');
  });

  /** The refresh waits for a browser lock, so its request appears a moment later: wait for it, up to a second. */
  async function nextRequest(url: string) {
    for (let i = 0; i < 100; i++) {
      const found = ctrl.match(url);
      if (found.length) return found[0];
      await new Promise((resolve) => setTimeout(resolve, 10));
    }
    throw new Error(`no request to ${url}`);
  }

  it('refreshes once and retries when an action needs a token issued in the last 5 minutes', async () => {
    session.accessToken.set('old');
    const reply = firstValueFrom(http.post('/api/v1/admin/verification/cases/1/approve', {}));

    const first = ctrl.expectOne('/api/v1/admin/verification/cases/1/approve');
    expect(first.request.headers.get('Authorization')).toBe('Bearer old');
    first.flush({ code: 'REAUTH_REQUIRED' }, { status: 403, statusText: 'Forbidden' });
    (await nextRequest('/api/v1/auth/refresh')).flush({ accessToken: 'new', expiresIn: 900, user: USER });

    const retry = await nextRequest('/api/v1/admin/verification/cases/1/approve');
    expect(retry.request.headers.get('Authorization')).toBe('Bearer new');
    retry.flush(null, { status: 204, statusText: 'No Content' });
    await reply;
  });

  it('does not retry other refusals', async () => {
    session.accessToken.set('t');
    const reply = firstValueFrom(http.post('/api/v1/admin/verification/cases/1/approve', {})).catch((e) => e);
    ctrl.expectOne('/api/v1/admin/verification/cases/1/approve').flush(
      { code: 'CLAIM_REQUIRED' }, { status: 409, statusText: 'Conflict' });
    expect(messageOf(await reply)).toContain('Claim it again');
  });
});

describe('queue helpers', () => {
  it('writes the waiting time the way the mockup does', () => {
    expect(waitingText(25 * 60_000)).toBe('25 min');
    expect(waitingText(5 * 3_600_000)).toBe('5 h');
    expect(waitingText((28 * 60) * 60_000)).toBe('1 d 4 h');
    expect(waitingText(-5)).toBe('0 min');
  });
});
