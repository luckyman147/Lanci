import { HttpClient, HttpEvent } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { CompanyVerificationState } from './models';

const BASE = '/api/v1/verification/company/me';

/** The verification of the signed-in business (identity-service). */
@Injectable({ providedIn: 'root' })
export class CompanyVerificationApi {
  private readonly http = inject(HttpClient);

  status(): Observable<CompanyVerificationState> {
    return this.http.get<CompanyVerificationState>(BASE);
  }

  saveDetails(details: { legalName: string; taxId: string; registryNumber: string; representativeName: string }): Observable<CompanyVerificationState> {
    return this.http.put<CompanyVerificationState>(`${BASE}/details`, details);
  }

  acceptConsent(version: string): Observable<CompanyVerificationState> {
    return this.http.post<CompanyVerificationState>(`${BASE}/consent`, { version });
  }

  /** Progress events tell how much of the file has been sent. */
  upload(kind: 'REGISTRY_EXTRACT' | 'REPRESENTATIVE_ID', file: File): Observable<HttpEvent<CompanyVerificationState>> {
    const body = new FormData();
    body.append('kind', kind);
    body.append('file', file);
    return this.http.post<CompanyVerificationState>(`${BASE}/documents`, body, { reportProgress: true, observe: 'events' });
  }

  submit(): Observable<CompanyVerificationState> {
    return this.http.post<CompanyVerificationState>(`${BASE}/submit`, {});
  }

  restart(): Observable<CompanyVerificationState> {
    return this.http.post<CompanyVerificationState>(`${BASE}/restart`, {});
  }
}
