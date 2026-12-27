import { HttpClient } from '@angular/common/http';
import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, TestRequest, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { firstValueFrom } from 'rxjs';
import { UserView } from '../api/models';
import { AuthStore } from './auth-store';
import { authInterceptor, headersInterceptor } from './interceptors';

const USER: UserView = {
  id: '1', email: 'a@b.tn', roles: ['STUDENT'], permissions: ['profile:own:read'], status: 'ACTIVE',
  mfa: false, profile: { firstName: 'A', lastName: 'B', displayName: 'A B.', locale: 'fr' },
};
const REFRESH = '/api/v1/auth/refresh';
const UNAUTHORIZED = { status: 401, statusText: 'Unauthorized' };

/** The refresh waits for a browser lock, so requests appear a moment later: poll for them. */
async function take(ctrl: HttpTestingController, url: string, count: number): Promise<TestRequest[]> {
  const found: TestRequest[] = [];
  for (let i = 0; i < 100 && found.length < count; i++) {
    found.push(...ctrl.match(url));
    await new Promise((resolve) => setTimeout(resolve, 5));
  }
  return found;
}

describe('HTTP interceptors', () => {
  let http: HttpClient;
  let ctrl: HttpTestingController;
  let store: AuthStore;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideZonelessChangeDetection(),
        provideHttpClient(withInterceptors([headersInterceptor, authInterceptor])),
        provideHttpClientTesting(),
      ],
    });
    http = TestBed.inject(HttpClient);
    ctrl = TestBed.inject(HttpTestingController);
    store = TestBed.inject(AuthStore);
    store.set('old-token', USER);
  });

  afterEach(() => ctrl.verify());

  it('tells the API which app is calling and adds the token', async () => {
    const call = firstValueFrom(http.get('/api/v1/things'));
    const req = ctrl.expectOne('/api/v1/things');
    expect(req.request.headers.get('X-LANCI-App')).toBe('web');
    expect(req.request.headers.get('Authorization')).toBe('Bearer old-token');
    req.flush({});
    await call;
  });

  it('shares ONE refresh between parallel 401s and retries each call once with the new token', async () => {
    const first = firstValueFrom(http.get('/api/v1/things/1'));
    const second = firstValueFrom(http.get('/api/v1/things/2'));
    ctrl.expectOne('/api/v1/things/1').flush({}, UNAUTHORIZED);
    ctrl.expectOne('/api/v1/things/2').flush({}, UNAUTHORIZED);

    const refreshes = await take(ctrl, REFRESH, 1);
    expect(refreshes.length).toBe(1);
    refreshes[0].flush({ accessToken: 'new-token', tokenType: 'Bearer', expiresIn: 900, user: USER });
    expect((await take(ctrl, REFRESH, 1)).length).toBe(0);

    for (const url of ['/api/v1/things/1', '/api/v1/things/2']) {
      const [retry] = await take(ctrl, url, 1);
      expect(retry.request.headers.get('Authorization')).toBe('Bearer new-token');
      retry.flush({ ok: true });
    }
    expect(await first).toEqual({ ok: true });
    expect(await second).toEqual({ ok: true });
  });

  it('gives up and signs out when the refresh itself fails', async () => {
    const call = firstValueFrom(http.get('/api/v1/things')).catch((e) => e);
    ctrl.expectOne('/api/v1/things').flush({}, UNAUTHORIZED);

    (await take(ctrl, REFRESH, 1))[0].flush({}, UNAUTHORIZED);

    expect((await call).status).toBe(401);
    expect(store.signedIn()).toBeFalse();
  });

  it('never tries to refresh after a failed sign-in', async () => {
    const call = firstValueFrom(http.post('/api/v1/auth/login', {})).catch((e) => e);
    ctrl.expectOne('/api/v1/auth/login').flush({ code: 'INVALID_CREDENTIALS' }, UNAUTHORIZED);

    expect((await call).status).toBe(401);
    expect((await take(ctrl, REFRESH, 1)).length).toBe(0);
  });

  it('does not refresh after a wrong code or password typed in the account settings (an answer, not an expired token)', async () => {
    const call = firstValueFrom(http.post('/api/v1/auth/second-factor/totp/confirm', {})).catch((e) => e);
    ctrl.expectOne('/api/v1/auth/second-factor/totp/confirm').flush({ code: 'INVALID_OTP' }, UNAUTHORIZED);

    expect((await call).status).toBe(401);
    expect((await take(ctrl, REFRESH, 1)).length).toBe(0);
  });

  it('never tries to refresh for the public steps of the second sign-in step', async () => {
    const call = firstValueFrom(http.post('/api/v1/auth/second-factor/login/verify', {})).catch((e) => e);
    ctrl.expectOne('/api/v1/auth/second-factor/login/verify').flush({ code: 'INVALID_OTP' }, UNAUTHORIZED);

    expect((await call).status).toBe(401);
    expect((await take(ctrl, REFRESH, 1)).length).toBe(0);
  });

  it('leaves other servers alone', async () => {
    const call = firstValueFrom(http.get('https://example.org/data'));
    const req = ctrl.expectOne('https://example.org/data');
    expect(req.request.headers.has('Authorization')).toBeFalse();
    req.flush({});
    await call;
  });
});
