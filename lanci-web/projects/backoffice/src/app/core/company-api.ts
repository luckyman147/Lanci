import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

const BASE = '/api/v1/admin/verification/companies';

export type CompanyDocKind = 'REGISTRY_EXTRACT' | 'REPRESENTATIVE_ID';
export type CompanyRejectReason =
  'UNREADABLE' | 'EXPIRED_DOCUMENT' | 'NAME_MISMATCH' | 'MISSING_DOCUMENT' | 'NOT_REGISTERED' | 'SUSPECTED_FRAUD' | 'OTHER';

export interface CompanyRow {
  id: string;
  legalName: string;
  taxId: string;
  submittedAt: string;
}

export interface CompanyQueue {
  rows: CompanyRow[];
  pending: number;
  decidedToday: number;
}

export interface CompanyCase {
  id: string;
  status: 'DRAFT' | 'PENDING' | 'APPROVED' | 'REJECTED';
  attempt: number;
  submittedAt?: string;
  details: { legalName: string; taxId: string; registryNumber: string; representativeName: string };
  documents: { kind: CompanyDocKind; fileName: string; sizeBytes: number }[];
  ownerEmail: string;
}

/** The reviewer's side of the company verification. */
@Injectable({ providedIn: 'root' })
export class CompanyOfficeApi {
  private readonly http = inject(HttpClient);

  queue(tab: 'PENDING' | 'DECIDED_TODAY'): Observable<CompanyQueue> {
    return this.http.get<CompanyQueue>(BASE, { params: new HttpParams().set('tab', tab) });
  }

  detail(id: string): Observable<CompanyCase> {
    return this.http.get<CompanyCase>(`${BASE}/${id}`);
  }

  /** The decrypted file. Every call is written to the access log on the server. */
  document(id: string, kind: CompanyDocKind): Observable<Blob> {
    return this.http.get(`${BASE}/${id}/documents/${kind}`, { responseType: 'blob' });
  }

  approve(id: string): Observable<void> {
    return this.http.post<void>(`${BASE}/${id}/approve`, {});
  }

  reject(id: string, reason: CompanyRejectReason, note: string): Observable<void> {
    return this.http.post<void>(`${BASE}/${id}/reject`, { reason, note });
  }
}
