import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { CaseView, DocKind, QueuePage, QueueTab, RejectReason } from './models';

const BASE = '/api/v1/admin/verification/cases';

/** The reviewer's endpoints (O03, O04). */
@Injectable({ providedIn: 'root' })
export class OfficeApi {
  private readonly http = inject(HttpClient);

  queue(tab: QueueTab, search: string): Observable<QueuePage> {
    let params = new HttpParams().set('tab', tab);
    if (search.trim()) params = params.set('q', search.trim());
    return this.http.get<QueuePage>(BASE, { params });
  }

  detail(id: string): Observable<CaseView> {
    return this.http.get<CaseView>(`${BASE}/${id}`);
  }

  claim(id: string): Observable<CaseView> {
    return this.http.post<CaseView>(`${BASE}/${id}/claim`, {});
  }

  /** The decrypted file. Every call is written to the access log on the server. */
  document(id: string, kind: DocKind): Observable<Blob> {
    return this.http.get(`${BASE}/${id}/documents/${kind}`, { responseType: 'blob' });
  }

  approve(id: string): Observable<void> {
    return this.http.post<void>(`${BASE}/${id}/approve`, {});
  }

  reject(id: string, reason: RejectReason, note: string): Observable<void> {
    return this.http.post<void>(`${BASE}/${id}/reject`, { reason, note });
  }

  escalate(id: string, note: string): Observable<void> {
    return this.http.post<void>(`${BASE}/${id}/escalate`, { note });
  }
}
