import { HttpErrorResponse } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { I18n } from '../i18n/i18n';
import { describe as describeError } from './problem';

function failure(status: number, body: object): HttpErrorResponse {
  return new HttpErrorResponse({ status, error: body });
}

describe('API error messages', () => {
  let i18n: I18n;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideZonelessChangeDetection()] });
    i18n = TestBed.inject(I18n);
    i18n.set('en');
  });

  it('says how many attempts are left after a wrong password', () => {
    const d = describeError(failure(401, { code: 'INVALID_CREDENTIALS', attemptsLeft: 3 }), i18n);
    expect(d.message).toBe('The email or the password is not correct. 3 attempts left.');
  });

  it('turns the lock into minutes and says what to do', () => {
    const d = describeError(failure(423, { code: 'ACCOUNT_LOCKED', retryAfterSeconds: 840 }), i18n);
    expect(d.message).toContain('14 minutes');
    expect(d.message).toContain('reset your password');
  });

  it('puts a duplicate email and a weak password on their fields', () => {
    expect(describeError(failure(409, { code: 'EMAIL_ALREADY_USED' }), i18n).fields['email']).toBeTruthy();
    expect(describeError(failure(422, { code: 'WEAK_PASSWORD' }), i18n).fields['password']).toBeTruthy();
  });

  it('reads a problem that is still inside the envelope', () => {
    const body = { success: false, status: 409, message: 'x', error: { code: 'EMAIL_ALREADY_USED' }, meta: {} };
    expect(describeError(failure(409, body), i18n).fields['email']).toBeTruthy();
  });

  it('tells a network failure from a server error', () => {
    expect(describeError(new HttpErrorResponse({ status: 0 }), i18n).message).toContain('Cannot connect');
    expect(describeError(failure(500, {}), i18n).message).toContain('Something went wrong');
  });

  it('asks people to wait after a rate limit, from the service or from the gateway', () => {
    expect(describeError(failure(429, { code: 'RATE_LIMITED', retryAfterSeconds: 12 }), i18n).message)
      .toBe('Too many requests in a short time. Try again in 12 seconds.');
    expect(describeError(failure(429, {}), i18n).message).toContain('Try again in 30 seconds');
    i18n.set('fr');
    expect(describeError(failure(429, { code: 'RATE_LIMITED', retryAfterSeconds: 5 }), i18n).message)
      .toContain('Réessayez dans 5 secondes');
  });

  it('answers in the chosen language, including Arabic', () => {
    i18n.set('ar');
    expect(describeError(failure(410, { code: 'TOKEN_EXPIRED' }), i18n).message).toContain('انتهت صلاحية');
  });
});
