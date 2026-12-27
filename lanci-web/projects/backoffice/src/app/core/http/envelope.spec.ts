import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { envelopeInterceptor } from './envelope';

const meta = { traceId: 't-1', durationMs: 3, timestamp: '2026-12-18T10:00:00.000Z', path: '/api/v1/x' };

describe('envelopeInterceptor', () => {
  let http: HttpClient;
  let backend: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideZonelessChangeDetection(), provideHttpClient(withInterceptors([envelopeInterceptor])), provideHttpClientTesting()],
    });
    http = TestBed.inject(HttpClient);
    backend = TestBed.inject(HttpTestingController);
  });

  afterEach(() => backend.verify());

  it('hands over the data of a success', () => {
    let got: unknown;
    http.get('/api/v1/x').subscribe((b) => (got = b));
    backend.expectOne('/api/v1/x').flush({ success: true, status: 200, message: 'OK', data: { id: 1 }, meta });
    expect(got).toEqual({ id: 1 });
  });

  it('hands over a list as the list', () => {
    let got: unknown;
    http.get('/api/v1/x').subscribe((b) => (got = b));
    backend.expectOne('/api/v1/x').flush({ success: true, status: 200, message: 'OK', data: ['a', 'b'], meta });
    expect(got).toEqual(['a', 'b']);
  });

  it('keeps an answer without a body empty', () => {
    let got: unknown = 'unset';
    http.delete('/api/v1/x').subscribe((b) => (got = b));
    backend.expectOne('/api/v1/x').flush(null, { status: 204, statusText: 'No Content' });
    expect(got).toBeNull();
  });

  it('leaves a body that is not an envelope alone', () => {
    let got: unknown;
    http.get('/api/v1/x').subscribe((b) => (got = b));
    backend.expectOne('/api/v1/x').flush({ items: [], success: 'maybe' });
    expect(got).toEqual({ items: [], success: 'maybe' });
  });

  it('puts the problem of a failure where the services look for it', () => {
    let failure: any;
    http.get('/api/v1/x').subscribe({ error: (e) => (failure = e) });
    backend.expectOne('/api/v1/x').flush(
      { success: false, status: 409, message: 'Taken', error: { code: 'EMAIL_ALREADY_USED', title: 'Taken' }, meta },
      { status: 409, statusText: 'Conflict' });
    expect(failure.status).toBe(409);
    expect(failure.error.code).toBe('EMAIL_ALREADY_USED');
  });

  it('passes a failure that is not an envelope through', () => {
    let failure: any;
    http.get('/api/v1/x').subscribe({ error: (e) => (failure = e) });
    backend.expectOne('/api/v1/x').flush('Bad gateway', { status: 502, statusText: 'Bad Gateway' });
    expect(failure.status).toBe(502);
    expect(failure.error).toBe('Bad gateway');
  });
});
