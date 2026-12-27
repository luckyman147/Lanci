import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { DocKind, VerificationDetails, VerificationState } from './models';

const BASE = '/api/v1/verification/me';

/** The student's own verification (W04 to W06). Tokens and headers come from the interceptors. */
@Injectable({ providedIn: 'root' })
export class VerificationApi {
  private readonly http = inject(HttpClient);

  status(): Observable<VerificationState> {
    return this.http.get<VerificationState>(BASE);
  }

  saveDetails(details: VerificationDetails): Observable<VerificationState> {
    return this.http.put<VerificationState>(`${BASE}/details`, details);
  }

  acceptConsent(version: string): Observable<VerificationState> {
    return this.http.post<VerificationState>(`${BASE}/consent`, { version });
  }

  upload(kind: DocKind, file: File): Observable<VerificationState> {
    const body = new FormData();
    body.append('kind', kind);
    body.append('file', file);
    return this.http.post<VerificationState>(`${BASE}/documents`, body);
  }

  submit(): Observable<VerificationState> {
    return this.http.post<VerificationState>(`${BASE}/submit`, {});
  }

  restart(): Observable<VerificationState> {
    return this.http.post<VerificationState>(`${BASE}/restart`, {});
  }
}
